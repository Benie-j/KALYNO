-- Test de cohérence géré dans la base : contenu, durée, seuil de validation et liens logiques.
-- Le test est créé au statut 'draft' : seuls les administrateurs le voient tant qu'il n'est pas publié.
-- Idempotente : peut être rejouée sans écraser un test déjà modifié ou publié.
--
-- Retour arrière (manuel) :
--   delete from public.psy_tests where id = md5('coherence-v1:test')::uuid;   -- supprime aussi questions et liens (cascade)
--   delete from public.psy_categories where id = md5('coherence-v1:category')::uuid;
--   drop table if exists public.psy_coherence_relations;
--   alter table public.psy_questions drop constraint if exists psy_questions_id_test_key;
--   alter table public.psy_tests drop column if exists pass_percent;
--   alter table public.psy_tests drop constraint psy_tests_format_check,
--     add constraint psy_tests_format_check check (format is null or format = any (array['aptitude','personality']));

-- 1. Nouveau format de test : 'coherence'. Les anciennes versions de l'app l'ignorent (format inconnu = test masqué).
alter table public.psy_tests drop constraint if exists psy_tests_format_check;
alter table public.psy_tests add constraint psy_tests_format_check
  check (format is null or format = any (array['aptitude'::text, 'personality'::text, 'coherence'::text]));

-- 2. Seuil de validation propre à chaque test (la durée reste time_limit_seconds).
alter table public.psy_tests add column if not exists pass_percent smallint;
alter table public.psy_tests drop constraint if exists psy_tests_pass_percent_check;
alter table public.psy_tests add constraint psy_tests_pass_percent_check
  check (pass_percent is null or (pass_percent >= 1 and pass_percent <= 100));

-- 3. Les liens logiques ne peuvent relier que deux questions du même test.
do $$
begin
  if not exists (select 1 from pg_constraint where conname = 'psy_questions_id_test_key') then
    alter table public.psy_questions add constraint psy_questions_id_test_key unique (id, test_id);
  end if;
end $$;

create table if not exists public.psy_coherence_relations (
  id uuid primary key default gen_random_uuid(),
  test_id uuid not null references public.psy_tests(id) on delete cascade,
  relation_type text not null check (relation_type = any (array['negation'::text, 'exclusive'::text, 'implication'::text])),
  a_question_id uuid not null,
  b_question_id uuid not null,
  created_at timestamptz not null default now(),
  constraint psy_coherence_relations_distinct check (a_question_id <> b_question_id),
  constraint psy_coherence_relations_a_fkey foreign key (a_question_id, test_id)
    references public.psy_questions (id, test_id) on delete cascade,
  constraint psy_coherence_relations_b_fkey foreign key (b_question_id, test_id)
    references public.psy_questions (id, test_id) on delete cascade,
  constraint psy_coherence_relations_unique unique (test_id, relation_type, a_question_id, b_question_id)
);
comment on table public.psy_coherence_relations is
  'negation : a et b opposées ; exclusive : a et b jamais toutes deux vraies ; implication : a vraie entraîne b vraie.';
create index if not exists psy_coherence_relations_test_idx on public.psy_coherence_relations (test_id);

alter table public.psy_coherence_relations enable row level security;
drop policy if exists psy_coherence_relations_read on public.psy_coherence_relations;
create policy psy_coherence_relations_read on public.psy_coherence_relations for select to authenticated
  using (exists (select 1 from public.psy_tests t join public.psy_categories c on c.id = t.category_id
                 where t.id = psy_coherence_relations.test_id and t.status = 'published' and c.is_active));
drop policy if exists psy_coherence_relations_admin on public.psy_coherence_relations;
create policy psy_coherence_relations_admin on public.psy_coherence_relations for all to authenticated
  using ((select public.is_admin())) with check ((select public.is_admin()));
revoke all on public.psy_coherence_relations from anon, authenticated;
grant select, insert, update, delete on public.psy_coherence_relations to authenticated;

-- 4. Contenu : catégorie, test (draft), 20 affirmations, 10 liens.
insert into public.psy_categories (id, level_id, slug, title, description, position, is_active)
values (md5('coherence-v1:category')::uuid, 'TLE_A3', 'coherence', 'Test de cohérence',
        'Affirmations Vrai/Faux dont le professeur évaluateur contrôle la cohérence.', 90, true)
on conflict do nothing;

insert into public.psy_tests (id, category_id, difficulty, title, instructions, time_limit_seconds, position, status, format, source, pass_percent)
select md5('coherence-v1:test')::uuid, c.id, 'intermediaire', 'Test de cohérence',
       'Simulation d''entraînement conçue par KALYNO, non officielle. Juge chaque affirmation Vrai ou Faux en restant sincère : le professeur évaluateur repère les réponses qui se contredisent.',
       5400, 2, 'draft', 'coherence',
       'Simulation KALYNO — contenu original d''entraînement ; non officiel', 90
from public.psy_categories c where c.level_id = 'TLE_A3' and c.slug = 'coherence'
on conflict (id) do nothing;

-- correct_index est obligatoire dans le schéma : valeur neutre (0), ignorée par ce format.
insert into public.psy_questions (id, test_id, position, prompt, choices, correct_index, explanation, points)
select md5('coherence-v1:' || v.k)::uuid, md5('coherence-v1:test')::uuid, v.pos, v.prompt,
       '[{"text":"Vrai"},{"text":"Faux"}]'::jsonb, 0, '', 1
from (values
    ('s01', 1, 'Je termine toujours mes tâches à temps.'),
    ('s02', 2, 'Il m''arrive de terminer mes tâches en retard.'),
    ('s03', 3, 'Je ne perds jamais mon calme.'),
    ('s04', 4, 'Il m''arrive de perdre mon calme.'),
    ('s05', 5, 'Je préfère toujours travailler seul(e).'),
    ('s06', 6, 'Il m''arrive de préférer travailler en groupe.'),
    ('s07', 7, 'Je n''ai jamais menti.'),
    ('s08', 8, 'Il m''est déjà arrivé de mentir.'),
    ('s09', 9, 'Je respecte toujours les consignes.'),
    ('s10', 10, 'Il m''arrive de ne pas respecter une consigne.'),
    ('s11', 11, 'Je suis toujours en avance à mes rendez-vous.'),
    ('s12', 12, 'Je suis souvent en retard à mes rendez-vous.'),
    ('s13', 13, 'Je ne demande jamais d''aide, même quand je suis en difficulté.'),
    ('s14', 14, 'Quand je suis en difficulté, je demande de l''aide.'),
    ('s15', 15, 'J''ai déjà dirigé un groupe.'),
    ('s16', 16, 'J''ai déjà travaillé en groupe.'),
    ('s17', 17, 'J''ai déjà enseigné quelque chose à des enfants.'),
    ('s18', 18, 'J''ai déjà expliqué une notion à quelqu''un.'),
    ('s19', 19, 'Je ne remets jamais à plus tard ce que je dois faire.'),
    ('s20', 20, 'Il m''arrive de remettre à plus tard ce que je dois faire.')
) as v(k, pos, prompt)
where exists (select 1 from public.psy_tests where id = md5('coherence-v1:test')::uuid)
on conflict (id) do nothing;

insert into public.psy_coherence_relations (test_id, relation_type, a_question_id, b_question_id)
select md5('coherence-v1:test')::uuid, v.t, md5('coherence-v1:' || v.a)::uuid, md5('coherence-v1:' || v.b)::uuid
from (values
    ('negation', 's01', 's02'),
    ('negation', 's03', 's04'),
    ('negation', 's05', 's06'),
    ('negation', 's07', 's08'),
    ('negation', 's09', 's10'),
    ('exclusive', 's11', 's12'),
    ('exclusive', 's13', 's14'),
    ('implication', 's15', 's16'),
    ('implication', 's17', 's18'),
    ('negation', 's19', 's20')
) as v(t, a, b)
where exists (select 1 from public.psy_tests where id = md5('coherence-v1:test')::uuid)
on conflict (test_id, relation_type, a_question_id, b_question_id) do nothing;

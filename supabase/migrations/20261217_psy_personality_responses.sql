-- Réponses aux questionnaires de personnalité : aucune note, aucun trigger de score.
-- Table nouvelle, sans effet sur psy_attempts ni sur les tests d'aptitude.
create table public.psy_personality_responses (
  id uuid primary key default gen_random_uuid(),
  client_attempt_id text not null,
  user_id uuid not null default auth.uid(),
  test_id uuid references public.psy_tests(id) on delete set null,
  level_id text,
  test_title text not null default '',
  answers jsonb not null,
  finished_at timestamptz not null default now(),
  created_at timestamptz not null default now(),
  constraint psy_personality_answers_array check (jsonb_typeof(answers) = 'array' and jsonb_array_length(answers) between 1 and 500),
  unique (user_id, client_attempt_id)
);
create index psy_personality_user_idx on public.psy_personality_responses (user_id, finished_at desc);
create index psy_personality_test_idx on public.psy_personality_responses (test_id) where test_id is not null;

alter table public.psy_personality_responses enable row level security;
create policy psy_personality_own_insert on public.psy_personality_responses
  for insert to authenticated with check (user_id = (select auth.uid()));
create policy psy_personality_own_read on public.psy_personality_responses
  for select to authenticated using (user_id = (select auth.uid()) or (select public.is_admin()));
create policy psy_personality_admin_delete on public.psy_personality_responses
  for delete to authenticated using ((select public.is_admin()));

revoke all on public.psy_personality_responses from anon, authenticated;
grant select, insert, delete on public.psy_personality_responses to authenticated;

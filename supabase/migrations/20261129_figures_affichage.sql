-- =====================================================================
-- KALYNO — configuration de l'affichage des figures dans l'app Android
-- Projet Supabase : KALYNO (nscxeuaouowaemlqjagk)
-- Idempotent : peut être rejoué sans risque.
--
-- Constat avant ce script :
--   * document_figures / document_figure_placements / document_figure_links
--     ont RLS activée mais AUCUNE policy de lecture pour l'app
--     (seul service_role accède aux placements) ;
--   * le bucket « kalyno-documents » est privé et seuls les admins
--     peuvent lire les objets ;
--   => l'app ne pouvait lire aucune figure.
--
-- Ce script :
--   1. ajoute les index utiles ;
--   2. ouvre la lecture des figures liées à une capsule lisible
--      (même règle que capsules_read : chapitre publié, session dispo) ;
--   3. autorise la lecture des images figures/* dans le bucket ;
--   4. crée la vue capsule_figures_v consommée par l'app ;
--   5. incrémente content_meta.version quand les figures changent.
-- =====================================================================

begin;

-- 1. Index ------------------------------------------------------------
create index if not exists document_figure_placements_capsule_idx
  on public.document_figure_placements (capsule_id)
  where capsule_id is not null;
create index if not exists document_figure_placements_figure_idx
  on public.document_figure_placements (figure_id);
create index if not exists document_figure_links_capsule_idx
  on public.document_figure_links (capsule_id);
create index if not exists document_figure_links_figure_idx
  on public.document_figure_links (figure_id);

-- 2. Policies de lecture (RLS déjà activée) ----------------------------
-- « anon » est inclus pour le mode invité, comme capsules_read (public).
-- Retire « anon » si les invités ne doivent pas voir les figures.

drop policy if exists document_figure_placements_read on public.document_figure_placements;
create policy document_figure_placements_read
  on public.document_figure_placements
  for select to anon, authenticated
  using (
    public.is_admin()
    or (
      capsule_id is not null
      and exists (
        select 1 from public.capsules c
        where c.id = document_figure_placements.capsule_id
      )
    )
  );

drop policy if exists document_figure_links_read on public.document_figure_links;
create policy document_figure_links_read
  on public.document_figure_links
  for select to anon, authenticated
  using (
    public.is_admin()
    or exists (
      select 1 from public.capsules c
      where c.id = document_figure_links.capsule_id
    )
  );

drop policy if exists document_figures_read on public.document_figures;
create policy document_figures_read
  on public.document_figures
  for select to anon, authenticated
  using (
    public.is_admin()
    or exists (
      select 1 from public.document_figure_placements p
      where p.figure_id = document_figures.id
    )
    or exists (
      select 1 from public.document_figure_links l
      where l.figure_id = document_figures.id
    )
  );

-- 3. Lecture des images dans le bucket privé ---------------------------
-- Seules les images référencées par une figure visible sont lisibles
-- (le sous-select est filtré par la RLS de document_figures).
-- L'app obtient une URL signée : createSignedUrl(storage_path, ...).

drop policy if exists kalyno_figures_read on storage.objects;
create policy kalyno_figures_read
  on storage.objects
  for select to anon, authenticated
  using (
    bucket_id = 'kalyno-documents'
    and name like 'figures/%'
    and exists (
      select 1 from public.document_figures f
      where f.storage_path = storage.objects.name
    )
  );

-- 4. Vue consommée par l'app Android -----------------------------------
-- security_invoker : la RLS de l'appelant s'applique, donc un élève ne
-- voit que les figures des capsules qu'il peut déjà lire.
-- display_order : ordre d'affichage dans la capsule (liens manuels
-- d'abord, puis position dans le PDF : page, opérateur, occurrence).

create or replace view public.capsule_figures_v
with (security_invoker = true) as
select
  s.capsule_id,
  s.figure_id,
  'kalyno-documents'::text                                   as bucket,
  f.storage_path,
  f.mime_type,
  f.image_width,
  f.image_height,
  round(f.image_width::numeric / nullif(f.image_height, 0), 4) as aspect_ratio,
  nullif(btrim(f.description), '')                           as description,
  f.figure_type,
  s.anchor_text,
  s.anchor_offset,
  s.page_number,
  row_number() over (
    partition by s.capsule_id
    order by s.src_rank, s.page_number, s.operator_index, s.occurrence_index
  )                                                          as display_order,
  f.updated_at
from (
  select distinct on (x.capsule_id, x.figure_id) x.*
  from (
    select p.capsule_id, p.figure_id, p.page_number,
           p.operator_index, p.occurrence_index,
           p.anchor_text, p.anchor_offset, 1 as src_rank
      from public.document_figure_placements p
     where p.capsule_id is not null
    union all
    select l.capsule_id, l.figure_id, f2.page_number,
           0, 0, null::text, null::integer, 0
      from public.document_figure_links l
      join public.document_figures f2 on f2.id = l.figure_id
  ) x
  order by x.capsule_id, x.figure_id, x.src_rank,
           x.page_number, x.operator_index, x.occurrence_index
) s
join public.document_figures f on f.id = s.figure_id;

grant select on public.capsule_figures_v to anon, authenticated;

-- 5. Synchronisation du contenu côté app --------------------------------
-- Même mécanisme que le reste du contenu : l'app voit content_meta.version
-- changer et recharge. Supprime ces triggers si l'app ne s'en sert pas.

drop trigger if exists bump_content_version_figure_placements on public.document_figure_placements;
create trigger bump_content_version_figure_placements
  after insert or update or delete on public.document_figure_placements
  for each statement execute function public.bump_content_version();

drop trigger if exists bump_content_version_figure_links on public.document_figure_links;
create trigger bump_content_version_figure_links
  after insert or update or delete on public.document_figure_links
  for each statement execute function public.bump_content_version();

-- Recharge le schéma exposé par l'API REST (rend la vue visible tout de suite)
notify pgrst, 'reload schema';

commit;

-- =====================================================================
-- Vérifications (à lancer à part, après le script)
-- =====================================================================
-- select count(*) from public.capsule_figures_v;                 -- attendu : > 0
-- select capsule_id, count(*) from public.capsule_figures_v group by 1;
-- select * from public.capsule_figures_v order by capsule_id, display_order limit 10;
--
-- Test côté élève (simule un utilisateur connecté) :
-- set local role authenticated;
-- select count(*) from public.capsule_figures_v;

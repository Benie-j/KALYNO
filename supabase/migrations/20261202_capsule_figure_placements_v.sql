-- =====================================================================
-- KALYNO — correspondance « repère [[figure:<id>]] -> figure » pour l'app
-- Idempotent : peut être rejoué sans risque. Ne modifie aucune donnée,
-- aucune policy et aucune vue existante (capsule_figures_v reste telle quelle).
--
-- Pourquoi : kalyno-figures écrit dans le corps d'une capsule le repère
-- <p>[[figure:<ID DU PLACEMENT>]]</p> (identifiant de la ligne de
-- document_figure_placements, pas de la figure). capsule_figures_v ne donne
-- que figure_id, avec une seule ligne par capsule et par figure : l'app ne
-- pouvait pas relier un repère à son image.
--
-- Cette vue donne, pour chaque placement rattaché à une capsule, son
-- identifiant, sa capsule et sa figure. security_invoker : la RLS de
-- l'appelant s'applique (policy document_figure_placements_read).
-- =====================================================================

create or replace view public.capsule_figure_placements_v
with (security_invoker = true) as
select
  p.capsule_id,
  p.id        as placement_id,
  p.figure_id
from public.document_figure_placements p
join public.document_figures f on f.id = p.figure_id and not f.is_blank
where p.capsule_id is not null;

-- Lecture seule : Supabase donne par défaut INSERT/UPDATE/DELETE aux nouveaux objets de public.
revoke all on public.capsule_figure_placements_v from anon, authenticated;
grant select on public.capsule_figure_placements_v to anon, authenticated;

notify pgrst, 'reload schema';

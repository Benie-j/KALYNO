-- Liens logiques de l'inventaire de personnalité CAFOP-IA CIV (180 énoncés), déjà appliqués dans Supabase le 2026-12-18.
-- 'exclusive' : les deux énoncés ne peuvent pas recevoir un « d'accord » en même temps. Chaque énoncé n'apparaît qu'une fois.
-- Idempotente : peut être rejouée sans doublon. Les énoncés sont désignés par leur position dans le test.
--
-- Retour arrière :
--   delete from public.psy_coherence_relations where test_id = '8f4a9a1d-7c7d-4c22-9e14-2f0a8d4c3102';
with pairs(a, b) as (values
  (130,148),(26,18),(139,123),(149,125),(136,122),(126,121),(146,110),(112,129),(99,43),(106,92),(96,91),(109,115),
  (39,51),(49,38),(59,177),(79,63),(86,71),(89,75),(166,154),(156,151),(162,153),(176,155),(142,127)
),
q as (select id, position from public.psy_questions where test_id = '8f4a9a1d-7c7d-4c22-9e14-2f0a8d4c3102')
insert into public.psy_coherence_relations (test_id, relation_type, a_question_id, b_question_id)
select '8f4a9a1d-7c7d-4c22-9e14-2f0a8d4c3102', 'exclusive', qa.id, qb.id
from pairs p join q qa on qa.position = p.a join q qb on qb.position = p.b
on conflict (test_id, relation_type, a_question_id, b_question_id) do nothing;

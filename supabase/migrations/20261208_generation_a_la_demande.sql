-- KALYNO : la génération d'exercices IA ne part plus que d'une demande de l'élève.
-- La tâche planifiée est retirée (déjà appliqué sur le projet ; script rejouable).
do $$
begin
  if exists (select 1 from cron.job where jobname = 'kalyno-personal-exercise-generation') then
    perform cron.unschedule('kalyno-personal-exercise-generation');
  end if;
end $$;

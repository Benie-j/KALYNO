-- Classement hebdomadaire par classe (lundi 00:00 UTC = heure d'Abidjan)
create or replace function public.weekly_leaderboard()
returns table(rank int, nickname text, points int, is_me boolean, total int)
language sql stable security definer set search_path = ''
as $$
  with me as (select p.level_id from public.student_profiles p where p.user_id = auth.uid()),
  scores as (
    select a.user_id,
           10 * count(distinct (a.flashcard_id, (to_timestamp(a.attempted_at / 1000.0) at time zone 'UTC')::date))::int as points
    from public.student_dojo_attempts a
    join public.student_profiles p on p.user_id = a.user_id
    join me on me.level_id = p.level_id
    where a.is_success
      and a.attempted_at >= (extract(epoch from date_trunc('week', now() at time zone 'UTC') at time zone 'UTC') * 1000)::bigint
      and a.attempted_at <= (extract(epoch from now()) * 1000)::bigint
    group by a.user_id
  ),
  ranked as (
    select s.user_id, s.points,
           (rank() over (order by s.points desc))::int as rank,
           (count(*) over ())::int as total
    from scores s
  )
  select r.rank, p.nickname, r.points, r.user_id = auth.uid(), r.total
  from ranked r join public.student_profiles p on p.user_id = r.user_id
  where r.rank <= 20 or r.user_id = auth.uid()
  order by r.rank, p.nickname;
$$;
revoke all on function public.weekly_leaderboard() from public, anon;
grant execute on function public.weekly_leaderboard() to authenticated;

-- La suppression de compte ne doit plus toucher aux tables psy
create or replace function public.delete_my_account()
returns void language plpgsql security definer set search_path = ''
as $function$
declare
  uid uuid := auth.uid();
begin
  if uid is null then
    raise exception 'Connexion requise';
  end if;
  if public.is_admin() then
    raise exception 'Un compte administrateur ne peut pas être supprimé depuis cette procédure';
  end if;
  delete from public.ai_usage_logs where user_id = uid;
  delete from public.reports where user_id = uid::text;
  delete from auth.users where id = uid;
end;
$function$;

-- Retrait des tests psychotechniques
drop view if exists public.psy_performance_v, public.psy_test_overview_v;
drop table if exists public.psy_personality_responses, public.psy_attempts, public.psy_coherence_relations,
  public.psy_questions, public.psy_tests, public.psy_categories, public.psy_figures cascade;
drop function if exists public.psy_attempts_check(), public.psy_attempts_score(), public.psy_choices_are_valid(jsonb),
  public.psy_figure_spec_is_valid(jsonb), public.psy_figures_keep_level_when_used(),
  public.psy_figures_protect_in_use(), public.psy_questions_check_figures();

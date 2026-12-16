-- Score recalculé par le serveur et synthèse des performances.
create or replace function public.psy_attempts_score() returns trigger
language plpgsql set search_path = '' as $$
declare t record;
begin
  select pt.title, pt.difficulty, pt.time_limit_seconds, c.title as category, c.level_id into t
  from public.psy_tests pt join public.psy_categories c on c.id = pt.category_id
  where pt.id = new.test_id and pt.status = 'published';
  if not found then raise exception 'Test introuvable ou non publié.' using errcode = '23514'; end if;
  select count(*), coalesce(sum(points),0),
         count(*) filter (where new.answers ->> (i::int) = correct_index::text),
         coalesce(sum(points) filter (where new.answers ->> (i::int) = correct_index::text),0)
    into new.total_count, new.max_score, new.correct_count, new.score
  from (select correct_index, points, row_number() over (order by position, id) - 1 as i
        from public.psy_questions where test_id = new.test_id) q;
  if new.total_count = 0 or jsonb_array_length(new.answers) <> new.total_count then
    raise exception 'Réponses incompatibles avec le test.' using errcode = '23514';
  end if;
  new.test_title := t.title; new.category_title := t.category; new.level_id := t.level_id;
  new.difficulty := t.difficulty; new.time_limit_seconds := t.time_limit_seconds;
  new.duration_seconds := least(new.duration_seconds, t.time_limit_seconds);
  return new;
end $$;
create trigger psy_attempts_score before insert on public.psy_attempts
for each row execute function public.psy_attempts_score();
create view public.psy_performance_v with (security_invoker = true) as
select user_id, level_id, category_title, count(*)::int as attempts,
       round(avg(score / max_score) * 100)::int as average_pct,
       round(max(score / max_score) * 100)::int as best_pct,
       max(finished_at) as last_at
from public.psy_attempts group by user_id, level_id, category_title;
revoke all on public.psy_performance_v from anon, authenticated;
grant select on public.psy_performance_v to authenticated;

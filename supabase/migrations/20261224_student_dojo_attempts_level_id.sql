-- Déjà appliquée au projet KALYNO le 24/12/2026. Ajout seul : rien n'est supprimé.
alter table public.student_dojo_attempts add column if not exists level_id text;

create or replace function public.set_dojo_attempt_level()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  new.level_id := null;
  if new.flashcard_id ~ '^[0-9a-fA-F]{8}-([0-9a-fA-F]{4}-){3}[0-9a-fA-F]{12}$' then
    select s.level_id into new.level_id
    from public.cards c
    join public.chapters ch on ch.id = c.chapter_id
    join public.subjects s on s.id = ch.subject_id
    where c.id = new.flashcard_id::uuid;
  end if;
  return new;
end $$;

revoke all on function public.set_dojo_attempt_level() from public, anon, authenticated;

drop trigger if exists set_dojo_attempt_level on public.student_dojo_attempts;
create trigger set_dojo_attempt_level before insert on public.student_dojo_attempts
for each row execute function public.set_dojo_attempt_level();

update public.student_dojo_attempts a set level_id = s.level_id
from public.cards c
join public.chapters ch on ch.id = c.chapter_id
join public.subjects s on s.id = ch.subject_id
where c.id::text = a.flashcard_id and a.level_id is null;

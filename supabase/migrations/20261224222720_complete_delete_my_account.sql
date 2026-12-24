create or replace function public.delete_my_account()
returns void
language plpgsql
security definer
set search_path = ''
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

  delete from public.ai_usage_logs
  where user_id = uid;

  delete from public.psy_personality_responses
  where user_id = uid;

  delete from public.reports
  where user_id = uid::text;

  delete from auth.users
  where id = uid;
end;
$function$;

revoke execute on function public.delete_my_account()
from public, anon;

grant execute on function public.delete_my_account()
to authenticated;

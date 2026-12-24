create function public.delete_my_account() returns void language plpgsql security definer set search_path = '' as $b$
declare uid uuid := auth.uid();
begin
  if uid is null then raise exception 'Connexion requise'; end if;
  if public.is_admin() then raise exception 'Un compte admin ne se supprime pas depuis l''application'; end if;
  delete from public.psy_personality_responses where user_id::text = uid::text;
  delete from public.reports where user_id::text = uid::text;
  delete from auth.users where id = uid;
end $b$;
revoke execute on function public.delete_my_account() from public, anon;
grant execute on function public.delete_my_account() to authenticated;

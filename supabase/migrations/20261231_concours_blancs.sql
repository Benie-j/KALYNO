create table public.concours_blancs (
  id uuid primary key default gen_random_uuid(),
  title text not null,
  level_id text,
  duration_minutes int not null default 120 check (duration_minutes > 0),
  questions jsonb not null default '[]',
  published boolean not null default false,
  created_at timestamptz not null default now()
);
alter table public.concours_blancs enable row level security;
grant select on public.concours_blancs to anon, authenticated;
grant insert, update, delete on public.concours_blancs to authenticated;
create policy cb_read on public.concours_blancs for select using (published);
create policy cb_admin on public.concours_blancs for all to authenticated
  using ((select public.is_admin())) with check ((select public.is_admin()));

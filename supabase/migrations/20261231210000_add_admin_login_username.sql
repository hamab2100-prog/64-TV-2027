alter table private.admin_users
  add column if not exists login_username text;

do $$
begin
  if not exists (
    select 1 from pg_constraint
    where conname = 'admin_users_login_username_format'
      and conrelid = 'private.admin_users'::regclass
  ) then
    alter table private.admin_users
      add constraint admin_users_login_username_format
      check (
        login_username is null
        or login_username ~ '^[a-z0-9][a-z0-9._-]{2,31}$'
      );
  end if;
end
$$;

create unique index if not exists admin_users_login_username_unique
  on private.admin_users (login_username)
  where login_username is not null;

update private.admin_users
set login_username = 'hama'
where role = 'owner'
  and is_active = true
  and login_username is null;

create or replace function public.resolve_64tv_admin_login(p_username text)
returns uuid
language sql
stable
security definer
set search_path = pg_catalog, private
as $$
  select user_id
  from private.admin_users
  where login_username = lower(trim(coalesce(p_username, '')))
    and role in ('owner', 'admin')
    and is_active = true
  limit 1;
$$;

revoke all on function public.resolve_64tv_admin_login(text) from public;
revoke all on function public.resolve_64tv_admin_login(text) from anon, authenticated;
grant execute on function public.resolve_64tv_admin_login(text) to service_role;

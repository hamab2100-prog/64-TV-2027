alter table public.subscriber_accounts
  drop constraint if exists subscriber_accounts_user_id_fkey;
alter table public.subscriber_accounts
  add column if not exists password_hash text,
  add column if not exists password_salt text,
  add column if not exists password_iterations integer not null default 310000;
alter table public.subscriber_accounts
  alter column password_hash set not null,
  alter column password_salt set not null;

create table if not exists public.subscriber_sessions (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.subscriber_accounts(user_id) on delete cascade,
  token_hash text not null unique check (length(token_hash)=64),
  created_at timestamptz not null default now(),
  last_used_at timestamptz not null default now(),
  expires_at timestamptz not null,
  revoked_at timestamptz
);
create index if not exists subscriber_sessions_user_active_idx
  on public.subscriber_sessions(user_id,expires_at) where revoked_at is null;
alter table public.subscriber_sessions enable row level security;
revoke all on public.subscriber_sessions from public,anon,authenticated;
grant all on public.subscriber_sessions to service_role;

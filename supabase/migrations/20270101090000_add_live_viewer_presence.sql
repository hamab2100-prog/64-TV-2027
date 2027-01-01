-- Live viewer presence: subscriber playback sessions, independent from login sessions.
create table if not exists public.live_viewer_sessions (
  session_id uuid primary key,
  user_id uuid not null references public.subscriber_accounts(user_id) on delete cascade,
  live_channel_id uuid not null references public.live_channels(id) on delete cascade,
  started_at timestamptz not null default now(),
  last_seen_at timestamptz not null default now(),
  ended_at timestamptz
);
create index if not exists live_viewer_sessions_active_channel_idx
  on public.live_viewer_sessions(live_channel_id, last_seen_at)
  where ended_at is null;
create index if not exists live_viewer_sessions_user_idx
  on public.live_viewer_sessions(user_id, last_seen_at);
alter table public.live_viewer_sessions enable row level security;
revoke all on public.live_viewer_sessions from public, anon, authenticated;
grant all on public.live_viewer_sessions to service_role;

-- Keep presence rows bounded: stale sessions are excluded from counts immediately,
-- and can be pruned periodically without affecting active viewers.
create or replace function public.get_live_viewer_counts()
returns table(live_channel_id uuid, viewer_count bigint)
language sql
security definer
set search_path = ''
as $$
  select s.live_channel_id, count(*)::bigint
  from public.live_viewer_sessions s
  where s.ended_at is null
    and s.last_seen_at > now() - interval '75 seconds'
  group by s.live_channel_id;
$$;
revoke all on function public.get_live_viewer_counts() from public, anon, authenticated;
grant execute on function public.get_live_viewer_counts() to service_role;

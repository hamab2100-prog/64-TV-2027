-- Subscriber accounts and per-user content entitlements for the 64 TV companion client.
create table if not exists public.subscriber_accounts (
  user_id uuid primary key references auth.users(id) on delete cascade,
  username text not null,
  subscription_plan text not null check (subscription_plan in ('month_1','months_3','months_6','year_1','lifetime')),
  status text not null default 'active' check (status in ('active','suspended')),
  starts_at timestamptz not null default now(),
  expires_at timestamptz,
  created_by uuid references auth.users(id) on delete set null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  last_login_at timestamptz,
  constraint subscriber_username_format check (username = lower(username) and username ~ '^[a-z0-9][a-z0-9._-]{2,31}$'),
  constraint subscriber_expiration_matches_plan check (
    (subscription_plan = 'lifetime' and expires_at is null) or
    (subscription_plan <> 'lifetime' and expires_at is not null)
  )
);
create unique index if not exists subscriber_accounts_username_lower_uidx
  on public.subscriber_accounts (lower(username));

create table if not exists public.subscriber_live_access (
  user_id uuid not null references public.subscriber_accounts(user_id) on delete cascade,
  live_channel_id uuid not null references public.live_channels(id) on delete cascade,
  granted_at timestamptz not null default now(),
  primary key (user_id, live_channel_id)
);
create table if not exists public.subscriber_media_access (
  user_id uuid not null references public.subscriber_accounts(user_id) on delete cascade,
  content_item_id uuid not null references public.content_items(id) on delete cascade,
  granted_at timestamptz not null default now(),
  primary key (user_id, content_item_id)
);

alter table public.subscriber_accounts enable row level security;
alter table public.subscriber_live_access enable row level security;
alter table public.subscriber_media_access enable row level security;
revoke all on public.subscriber_accounts, public.subscriber_live_access, public.subscriber_media_access from public, anon, authenticated;
grant all on public.subscriber_accounts, public.subscriber_live_access, public.subscriber_media_access to service_role;

create or replace function public.replace_subscriber_entitlements(
  p_user_id uuid,
  p_live_channel_ids uuid[] default '{}'::uuid[],
  p_media_content_ids uuid[] default '{}'::uuid[]
) returns jsonb
language plpgsql
security definer
set search_path = ''
as $function$
declare
  v_live_count integer;
  v_media_count integer;
begin
  if coalesce(auth.role(), '') <> 'service_role' then
    raise exception 'service_role_required' using errcode = '42501';
  end if;
  if p_user_id is null or not exists(select 1 from public.subscriber_accounts where user_id = p_user_id) then
    raise exception 'subscriber_not_found' using errcode = 'P0002';
  end if;
  if coalesce(cardinality(p_live_channel_ids),0) > 2000 or coalesce(cardinality(p_media_content_ids),0) > 2000 then
    raise exception 'too_many_entitlements' using errcode = '22023';
  end if;

  select count(*) into v_live_count
  from (select distinct unnest(coalesce(p_live_channel_ids,'{}'::uuid[])) as id) requested
  join public.live_channels c on c.id=requested.id and c.is_active=true and c.is_published=true;

  select count(*) into v_media_count
  from (select distinct unnest(coalesce(p_media_content_ids,'{}'::uuid[])) as id) requested
  join public.content_items ci on ci.id=requested.id and ci.is_published=true
    and ci.content_type in ('movie','series');

  if v_live_count <> (select count(distinct id) from unnest(coalesce(p_live_channel_ids,'{}'::uuid[])) as requested(id)) then
    raise exception 'invalid_live_entitlement' using errcode = '22023';
  end if;
  if v_media_count <> (select count(distinct id) from unnest(coalesce(p_media_content_ids,'{}'::uuid[])) as requested(id)) then
    raise exception 'invalid_media_entitlement' using errcode = '22023';
  end if;

  delete from public.subscriber_live_access where user_id=p_user_id;
  delete from public.subscriber_media_access where user_id=p_user_id;
  insert into public.subscriber_live_access(user_id,live_channel_id)
    select p_user_id,id from (select distinct unnest(coalesce(p_live_channel_ids,'{}'::uuid[])) id) ids;
  insert into public.subscriber_media_access(user_id,content_item_id)
    select p_user_id,id from (select distinct unnest(coalesce(p_media_content_ids,'{}'::uuid[])) id) ids;
  return jsonb_build_object('live_channels',v_live_count,'media_items',v_media_count);
end;
$function$;
revoke all on function public.replace_subscriber_entitlements(uuid,uuid[],uuid[]) from public, anon, authenticated;
grant execute on function public.replace_subscriber_entitlements(uuid,uuid[],uuid[]) to service_role;

-- Playback tokens issued for subscriber accounts stop resolving immediately after
-- suspension, expiry, or entitlement removal. Legacy null-user sessions remain
-- compatible with the existing administrator-only application flow.
create or replace function public.resolve_content_playback_token(p_token_hash text)
returns jsonb language plpgsql security definer set search_path=''
as $function$
declare v_content uuid;v_result jsonb;
begin
 if coalesce(auth.role(),'')<>'service_role' then raise exception 'service_role_required' using errcode='42501';end if;
 update private.playback_sessions ps set request_count=request_count+1
 where ps.token_hash=p_token_hash and ps.revoked_at is null and ps.expires_at>now() and ps.request_count<120
 and exists(select 1 from public.content_items ci join private.content_addon_sources cas on cas.content_id=ci.id join private.addons a on a.id=cas.addon_id where ci.id=ps.content_id and ci.is_published and a.is_approved and a.is_enabled)
 and (
   ps.user_id is null
   or exists(select 1 from public.subscriber_accounts sa join public.subscriber_media_access sma on sma.user_id=sa.user_id
     where sa.user_id=ps.user_id and sa.status='active' and (sa.expires_at is null or sa.expires_at>now()) and sma.content_item_id=ps.content_id)
   or exists(select 1 from private.admin_users au where au.user_id=ps.user_id and au.is_active)
 )
 returning ps.content_id into v_content;
 if v_content is null then raise exception 'playback_token_expired_or_invalid' using errcode='42501';end if;
 select jsonb_build_object('content_id',v_content,'sources',coalesce(jsonb_agg(jsonb_build_object('source_id',s.id,'source_kind',s.source_kind,'source_url',s.source_url,'request_headers',s.request_headers,'quality_label',s.quality_label) order by s.created_at asc),'[]'::jsonb))
 into v_result from private.playback_sources s join private.addons a on a.id=s.addon_id
 where s.content_id=v_content and s.is_enabled and a.is_approved and a.is_enabled;
 return v_result;
end;$function$;
revoke all on function public.resolve_content_playback_token(text) from public,anon,authenticated;
grant execute on function public.resolve_content_playback_token(text) to service_role;

create or replace function public.resolve_live_playback_token(p_token_hash text)
returns jsonb language plpgsql security definer set search_path=''
as $function$
declare v_result jsonb;
begin
 if coalesce(auth.role(),'')<>'service_role' then raise exception 'service_role_required' using errcode='42501';end if;
 if p_token_hash is null or length(p_token_hash)<>64 then raise exception 'invalid_playback_token' using errcode='22023';end if;
 update private.live_playback_tokens t
 set request_count=request_count+1
 where t.token_hash=p_token_hash and t.revoked_at is null and t.expires_at>now() and t.request_count<120
 and exists(select 1 from private.live_channel_sources s join private.addons a on a.id=s.addon_id join public.live_channels lc on lc.id=s.live_channel_id
   where s.id=t.source_id and s.live_channel_id=t.live_channel_id and s.is_enabled and a.is_enabled and a.is_approved and lc.is_active and lc.is_published)
 and (
   t.user_id is null
   or exists(select 1 from public.subscriber_accounts sa join public.subscriber_live_access sla on sla.user_id=sa.user_id
     where sa.user_id=t.user_id and sa.status='active' and (sa.expires_at is null or sa.expires_at>now()) and sla.live_channel_id=t.live_channel_id)
   or exists(select 1 from private.admin_users au where au.user_id=t.user_id and au.is_active)
 )
 returning (
   select jsonb_build_object('source_id',s.id,'source_kind',s.source_kind,'source_url',s.source_url,
     'request_headers',s.request_headers,'quality_label',s.quality_label,'expires_at',t.expires_at)
   from private.live_channel_sources s where s.id=t.source_id
 ) into v_result;
 if v_result is null then raise exception 'playback_token_expired_or_invalid' using errcode='42501';end if;
 return v_result;
end;$function$;
revoke all on function public.resolve_live_playback_token(text) from public,anon,authenticated;
grant execute on function public.resolve_live_playback_token(text) to service_role;

-- Privacy-first diagnostics ingestion for 64 TV.
create table if not exists private.app_diagnostic_events (
  id uuid primary key default gen_random_uuid(),
  installation_id uuid not null,
  event_type text not null,
  severity text not null default 'error',
  screen text not null default '',
  message text not null default '',
  stack_trace text not null default '',
  app_version text not null default '',
  android_version text not null default '',
  device_model text not null default '',
  thread_name text not null default '',
  client_occurred_at timestamptz,
  created_at timestamptz not null default now(),
  constraint app_diagnostic_events_type_check check (
    event_type in (
      'uncaught_exception',
      'main_thread_stall',
      'admin_addons_load_failed',
      'repository_sync_failed',
      'addon_catalog_fetch_failed',
      'screen_error',
      'network_error',
      'manual_test'
    )
  ),
  constraint app_diagnostic_events_severity_check check (severity in ('warning', 'error', 'fatal'))
);

create index if not exists app_diagnostic_events_created_at_idx
  on private.app_diagnostic_events (created_at desc);
create index if not exists app_diagnostic_events_installation_idx
  on private.app_diagnostic_events (installation_id, created_at desc);
create index if not exists app_diagnostic_events_type_idx
  on private.app_diagnostic_events (event_type, created_at desc);

create table if not exists private.app_diagnostic_rate_limits (
  installation_id uuid primary key,
  window_started_at timestamptz not null default now(),
  event_count integer not null default 0
);

alter table private.app_diagnostic_events enable row level security;
alter table private.app_diagnostic_rate_limits enable row level security;
revoke all on private.app_diagnostic_events from public, anon, authenticated;
revoke all on private.app_diagnostic_rate_limits from public, anon, authenticated;

create or replace function public.ingest_64tv_diagnostic(p_payload jsonb)
returns jsonb
language plpgsql
security definer
set search_path to ''
as $function$
declare
  v_installation uuid;
  v_type text;
  v_severity text;
  v_count integer;
begin
  if jsonb_typeof(p_payload) <> 'object' then
    raise exception 'invalid_payload' using errcode = '22023';
  end if;

  if coalesce(p_payload->>'installation_id', '') !~* '^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$' then
    raise exception 'invalid_installation_id' using errcode = '22023';
  end if;

  v_installation := (p_payload->>'installation_id')::uuid;
  v_type := coalesce(p_payload->>'event_type', '');
  v_severity := coalesce(p_payload->>'severity', 'error');

  if v_type not in (
    'uncaught_exception','main_thread_stall','admin_addons_load_failed',
    'repository_sync_failed','addon_catalog_fetch_failed','screen_error',
    'network_error','manual_test'
  ) then
    raise exception 'invalid_event_type' using errcode = '22023';
  end if;
  if v_severity not in ('warning','error','fatal') then
    raise exception 'invalid_severity' using errcode = '22023';
  end if;

  insert into private.app_diagnostic_rate_limits as limits
    (installation_id, window_started_at, event_count)
  values (v_installation, now(), 1)
  on conflict (installation_id) do update
    set window_started_at = case
          when now() - limits.window_started_at > interval '1 minute' then now()
          else limits.window_started_at
        end,
        event_count = case
          when now() - limits.window_started_at > interval '1 minute' then 1
          else limits.event_count + 1
        end
  returning event_count into v_count;

  if v_count > 30 then
    return jsonb_build_object('accepted', false, 'reason', 'rate_limited');
  end if;

  insert into private.app_diagnostic_events (
    installation_id, event_type, severity, screen, message, stack_trace,
    app_version, android_version, device_model, thread_name, client_occurred_at
  ) values (
    v_installation,
    v_type,
    v_severity,
    left(coalesce(p_payload->>'screen', ''), 80),
    left(coalesce(p_payload->>'message', ''), 2000),
    left(coalesce(p_payload->>'stack_trace', ''), 12000),
    left(coalesce(p_payload->>'app_version', ''), 32),
    left(coalesce(p_payload->>'android_version', ''), 40),
    left(coalesce(p_payload->>'device_model', ''), 120),
    left(coalesce(p_payload->>'thread_name', ''), 80),
    case
      when coalesce(p_payload->>'client_occurred_at', '') ~ '^\\d{4}-\\d{2}-\\d{2}T'
      then (p_payload->>'client_occurred_at')::timestamptz
      else null
    end
  );

  return jsonb_build_object('accepted', true);
end;
$function$;

revoke all on function public.ingest_64tv_diagnostic(jsonb) from public, anon, authenticated;
grant execute on function public.ingest_64tv_diagnostic(jsonb) to service_role;

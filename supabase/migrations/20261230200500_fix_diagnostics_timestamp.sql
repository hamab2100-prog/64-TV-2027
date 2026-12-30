create or replace function public.ingest_64tv_diagnostic(p_payload jsonb)
returns jsonb language plpgsql security definer set search_path to ''
as $function$
declare v_installation uuid; v_type text; v_severity text; v_count integer;
begin
 if jsonb_typeof(p_payload) <> 'object' then raise exception 'invalid_payload' using errcode='22023'; end if;
 if coalesce(p_payload->>'installation_id','') !~* '^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$' then raise exception 'invalid_installation_id' using errcode='22023'; end if;
 v_installation := (p_payload->>'installation_id')::uuid;
 v_type := coalesce(p_payload->>'event_type',''); v_severity := coalesce(p_payload->>'severity','error');
 if v_type not in ('uncaught_exception','main_thread_stall','admin_addons_load_failed','repository_sync_failed','addon_catalog_fetch_failed','screen_error','network_error','manual_test') then raise exception 'invalid_event_type' using errcode='22023'; end if;
 if v_severity not in ('warning','error','fatal') then raise exception 'invalid_severity' using errcode='22023'; end if;
 insert into private.app_diagnostic_rate_limits as limits(installation_id,window_started_at,event_count)
 values(v_installation,now(),1)
 on conflict(installation_id) do update set
 window_started_at=case when now()-limits.window_started_at > interval '1 minute' then now() else limits.window_started_at end,
 event_count=case when now()-limits.window_started_at > interval '1 minute' then 1 else limits.event_count+1 end
 returning event_count into v_count;
 if v_count > 30 then return jsonb_build_object('accepted',false,'reason','rate_limited'); end if;
 insert into private.app_diagnostic_events(installation_id,event_type,severity,screen,message,stack_trace,app_version,android_version,device_model,thread_name,client_occurred_at)
 values(v_installation,v_type,v_severity,left(coalesce(p_payload->>'screen',''),80),left(coalesce(p_payload->>'message',''),2000),left(coalesce(p_payload->>'stack_trace',''),12000),left(coalesce(p_payload->>'app_version',''),32),left(coalesce(p_payload->>'android_version',''),40),left(coalesce(p_payload->>'device_model',''),120),left(coalesce(p_payload->>'thread_name',''),80),
 case when coalesce(p_payload->>'client_occurred_at','') ~ '^[0-9]{4}-[0-9]{2}-[0-9]{2}T' then (p_payload->>'client_occurred_at')::timestamptz else null end);
 return jsonb_build_object('accepted',true);
end;
$function$;
revoke all on function public.ingest_64tv_diagnostic(jsonb) from public, anon, authenticated;
grant execute on function public.ingest_64tv_diagnostic(jsonb) to service_role;
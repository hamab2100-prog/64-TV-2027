create or replace function public.issue_content_playback_token(p_content_id uuid,p_token_hash text,p_user_id uuid default null,p_ttl_seconds integer default 180)
returns jsonb language plpgsql security definer set search_path=''
as $function$
declare v_exp timestamptz;
begin
 if coalesce(auth.role(),'')<>'service_role' then raise exception 'service_role_required' using errcode='42501'; end if;
 if p_user_id is null or p_content_id is null or p_token_hash is null or length(p_token_hash)<>64 or p_ttl_seconds<30 or p_ttl_seconds>600 then
   raise exception 'invalid_playback_request' using errcode='22023';
 end if;
 if not exists(select 1 from public.content_items ci where ci.id=p_content_id and ci.is_published=true
   and exists(select 1 from private.content_addon_sources cas join private.addons a on a.id=cas.addon_id
     where cas.content_id=ci.id and a.is_approved=true and a.is_enabled=true)) then
   raise exception 'content_unavailable' using errcode='P0002';
 end if;
 if not (
   exists(select 1 from public.subscriber_accounts sa join public.subscriber_media_access sma on sma.user_id=sa.user_id
     where sa.user_id=p_user_id and sa.status='active' and (sa.expires_at is null or sa.expires_at>now()) and sma.content_item_id=p_content_id)
   or exists(select 1 from private.admin_users au where au.user_id=p_user_id and au.is_active)
 ) then raise exception 'content_not_in_subscription' using errcode='42501'; end if;
 v_exp:=now()+make_interval(secs=>p_ttl_seconds);
 insert into private.playback_sessions(token_hash,content_id,user_id,expires_at) values(p_token_hash,p_content_id,p_user_id,v_exp);
 return jsonb_build_object('expires_at',v_exp);
end;$function$;
revoke all on function public.issue_content_playback_token(uuid,text,uuid,integer) from public,anon,authenticated;
grant execute on function public.issue_content_playback_token(uuid,text,uuid,integer) to service_role;

create or replace function public.issue_live_playback_token(p_channel_id uuid,p_source_id uuid,p_token_hash text,p_user_id uuid default null,p_ttl_seconds integer default 180)
returns jsonb language plpgsql security definer set search_path=''
as $function$
declare v_source_id uuid; v_expires timestamptz;
begin
 if coalesce(auth.role(),'')<>'service_role' then raise exception 'service_role_required' using errcode='42501'; end if;
 if p_channel_id is null or p_token_hash is null or length(p_token_hash)<>64 or p_user_id is null
    or p_ttl_seconds<30 or p_ttl_seconds>600 then
   raise exception 'invalid_playback_request' using errcode='22023';
 end if;
 if not (
   exists(select 1 from public.subscriber_accounts sa join public.subscriber_live_access sla on sla.user_id=sa.user_id
     where sa.user_id=p_user_id and sa.status='active' and (sa.expires_at is null or sa.expires_at>now()) and sla.live_channel_id=p_channel_id)
   or exists(select 1 from private.admin_users au where au.user_id=p_user_id and au.is_active)
 ) then raise exception 'content_not_in_subscription' using errcode='42501'; end if;
 select s.id into v_source_id
 from private.live_channel_sources s join private.addons a on a.id=s.addon_id join public.live_channels lc on lc.id=s.live_channel_id
 where s.live_channel_id=p_channel_id and (p_source_id is null or s.id=p_source_id)
   and s.is_enabled and a.is_enabled and a.is_approved and lc.is_active and lc.is_published
 order by s.priority asc,a.sort_order asc,s.created_at asc limit 1;
 if v_source_id is null then raise exception 'playback_source_unavailable' using errcode='P0002'; end if;
 v_expires:=now()+make_interval(secs=>p_ttl_seconds);
 insert into private.live_playback_tokens(token_hash,live_channel_id,source_id,user_id,expires_at)
 values(p_token_hash,p_channel_id,v_source_id,p_user_id,v_expires);
 return jsonb_build_object('expires_at',v_expires,'source_id',v_source_id);
end;$function$;
revoke all on function public.issue_live_playback_token(uuid,uuid,text,uuid,integer) from public,anon,authenticated;
grant execute on function public.issue_live_playback_token(uuid,uuid,text,uuid,integer) to service_role;

drop function if exists public.resolve_content_playback_token(text);
drop function if exists public.resolve_live_playback_token(text);
create or replace function public.resolve_content_playback_token(p_token_hash text,p_request_user_id uuid)
returns jsonb language plpgsql security definer set search_path=''
as $function$
declare v_content uuid;v_result jsonb;
begin
 if coalesce(auth.role(),'')<>'service_role' then raise exception 'service_role_required' using errcode='42501';end if;
 if p_request_user_id is null then raise exception 'user_required' using errcode='42501';end if;
 update private.playback_sessions ps set request_count=request_count+1
 where ps.token_hash=p_token_hash and ps.user_id=p_request_user_id and ps.revoked_at is null
   and ps.expires_at>now() and ps.request_count<120
   and exists(select 1 from public.content_items ci join private.content_addon_sources cas on cas.content_id=ci.id join private.addons a on a.id=cas.addon_id
     where ci.id=ps.content_id and ci.is_published and a.is_approved and a.is_enabled)
   and (
     exists(select 1 from public.subscriber_accounts sa join public.subscriber_media_access sma on sma.user_id=sa.user_id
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
revoke all on function public.resolve_content_playback_token(text,uuid) from public,anon,authenticated;
grant execute on function public.resolve_content_playback_token(text,uuid) to service_role;

create or replace function public.resolve_live_playback_token(p_token_hash text,p_request_user_id uuid)
returns jsonb language plpgsql security definer set search_path=''
as $function$
declare v_result jsonb;
begin
 if coalesce(auth.role(),'')<>'service_role' then raise exception 'service_role_required' using errcode='42501';end if;
 if p_token_hash is null or length(p_token_hash)<>64 or p_request_user_id is null then raise exception 'invalid_playback_token' using errcode='22023';end if;
 update private.live_playback_tokens t set request_count=request_count+1
 where t.token_hash=p_token_hash and t.user_id=p_request_user_id and t.revoked_at is null and t.expires_at>now() and t.request_count<120
   and exists(select 1 from private.live_channel_sources s join private.addons a on a.id=s.addon_id join public.live_channels lc on lc.id=s.live_channel_id
     where s.id=t.source_id and s.live_channel_id=t.live_channel_id and s.is_enabled and a.is_enabled and a.is_approved and lc.is_active and lc.is_published)
   and (
     exists(select 1 from public.subscriber_accounts sa join public.subscriber_live_access sla on sla.user_id=sa.user_id
       where sa.user_id=t.user_id and sa.status='active' and (sa.expires_at is null or sa.expires_at>now()) and sla.live_channel_id=t.live_channel_id)
     or exists(select 1 from private.admin_users au where au.user_id=t.user_id and au.is_active)
   )
 returning (select jsonb_build_object('source_id',s.id,'source_kind',s.source_kind,'source_url',s.source_url,
   'request_headers',s.request_headers,'quality_label',s.quality_label,'expires_at',t.expires_at)
   from private.live_channel_sources s where s.id=t.source_id) into v_result;
 if v_result is null then raise exception 'playback_token_expired_or_invalid' using errcode='42501';end if;
 return v_result;
end;$function$;
revoke all on function public.resolve_live_playback_token(text,uuid) from public,anon,authenticated;
grant execute on function public.resolve_live_playback_token(text,uuid) to service_role;

create or replace function public.issue_content_playback_token(p_content_id uuid,p_token_hash text,p_user_id uuid default null,p_ttl_seconds integer default 180)
returns jsonb language plpgsql security definer set search_path=''
as $function$
declare v_exp timestamptz;
begin
 if coalesce(auth.role(),'')<>'service_role' then raise exception 'service_role_required' using errcode='42501'; end if;
 if p_content_id is null or p_token_hash is null or length(p_token_hash)<>64 or p_ttl_seconds<30 or p_ttl_seconds>600 then raise exception 'invalid_playback_request' using errcode='22023'; end if;
 if not exists(select 1 from public.content_items ci where ci.id=p_content_id and ci.is_published=true and exists(select 1 from private.content_addon_sources cas join private.addons a on a.id=cas.addon_id where cas.content_id=ci.id and a.is_approved=true and a.is_enabled=true)) then raise exception 'content_unavailable' using errcode='P0002'; end if;
 v_exp:=now()+make_interval(secs=>p_ttl_seconds);
 insert into private.playback_sessions(token_hash,content_id,user_id,expires_at) values(p_token_hash,p_content_id,p_user_id,v_exp);
 return jsonb_build_object('expires_at',v_exp);
end;$function$;
create or replace function public.resolve_content_playback_token(p_token_hash text)
returns jsonb language plpgsql security definer set search_path=''
as $function$
declare v_content uuid; v_result jsonb;
begin
 if coalesce(auth.role(),'')<>'service_role' then raise exception 'service_role_required' using errcode='42501'; end if;
 update private.playback_sessions ps set request_count=request_count+1 where ps.token_hash=p_token_hash and ps.revoked_at is null and ps.expires_at>now() and ps.request_count<120 and exists(select 1 from public.content_items ci join private.content_addon_sources cas on cas.content_id=ci.id join private.addons a on a.id=cas.addon_id where ci.id=ps.content_id and ci.is_published and a.is_approved and a.is_enabled) returning ps.content_id into v_content;
 if v_content is null then raise exception 'playback_token_expired_or_invalid' using errcode='42501'; end if;
 select jsonb_build_object('content_id',v_content,'sources',coalesce(jsonb_agg(jsonb_build_object('source_id',s.id,'source_kind',s.source_kind,'source_url',s.source_url,'request_headers',s.request_headers,'quality_label',s.quality_label) order by s.created_at asc),'[]'::jsonb)) into v_result from private.playback_sources s where s.content_id=v_content and s.is_enabled;
 return v_result;
end;$function$;
revoke all on function public.issue_content_playback_token(uuid,text,uuid,integer) from public,anon,authenticated;
revoke all on function public.resolve_content_playback_token(text) from public,anon,authenticated;
grant execute on function public.issue_content_playback_token(uuid,text,uuid,integer) to service_role;
grant execute on function public.resolve_content_playback_token(text) to service_role;

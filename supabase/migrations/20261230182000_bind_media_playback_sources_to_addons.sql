do $migration$
declare
  v_definition text;
begin
  select pg_get_functiondef('public.ingest_approved_media_batch(jsonb)'::regprocedure) into v_definition;
  v_definition := replace(v_definition,
    'insert into private.playback_sources(content_id,source_kind,source_url,request_headers,quality_label,is_enabled)',
    'insert into private.playback_sources(content_id,addon_id,source_kind,source_url,request_headers,quality_label,is_enabled)');
  v_definition := replace(v_definition,
    'values(v_content_id,''provider'',v_source_url,v_headers,nullif(v_item->>''quality_label'',''''),true)',
    'values(v_content_id,v_addon_id,''provider'',v_source_url,v_headers,nullif(v_item->>''quality_label'',''''),true)');
  execute v_definition;

  select pg_get_functiondef('public.ingest_cs3_media_batch(uuid,jsonb)'::regprocedure) into v_definition;
  v_definition := replace(v_definition,
    'insert into private.playback_sources(content_id,source_kind,source_url,request_headers,quality_label,is_enabled)',
    'insert into private.playback_sources(content_id,addon_id,source_kind,source_url,request_headers,quality_label,is_enabled)');
  v_definition := replace(v_definition,
    'values(v_content_id,''plugin_ref'',v_plugin_ref,''{}''::jsonb,null,true)',
    'values(v_content_id,v_addon_id,''plugin_ref'',v_plugin_ref,''{}''::jsonb,null,true)');
  execute v_definition;
end;
$migration$;
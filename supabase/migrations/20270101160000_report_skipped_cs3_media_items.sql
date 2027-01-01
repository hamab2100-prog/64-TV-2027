-- Return a bounded, privacy-safe list of CS3 media entries skipped during catalog ingestion.
-- Adult/explicit entries are excluded rather than surfaced in the catalog or diagnostic titles.
create or replace function public.ingest_cs3_media_batch(p_actor_id uuid,p_items jsonb)
returns jsonb language plpgsql security definer set search_path=''
as $function$
declare
 v_role text; v_item jsonb; v_addon_id uuid; v_content_id uuid;
 v_type text; v_title text; v_plugin_id text; v_plugin_name text; v_item_url text; v_plugin_ref text;
 v_addon_source_url text; v_source_item_id text; v_key text;
 v_year integer; v_category_name text; v_category_slug text; v_category_id uuid;
 v_saved integer:=0; v_sources integer:=0; v_skipped integer:=0;
 v_invalid integer:=0; v_addon_not_found integer:=0; v_database_errors integer:=0;
 v_error_state text; v_error_codes jsonb:='{}'::jsonb; v_slug_from_url text;
 v_skipped_items jsonb:='[]'::jsonb;
begin
 select role into v_role from private.admin_users
  where user_id=p_actor_id and is_active=true;
 if v_role is null or v_role not in ('owner','admin') then
   raise exception 'forbidden' using errcode='42501';
 end if;
 if jsonb_typeof(p_items)<>'array' or jsonb_array_length(p_items)>500 then
   raise exception 'invalid_catalog_batch' using errcode='22023';
 end if;

 for v_item in select value from jsonb_array_elements(p_items) loop
   begin
     v_addon_id:=null;
     v_content_id:=null;
     v_plugin_id:=left(trim(coalesce(v_item->>'plugin_id','')),160);
     v_plugin_name:=left(trim(coalesce(v_item->>'plugin_name','')),200);
     v_item_url:=left(trim(coalesce(v_item->>'item_url','')),2048);
     v_addon_source_url:=left(trim(coalesce(v_item->>'addon_source_url','')),2048);
     v_plugin_ref:=left(trim(coalesce(v_item->>'plugin_ref','')),4096);
     v_type:=lower(trim(coalesce(v_item->>'content_type','')));
     v_title:=left(trim(coalesce(v_item->>'title','')),200);
     v_category_name:=left(trim(coalesce(v_item->>'category_name','')),120);
     v_year:=nullif(v_item->>'year','')::integer;

     if coalesce((v_item->>'is_adult')::boolean,false)
       or coalesce((v_item->>'nsfw')::boolean,false)
       or lower(v_title||' '||v_category_name||' '||v_plugin_name) ~* '(^|[^a-z])(adult|xxx|porn|pornography|hentai|erotic)([^a-z]|$)|18[[:space:]]*\+' then
       v_skipped:=v_skipped+1;
       if jsonb_array_length(v_skipped_items)<200 then
         v_skipped_items:=v_skipped_items||jsonb_build_array(jsonb_build_object(
           'title','محتوى محجوب لملاءمة العمر','addon','إضافة معتمدة',
           'reason','محتوى مقيّد عمرياً'
         ));
       end if;
       continue;
     end if;

     if v_type not in ('movie','series') or v_plugin_id='' or v_item_url !~* '^https?://'
       or v_addon_source_url !~* '^https://'
       or v_title='' or v_plugin_ref !~ '^cs3://[A-Za-z0-9._%+-]{1,240}/0/https?%3A%2F%2F' then
       v_skipped:=v_skipped+1;
       v_invalid:=v_invalid+1;
       if jsonb_array_length(v_skipped_items)<200 then
         v_skipped_items:=v_skipped_items||jsonb_build_array(jsonb_build_object(
           'title',coalesce(nullif(v_title,''),'(بدون عنوان)'),
           'addon',coalesce(nullif(v_plugin_name,''),nullif(v_plugin_id,''),'إضافة غير معروفة'),
           'reason','بيانات العنصر أو مرجع CS3 غير صالح'
         ));
       end if;
       continue;
     end if;

     v_slug_from_url:=lower(regexp_replace(
       regexp_replace(split_part(v_addon_source_url,'?',1),'^.*/',''),
       '[.]cs3$',''
     ));

     select a.id into v_addon_id
     from private.addons a
     where a.is_approved=true and a.is_enabled=true
       and (a.target_section in (case when v_type='movie' then 'movies' else 'series' end,'mixed')
         or a.source_type='cs3')
       and (
         lower(trim(a.source_url))=lower(trim(v_addon_source_url))
         or lower(a.slug)=v_slug_from_url
         or (v_plugin_name<>'' and lower(a.name)=lower(v_plugin_name))
         or (v_plugin_name<>'' and lower(coalesce(a.metadata->>'internalName',''))=lower(v_plugin_name))
       )
     order by
       case when lower(trim(a.source_url))=lower(trim(v_addon_source_url)) then 0
            when lower(a.slug)=v_slug_from_url then 1
            else 2 end,
       a.updated_at desc
     limit 1;

     if v_addon_id is null then
       v_skipped:=v_skipped+1;
       v_addon_not_found:=v_addon_not_found+1;
       if jsonb_array_length(v_skipped_items)<200 then
         v_skipped_items:=v_skipped_items||jsonb_build_array(jsonb_build_object(
           'title',v_title,'addon',coalesce(nullif(v_plugin_name,''),v_plugin_id),
           'reason','الإضافة غير موجودة ضمن الإضافات المعتمدة والمفعّلة أو لم تتطابق هويتها'
         ));
       end if;
       continue;
     end if;

     v_source_item_id:=v_plugin_id||':'||v_item_url;
     v_key:=md5(v_type||'|'||lower(regexp_replace(v_title,'[[:space:]]+','','g'))||'|'||coalesce(v_year::text,''));
     insert into public.content_items(
       addon_id,source_item_id,content_type,title,description,poster_url,backdrop_url,year,
       is_published,canonical_key,metadata
     ) values (
       v_addon_id,v_source_item_id,v_type,v_title,
       left(coalesce(v_item->>'description',''),4000),
       nullif(left(coalesce(v_item->>'poster_url',''),2048),''),
       nullif(left(coalesce(v_item->>'backdrop_url',''),2048),''),
       v_year,true,v_key,
       jsonb_build_object(
         'ingest_version',5,'source_kind','plugin_ref','source_plugin_id',v_plugin_id,
         'source_plugin_name',v_plugin_name,'plugin_ref',v_plugin_ref,
         'tv_type',left(coalesce(v_item->>'tv_type',''),80),
         'is_anime',coalesce((v_item->>'is_anime')::boolean,false),
         'episode_count',nullif(v_item->>'episode_count','')::integer
       )
     )
     on conflict(canonical_key) where canonical_key is not null
     do update set
       title=case when length(excluded.title)>length(public.content_items.title) then excluded.title else public.content_items.title end,
       description=coalesce(public.content_items.description,excluded.description),
       poster_url=coalesce(public.content_items.poster_url,excluded.poster_url),
       backdrop_url=coalesce(public.content_items.backdrop_url,excluded.backdrop_url),
       is_published=true,updated_at=now()
     returning id into v_content_id;
     if v_content_id is null then
       select id into v_content_id from public.content_items where canonical_key=v_key;
     end if;

     insert into private.content_addon_sources(content_id,addon_id,source_item_id)
       values(v_content_id,v_addon_id,v_source_item_id) on conflict do nothing;
     insert into private.playback_sources(content_id,addon_id,source_kind,source_url,request_headers,quality_label,is_enabled)
       values(v_content_id,v_addon_id,'plugin_ref',v_plugin_ref,'{}'::jsonb,null,true)
       on conflict(content_id,source_url) do update set is_enabled=true,updated_at=now();
     v_sources:=v_sources+1;

     if v_category_name<>'' then
       v_category_slug:=left(trim(both '-' from regexp_replace(lower(v_category_name),'[^a-z0-9]+','-','g')),100);
       if v_category_slug='' then v_category_slug:='cat-'||substr(md5(lower(v_category_name)),1,16); end if;
       insert into public.categories(slug,name,content_type,is_active)
         values(v_category_slug,v_category_name,v_type,true)
         on conflict(slug) do update set is_active=true returning id into v_category_id;
       if v_category_id is not null then
         insert into public.content_category_map(content_id,category_id,assigned_by)
           values(v_content_id,v_category_id,'automatic') on conflict do nothing;
       end if;
     end if;
     v_saved:=v_saved+1;
   exception when others then
     get stacked diagnostics v_error_state = returned_sqlstate;
     v_skipped:=v_skipped+1;
     v_database_errors:=v_database_errors+1;
     v_error_codes:=jsonb_set(v_error_codes,array[coalesce(v_error_state,'unknown')],
       to_jsonb(coalesce((v_error_codes->>coalesce(v_error_state,'unknown'))::integer,0)+1),true);
     if jsonb_array_length(v_skipped_items)<200 then
       v_skipped_items:=v_skipped_items||jsonb_build_array(jsonb_build_object(
         'title',coalesce(nullif(v_title,''),'(بدون عنوان)'),
         'addon',coalesce(nullif(v_plugin_name,''),nullif(v_plugin_id,''),'إضافة غير معروفة'),
         'reason','خطأ قاعدة بيانات SQLSTATE '||coalesce(v_error_state,'unknown)'
       ));
     end if;
   end;
 end loop;

 insert into private.audit_logs(actor_id,action,resource_type,details)
 values(p_actor_id,'media_catalog.cs3_ingest','content_items',
   jsonb_build_object('saved',v_saved,'sources',v_sources,'skipped',v_skipped,
     'invalid_items',v_invalid,'addon_not_found',v_addon_not_found,
     'database_errors',v_database_errors,'database_error_codes',v_error_codes));

 return jsonb_build_object('saved',v_saved,'sources',v_sources,'skipped',v_skipped,
   'skip_reasons',jsonb_build_object('invalid_items',v_invalid,'addon_not_found',v_addon_not_found,
     'database_errors',v_database_errors,'database_error_codes',v_error_codes),
   'skipped_items',v_skipped_items);
end;
$function$;

revoke all on function public.ingest_cs3_media_batch(uuid,jsonb) from public,anon,authenticated;
grant execute on function public.ingest_cs3_media_batch(uuid,jsonb) to service_role;

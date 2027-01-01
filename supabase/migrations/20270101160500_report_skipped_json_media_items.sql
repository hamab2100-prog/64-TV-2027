-- Return item-level skip diagnostics for JSON media catalogs.
create or replace function public.ingest_approved_media_batch(p_items jsonb)
returns jsonb
language plpgsql
security definer
set search_path to ''
as $function$
declare
 v_item jsonb; v_addon_id uuid; v_content_id uuid; v_type text; v_title text;
 v_source_item_id text; v_source_url text; v_key text; v_saved integer:=0;
 v_sources integer:=0; v_skipped integer:=0; v_year integer;
 v_category_id uuid; v_category_name text; v_category_slug text; v_headers jsonb;
 v_addon_name text; v_error_state text; v_skipped_items jsonb:='[]'::jsonb;
begin
 if coalesce(auth.role(),'')<>'service_role' then
   raise exception 'service_role_required' using errcode='42501';
 end if;
 if jsonb_typeof(p_items)<>'array' or jsonb_array_length(p_items)>300 then
   raise exception 'invalid_batch' using errcode='22023';
 end if;

 for v_item in select value from jsonb_array_elements(p_items) loop
  begin
   v_addon_id:=(v_item->>'addon_id')::uuid;
   v_type:=lower(trim(coalesce(v_item->>'content_type','')));
   v_title:=left(trim(coalesce(v_item->>'title','')),200);
   v_source_item_id:=left(trim(coalesce(v_item->>'source_item_id','')),240);
   v_source_url:=trim(coalesce(v_item->>'source_url',''));
   v_category_name:=left(trim(coalesce(v_item->>'category_name','')),120);
   v_headers:=case when jsonb_typeof(v_item->'request_headers')='object' then v_item->'request_headers' else '{}'::jsonb end;
   v_year:=nullif(v_item->>'year','')::integer;
   select a.name into v_addon_name from private.addons a where a.id=v_addon_id;

   if coalesce((v_item->>'adult')::boolean,false) or coalesce((v_item->>'is_adult')::boolean,false)
      or coalesce((v_item->>'nsfw')::boolean,false)
      or lower(v_title||' '||v_category_name||' '||coalesce(v_item->'genres'::text,'')) ~* '(^|[^a-z])(adult|xxx|porn|pornography|hentai|erotic)([^a-z]|$)|18[[:space:]]*\+' then
     v_skipped:=v_skipped+1;
     if jsonb_array_length(v_skipped_items)<200 then
       v_skipped_items:=v_skipped_items||jsonb_build_array(jsonb_build_object(
         'addon','إضافة معتمدة','title','محتوى محجوب لملاءمة العمر','reason','محتوى مقيّد عمرياً'
       ));
     end if;
     continue;
   end if;

   if v_type not in ('movie','series') or v_title='' or v_source_item_id='' or v_source_url !~* '^https?://' then
     v_skipped:=v_skipped+1;
     if jsonb_array_length(v_skipped_items)<200 then
       v_skipped_items:=v_skipped_items||jsonb_build_array(jsonb_build_object(
         'addon',coalesce(v_addon_name,'إضافة غير معروفة'),
         'title',coalesce(nullif(v_title,''),'(بدون عنوان)'),
         'reason','نوع المحتوى أو العنوان أو رابط التشغيل غير صالح'
       ));
     end if;
     continue;
   end if;

   if not exists(
     select 1 from private.addons a
     where a.id=v_addon_id and a.is_approved and a.is_enabled
       and a.target_section in(case when v_type='movie' then 'movies' else 'series' end,'mixed')
   ) then
     v_skipped:=v_skipped+1;
     if jsonb_array_length(v_skipped_items)<200 then
       v_skipped_items:=v_skipped_items||jsonb_build_array(jsonb_build_object(
         'addon',coalesce(v_addon_name,'إضافة غير معروفة'),'title',v_title,
         'reason','الإضافة غير معتمدة أو معطّلة أو غير مخصصة لهذا القسم'
       ));
     end if;
     continue;
   end if;

   v_key:=md5(v_type||'|'||lower(regexp_replace(v_title,'[[:space:]]+','','g'))||'|'||coalesce(v_year::text,''));
   insert into public.content_items(
     addon_id,source_item_id,content_type,title,original_title,description,poster_url,backdrop_url,
     year,language,country,genres,duration_minutes,season_count,episode_count,is_published,canonical_key,metadata
   )
   values(
     v_addon_id,v_source_item_id,v_type,v_title,nullif(v_item->>'original_title',''),
     left(v_item->>'description',4000),nullif(v_item->>'poster_url',''),nullif(v_item->>'backdrop_url',''),
     v_year,nullif(v_item->>'language',''),nullif(v_item->>'country',''),
     case when jsonb_typeof(v_item->'genres')='array' then array(select jsonb_array_elements_text(v_item->'genres')) else '{}'::text[] end,
     nullif(v_item->>'duration_minutes','')::integer,nullif(v_item->>'season_count','')::integer,
     nullif(v_item->>'episode_count','')::integer,true,v_key,jsonb_build_object('ingest_version',3)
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
     values(v_content_id,v_addon_id,'provider',v_source_url,v_headers,nullif(v_item->>'quality_label',''),true)
     on conflict(content_id,source_url) do update set addon_id=excluded.addon_id,
       request_headers=excluded.request_headers,is_enabled=true,updated_at=now();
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
   if jsonb_array_length(v_skipped_items)<200 then
     v_skipped_items:=v_skipped_items||jsonb_build_array(jsonb_build_object(
       'addon',coalesce(v_addon_name,'إضافة غير معروفة'),
       'title',coalesce(nullif(v_title,''),'(بدون عنوان)'),
       'reason','خطأ قاعدة بيانات SQLSTATE '||coalesce(v_error_state,'unknown')
     ));
   end if;
  end;
 end loop;

 return jsonb_build_object('saved',v_saved,'sources',v_sources,'skipped',v_skipped,'skipped_items',v_skipped_items);
end;
$function$;

revoke all on function public.ingest_approved_media_batch(jsonb) from public,anon,authenticated;
grant execute on function public.ingest_approved_media_batch(jsonb) to service_role;

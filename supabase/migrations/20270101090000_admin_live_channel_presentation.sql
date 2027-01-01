-- Admin-managed live channel presentation metadata.
-- Playback source rows and their URLs are intentionally untouched.
create index if not exists live_channels_category_order_idx
  on public.live_channels(category_id, display_order);

create or replace function public.replace_live_channel_presentation(p_groups jsonb)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $function$
declare
  v_group jsonb;
  v_channel jsonb;
  v_category_id uuid;
  v_slug text;
  v_name text;
  v_count integer := 0;
  v_group_count integer := 0;
begin
  if coalesce(auth.role(), '') <> 'service_role' then
    raise exception 'service_role_required' using errcode = '42501';
  end if;
  if jsonb_typeof(p_groups) <> 'array' or jsonb_array_length(p_groups) > 100 then
    raise exception 'invalid_groups' using errcode = '22023';
  end if;

  for v_group in select value from jsonb_array_elements(p_groups) loop
    v_name := left(trim(coalesce(v_group->>'name','')), 100);
    if v_name = '' then raise exception 'invalid_group_name' using errcode='22023'; end if;
    v_slug := 'live-' || substr(md5(lower(v_name)), 1, 24);
    insert into public.categories(slug,name,content_type,is_active)
      values(v_slug,v_name,'live_tv',true)
      on conflict(slug) do update set name=excluded.name,is_active=true,display_order=v_group_count
      returning id into v_category_id;

    if jsonb_typeof(v_group->'channels') <> 'array' then
      raise exception 'invalid_group_channels' using errcode='22023';
    end if;
    for v_channel in select value from jsonb_array_elements(v_group->'channels') loop
      update public.live_channels
      set title=left(trim(coalesce(v_channel->>'title','')),200),
          category_id=v_category_id,
          manual_category_id=v_category_id,
          is_manual_category=true,
          display_order=greatest(0,coalesce((v_channel->>'display_order')::integer,0))
      where id=(v_channel->>'id')::uuid
        and is_active=true and is_published=true
        and trim(coalesce(v_channel->>'title','')) <> '';
      if not found then raise exception 'live_channel_not_found' using errcode='P0002'; end if;
      v_count := v_count + 1;
    end loop;
    v_group_count := v_group_count + 1;
  end loop;
  return jsonb_build_object('groups',v_group_count,'channels',v_count);
end;
$function$;

revoke all on function public.replace_live_channel_presentation(jsonb) from public,anon,authenticated;
grant execute on function public.replace_live_channel_presentation(jsonb) to service_role;

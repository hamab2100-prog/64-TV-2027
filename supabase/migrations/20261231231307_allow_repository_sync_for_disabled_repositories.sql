CREATE OR REPLACE FUNCTION public.sync_repository_addons(p_actor_id uuid, p_repository_id uuid, p_addons jsonb)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  v_role text;
  v_repo private.addon_repositories%rowtype;
  v_item jsonb;
  v_name text;
  v_slug text;
  v_url text;
  v_type text;
  v_section text;
  v_tv_types jsonb;
  v_count integer := 0;
  v_skipped integer := 0;
begin
  select role into v_role
  from private.admin_users
  where user_id = p_actor_id and is_active = true;

  if v_role is null or v_role not in ('owner', 'admin') then
    raise exception 'forbidden' using errcode = '42501';
  end if;

  select * into v_repo
  from private.addon_repositories
  where id = p_repository_id;

  if not found then
    raise exception 'repository_not_found' using errcode = 'P0002';
  end if;

  if jsonb_typeof(p_addons) <> 'array' or jsonb_array_length(p_addons) > 200 then
    raise exception 'invalid_addon_batch' using errcode = '22023';
  end if;

  for v_item in select value from jsonb_array_elements(p_addons)
  loop
    v_name := left(trim(coalesce(v_item->>'name', v_item->>'internalName', '')), 120);
    v_url := trim(coalesce(v_item->>'url', v_item->>'source_url', ''));

    if v_name = '' or v_url !~* '^https://' or length(v_url) > 2048 then
      v_skipped := v_skipped + 1;
      continue;
    end if;

    v_slug := lower(trim(both '-' from regexp_replace(
      regexp_replace(coalesce(v_item->>'internalName', v_name), '[^a-zA-Z0-9]+', '-', 'g'),
      '-+', '-', 'g'
    )));
    if v_slug = '' then
      v_slug := 'addon-' || substr(md5(v_url), 1, 12);
    end if;

    v_section := lower(coalesce(v_item->>'section', ''));
    v_tv_types := coalesce(v_item->'tvTypes', '[]'::jsonb);

    if v_section not in ('live_tv', 'movies', 'series', 'mixed') then
      if exists (
        select 1
        from jsonb_array_elements_text(
          case when jsonb_typeof(v_tv_types) = 'array' then v_tv_types else '[]'::jsonb end
        ) t
        where lower(t) in ('live', 'tvchannel', 'live_tv')
      ) then
        v_section := 'live_tv';
      elsif exists (
        select 1
        from jsonb_array_elements_text(
          case when jsonb_typeof(v_tv_types) = 'array' then v_tv_types else '[]'::jsonb end
        ) t
        where lower(t) in ('tvseries', 'series', 'drama', 'asiandrama')
      ) then
        v_section := 'series';
      elsif exists (
        select 1
        from jsonb_array_elements_text(
          case when jsonb_typeof(v_tv_types) = 'array' then v_tv_types else '[]'::jsonb end
        ) t
        where lower(t) = 'movie'
      ) then
        v_section := 'movies';
      else
        v_section := 'mixed';
      end if;
    end if;

    v_type := case when lower(v_url) like '%.cs3%' then 'cs3' else 'json' end;

    insert into private.addons(
      repository_id, slug, name, description, icon_url, version, source_type, source_url,
      target_section, sha256, metadata
    )
    values (
      p_repository_id, v_slug, v_name, left(v_item->>'description', 2000),
      nullif(v_item->>'iconUrl', ''), nullif(v_item->>'version', ''), v_type, v_url,
      v_section, nullif(v_item->>'fileHash', ''),
      jsonb_build_object(
        'internalName', v_item->>'internalName',
        'apiVersion', v_item->>'apiVersion',
        'fileSize', v_item->>'fileSize',
        'language', v_item->>'language',
        'authors', coalesce(v_item->'authors', '[]'::jsonb),
        'tvTypes', v_tv_types,
        'repositoryUrl', v_item->>'repositoryUrl'
      )
    )
    on conflict(slug) do update set
      repository_id = excluded.repository_id,
      name = excluded.name,
      description = excluded.description,
      icon_url = excluded.icon_url,
      version = excluded.version,
      source_type = excluded.source_type,
      source_url = excluded.source_url,
      target_section = excluded.target_section,
      sha256 = coalesce(excluded.sha256, private.addons.sha256),
      metadata = excluded.metadata,
      updated_at = now();

    v_count := v_count + 1;
  end loop;

  update private.addon_repositories
  set last_synced_at = now(), updated_at = now()
  where id = p_repository_id;

  -- sync_runs_status_check accepts 'succeeded', not 'completed'.
  -- Using the unsupported value used to abort this entire transaction,
  -- rolling back the add-on upserts above.
  insert into private.sync_runs(
    repository_id, status, discovered_count, saved_count, safe_summary, finished_at
  )
  values (
    p_repository_id, 'succeeded', jsonb_array_length(p_addons), v_count,
    'Repository metadata imported; packages were not executed.', now()
  );

  insert into private.audit_logs(actor_id, action, resource_type, resource_id, details)
  values (
    p_actor_id, 'repositories.sync', 'repository', p_repository_id::text,
    jsonb_build_object('saved', v_count, 'skipped', v_skipped)
  );

  return jsonb_build_object('saved', v_count, 'skipped', v_skipped);
end;
$function$


-- Every active subscriber receives the full published Supabase catalog.
-- Account-specific content entitlement rows are no longer required for catalog delivery
-- or live playback authorization. Playback still requires a valid active subscription.

CREATE OR REPLACE FUNCTION public.get_subscriber_complete_catalog(p_user_id uuid)
RETURNS jsonb
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path TO ''
AS $function$
  SELECT jsonb_build_object(
    'live_channels',
    COALESCE((
      SELECT jsonb_agg(jsonb_build_object(
        'id', lc.id, 'title', lc.title, 'logo_url', lc.logo_url,
        'category_id', lc.category_id, 'display_order', lc.display_order
      ) ORDER BY lc.display_order ASC NULLS LAST, lc.title ASC)
      FROM public.live_channels lc
      WHERE lc.is_active = true AND lc.is_published = true
    ), '[]'::jsonb),
    'media_items',
    COALESCE((
      SELECT jsonb_agg(jsonb_build_object(
        'id', ci.id, 'title', ci.title, 'content_type', ci.content_type,
        'genres', ci.genres, 'poster_url', ci.poster_url, 'backdrop_url', ci.backdrop_url,
        'year', ci.year, 'description', ci.description, 'display_order', ci.display_order
      ) ORDER BY ci.display_order ASC NULLS LAST, ci.title ASC)
      FROM public.get_subscriber_enabled_media_catalog() ci
    ), '[]'::jsonb),
    'categories',
    COALESCE((
      SELECT jsonb_agg(jsonb_build_object(
        'id', c.id, 'slug', c.slug, 'name', c.name, 'content_type', c.content_type,
        'parent_id', c.parent_id, 'display_order', c.display_order,
        'icon_url', c.icon_url, 'poster_url', c.poster_url
      ) ORDER BY c.display_order ASC NULLS LAST, c.name ASC)
      FROM public.categories c
      WHERE c.is_active = true
        AND (
          c.content_type IN ('movie', 'series', 'mixed')
          OR EXISTS (
            SELECT 1 FROM public.live_channels lc
            WHERE lc.category_id = c.id
              AND lc.is_active = true AND lc.is_published = true
          )
        )
    ), '[]'::jsonb)
  );
$function$;

COMMENT ON FUNCTION public.get_subscriber_complete_catalog(uuid) IS
'Returns the complete published subscriber catalog to every active subscriber. Live channels are all active and published rows; media is all published items from enabled approved addons. Account-specific entitlement lists are not used.';

CREATE OR REPLACE FUNCTION public.get_subscriber_playback_addons(p_user_id uuid)
RETURNS jsonb
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path TO ''
AS $function$
  SELECT COALESCE(
    jsonb_agg(jsonb_build_object(
      'name', x.name, 'version', x.version,
      'source_type', x.source_type, 'source_url', x.source_url
    ) ORDER BY x.name),
    '[]'::jsonb
  )
  FROM (
    SELECT DISTINCT a.name, a.version, a.source_type, a.source_url
    FROM private.addons a
    WHERE a.is_enabled = true AND a.is_approved = true
      AND a.source_type = 'cs3' AND a.source_url ~ '^https?://'
      AND (
        EXISTS (
          SELECT 1 FROM private.live_channel_sources lcs
          JOIN public.live_channels lc ON lc.id = lcs.live_channel_id
          WHERE lcs.addon_id = a.id AND lcs.is_enabled = true
            AND lc.is_active = true AND lc.is_published = true
        )
        OR EXISTS (
          SELECT 1 FROM private.playback_sources ps
          JOIN public.content_items ci ON ci.id = ps.content_id
          WHERE ps.addon_id = a.id AND ps.is_enabled = true
            AND ci.is_published = true AND ci.content_type IN ('movie', 'series')
        )
      )
  ) x;
$function$;

CREATE OR REPLACE FUNCTION public.issue_live_playback_token(
  p_channel_id uuid, p_source_id uuid, p_token_hash text,
  p_user_id uuid DEFAULT NULL::uuid, p_ttl_seconds integer DEFAULT 180
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path TO ''
AS $function$
DECLARE v_source_id uuid; v_expires timestamptz;
BEGIN
  IF coalesce(auth.role(), '') <> 'service_role' THEN
    RAISE EXCEPTION 'service_role_required' USING errcode = '42501';
  END IF;
  IF p_channel_id IS NULL OR p_token_hash IS NULL OR length(p_token_hash) <> 64
     OR p_user_id IS NULL OR p_ttl_seconds < 30 OR p_ttl_seconds > 600 THEN
    RAISE EXCEPTION 'invalid_playback_request' USING errcode = '22023';
  END IF;
  IF NOT (
    EXISTS (SELECT 1 FROM public.subscriber_accounts sa
      WHERE sa.user_id = p_user_id AND sa.status = 'active'
        AND (sa.expires_at IS NULL OR sa.expires_at > now()))
    OR EXISTS (SELECT 1 FROM private.admin_users au
      WHERE au.user_id = p_user_id AND au.is_active)
  ) THEN
    RAISE EXCEPTION 'subscription_inactive' USING errcode = '42501';
  END IF;
  SELECT s.id INTO v_source_id
  FROM private.live_channel_sources s
  JOIN private.addons a ON a.id = s.addon_id
  JOIN public.live_channels lc ON lc.id = s.live_channel_id
  WHERE s.live_channel_id = p_channel_id
    AND (p_source_id IS NULL OR s.id = p_source_id)
    AND s.is_enabled AND a.is_enabled AND a.is_approved
    AND lc.is_active AND lc.is_published
  ORDER BY s.priority ASC, a.sort_order ASC, s.created_at ASC LIMIT 1;
  IF v_source_id IS NULL THEN
    RAISE EXCEPTION 'playback_source_unavailable' USING errcode = 'P0002';
  END IF;
  v_expires := now() + make_interval(secs => p_ttl_seconds);
  INSERT INTO private.live_playback_tokens(token_hash, live_channel_id, source_id, user_id, expires_at)
  VALUES (p_token_hash, p_channel_id, v_source_id, p_user_id, v_expires);
  RETURN jsonb_build_object('expires_at', v_expires, 'source_id', v_source_id);
END;
$function$;

CREATE OR REPLACE FUNCTION public.resolve_live_playback_token(
  p_token_hash text, p_request_user_id uuid
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path TO ''
AS $function$
DECLARE v_result jsonb;
BEGIN
  IF coalesce(auth.role(), '') <> 'service_role' THEN
    RAISE EXCEPTION 'service_role_required' USING errcode = '42501';
  END IF;
  IF p_token_hash IS NULL OR length(p_token_hash) <> 64 OR p_request_user_id IS NULL THEN
    RAISE EXCEPTION 'invalid_playback_token' USING errcode = '22023';
  END IF;
  UPDATE private.live_playback_tokens t
  SET request_count = request_count + 1
  WHERE t.token_hash = p_token_hash AND t.user_id = p_request_user_id
    AND t.revoked_at IS NULL AND t.expires_at > now() AND t.request_count < 120
    AND EXISTS (
      SELECT 1 FROM private.live_channel_sources s
      JOIN private.addons a ON a.id = s.addon_id
      JOIN public.live_channels lc ON lc.id = s.live_channel_id
      WHERE s.id = t.source_id AND s.live_channel_id = t.live_channel_id
        AND s.is_enabled AND a.is_enabled AND a.is_approved
        AND lc.is_active AND lc.is_published
    )
    AND (
      EXISTS (SELECT 1 FROM public.subscriber_accounts sa
        WHERE sa.user_id = t.user_id AND sa.status = 'active'
          AND (sa.expires_at IS NULL OR sa.expires_at > now()))
      OR EXISTS (SELECT 1 FROM private.admin_users au
        WHERE au.user_id = t.user_id AND au.is_active)
    )
  RETURNING (
    SELECT jsonb_build_object(
      'source_id', s.id, 'source_kind', s.source_kind, 'source_url', s.source_url,
      'request_headers', s.request_headers, 'quality_label', s.quality_label,
      'expires_at', t.expires_at
    ) FROM private.live_channel_sources s WHERE s.id = t.source_id
  ) INTO v_result;
  IF v_result IS NULL THEN
    RAISE EXCEPTION 'playback_token_expired_or_invalid' USING errcode = '42501';
  END IF;
  RETURN v_result;
END;
$function$;

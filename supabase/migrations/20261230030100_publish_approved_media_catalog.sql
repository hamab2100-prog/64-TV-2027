-- Public media metadata is exposed only for content with at least one approved, enabled addon source.
create or replace function public.get_public_media_catalog(p_section text,p_limit integer default 200)
returns table(id uuid,content_type text,title text,original_title text,description text,poster_url text,backdrop_url text,year integer,language text,country text,genres text[],duration_minutes integer,season_count integer,episode_count integer,is_featured boolean,display_order integer)
language sql stable security definer set search_path=''
as $function$
 select distinct ci.id,ci.content_type,ci.title,ci.original_title,ci.description,ci.poster_url,ci.backdrop_url,
  ci.year,ci.language,ci.country,ci.genres,ci.duration_minutes,ci.season_count,ci.episode_count,ci.is_featured,ci.display_order
 from public.content_items ci
 where ci.is_published=true
 and ci.content_type=case when p_section='movies' then 'movie' when p_section='series' then 'series' else null end
 and exists(select 1 from private.content_addon_sources cas join private.addons a on a.id=cas.addon_id
   where cas.content_id=ci.id and a.is_approved=true and a.is_enabled=true and a.target_section in (p_section,'mixed'))
 order by ci.is_featured desc,ci.display_order asc,ci.title asc
 limit least(greatest(coalesce(p_limit,200),1),300);
$function$;
revoke all on function public.get_public_media_catalog(text,integer) from public;
grant execute on function public.get_public_media_catalog(text,integer) to anon,authenticated,service_role;

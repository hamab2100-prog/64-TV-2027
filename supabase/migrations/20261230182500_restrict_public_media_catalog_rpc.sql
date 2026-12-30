revoke all on function public.get_public_media_catalog(text,integer) from public,anon,authenticated;
grant execute on function public.get_public_media_catalog(text,integer) to service_role;
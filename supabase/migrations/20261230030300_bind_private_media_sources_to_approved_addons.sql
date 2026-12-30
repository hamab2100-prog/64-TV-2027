alter table private.playback_sources add column if not exists addon_id uuid references private.addons(id) on delete cascade;
update private.playback_sources ps set addon_id=ci.addon_id from public.content_items ci where ps.content_id=ci.id and ps.addon_id is null;
create index if not exists playback_sources_addon_enabled_idx on private.playback_sources(addon_id,is_enabled);
-- Recreate the media ingestion RPC so every private playback source is bound to its approved addon.
-- The active function body is managed in Supabase migration 20261230030300.

do $migration$
declare
  v_definition text;
begin
  select pg_get_functiondef('public.ingest_cs3_media_batch(uuid,jsonb)'::regprocedure)
    into v_definition;
  v_definition := replace(v_definition, '[A-Za-z0-9._%+-]', '[A-Za-z0-9._%+_-]');
  execute v_definition;
end;
$migration$;
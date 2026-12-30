-- Repair repository sync transaction rollback caused by an unsupported sync_runs status.
-- The existing CHECK constraint permits 'succeeded' but the function inserted 'completed'.
DO $migration$
DECLARE
  v_definition text;
  v_fixed text;
BEGIN
  SELECT pg_get_functiondef(
    'public.sync_repository_addons(uuid,uuid,jsonb)'::regprocedure
  ) INTO v_definition;

  v_fixed := replace(
    v_definition,
    'p_repository_id,''completed''',
    'p_repository_id,''succeeded'''
  );

  IF v_fixed = v_definition THEN
    -- Safe no-op if the function was already repaired in the hosted project.
    IF position('p_repository_id,''succeeded''' in v_definition) > 0 THEN
      RETURN;
    END IF;
    RAISE EXCEPTION 'Expected repository sync status literal was not found';
  END IF;

  EXECUTE v_fixed;
END
$migration$;

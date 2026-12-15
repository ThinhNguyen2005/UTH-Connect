-- The Android badge re-counts through its authenticated RPC on these changes.
-- Keep each table's existing SELECT policies as the Realtime visibility rules.
do $$
declare
  badge_table text;
begin
  foreach badge_table in array array[
    'notifications',
    'notification_inbox',
    'notification_dismissals',
    'notification_read_states'
  ] loop
    if not exists (
      select 1 from pg_publication_tables
      where pubname = 'supabase_realtime' and schemaname = 'public' and tablename = badge_table
    ) then
      execute format('alter publication supabase_realtime add table public.%I', badge_table);
    end if;
  end loop;
end
$$;

-- Older hosted projects have a custom trigger function outside migration
-- history. Preserve its endpoint, credentials and event filters.
do $$
declare
  webhook regprocedure := to_regprocedure('public.dispatch_notification_webhook()');
  definition text;
  timeout_pattern text := '(timeout_milliseconds[[:space:]]*(?::=|=>)[[:space:]]*)1000\M';
begin
  if webhook is null then
    return;
  end if;

  definition := pg_get_functiondef(webhook);
  if definition ~ timeout_pattern then
    execute regexp_replace(definition, timeout_pattern, '\1' || '25000');
  end if;
  revoke execute on function public.dispatch_notification_webhook() from public, anon, authenticated;
end
$$;

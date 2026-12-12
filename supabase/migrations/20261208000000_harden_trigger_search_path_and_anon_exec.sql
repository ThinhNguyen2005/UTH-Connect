-- Lock mutable search_path on trigger/maintenance functions and revoke direct API execute
-- from PUBLIC/anon/authenticated on internal trigger functions and app.cleanup_user_roles().
-- Verified live: zero RLS policies or SQL functions rely on anon executing current_user_role().

-- 1. Trigger functions: never callable directly via PostgREST RPC
revoke all on function public.handle_profile_role_sync() from public, anon, authenticated;
revoke all on function public.trg_housing_open_limit() from public, anon, authenticated;
revoke all on function public.trg_housing_require_verified_author() from public, anon, authenticated;
revoke all on function public.trg_housing_trusted_host() from public, anon, authenticated;

alter function public.protect_notification_fields() set search_path = '';
revoke all on function public.protect_notification_fields() from public, anon, authenticated;

alter function public.trg_housing_guard_status() set search_path = '';
revoke all on function public.trg_housing_guard_status() from public, anon, authenticated;

alter function public.trg_housing_insert_pending() set search_path = '';
revoke all on function public.trg_housing_insert_pending() from public, anon, authenticated;

alter function public.trg_housing_reset_report_count() set search_path = '';
revoke all on function public.trg_housing_reset_report_count() from public, anon, authenticated;

alter function public.trg_housing_url_guards() set search_path = '';
revoke all on function public.trg_housing_url_guards() from public, anon, authenticated;

-- 2. Internal maintenance helper in app schema
alter function app.cleanup_user_roles() set search_path = '';
revoke all on function app.cleanup_user_roles() from public, anon, authenticated;

-- 3. Role lookup helper: authenticated only (not anon)
revoke all on function public.current_user_role() from public, anon;
grant execute on function public.current_user_role() to authenticated;

begin;

-- Campus feed exposes only the same public fields as before, plus image keys.
-- Reporter identity and report description remain private.
create or replace function public.list_open_incidents_with_images(p_campus text default null)
returns table (
    id uuid, code text, campus text, room_code text, category text, severity text,
    title text, status text, created_at timestamptz, confirmation_count bigint,
    image_paths text[]
)
language plpgsql stable security definer set search_path = '' as $$
begin
    if auth.uid() is null or coalesce((auth.jwt() ->> 'is_anonymous')::boolean, false) then
        raise exception 'INCIDENT_UNAUTHENTICATED' using errcode = '42501';
    end if;
    return query
      select r.id, r.code, r.campus, r.room_code, r.category, r.severity,
             r.title, r.status, r.created_at,
             1 + (select count(*) from public.incident_confirmations c where c.incident_id = r.id),
             case when r.is_anonymous_public then '{}'::text[] else r.image_paths end as image_paths
      from public.incident_reports r
      where r.status in ('SUBMITTED', 'ACKNOWLEDGED', 'IN_PROGRESS', 'REOPENED')
        and (p_campus is null or r.campus = btrim(p_campus))
      order by r.created_at desc, r.id desc;
end;
$$;

revoke all on function public.list_open_incidents_with_images(text) from public, anon, authenticated;
grant execute on function public.list_open_incidents_with_images(text) to authenticated;

commit;

alter table public.events
  add column category text not null default 'OTHER'
  constraint events_category_check check (category in ('WORKSHOP', 'CULTURE_SPORTS', 'CAREER', 'OTHER'));

-- Reuse the existing organizer, ownership, status and validation checks. Save the
-- category in the same transaction and keep the original RPCs for existing clients.
create function public.save_event_with_category(
  p_title text,
  p_description text,
  p_location text,
  p_campus text,
  p_start_at timestamptz,
  p_end_at timestamptz,
  p_max_participants integer,
  p_banner_url text,
  p_registration_deadline timestamptz,
  p_category text,
  p_event_id uuid default null
) returns uuid
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_id uuid := p_event_id;
begin
  if v_id is null then
    v_id := public.create_event(
      p_title, p_description, p_location, p_campus, p_start_at, p_end_at,
      p_max_participants, p_banner_url, p_registration_deadline
    );
  else
    perform public.edit_event(
      v_id, p_title, p_description, p_location, p_campus, p_start_at, p_end_at,
      p_max_participants, p_banner_url, p_registration_deadline
    );
  end if;

  update public.events set category = p_category where id = v_id;
  return v_id;
end;
$$;

revoke all on function public.save_event_with_category(
  text, text, text, text, timestamptz, timestamptz, integer, text, timestamptz, text, uuid
) from public, anon, authenticated;

grant execute on function public.save_event_with_category(
  text, text, text, text, timestamptz, timestamptz, integer, text, timestamptz, text, uuid
) to authenticated;

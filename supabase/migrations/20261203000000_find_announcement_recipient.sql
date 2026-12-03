-- Let announcement publishers resolve one account without changing profiles RLS.
create or replace function public.find_announcement_recipient(p_identifier text)
returns table (id uuid, display_name text, student_id text)
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
  v_identifier text := btrim(p_identifier);
begin
  if not (select public.is_organizer()) then
    raise exception 'Không có quyền tìm người nhận thông báo' using errcode = '42501';
  end if;

  if v_identifier is null or char_length(v_identifier) not between 1 and 254 then
    return;
  end if;

  return query
  select profile.id, profile.display_name, profile.student_id
  from public.profiles as profile
  where case
    when strpos(v_identifier, '@') > 0 then lower(profile.email) = lower(v_identifier)
    else upper(btrim(profile.student_id)) = upper(v_identifier)
  end
  -- Return at most two matches so the caller can reject an ambiguous identifier.
  limit 2;
end;
$$;

revoke all on function public.find_announcement_recipient(text) from public, anon, authenticated;
grant execute on function public.find_announcement_recipient(text) to authenticated;

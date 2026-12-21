-- Validate only edits so a legacy signup value cannot block unrelated profile changes.
create function public.validate_profile_major() returns trigger
language plpgsql
set search_path = ''
as $$
begin
  new.major := nullif(btrim(new.major), '');
  if char_length(new.major) > 200 or new.major ~ '[[:cntrl:]]' then
    raise exception 'Invalid profile major' using errcode = '23514';
  end if;
  return new;
end;
$$;

revoke execute on function public.validate_profile_major() from public;
create trigger validate_profile_major
  before update of major on public.profiles
  for each row execute function public.validate_profile_major();

-- Existing profiles_update RLS restricts both USING and WITH CHECK to auth.uid().
grant update (major) on public.profiles to authenticated;

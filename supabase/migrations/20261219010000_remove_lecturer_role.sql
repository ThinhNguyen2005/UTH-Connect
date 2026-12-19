-- Remove lecturer access without deleting the legacy enum value, which may
-- still exist in databases created from older migrations.
-- Rollback: restore the prior RPC, policies, and role assignments from backup.
-- This migration only records changes when applied by an operator.

begin;

update public.profiles
set role = 'student'
where role::text = 'lecturer';

delete from public.user_roles where role::text = 'lecturer';

alter table public.profiles drop constraint if exists profiles_role_no_lecturer;
alter table public.profiles add constraint profiles_role_no_lecturer
  check (role::text <> 'lecturer');

alter table public.user_roles drop constraint if exists user_roles_role_no_lecturer;
alter table public.user_roles add constraint user_roles_role_no_lecturer
  check (role::text <> 'lecturer');

create or replace function public.handle_profile_role_sync()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  if tg_op = 'UPDATE' and old.role is distinct from new.role then
    delete from public.user_roles where user_id = new.id and role = old.role;
  end if;

  insert into public.user_roles(user_id, role)
  values (new.id, new.role)
  on conflict (user_id, role) do nothing;

  update auth.users
  set raw_app_meta_data = coalesce(raw_app_meta_data, '{}'::jsonb) || jsonb_build_object('role', new.role::text)
  where id = new.id;

  return new;
end;
$$;

create or replace function public.is_lecturer() returns boolean
language sql stable security definer set search_path = ''
as $$
  select (select public.is_admin());
$$;

revoke all on function public.is_lecturer() from public, anon;
grant execute on function public.is_lecturer() to authenticated;

create or replace function public.admin_set_user_role(p_user_id uuid, p_role public.user_role)
returns void language plpgsql security definer set search_path = '' as $$
begin
  if (select auth.uid()) is null or not public.is_admin() then
    raise exception 'FORBIDDEN' using errcode = '42501';
  end if;
  if p_role::text = 'lecturer' then
    raise exception 'INVALID_ROLE' using errcode = '22023';
  end if;
  if p_user_id = (select auth.uid()) and p_role <> 'admin' then
    raise exception 'ADMIN_CANNOT_DEMOTE_SELF';
  end if;
  update public.profiles set role = p_role where id = p_user_id;
  if not found then raise exception 'USER_NOT_FOUND'; end if;
end;
$$;

alter policy notifications_select on public.notifications
  using (
    (select public.is_admin())
    or (
      published_at <= statement_timestamp()
      and (
        user_id = (select auth.uid())
        or recipient_id = (select auth.uid())
        or (user_id is null and recipient_id is null)
      )
    )
  );

alter policy notifications_insert on public.notifications
  with check (
    (select public.is_admin())
    or (
      exists (
        select 1 from public.profiles p
        where p.id = (select auth.uid()) and p.role::text = 'organizer'
      )
      and user_id is null
      and recipient_id is null
      and category = 'ACTIVITIES'
      and is_pinned is false
      and type = 'SYSTEM'
      and target_id is null
      and is_read is false
    )
  );

alter policy notifications_update_staff on public.notifications
  using ((select public.is_admin()))
  with check ((select public.is_admin()));

-- Older deployments may retain this policy; newer migrations already dropped it.
drop policy if exists notifications_update on public.notifications;

alter policy notifications_delete on public.notifications
  using ((select public.is_admin()));

create or replace function public.protect_notification_fields()
returns trigger language plpgsql set search_path = '' as $$
begin
  if not (select public.is_admin()) then
    if (to_jsonb(new) - 'is_read') is distinct from (to_jsonb(old) - 'is_read') then
      raise exception 'Only administrators may edit notification content'
        using errcode = '42501';
    end if;
    if new.is_read is not true then
      raise exception 'Only administrators may clear notification read state'
        using errcode = '42501';
    end if;
  end if;
  return new;
end;
$$;

create or replace function public.find_announcement_recipient(p_identifier text)
returns table (id uuid, display_name text, student_id text)
language plpgsql stable security definer set search_path = '' as $$
declare
  v_identifier text := btrim(p_identifier);
begin
  if not (select public.is_admin()) then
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
  limit 2;
end;
$$;

drop policy if exists media_uploads_announcement_cover_insert on storage.objects;
create policy media_uploads_announcement_cover_insert on storage.objects
  for insert to authenticated
  with check (
    bucket_id = 'media_uploads'
    and (storage.foldername(name))[1] = (select auth.uid())::text
    and name ~ '^[^/]+/announcement-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\.webp$'
    and (select public.is_admin())
  );

drop policy if exists media_uploads_unused_announcement_cover_delete on storage.objects;
create policy media_uploads_unused_announcement_cover_delete on storage.objects
  for delete to authenticated
  using (
    bucket_id = 'media_uploads'
    and owner_id = (select auth.uid())::text
    and (select public.is_admin())
    and (storage.foldername(name))[1] = (select auth.uid())::text
    and name ~ '^[^/]+/announcement-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\.webp$'
    and not exists (
      select 1 from public.notifications n
      where n.id = substring(
        storage.objects.name from '/announcement-([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})\.webp$'
      )::uuid
    )
  );

commit;

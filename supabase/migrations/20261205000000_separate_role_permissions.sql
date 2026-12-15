-- ============================================================================
-- UTH Connect — Tach bach phan quyen 4 vai tro (student / organizer / lecturer / admin)
-- Migration: 20261205000000_separate_role_permissions.sql
-- ----------------------------------------------------------------------------
-- Muc tieu:
--   1. is_organizer() chi con ('admin', 'organizer') -> Giảng viên KHÔNG tạo/sửa/hủy
--      sự kiện CLB hay quét QR vé sinh viên.
--   2. is_lecturer() chi con ('admin', 'lecturer') -> Ban tổ chức KHÔNG đăng/sửa/xóa
--      thông báo toàn trường hay tra cứu người nhận thông báo cá nhân.
--   3. Cập nhật RLS notifications (ALTER POLICY), protect_notification_fields() và
--      find_announcement_recipient() để phân quyền thông báo cho Lecturer & Admin.
-- ============================================================================

-- 1. Tách hàm kiểm tra vai trò ở DB
create or replace function public.is_admin() returns boolean
language sql stable security definer set search_path = ''
as $$
  select exists (
    select 1 from public.profiles p
    where p.id = (select auth.uid()) and p.role::text = 'admin'
  );
$$;

create or replace function public.is_organizer() returns boolean
language sql stable security definer set search_path = ''
as $$
  select exists (
    select 1 from public.profiles p
    where p.id = (select auth.uid()) and p.role::text in ('admin', 'organizer')
  );
$$;

create or replace function public.is_lecturer() returns boolean
language sql stable security definer set search_path = ''
as $$
  select exists (
    select 1 from public.profiles p
    where p.id = (select auth.uid()) and p.role::text in ('admin', 'lecturer')
  );
$$;

revoke all on function public.is_lecturer() from public, anon;
grant execute on function public.is_lecturer() to authenticated;

-- 2. Notifications: chỉ Giảng viên & Admin được đăng, sửa nội dung, xóa thông báo
alter policy notifications_select on public.notifications
  using (
    (select public.is_admin())
    or (
      (select public.is_lecturer())
      and user_id is null
      and recipient_id is null
    )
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
  with check ((select public.is_admin()) or (select public.is_lecturer()));

alter policy notifications_update_staff on public.notifications
  using ((select public.is_admin()) or (select public.is_lecturer()))
  with check ((select public.is_admin()) or (select public.is_lecturer()));

alter policy notifications_delete on public.notifications
  using ((select public.is_admin()) or (select public.is_lecturer()));

create or replace function public.protect_notification_fields()
returns trigger
language plpgsql
as $$
begin
  if not (select public.is_admin() or public.is_lecturer()) then
    if (to_jsonb(new) - 'is_read') is distinct from (to_jsonb(old) - 'is_read') then
      raise exception 'Only lecturers or administrators may edit notification content'
        using errcode = '42501';
    end if;
    if new.is_read is not true then
      raise exception 'Only lecturers or administrators may clear notification read state'
        using errcode = '42501';
    end if;
  end if;
  return new;
end;
$$;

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
  if not (select public.is_admin() or public.is_lecturer()) then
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

revoke all on function public.find_announcement_recipient(text) from public, anon, authenticated;
grant execute on function public.find_announcement_recipient(text) to authenticated;

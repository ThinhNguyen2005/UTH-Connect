-- ============================================================================
-- UTH Connect — Ghép trọ: chuẩn hóa trạng thái & siết RBAC xác thực sinh viên
-- Migration: 20261202000000_housing_rbac_hardening.sql
-- ----------------------------------------------------------------------------
-- Vá 3 lỗ hổng / điểm lệch sau rà soát:
--   1. Chuẩn hóa status chữ HOA (PENDING/OPEN/REJECTED/FULFILLED/HIDDEN_BY_REPORTS),
--      khắc phục xung đột chữ thường từ 20261114010000.
--   2. Bắt buộc student_id_verified = true (hoặc is_admin()) khi INSERT tin trọ
--      (cả ở RLS policy lẫn BEFORE INSERT trigger để trả mã lỗi rõ ràng).
--   3. Bắt buộc student_id_verified = true (hoặc is_admin()) khi báo cáo tin
--      và chặn chủ tin tự báo cáo bài đăng của chính mình (HOUSING_REPORT_SELF).
-- ============================================================================

begin;

-- 1. Chuẩn hóa trạng thái cũ & đồng nhất CHECK constraint chữ HOA --------------
select set_config('housing.bypass_guard', 'on', true);

-- Bỏ constraint cũ trước khi chuẩn hóa để không vướng các hàng chữ thường ('pending'/'rejected').
alter table public.housing_posts drop constraint if exists housing_posts_status_check;

update public.housing_posts
set status = case lower(btrim(status))
    when 'pending' then 'PENDING'
    when 'approved' then 'OPEN'
    when 'open' then 'OPEN'
    when 'rejected' then 'REJECTED'
    when 'fulfilled' then 'FULFILLED'
    when 'hidden_by_reports' then 'HIDDEN_BY_REPORTS'
    else status
end
where status <> upper(status) or lower(btrim(status)) = 'approved';

alter table public.housing_posts
    add constraint housing_posts_status_check
    check (status in ('PENDING', 'OPEN', 'REJECTED', 'FULFILLED', 'HIDDEN_BY_REPORTS'));

alter table public.housing_posts alter column status set default 'PENDING';

-- 2. Chặn tài khoản chưa xác thực MSSV đăng tin (RLS + Trigger) ---------------
drop policy if exists housing_posts_insert on public.housing_posts;
create policy housing_posts_insert on public.housing_posts
    for insert to authenticated
    with check (
        author_id = (select auth.uid())
        and (
            (select public.is_admin())
            or exists (
                select 1 from public.profiles p
                where p.id = (select auth.uid()) and p.student_id_verified = true
            )
        )
    );

create or replace function public.trg_housing_require_verified_author()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
    if coalesce(current_setting('housing.bypass_guard', true), '') <> 'on' then
        if not public.is_admin() and not exists (
            select 1 from public.profiles p
            where p.id = new.author_id
              and p.student_id_verified = true
        ) then
            raise exception 'STUDENT_NOT_VERIFIED' using errcode = '42501';
        end if;
    end if;
    return new;
end;
$$;

drop trigger if exists housing_a_require_verified_author on public.housing_posts;
create trigger housing_a_require_verified_author
    before insert on public.housing_posts
    for each row execute function public.trg_housing_require_verified_author();

-- 3. Siết quyền báo cáo tin: phải xác thực MSSV + không tự báo cáo ------------
create or replace function public.report_housing_listing(p_listing_id uuid, p_reason text)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_actor uuid := (select auth.uid());
    v_author uuid;
    v_count integer;
    v_inserted integer;
begin
    if v_actor is null then
        raise exception 'AUTH_REQUIRED' using errcode = '42501';
    end if;

    if not public.is_admin() and not exists (
        select 1 from public.profiles p
        where p.id = v_actor and p.student_id_verified = true
    ) then
        raise exception 'STUDENT_NOT_VERIFIED' using errcode = '42501';
    end if;

    if p_reason is null or length(btrim(p_reason)) = 0 then
        raise exception 'HOUSING_REPORT_REASON_REQUIRED' using errcode = 'P0001';
    end if;

    select author_id into v_author
    from public.housing_posts
    where id = p_listing_id and status = 'OPEN';

    if not found then
        raise exception 'HOUSING_NOT_FOUND' using errcode = 'P0001';
    end if;

    if v_author = v_actor then
        raise exception 'HOUSING_REPORT_SELF' using errcode = 'P0001';
    end if;

    insert into public.housing_reports (listing_id, reporter_id, reason)
    values (p_listing_id, v_actor, btrim(p_reason))
    on conflict (listing_id, reporter_id) do nothing;
    get diagnostics v_inserted = row_count;
    if v_inserted = 0 then
        return;
    end if;

    perform set_config('housing.bypass_guard', 'on', true);
    update public.housing_posts
    set report_count = report_count + 1
    where id = p_listing_id and status = 'OPEN'
    returning report_count into v_count;
    if not found then
        raise exception 'HOUSING_NOT_FOUND' using errcode = 'P0001';
    end if;
    if v_count >= 3 then
        update public.housing_posts
        set status = 'HIDDEN_BY_REPORTS'
        where id = p_listing_id;
    end if;
end;
$$;

revoke all on function public.report_housing_listing(uuid, text) from public, anon;
grant execute on function public.report_housing_listing(uuid, text) to authenticated;

commit;

-- ============================================================================
-- UTH Connect — Ghép xe (Ride-Sharing): báo cáo, chặn hai chiều, admin & cron
-- Migration: 20261231100200_ride_share_safety_cron.sql
-- ----------------------------------------------------------------------------
-- Bổ sung RPC an toàn người dùng, xử lý khiếu nại & thống kê cho Web Admin,
-- hàm dọn bài hết hạn private.expire_ride_posts() và lịch pg_cron 5 phút/lần.
-- Idempotent: chạy lại an toàn.
-- ============================================================================

begin;

-- 1. Báo cáo & chặn người dùng -----------------------------------------------
create or replace function public.report_ride_user(
    p_reported_user_id uuid,
    p_post_id uuid default null,
    p_match_id uuid default null,
    p_reason text default 'OTHER',
    p_details text default ''
)
returns uuid
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid;
    v_reason text := upper(btrim(coalesce(p_reason, '')));
    v_details text := btrim(coalesce(p_details, ''));
    v_today_vn date := (now() at time zone 'Asia/Ho_Chi_Minh')::date;
    v_count integer;
    v_id uuid;
begin
    v_uid := private.require_verified_student();

    if p_reported_user_id is null or p_reported_user_id = v_uid then
        raise exception 'RIDE_SELF_REPORT' using errcode = 'P0001';
    end if;
    if v_reason not in ('HARASSMENT', 'NO_SHOW', 'UNSAFE_DRIVING', 'FAKE_INFO', 'COMMERCIAL', 'OTHER') then
        raise exception 'RIDE_INVALID_INPUT' using errcode = 'P0001';
    end if;
    if length(v_details) > 1000 then
        raise exception 'RIDE_INVALID_INPUT' using errcode = 'P0001';
    end if;

    perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtext('ride_report:' || v_uid::text));

    select count(*) into v_count
    from public.ride_reports r
    where r.reporter_id = v_uid
      and (r.created_at at time zone 'Asia/Ho_Chi_Minh')::date = v_today_vn;

    if v_count >= 5 then
        raise exception 'RIDE_REPORT_LIMIT' using errcode = 'P0001';
    end if;

    insert into public.ride_reports (
        reporter_id, reported_user_id, post_id, match_id, reason, details
    ) values (
        v_uid, p_reported_user_id, p_post_id, p_match_id, v_reason, v_details
    ) returning id into v_id;

    return v_id;
end;
$$;

create or replace function public.block_ride_user(p_blocked_id uuid)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_now timestamptz := now();
begin
    if v_uid is null then
        raise exception 'AUTH_REQUIRED' using errcode = '42501';
    end if;
    if p_blocked_id is null or p_blocked_id = v_uid then
        raise exception 'RIDE_INVALID_INPUT' using errcode = 'P0001';
    end if;

    insert into public.ride_user_blocks (blocker_id, blocked_id)
    values (v_uid, p_blocked_id)
    on conflict do nothing;

    -- Hủy mọi lời mời PENDING giữa hai người theo cả hai chiều.
    update public.ride_matches m
    set status = 'CANCELLED',
        cancelled_by = v_uid,
        cancel_reason = 'BLOCKED',
        chat_closes_at = v_now + interval '24 hours',
        updated_at = v_now
    from public.ride_posts tp
    where tp.id = m.target_post_id
      and m.status = 'PENDING'
      and (
          (m.requester_id = v_uid and tp.author_id = p_blocked_id)
          or (m.requester_id = p_blocked_id and tp.author_id = v_uid)
      );
end;
$$;

create or replace function public.unblock_ride_user(p_blocked_id uuid)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
begin
    if v_uid is null then
        raise exception 'AUTH_REQUIRED' using errcode = '42501';
    end if;

    delete from public.ride_user_blocks
    where blocker_id = v_uid
      and blocked_id = p_blocked_id;
end;
$$;

-- 2. RPC quản trị viên (Web Admin) -------------------------------------------
create or replace function public.admin_ride_report_context(p_report_id uuid)
returns jsonb
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
    v_report jsonb;
    v_post_id uuid;
    v_match_id uuid;
    v_post jsonb;
    v_messages jsonb := '[]'::jsonb;
begin
    if not coalesce((select public.is_admin()), false) then
        raise exception 'ADMIN_REQUIRED' using errcode = '42501';
    end if;

    select
        jsonb_build_object(
            'id', r.id,
            'reporter_id', r.reporter_id,
            'reporter_name', rep.display_name,
            'reported_user_id', r.reported_user_id,
            'reported_user_name', tgt.display_name,
            'post_id', r.post_id,
            'match_id', r.match_id,
            'reason', r.reason,
            'details', r.details,
            'status', r.status,
            'admin_note', r.admin_note,
            'resolved_by', r.resolved_by,
            'resolved_at', r.resolved_at,
            'created_at', r.created_at
        ),
        r.post_id,
        r.match_id
    into v_report, v_post_id, v_match_id
    from public.ride_reports r
    left join public.profiles rep on rep.id = r.reporter_id
    left join public.profiles tgt on tgt.id = r.reported_user_id
    where r.id = p_report_id;

    if v_report is null then
        raise exception 'RIDE_REPORT_NOT_FOUND' using errcode = 'P0001';
    end if;

    if v_post_id is not null then
        select jsonb_build_object(
            'id', p.id,
            'author_id', p.author_id,
            'author_name', ap.display_name,
            'role', p.role,
            'direction', p.direction,
            'origin_campus', p.origin_campus,
            'destination_campus', p.destination_campus,
            'area_label', p.area_label,
            'departure_at', p.departure_at,
            'seats_total', p.seats_total,
            'seats_filled', p.seats_filled,
            'status', p.status
        ) into v_post
        from public.ride_posts p
        left join public.profiles ap on ap.id = p.author_id
        where p.id = v_post_id;
    end if;

    if v_match_id is not null then
        select coalesce(jsonb_agg(msg_row order by msg_row.created_at asc), '[]'::jsonb)
        into v_messages
        from (
            select
                m.id,
                m.match_id,
                m.sender_id,
                sp.display_name as sender_name,
                m.content,
                m.quick_reply_code,
                m.created_at
            from public.ride_messages m
            left join public.profiles sp on sp.id = m.sender_id
            where m.match_id = v_match_id
            order by m.created_at desc, m.id desc
            limit 20
        ) msg_row;
    end if;

    return jsonb_build_object(
        'report', v_report,
        'post', v_post,
        'messages', v_messages
    );
end;
$$;

create or replace function public.admin_resolve_ride_report(
    p_report_id uuid,
    p_status text,
    p_note text default '',
    p_close_post boolean default false
)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_status text := upper(btrim(coalesce(p_status, '')));
    v_note text := btrim(coalesce(p_note, ''));
    v_post_id uuid;
begin
    if not coalesce((select public.is_admin()), false) then
        raise exception 'ADMIN_REQUIRED' using errcode = '42501';
    end if;
    if v_status not in ('REVIEWED', 'DISMISSED') then
        raise exception 'RIDE_INVALID_INPUT' using errcode = 'P0001';
    end if;
    if length(v_note) > 1000 then
        raise exception 'RIDE_INVALID_INPUT' using errcode = 'P0001';
    end if;

    update public.ride_reports
    set status = v_status,
        admin_note = v_note,
        resolved_by = v_uid,
        resolved_at = now()
    where id = p_report_id
    returning post_id into v_post_id;

    if not found then
        raise exception 'RIDE_REPORT_NOT_FOUND' using errcode = 'P0001';
    end if;

    if coalesce(p_close_post, false) and v_post_id is not null then
        perform private.close_ride_post(v_post_id, v_uid, 'ADMIN_CLOSED');
    end if;
end;
$$;

create or replace function public.admin_ride_share_stats()
returns jsonb
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
    v_now timestamptz := now();
    v_cs1 integer;
    v_cs2 integer;
    v_cs3 integer;
    v_matches_total integer;
    v_matches_confirmed integer;
    v_open_reports integer;
begin
    if not coalesce((select public.is_admin()), false) then
        raise exception 'ADMIN_REQUIRED' using errcode = '42501';
    end if;

    select
        count(*) filter (where origin_campus = 'CS1_QUANG_TRUNG' or destination_campus = 'CS1_QUANG_TRUNG'),
        count(*) filter (where origin_campus = 'CS2_THU_DUC' or destination_campus = 'CS2_THU_DUC'),
        count(*) filter (where origin_campus = 'CS3_TO_KY' or destination_campus = 'CS3_TO_KY')
    into v_cs1, v_cs2, v_cs3
    from public.ride_posts
    where status = 'OPEN'
      and expires_at > v_now;

    select
        count(*),
        count(*) filter (where status in ('CONFIRMED', 'COMPLETED'))
    into v_matches_total, v_matches_confirmed
    from public.ride_matches
    where created_at >= v_now - interval '7 days';

    select count(*) into v_open_reports
    from public.ride_reports
    where status = 'OPEN';

    return jsonb_build_object(
        'open_by_campus', jsonb_build_object(
            'CS1_QUANG_TRUNG', v_cs1,
            'CS2_THU_DUC', v_cs2,
            'CS3_TO_KY', v_cs3
        ),
        'matches_7d_total', v_matches_total,
        'matches_7d_confirmed', v_matches_confirmed,
        'open_reports', v_open_reports
    );
end;
$$;

-- 3. Dọn bài hết hạn & pg_cron -----------------------------------------------
create or replace function private.expire_ride_posts()
returns integer
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_now timestamptz := now();
    v_expired_ids uuid[];
    v_count integer;
begin
    with expired as (
        update public.ride_posts
        set status = 'EXPIRED',
            updated_at = v_now
        where status = 'OPEN'
          and expires_at <= v_now
        returning id
    )
    select coalesce(array_agg(id), '{}'::uuid[]), count(*)
    into v_expired_ids, v_count
    from expired;

    if v_count > 0 then
        update public.ride_matches
        set status = 'CANCELLED',
            cancel_reason = 'EXPIRED',
            chat_closes_at = v_now + interval '24 hours',
            updated_at = v_now
        where status = 'PENDING'
          and (target_post_id = any(v_expired_ids) or requester_post_id = any(v_expired_ids));
    end if;

    return v_count;
end;
$$;

revoke all on function private.expire_ride_posts() from public, anon, authenticated;

do $$
begin
    if exists (select 1 from pg_extension where extname = 'pg_cron') then
        if exists (select 1 from cron.job where jobname = 'ride-share-expire') then
            perform cron.unschedule('ride-share-expire');
        end if;
        perform cron.schedule('ride-share-expire', '*/5 * * * *', 'select private.expire_ride_posts()');
    end if;
end $$;

-- 4. Phân quyền RPC ----------------------------------------------------------
revoke all on function public.report_ride_user(uuid, uuid, uuid, text, text) from public, anon;
revoke all on function public.block_ride_user(uuid) from public, anon;
revoke all on function public.unblock_ride_user(uuid) from public, anon;
revoke all on function public.admin_ride_report_context(uuid) from public, anon;
revoke all on function public.admin_resolve_ride_report(uuid, text, text, boolean) from public, anon;
revoke all on function public.admin_ride_share_stats() from public, anon;

grant execute on function public.report_ride_user(uuid, uuid, uuid, text, text) to authenticated;
grant execute on function public.block_ride_user(uuid) to authenticated;
grant execute on function public.unblock_ride_user(uuid) to authenticated;
grant execute on function public.admin_ride_report_context(uuid) to authenticated;
grant execute on function public.admin_resolve_ride_report(uuid, text, text, boolean) to authenticated;
grant execute on function public.admin_ride_share_stats() to authenticated;

commit;

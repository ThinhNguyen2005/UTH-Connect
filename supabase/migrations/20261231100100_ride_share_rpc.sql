-- ============================================================================
-- UTH Connect — Ghép xe (Ride-Sharing): helper nội bộ và các RPC nghiệp vụ
-- Migration: 20261231100100_ride_share_rpc.sql
-- ----------------------------------------------------------------------------
-- Mọi thao tác ghi đều đi qua RPC security definer với search_path = ''.
-- Khóa dòng theo ORDER BY id FOR UPDATE khi xác nhận/hủy ghép nhằm chặn
-- overbooking và deadlock khi hai phía thao tác đồng thời.
-- Idempotent: chạy lại an toàn.
-- ============================================================================

begin;

create schema if not exists private;
revoke all on schema private from public, anon, authenticated;

-- 1. Helper nội bộ (không mở EXECUTE cho client) -----------------------------
create or replace function private.require_verified_student()
returns uuid
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
begin
    if v_uid is null or not exists (
        select 1
        from public.profiles p
        where p.id = v_uid
          and p.student_id_verified = true
    ) then
        raise exception 'STUDENT_NOT_VERIFIED' using errcode = '42501';
    end if;
    return v_uid;
end;
$$;

create or replace function private.ride_campus_coords(p_campus text)
returns table(lat double precision, lng double precision)
language plpgsql
immutable
set search_path = ''
as $$
begin
    case p_campus
        when 'CS1_QUANG_TRUNG' then
            return query select 10.8049::double precision, 106.7168::double precision;
        when 'CS2_THU_DUC' then
            return query select 10.7921::double precision, 106.7317::double precision;
        when 'CS3_TO_KY' then
            return query select 10.8657::double precision, 106.6187::double precision;
        else
            raise exception 'RIDE_INVALID_CAMPUS' using errcode = 'P0001';
    end case;
end;
$$;

create or replace function private.is_ride_blocked(p_a uuid, p_b uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
    select exists (
        select 1
        from public.ride_user_blocks b
        where (b.blocker_id = p_a and b.blocked_id = p_b)
           or (b.blocker_id = p_b and b.blocked_id = p_a)
    );
$$;

create or replace function private.ride_cross_track(
    o_lat double precision,
    o_lng double precision,
    d_lat double precision,
    d_lng double precision,
    p_lat double precision,
    p_lng double precision
)
returns table(cross_m double precision, t double precision)
language plpgsql
immutable
set search_path = ''
as $$
declare
    v_kx double precision;
    v_ky double precision := 110574.0;
    v_dx double precision;
    v_dy double precision;
    v_px double precision;
    v_py double precision;
    v_len2 double precision;
    v_t double precision;
    v_tc double precision;
begin
    v_kx := 111320.0 * cos(radians(o_lat));
    v_dx := (d_lng - o_lng) * v_kx;
    v_dy := (d_lat - o_lat) * v_ky;
    v_px := (p_lng - o_lng) * v_kx;
    v_py := (p_lat - o_lat) * v_ky;
    v_len2 := greatest(v_dx * v_dx + v_dy * v_dy, 1.0);
    v_t := (v_px * v_dx + v_py * v_dy) / v_len2;
    v_tc := least(greatest(v_t, 0.0), 1.0);
    return query select
        sqrt((v_px - v_tc * v_dx) * (v_px - v_tc * v_dx) + (v_py - v_tc * v_dy) * (v_py - v_tc * v_dy)),
        v_t;
end;
$$;

create or replace function private.gender_compatible(
    p_g1 text,
    p_pref1 text,
    p_g2 text,
    p_pref2 text
)
returns boolean
language sql
immutable
set search_path = ''
as $$
    select (p_pref1 = 'ANY' or p_pref1 = p_g2)
       and (p_pref2 = 'ANY' or p_pref2 = p_g1);
$$;

-- Helper đóng một chuyến và hoàn ghế cho phía đối tác còn hạn.
create or replace function private.close_ride_post(
    p_post_id uuid,
    p_actor_id uuid,
    p_reason text
)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_post public.ride_posts%rowtype;
    v_match record;
    v_other_id uuid;
    v_other_post public.ride_posts%rowtype;
    v_dec smallint;
    v_now timestamptz := now();
begin
    -- Khóa tất cả ride_posts liên quan theo thứ tự id để tránh deadlock.
    perform 1
    from public.ride_posts rp
    where rp.id = p_post_id
       or rp.id in (
           select m.target_post_id
           from public.ride_matches m
           where m.requester_post_id = p_post_id and m.status = 'CONFIRMED'
           union
           select m.requester_post_id
           from public.ride_matches m
           where m.target_post_id = p_post_id
             and m.requester_post_id is not null
             and m.status = 'CONFIRMED'
       )
    order by rp.id
    for update;

    select * into v_post
    from public.ride_posts
    where id = p_post_id;

    if not found then
        raise exception 'RIDE_POST_NOT_OPEN' using errcode = 'P0001';
    end if;

    update public.ride_posts
    set status = 'CANCELLED', updated_at = v_now
    where id = p_post_id
      and status in ('OPEN', 'MATCHED');

    update public.ride_matches
    set status = 'CANCELLED',
        cancelled_by = p_actor_id,
        cancel_reason = nullif(btrim(coalesce(p_reason, '')), ''),
        chat_closes_at = v_now + interval '24 hours',
        updated_at = v_now
    where status = 'PENDING'
      and (target_post_id = p_post_id or requester_post_id = p_post_id);

    for v_match in
        select *
        from public.ride_matches
        where status = 'CONFIRMED'
          and (target_post_id = p_post_id or requester_post_id = p_post_id)
        for update
    loop
        v_other_id := case
            when v_match.target_post_id = p_post_id then v_match.requester_post_id
            else v_match.target_post_id
        end;

        if v_other_id is not null then
            select * into v_other_post
            from public.ride_posts
            where id = v_other_id;

            if found and v_other_post.status in ('OPEN', 'MATCHED') then
                v_dec := case
                    when v_match.target_post_id = v_other_id then v_match.seats_requested
                    when v_other_post.role = 'DRIVER' then v_match.seats_requested
                    else 1::smallint
                end;

                update public.ride_posts
                set seats_filled = greatest(0, seats_filled - v_dec)::smallint,
                    status = case
                        when status = 'MATCHED' and v_now < expires_at then 'OPEN'::public.ride_post_status
                        else status
                    end,
                    updated_at = v_now
                where id = v_other_id;
            end if;
        end if;

        update public.ride_matches
        set status = 'CANCELLED',
            cancelled_by = p_actor_id,
            cancel_reason = nullif(btrim(coalesce(p_reason, '')), ''),
            chat_closes_at = v_now + interval '24 hours',
            updated_at = v_now
        where id = v_match.id;
    end loop;
end;
$$;

revoke all on function private.require_verified_student() from public, anon, authenticated;
revoke all on function private.ride_campus_coords(text) from public, anon, authenticated;
revoke all on function private.is_ride_blocked(uuid, uuid) from public, anon, authenticated;
revoke all on function private.ride_cross_track(double precision, double precision, double precision, double precision, double precision, double precision) from public, anon, authenticated;
revoke all on function private.gender_compatible(text, text, text, text) from public, anon, authenticated;
revoke all on function private.close_ride_post(uuid, uuid, text) from public, anon, authenticated;

-- 2. Tạo và hủy bài đăng -----------------------------------------------------
create or replace function public.create_ride_post(p_payload jsonb)
returns uuid
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid;
    v_role public.ride_role;
    v_direction public.ride_direction;
    v_timing public.ride_timing;
    v_cost public.ride_cost;
    v_vehicle public.ride_vehicle;
    v_origin text;
    v_dest text;
    v_exact_lat double precision;
    v_exact_lng double precision;
    v_pub_lat double precision;
    v_pub_lng double precision;
    v_r double precision;
    v_theta double precision;
    v_area_label text;
    v_exact_address text;
    v_contact_phone text;
    v_contact_zalo_enabled boolean;
    v_vehicle_plate text;
    v_seats_total smallint;
    v_author_gender text;
    v_gender_pref text;
    v_has_spare_helmet boolean;
    v_note text;
    v_now timestamptz := now();
    v_departure timestamptz;
    v_expires timestamptz;
    v_today_vn date;
    v_dep_date_vn date;
    v_open_count integer;
    v_post_id uuid;
begin
    v_uid := private.require_verified_student();

    if p_payload is null or jsonb_typeof(p_payload) <> 'object' then
        raise exception 'RIDE_INVALID_INPUT' using errcode = 'P0001';
    end if;

    begin
        v_role := (p_payload ->> 'role')::public.ride_role;
        v_direction := (p_payload ->> 'direction')::public.ride_direction;
        v_timing := (p_payload ->> 'timing')::public.ride_timing;
        v_cost := coalesce((p_payload ->> 'cost')::public.ride_cost, 'FREE'::public.ride_cost);
        v_vehicle := case
            when nullif(btrim(p_payload ->> 'vehicle'), '') is null then null
            else (p_payload ->> 'vehicle')::public.ride_vehicle
        end;
        v_seats_total := coalesce((p_payload ->> 'seats_total')::smallint, 1::smallint);
    exception when invalid_text_representation or numeric_value_out_of_range then
        raise exception 'RIDE_INVALID_INPUT' using errcode = 'P0001';
    end;

    if v_role is null or v_direction is null or v_timing is null then
        raise exception 'RIDE_INVALID_INPUT' using errcode = 'P0001';
    end if;
    if v_seats_total < 1 or v_seats_total > 4 then
        raise exception 'RIDE_INVALID_INPUT' using errcode = 'P0001';
    end if;
    if v_role = 'DRIVER' and v_vehicle is null then
        raise exception 'RIDE_INVALID_INPUT' using errcode = 'P0001';
    end if;
    if v_role = 'PASSENGER' then
        v_vehicle := null;
    end if;

    v_origin := nullif(btrim(p_payload ->> 'origin_campus'), '');
    v_dest := nullif(btrim(p_payload ->> 'destination_campus'), '');
    if v_direction = 'TO_CAMPUS' then
        v_origin := null;
        if v_dest not in ('CS1_QUANG_TRUNG', 'CS2_THU_DUC', 'CS3_TO_KY') or v_dest is null then
            raise exception 'RIDE_INVALID_INPUT' using errcode = 'P0001';
        end if;
    elsif v_direction = 'FROM_CAMPUS' then
        v_dest := null;
        if v_origin not in ('CS1_QUANG_TRUNG', 'CS2_THU_DUC', 'CS3_TO_KY') or v_origin is null then
            raise exception 'RIDE_INVALID_INPUT' using errcode = 'P0001';
        end if;
    else
        if v_origin not in ('CS1_QUANG_TRUNG', 'CS2_THU_DUC', 'CS3_TO_KY')
           or v_dest not in ('CS1_QUANG_TRUNG', 'CS2_THU_DUC', 'CS3_TO_KY')
           or v_origin is null
           or v_dest is null
           or v_origin = v_dest then
            raise exception 'RIDE_INVALID_INPUT' using errcode = 'P0001';
        end if;
    end if;

    v_author_gender := upper(btrim(coalesce(p_payload ->> 'author_gender', '')));
    v_gender_pref := upper(btrim(coalesce(nullif(p_payload ->> 'gender_preference', ''), 'ANY')));
    if v_author_gender not in ('MALE', 'FEMALE') or v_gender_pref not in ('ANY', 'MALE', 'FEMALE') then
        raise exception 'RIDE_INVALID_INPUT' using errcode = 'P0001';
    end if;

    if v_timing = 'NOW' then
        v_departure := v_now;
        v_expires := v_now + interval '45 minutes';
    else
        begin
            v_departure := (p_payload ->> 'departure_at')::timestamptz;
        exception when invalid_datetime_format or datetime_field_overflow then
            raise exception 'RIDE_INVALID_DEPARTURE' using errcode = 'P0001';
        end;
        v_today_vn := (v_now at time zone 'Asia/Ho_Chi_Minh')::date;
        v_dep_date_vn := (v_departure at time zone 'Asia/Ho_Chi_Minh')::date;
        if v_departure is null
           or v_departure < v_now - interval '1 minute'
           or v_dep_date_vn not in (v_today_vn, v_today_vn + 1) then
            raise exception 'RIDE_INVALID_DEPARTURE' using errcode = 'P0001';
        end if;
        v_expires := v_departure + interval '15 minutes';
    end if;

    begin
        v_exact_lat := nullif(p_payload ->> 'exact_lat', '')::double precision;
        v_exact_lng := nullif(p_payload ->> 'exact_lng', '')::double precision;
    exception when invalid_text_representation then
        raise exception 'RIDE_INVALID_INPUT' using errcode = 'P0001';
    end;

    if v_direction = 'CAMPUS_TO_CAMPUS' and (v_exact_lat is null or v_exact_lng is null) then
        select c.lat, c.lng into v_exact_lat, v_exact_lng
        from private.ride_campus_coords(v_origin) c;
    end if;

    if v_exact_lat is null or v_exact_lng is null
       or v_exact_lat < -90 or v_exact_lat > 90
       or v_exact_lng < -180 or v_exact_lng > 180 then
        raise exception 'RIDE_INVALID_INPUT' using errcode = 'P0001';
    end if;

    v_area_label := left(btrim(coalesce(p_payload ->> 'area_label', '')), 120);
    v_exact_address := left(btrim(coalesce(p_payload ->> 'exact_address', '')), 300);
    v_contact_phone := left(btrim(coalesce(p_payload ->> 'contact_phone', '')), 30);
    v_contact_zalo_enabled := coalesce((p_payload ->> 'contact_zalo_enabled')::boolean, true);
    v_vehicle_plate := nullif(left(btrim(coalesce(p_payload ->> 'vehicle_plate', '')), 20), '');
    v_has_spare_helmet := coalesce((p_payload ->> 'has_spare_helmet')::boolean, false);
    v_note := left(btrim(coalesce(p_payload ->> 'note', '')), 300);

    -- Tuần tự hóa kiểm tra quota đăng bài theo từng sinh viên trong transaction.
    perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtext('ride_post:' || v_uid::text));

    v_dep_date_vn := (v_departure at time zone 'Asia/Ho_Chi_Minh')::date;
    select count(*) into v_open_count
    from public.ride_posts rp
    where rp.author_id = v_uid
      and rp.status = 'OPEN'
      and rp.expires_at > v_now
      and (rp.departure_at at time zone 'Asia/Ho_Chi_Minh')::date = v_dep_date_vn;

    if v_open_count >= 3 then
        raise exception 'RIDE_POST_LIMIT' using errcode = 'P0001';
    end if;

    if exists (
        select 1
        from public.ride_posts rp
        where rp.author_id = v_uid
          and rp.status = 'OPEN'
          and rp.expires_at > v_now
          and abs(extract(epoch from (rp.departure_at - v_departure))) < 45 * 60
    ) then
        raise exception 'RIDE_POST_TIME_CONFLICT' using errcode = 'P0001';
    end if;

    v_r := 200.0 + random() * 100.0;
    v_theta := random() * 2.0 * pi();
    v_pub_lat := v_exact_lat + (v_r * cos(v_theta)) / 111320.0;
    v_pub_lng := v_exact_lng + (v_r * sin(v_theta)) / (111320.0 * greatest(abs(cos(radians(v_exact_lat))), 0.01));

    insert into public.ride_posts (
        author_id, role, direction, origin_campus, destination_campus,
        public_lat, public_lng, area_label, timing, departure_at, expires_at,
        seats_total, seats_filled, cost, author_gender, gender_preference,
        vehicle, has_spare_helmet, note, status, created_at, updated_at
    ) values (
        v_uid, v_role, v_direction, v_origin, v_dest,
        v_pub_lat, v_pub_lng, v_area_label, v_timing, v_departure, v_expires,
        v_seats_total, 0, v_cost, v_author_gender, v_gender_pref,
        v_vehicle, v_has_spare_helmet, v_note, 'OPEN', v_now, v_now
    ) returning id into v_post_id;

    insert into public.ride_post_private_details (
        post_id, exact_lat, exact_lng, exact_address,
        contact_phone, contact_zalo_enabled, vehicle_plate
    ) values (
        v_post_id, v_exact_lat, v_exact_lng, v_exact_address,
        v_contact_phone, v_contact_zalo_enabled, v_vehicle_plate
    );

    return v_post_id;
end;
$$;

create or replace function public.cancel_ride_post(p_post_id uuid)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid;
    v_author uuid;
begin
    v_uid := private.require_verified_student();

    select author_id into v_author
    from public.ride_posts
    where id = p_post_id;

    if not found then
        raise exception 'RIDE_POST_NOT_OPEN' using errcode = 'P0001';
    end if;
    if v_author <> v_uid then
        raise exception 'RIDE_MATCH_FORBIDDEN' using errcode = 'P0001';
    end if;

    perform private.close_ride_post(p_post_id, v_uid, 'POST_CANCELLED');
end;
$$;

-- 3. Khớp chuyến & vòng đời match --------------------------------------------
create or replace function public.request_ride_match(
    p_target_post_id uuid,
    p_seats smallint default 1,
    p_message text default ''
)
returns uuid
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid;
    v_target public.ride_posts%rowtype;
    v_requester_post_id uuid;
    v_pending_count integer;
    v_match_id uuid;
    v_msg text := btrim(coalesce(p_message, ''));
    v_now timestamptz := now();
begin
    v_uid := private.require_verified_student();

    if p_seats is null or p_seats < 1 or p_seats > 4 then
        raise exception 'RIDE_INVALID_INPUT' using errcode = 'P0001';
    end if;

    select * into v_target
    from public.ride_posts
    where id = p_target_post_id;

    if not found or v_target.status <> 'OPEN' or v_target.expires_at <= v_now then
        raise exception 'RIDE_POST_NOT_OPEN' using errcode = 'P0001';
    end if;
    if v_target.author_id = v_uid then
        raise exception 'RIDE_SELF_MATCH' using errcode = 'P0001';
    end if;
    if private.is_ride_blocked(v_uid, v_target.author_id) then
        raise exception 'RIDE_BLOCKED' using errcode = 'P0001';
    end if;
    if v_target.seats_filled + p_seats > v_target.seats_total then
        raise exception 'RIDE_POST_FULL' using errcode = 'P0001';
    end if;

    perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtext('ride_req:' || v_uid::text));

    select count(*) into v_pending_count
    from public.ride_matches m
    where m.requester_id = v_uid
      and m.status = 'PENDING';

    if v_pending_count >= 3 then
        raise exception 'RIDE_PENDING_LIMIT' using errcode = 'P0001';
    end if;

    -- Tự động liên kết bài OPEN cùng tuyến, khung giờ ±45 phút của người gửi nếu hợp lệ.
    select rp.id into v_requester_post_id
    from public.ride_posts rp
    where rp.author_id = v_uid
      and rp.status = 'OPEN'
      and rp.expires_at > v_now
      and rp.role <> v_target.role
      and rp.direction = v_target.direction
      and rp.origin_campus is not distinct from v_target.origin_campus
      and rp.destination_campus is not distinct from v_target.destination_campus
      and rp.seats_filled < rp.seats_total
      and abs(extract(epoch from (rp.departure_at - v_target.departure_at))) <= 45 * 60
      and private.gender_compatible(rp.author_gender, rp.gender_preference, v_target.author_gender, v_target.gender_preference)
    order by abs(extract(epoch from (rp.departure_at - v_target.departure_at))) asc, rp.created_at desc
    limit 1;

    if v_requester_post_id is null then
        if exists (
            select 1
            from public.ride_posts rp
            where rp.author_id = v_uid
              and rp.status = 'OPEN'
              and rp.expires_at > v_now
              and rp.role <> v_target.role
              and rp.direction = v_target.direction
              and rp.origin_campus is not distinct from v_target.origin_campus
              and rp.destination_campus is not distinct from v_target.destination_campus
              and rp.seats_filled < rp.seats_total
              and abs(extract(epoch from (rp.departure_at - v_target.departure_at))) <= 45 * 60
              and not private.gender_compatible(rp.author_gender, rp.gender_preference, v_target.author_gender, v_target.gender_preference)
        ) then
            raise exception 'RIDE_GENDER_MISMATCH' using errcode = 'P0001';
        end if;

        if exists (
            select 1
            from public.ride_posts rp
            where rp.author_id = v_uid
              and rp.status = 'OPEN'
              and rp.expires_at > v_now
              and rp.role = v_target.role
              and rp.direction = v_target.direction
              and rp.origin_campus is not distinct from v_target.origin_campus
              and rp.destination_campus is not distinct from v_target.destination_campus
              and abs(extract(epoch from (rp.departure_at - v_target.departure_at))) <= 45 * 60
        ) then
            raise exception 'RIDE_ROLE_MISMATCH' using errcode = 'P0001';
        end if;
    end if;

    insert into public.ride_matches (
        target_post_id, requester_id, requester_post_id,
        seats_requested, status, created_at, updated_at
    ) values (
        p_target_post_id, v_uid, v_requester_post_id,
        p_seats, 'PENDING', v_now, v_now
    ) returning id into v_match_id;

    if v_msg <> '' then
        -- Lời mời đã phát thông báo qua trigger ride_matches, nên tránh push lặp ở tin nhắn mở đầu.
        perform pg_catalog.set_config('ride_share.suppress_message_notif', 'on', true);
        insert into public.ride_messages (match_id, sender_id, content, created_at)
        values (v_match_id, v_uid, left(v_msg, 500), clock_timestamp());
        perform pg_catalog.set_config('ride_share.suppress_message_notif', 'off', true);
    end if;

    return v_match_id;
end;
$$;

create or replace function public.respond_ride_match(
    p_match_id uuid,
    p_accept boolean
)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid;
    v_match public.ride_matches%rowtype;
    v_target public.ride_posts%rowtype;
    v_req_post public.ride_posts%rowtype;
    v_req_inc smallint;
    v_target_matched boolean := false;
    v_req_matched boolean := false;
    v_now timestamptz := now();
begin
    v_uid := private.require_verified_student();

    select * into v_match
    from public.ride_matches
    where id = p_match_id;

    if not found then
        raise exception 'RIDE_MATCH_NOT_FOUND' using errcode = 'P0001';
    end if;

    select * into v_target
    from public.ride_posts
    where id = v_match.target_post_id;

    if v_target.author_id is distinct from v_uid then
        raise exception 'RIDE_MATCH_FORBIDDEN' using errcode = 'P0001';
    end if;

    if not coalesce(p_accept, false) then
        select * into v_match
        from public.ride_matches
        where id = p_match_id
        for update;

        if v_match.status <> 'PENDING' then
            raise exception 'RIDE_MATCH_NOT_PENDING' using errcode = 'P0001';
        end if;

        update public.ride_matches
        set status = 'REJECTED', updated_at = v_now
        where id = p_match_id;
        return;
    end if;

    -- Khóa tất cả bài đăng liên quan theo ORDER BY id FOR UPDATE để tránh overbooking/deadlock.
    perform 1
    from public.ride_posts
    where id = v_match.target_post_id
       or (v_match.requester_post_id is not null and id = v_match.requester_post_id)
    order by id
    for update;

    select * into v_match
    from public.ride_matches
    where id = p_match_id
    for update;

    if v_match.status <> 'PENDING' then
        raise exception 'RIDE_MATCH_NOT_PENDING' using errcode = 'P0001';
    end if;

    select * into v_target
    from public.ride_posts
    where id = v_match.target_post_id;

    if v_target.status <> 'OPEN' or v_target.expires_at <= v_now then
        raise exception 'RIDE_POST_NOT_OPEN' using errcode = 'P0001';
    end if;
    if private.is_ride_blocked(v_uid, v_match.requester_id) then
        raise exception 'RIDE_BLOCKED' using errcode = 'P0001';
    end if;
    if v_target.seats_filled + v_match.seats_requested > v_target.seats_total then
        raise exception 'RIDE_POST_FULL' using errcode = 'P0001';
    end if;

    v_target_matched := (v_target.seats_filled + v_match.seats_requested) >= v_target.seats_total;

    update public.ride_posts
    set seats_filled = (seats_filled + v_match.seats_requested)::smallint,
        status = case
            when v_target_matched then 'MATCHED'::public.ride_post_status
            else status
        end,
        updated_at = v_now
    where id = v_target.id;

    if v_match.requester_post_id is not null then
        select * into v_req_post
        from public.ride_posts
        where id = v_match.requester_post_id;

        if found and v_req_post.status = 'OPEN' then
            v_req_inc := least(
                v_req_post.seats_total - v_req_post.seats_filled,
                case when v_req_post.role = 'DRIVER' then v_match.seats_requested else 1::smallint end
            )::smallint;
            v_req_matched := (v_req_post.seats_filled + v_req_inc) >= v_req_post.seats_total;

            update public.ride_posts
            set seats_filled = (seats_filled + v_req_inc)::smallint,
                status = case
                    when v_req_matched then 'MATCHED'::public.ride_post_status
                    else status
                end,
                updated_at = v_now
            where id = v_req_post.id;
        end if;
    end if;

    update public.ride_matches
    set status = 'CONFIRMED',
        confirmed_at = v_now,
        updated_at = v_now
    where id = p_match_id;

    if v_target_matched then
        update public.ride_matches
        set status = 'REJECTED', updated_at = v_now
        where status = 'PENDING'
          and id <> p_match_id
          and (target_post_id = v_target.id or requester_post_id = v_target.id);
    end if;

    if v_req_matched then
        update public.ride_matches
        set status = 'REJECTED', updated_at = v_now
        where status = 'PENDING'
          and id <> p_match_id
          and (target_post_id = v_req_post.id or requester_post_id = v_req_post.id);
    end if;
end;
$$;

create or replace function public.cancel_ride_match(
    p_match_id uuid,
    p_reason text default ''
)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid;
    v_match public.ride_matches%rowtype;
    v_target public.ride_posts%rowtype;
    v_req_post public.ride_posts%rowtype;
    v_req_dec smallint;
    v_reason text := nullif(btrim(coalesce(p_reason, '')), '');
    v_now timestamptz := now();
begin
    v_uid := private.require_verified_student();

    if v_reason is not null and length(v_reason) > 300 then
        raise exception 'RIDE_INVALID_INPUT' using errcode = 'P0001';
    end if;

    select * into v_match
    from public.ride_matches
    where id = p_match_id;

    if not found then
        raise exception 'RIDE_MATCH_NOT_FOUND' using errcode = 'P0001';
    end if;

    select * into v_target
    from public.ride_posts
    where id = v_match.target_post_id;

    if v_match.requester_id <> v_uid and v_target.author_id <> v_uid then
        raise exception 'RIDE_MATCH_FORBIDDEN' using errcode = 'P0001';
    end if;

    if v_match.status = 'PENDING' then
        update public.ride_matches
        set status = 'CANCELLED',
            cancelled_by = v_uid,
            cancel_reason = v_reason,
            chat_closes_at = v_now + interval '24 hours',
            updated_at = v_now
        where id = p_match_id and status = 'PENDING';
        return;
    end if;

    if v_match.status <> 'CONFIRMED' then
        raise exception 'RIDE_MATCH_NOT_CONFIRMED' using errcode = 'P0001';
    end if;

    perform 1
    from public.ride_posts
    where id = v_match.target_post_id
       or (v_match.requester_post_id is not null and id = v_match.requester_post_id)
    order by id
    for update;

    select * into v_match
    from public.ride_matches
    where id = p_match_id
    for update;

    if v_match.status <> 'CONFIRMED' then
        raise exception 'RIDE_MATCH_NOT_CONFIRMED' using errcode = 'P0001';
    end if;

    -- Chỉ mở lại chuyến MATCHED khi chưa quá hạn expires_at; bài hết hạn giữ đóng.
    update public.ride_posts
    set seats_filled = greatest(0, seats_filled - v_match.seats_requested)::smallint,
        status = case
            when status = 'MATCHED' and v_now < expires_at then 'OPEN'::public.ride_post_status
            else status
        end,
        updated_at = v_now
    where id = v_match.target_post_id
      and status in ('OPEN', 'MATCHED');

    if v_match.requester_post_id is not null then
        select * into v_req_post
        from public.ride_posts
        where id = v_match.requester_post_id;

        if found and v_req_post.status in ('OPEN', 'MATCHED') then
            v_req_dec := case
                when v_req_post.role = 'DRIVER' then v_match.seats_requested
                else 1::smallint
            end;

            update public.ride_posts
            set seats_filled = greatest(0, seats_filled - v_req_dec)::smallint,
                status = case
                    when status = 'MATCHED' and v_now < expires_at then 'OPEN'::public.ride_post_status
                    else status
                end,
                updated_at = v_now
            where id = v_req_post.id;
        end if;
    end if;

    update public.ride_matches
    set status = 'CANCELLED',
        cancelled_by = v_uid,
        cancel_reason = v_reason,
        chat_closes_at = v_now + interval '24 hours',
        updated_at = v_now
    where id = p_match_id;
end;
$$;

create or replace function public.complete_ride_match(p_match_id uuid)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid;
    v_match public.ride_matches%rowtype;
    v_target_author uuid;
    v_now timestamptz := now();
begin
    v_uid := private.require_verified_student();

    select * into v_match
    from public.ride_matches
    where id = p_match_id;

    if not found then
        raise exception 'RIDE_MATCH_NOT_FOUND' using errcode = 'P0001';
    end if;

    select author_id into v_target_author
    from public.ride_posts
    where id = v_match.target_post_id;

    if v_match.requester_id <> v_uid and v_target_author <> v_uid then
        raise exception 'RIDE_MATCH_FORBIDDEN' using errcode = 'P0001';
    end if;

    perform 1
    from public.ride_posts
    where id = v_match.target_post_id
       or (v_match.requester_post_id is not null and id = v_match.requester_post_id)
    order by id
    for update;

    select * into v_match
    from public.ride_matches
    where id = p_match_id
    for update;

    if v_match.status <> 'CONFIRMED' then
        raise exception 'RIDE_MATCH_NOT_CONFIRMED' using errcode = 'P0001';
    end if;

    update public.ride_matches
    set status = 'COMPLETED',
        completed_at = v_now,
        chat_closes_at = v_now + interval '24 hours',
        updated_at = v_now
    where id = p_match_id;

    update public.ride_posts rp
    set status = 'COMPLETED', updated_at = v_now
    where rp.id = v_match.target_post_id
      and rp.status = 'MATCHED'
      and not exists (
          select 1
          from public.ride_matches m
          where m.status = 'CONFIRMED'
            and (m.target_post_id = rp.id or m.requester_post_id = rp.id)
      );

    if v_match.requester_post_id is not null then
        update public.ride_posts rp
        set status = 'COMPLETED', updated_at = v_now
        where rp.id = v_match.requester_post_id
          and rp.status = 'MATCHED'
          and not exists (
              select 1
              from public.ride_matches m
              where m.status = 'CONFIRMED'
                and (m.target_post_id = rp.id or m.requester_post_id = rp.id)
          );
    end if;
end;
$$;

-- 4. Mở khóa thông tin riêng tư sau Connect ---------------------------------
create or replace function public.reveal_ride_match_details(p_match_id uuid)
returns jsonb
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
    v_uid uuid;
    v_match public.ride_matches%rowtype;
    v_target_author uuid;
    v_details public.ride_post_private_details%rowtype;
    v_has_details boolean := false;
    v_profile_phone text;
    v_phone text;
    v_zalo_enabled boolean := true;
    v_digits text;
    v_zalo_url text;
begin
    v_uid := private.require_verified_student();

    select * into v_match
    from public.ride_matches
    where id = p_match_id;

    if not found then
        raise exception 'RIDE_MATCH_NOT_FOUND' using errcode = 'P0001';
    end if;

    select author_id into v_target_author
    from public.ride_posts
    where id = v_match.target_post_id;

    if v_match.requester_id <> v_uid and v_target_author <> v_uid then
        raise exception 'RIDE_MATCH_FORBIDDEN' using errcode = 'P0001';
    end if;
    if v_match.status not in ('CONFIRMED', 'COMPLETED') then
        raise exception 'RIDE_MATCH_NOT_CONFIRMED' using errcode = 'P0001';
    end if;

    if v_uid = v_match.requester_id then
        select * into v_details
        from public.ride_post_private_details
        where post_id = v_match.target_post_id;
        v_has_details := found;

        select p.phone_number into v_profile_phone
        from public.profiles p
        where p.id = v_target_author;
    else
        -- Chủ bài đích xem thông tin của requester: dùng private details của requester_post_id nếu có,
        -- ngược lại chỉ fallback về profiles.phone_number (tọa độ/địa chỉ/biển số trả null).
        if v_match.requester_post_id is not null then
            select * into v_details
            from public.ride_post_private_details
            where post_id = v_match.requester_post_id;
            v_has_details := found;
        end if;

        select p.phone_number into v_profile_phone
        from public.profiles p
        where p.id = v_match.requester_id;
    end if;

    if v_has_details then
        v_phone := coalesce(nullif(btrim(v_details.contact_phone), ''), btrim(coalesce(v_profile_phone, '')));
        v_zalo_enabled := v_details.contact_zalo_enabled;
    else
        v_phone := btrim(coalesce(v_profile_phone, ''));
        v_zalo_enabled := true;
    end if;

    if v_zalo_enabled then
        v_digits := regexp_replace(coalesce(v_phone, ''), '[^0-9]', '', 'g');
        if length(v_digits) between 8 and 15 then
            v_zalo_url := 'https://zalo.me/' || v_digits;
        end if;
    end if;

    return jsonb_build_object(
        'exact_lat', case when v_has_details then v_details.exact_lat else null end,
        'exact_lng', case when v_has_details then v_details.exact_lng else null end,
        'exact_address', case when v_has_details then v_details.exact_address else null end,
        'contact_phone', v_phone,
        'zalo_url', v_zalo_url,
        'vehicle_plate', case when v_has_details then v_details.vehicle_plate else null end
    );
end;
$$;

-- 5. Tìm ứng viên theo hành lang & duyệt bản đồ công khai --------------------
create or replace function public.find_ride_candidates(p_post_id uuid)
returns table(
    post_id uuid,
    author_id uuid,
    display_name text,
    avatar_url text,
    student_verified boolean,
    role public.ride_role,
    public_lat double precision,
    public_lng double precision,
    area_label text,
    departure_at timestamptz,
    seats_left smallint,
    cost public.ride_cost,
    vehicle public.ride_vehicle,
    has_spare_helmet boolean,
    gender_preference text,
    note text,
    cross_track_m integer,
    time_gap_min integer
)
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
    v_uid uuid;
    v_my public.ride_posts%rowtype;
    v_my_lat double precision;
    v_my_lng double precision;
    v_campus_lat double precision;
    v_campus_lng double precision;
    v_now timestamptz := now();
begin
    v_uid := private.require_verified_student();

    select * into v_my
    from public.ride_posts
    where id = p_post_id;

    if not found or v_my.author_id <> v_uid then
        raise exception 'RIDE_MATCH_FORBIDDEN' using errcode = 'P0001';
    end if;
    if v_my.status <> 'OPEN' or v_my.expires_at <= v_now then
        raise exception 'RIDE_POST_NOT_OPEN' using errcode = 'P0001';
    end if;

    select pd.exact_lat, pd.exact_lng
    into v_my_lat, v_my_lng
    from public.ride_post_private_details pd
    where pd.post_id = p_post_id;

    if v_my.direction = 'TO_CAMPUS' then
        select c.lat, c.lng into v_campus_lat, v_campus_lng
        from private.ride_campus_coords(v_my.destination_campus) c;
    elsif v_my.direction = 'FROM_CAMPUS' then
        select c.lat, c.lng into v_campus_lat, v_campus_lng
        from private.ride_campus_coords(v_my.origin_campus) c;
    end if;

    return query
    with scored as (
        select
            c.id as post_id,
            c.author_id,
            p.display_name,
            p.avatar_url,
            p.student_id_verified as student_verified,
            c.role,
            c.public_lat,
            c.public_lng,
            c.area_label,
            c.departure_at,
            (c.seats_total - c.seats_filled)::smallint as seats_left,
            c.cost,
            c.vehicle,
            c.has_spare_helmet,
            c.gender_preference,
            c.note,
            case
                when v_my.direction = 'CAMPUS_TO_CAMPUS' then 0.0::double precision
                else ct.cross_m
            end as cross_m,
            case
                when v_my.direction = 'CAMPUS_TO_CAMPUS' then 0.0::double precision
                else ct.t
            end as seg_t,
            abs(extract(epoch from (c.departure_at - v_my.departure_at))) / 60.0 as gap_min
        from public.ride_posts c
        join public.ride_post_private_details cpd on cpd.post_id = c.id
        join public.profiles p on p.id = c.author_id
        left join lateral (
            select r.cross_m, r.t
            from private.ride_cross_track(
                case
                    when v_my.direction = 'TO_CAMPUS' and v_my.role = 'DRIVER' then v_my_lat
                    when v_my.direction = 'TO_CAMPUS' then cpd.exact_lat
                    else v_campus_lat
                end,
                case
                    when v_my.direction = 'TO_CAMPUS' and v_my.role = 'DRIVER' then v_my_lng
                    when v_my.direction = 'TO_CAMPUS' then cpd.exact_lng
                    else v_campus_lng
                end,
                case
                    when v_my.direction = 'TO_CAMPUS' then v_campus_lat
                    when v_my.role = 'DRIVER' then v_my_lat
                    else cpd.exact_lat
                end,
                case
                    when v_my.direction = 'TO_CAMPUS' then v_campus_lng
                    when v_my.role = 'DRIVER' then v_my_lng
                    else cpd.exact_lng
                end,
                case when v_my.role = 'DRIVER' then cpd.exact_lat else v_my_lat end,
                case when v_my.role = 'DRIVER' then cpd.exact_lng else v_my_lng end
            ) r
            where v_my.direction <> 'CAMPUS_TO_CAMPUS'
        ) ct on true
        where c.status = 'OPEN'
          and c.expires_at > v_now
          and c.seats_filled < c.seats_total
          and c.author_id <> v_uid
          and c.role <> v_my.role
          and c.direction = v_my.direction
          and c.origin_campus is not distinct from v_my.origin_campus
          and c.destination_campus is not distinct from v_my.destination_campus
          and not private.is_ride_blocked(v_uid, c.author_id)
          and private.gender_compatible(v_my.author_gender, v_my.gender_preference, c.author_gender, c.gender_preference)
          and abs(extract(epoch from (c.departure_at - v_my.departure_at))) <= 45 * 60
          and (
              v_my.direction = 'CAMPUS_TO_CAMPUS'
              or (
                  v_my.role = 'DRIVER'
                  and cpd.exact_lat between least(v_my_lat, v_campus_lat) - 0.03 and greatest(v_my_lat, v_campus_lat) + 0.03
                  and cpd.exact_lng between least(v_my_lng, v_campus_lng) - 0.03 and greatest(v_my_lng, v_campus_lng) + 0.03
              )
              or (
                  v_my.role = 'PASSENGER'
                  and v_my_lat between least(cpd.exact_lat, v_campus_lat) - 0.03 and greatest(cpd.exact_lat, v_campus_lat) + 0.03
                  and v_my_lng between least(cpd.exact_lng, v_campus_lng) - 0.03 and greatest(cpd.exact_lng, v_campus_lng) + 0.03
              )
          )
    )
    select
        s.post_id,
        s.author_id,
        s.display_name,
        s.avatar_url,
        s.student_verified,
        s.role,
        s.public_lat,
        s.public_lng,
        s.area_label,
        s.departure_at,
        s.seats_left,
        s.cost,
        s.vehicle,
        s.has_spare_helmet,
        s.gender_preference,
        s.note,
        round(s.cross_m)::integer as cross_track_m,
        round(s.gap_min)::integer as time_gap_min
    from scored s
    where s.cross_m <= 1500
      and s.seg_t between -0.15 and 1.05
    order by (s.cross_m + 30.0 * s.gap_min) asc, s.departure_at asc, s.post_id asc
    limit 12;
end;
$$;

create or replace function public.browse_ride_posts(
    p_direction public.ride_direction,
    p_campus text,
    p_role public.ride_role default null
)
returns table(
    post_id uuid,
    author_id uuid,
    display_name text,
    avatar_url text,
    student_verified boolean,
    role public.ride_role,
    public_lat double precision,
    public_lng double precision,
    area_label text,
    departure_at timestamptz,
    seats_left smallint,
    cost public.ride_cost,
    vehicle public.ride_vehicle,
    has_spare_helmet boolean,
    gender_preference text,
    note text,
    cross_track_m integer,
    time_gap_min integer
)
language plpgsql
stable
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

    return query
    select
        rp.id as post_id,
        rp.author_id,
        p.display_name,
        p.avatar_url,
        p.student_id_verified as student_verified,
        rp.role,
        rp.public_lat,
        rp.public_lng,
        rp.area_label,
        rp.departure_at,
        (rp.seats_total - rp.seats_filled)::smallint as seats_left,
        rp.cost,
        rp.vehicle,
        rp.has_spare_helmet,
        rp.gender_preference,
        rp.note,
        null::integer as cross_track_m,
        null::integer as time_gap_min
    from public.ride_posts rp
    join public.profiles p on p.id = rp.author_id
    where rp.status = 'OPEN'
      and rp.expires_at > v_now
      and rp.seats_filled < rp.seats_total
      and rp.direction = p_direction
      and (rp.origin_campus = p_campus or rp.destination_campus = p_campus)
      and (p_role is null or rp.role = p_role)
      and not private.is_ride_blocked(v_uid, rp.author_id)
    order by rp.departure_at asc, rp.created_at desc
    limit 50;
end;
$$;

-- 6. Chat trong phiên ghép xe ------------------------------------------------
create or replace function public.send_ride_message(
    p_match_id uuid,
    p_content text,
    p_quick_reply_code text default null
)
returns uuid
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid;
    v_match public.ride_matches%rowtype;
    v_target_author uuid;
    v_other uuid;
    v_content text := btrim(coalesce(p_content, ''));
    v_quick text := nullif(btrim(coalesce(p_quick_reply_code, '')), '');
    v_consec integer;
    v_msg_id uuid;
    v_now timestamptz := now();
begin
    v_uid := private.require_verified_student();

    if v_content = '' or length(v_content) > 500 then
        raise exception 'RIDE_INVALID_INPUT' using errcode = 'P0001';
    end if;
    if v_quick is not null and length(v_quick) > 40 then
        raise exception 'RIDE_INVALID_INPUT' using errcode = 'P0001';
    end if;

    select * into v_match
    from public.ride_matches
    where id = p_match_id
    for update;

    if not found then
        raise exception 'RIDE_MATCH_NOT_FOUND' using errcode = 'P0001';
    end if;

    select author_id into v_target_author
    from public.ride_posts
    where id = v_match.target_post_id;

    if v_match.requester_id <> v_uid and v_target_author <> v_uid then
        raise exception 'RIDE_MATCH_FORBIDDEN' using errcode = 'P0001';
    end if;

    v_other := case when v_uid = v_match.requester_id then v_target_author else v_match.requester_id end;
    if private.is_ride_blocked(v_uid, v_other) then
        raise exception 'RIDE_BLOCKED' using errcode = 'P0001';
    end if;

    if v_match.status not in ('PENDING', 'CONFIRMED', 'COMPLETED')
       or (v_match.chat_closes_at is not null and v_now >= v_match.chat_closes_at) then
        raise exception 'RIDE_CHAT_CLOSED' using errcode = 'P0001';
    end if;

    if v_match.status = 'PENDING' then
        -- Đếm số tin liên tiếp mới nhất của caller kể từ tin gần nhất của phía đối tác.
        with last_other as (
            select m.created_at, m.id
            from public.ride_messages m
            where m.match_id = p_match_id
              and m.sender_id <> v_uid
            order by m.created_at desc, m.id desc
            limit 1
        )
        select count(*) into v_consec
        from public.ride_messages m
        where m.match_id = p_match_id
          and m.sender_id = v_uid
          and (
              not exists (select 1 from last_other)
              or (m.created_at, m.id) > (select lo.created_at, lo.id from last_other lo)
          );

        if v_consec >= 3 then
            raise exception 'RIDE_CHAT_RATE_LIMIT' using errcode = 'P0001';
        end if;
    end if;

    insert into public.ride_messages (match_id, sender_id, content, quick_reply_code, created_at)
    values (p_match_id, v_uid, v_content, v_quick, clock_timestamp())
    returning id into v_msg_id;

    return v_msg_id;
end;
$$;

-- 7. Danh sách match của người dùng hiện tại ---------------------------------
create or replace function public.list_my_ride_matches()
returns table(
    id uuid,
    target_post_id uuid,
    requester_id uuid,
    requester_post_id uuid,
    seats_requested smallint,
    status public.ride_match_status,
    cancelled_by uuid,
    cancel_reason text,
    confirmed_at timestamptz,
    completed_at timestamptz,
    chat_closes_at timestamptz,
    created_at timestamptz,
    updated_at timestamptz,
    target_author_id uuid,
    direction public.ride_direction,
    origin_campus text,
    destination_campus text,
    area_label text,
    departure_at timestamptz,
    target_role public.ride_role,
    counterpart_id uuid,
    counterpart_name text,
    counterpart_avatar_url text,
    counterpart_verified boolean,
    is_target_author boolean
)
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
begin
    if v_uid is null then
        raise exception 'AUTH_REQUIRED' using errcode = '42501';
    end if;

    return query
    select
        m.id,
        m.target_post_id,
        m.requester_id,
        m.requester_post_id,
        m.seats_requested,
        m.status,
        m.cancelled_by,
        m.cancel_reason,
        m.confirmed_at,
        m.completed_at,
        m.chat_closes_at,
        m.created_at,
        m.updated_at,
        tp.author_id as target_author_id,
        tp.direction,
        tp.origin_campus,
        tp.destination_campus,
        tp.area_label,
        tp.departure_at,
        tp.role as target_role,
        case when tp.author_id = v_uid then m.requester_id else tp.author_id end as counterpart_id,
        cp.display_name as counterpart_name,
        cp.avatar_url as counterpart_avatar_url,
        cp.student_id_verified as counterpart_verified,
        (tp.author_id = v_uid) as is_target_author
    from public.ride_matches m
    join public.ride_posts tp on tp.id = m.target_post_id
    join public.profiles cp
      on cp.id = case when tp.author_id = v_uid then m.requester_id else tp.author_id end
    where m.requester_id = v_uid
       or tp.author_id = v_uid
    order by m.updated_at desc, m.created_at desc;
end;
$$;

-- 8. Phân quyền RPC ----------------------------------------------------------
revoke all on function public.create_ride_post(jsonb) from public, anon;
revoke all on function public.cancel_ride_post(uuid) from public, anon;
revoke all on function public.request_ride_match(uuid, smallint, text) from public, anon;
revoke all on function public.respond_ride_match(uuid, boolean) from public, anon;
revoke all on function public.cancel_ride_match(uuid, text) from public, anon;
revoke all on function public.complete_ride_match(uuid) from public, anon;
revoke all on function public.reveal_ride_match_details(uuid) from public, anon;
revoke all on function public.find_ride_candidates(uuid) from public, anon;
revoke all on function public.browse_ride_posts(public.ride_direction, text, public.ride_role) from public, anon;
revoke all on function public.send_ride_message(uuid, text, text) from public, anon;
revoke all on function public.list_my_ride_matches() from public, anon;

grant execute on function public.create_ride_post(jsonb) to authenticated;
grant execute on function public.cancel_ride_post(uuid) to authenticated;
grant execute on function public.request_ride_match(uuid, smallint, text) to authenticated;
grant execute on function public.respond_ride_match(uuid, boolean) to authenticated;
grant execute on function public.cancel_ride_match(uuid, text) to authenticated;
grant execute on function public.complete_ride_match(uuid) to authenticated;
grant execute on function public.reveal_ride_match_details(uuid) to authenticated;
grant execute on function public.find_ride_candidates(uuid) to authenticated;
grant execute on function public.browse_ride_posts(public.ride_direction, text, public.ride_role) to authenticated;
grant execute on function public.send_ride_message(uuid, text, text) to authenticated;
grant execute on function public.list_my_ride_matches() to authenticated;

commit;

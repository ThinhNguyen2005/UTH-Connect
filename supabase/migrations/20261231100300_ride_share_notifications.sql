-- ============================================================================
-- UTH Connect — Ghép xe (Ride-Sharing): thông báo cá nhân & gom push chat 30s
-- Migration: 20261231100300_ride_share_notifications.sql
-- ----------------------------------------------------------------------------
-- Mở rộng validate_personal_notification_type() và
-- notification_inbox_target_type_check để hỗ trợ 'RIDE_SHARE'.
-- Trigger trên ride_matches và ride_messages ghi vào public.notifications
-- để dispatch-notification gửi FCM data-only kèm target_id = match_id.
-- Idempotent: chạy lại an toàn.
-- ============================================================================

begin;

-- 1. Mở rộng ràng buộc loại thông báo -----------------------------------------
create or replace function public.validate_personal_notification_type()
returns trigger
language plpgsql
set search_path = ''
as $$
declare
    should_validate_type boolean;
begin
    if tg_op = 'INSERT' then
        should_validate_type := true;
    else
        should_validate_type := old.type is distinct from new.type;
    end if;

    if should_validate_type and (
        new.type is null or new.type not in (
            'HOUSING_APPROVED', 'HOUSING_REJECTED', 'EVENT_REMINDER', 'SYSTEM',
            'INCIDENT_SUBMITTED', 'INCIDENT_STATUS_UPDATED', 'INCIDENT_RESOLVED', 'INCIDENT_REJECTED',
            'RIDE_SHARE'
        )
    ) then
        raise exception 'Unsupported personal notification type: %', new.type using errcode = '23514';
    end if;
    return new;
end;
$$;

revoke all on function public.validate_personal_notification_type() from public, anon, authenticated;

alter table public.notifications
    drop constraint if exists notifications_personal_type_check;

drop trigger if exists validate_personal_notification_type on public.notifications;
create trigger validate_personal_notification_type
    before insert or update of type on public.notifications
    for each row
    execute function public.validate_personal_notification_type();

alter table public.notification_inbox
    drop constraint if exists notification_inbox_target_type_check;
alter table public.notification_inbox
    add constraint notification_inbox_target_type_check
    check (target_type in ('EVENT', 'ACADEMIC', 'HOUSING', 'SYSTEM', 'INCIDENT', 'RIDE_SHARE'));

-- 2. Helper ghi thông báo có dedupe 30 giây cho tin nhắn chat ----------------
create or replace function private.notify_ride_event(
    p_user uuid,
    p_match uuid,
    p_title text,
    p_body text,
    p_dedupe_chat boolean default false
)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_body text := left(coalesce(btrim(p_body), ''), 500);
begin
    if p_user is null then
        return;
    end if;

    if p_dedupe_chat then
        if exists (
            select 1
            from public.notifications n
            where n.recipient_id = p_user
              and n.type = 'RIDE_SHARE'
              and n.target_id = p_match
              and n.title = 'Tin nhắn ghép xe mới'
              and n.created_at >= now() - interval '30 seconds'
        ) then
            return;
        end if;
    end if;

    insert into public.notifications (
        recipient_id, user_id, title, summary, content, type, target_id, author
    ) values (
        p_user, p_user, p_title, left(v_body, 180), v_body, 'RIDE_SHARE', p_match, 'Ghép xe UTH'
    );
end;
$$;

-- 3. Trigger trên ride_matches và ride_messages ------------------------------
create or replace function private.trg_notify_ride_match()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_target_author uuid;
    v_area text;
    v_requester_name text;
    v_author_name text;
    v_counterpart uuid;
begin
    select tp.author_id, tp.area_label
    into v_target_author, v_area
    from public.ride_posts tp
    where tp.id = new.target_post_id;

    select p.display_name into v_requester_name
    from public.profiles p
    where p.id = new.requester_id;

    select p.display_name into v_author_name
    from public.profiles p
    where p.id = v_target_author;

    if tg_op = 'INSERT' and new.status = 'PENDING' then
        perform private.notify_ride_event(
            v_target_author,
            new.id,
            'Lời mời ghép xe mới',
            coalesce(nullif(btrim(v_requester_name), ''), 'Một sinh viên')
                || ' muốn ghép chuyến'
                || case when nullif(btrim(v_area), '') is not null then ' gần ' || btrim(v_area) else '' end
                || '.',
            false
        );
    elsif tg_op = 'UPDATE' and old.status is distinct from new.status then
        if new.status = 'CONFIRMED' then
            perform private.notify_ride_event(
                new.requester_id,
                new.id,
                'Chuyến ghép xe đã được xác nhận',
                coalesce(nullif(btrim(v_author_name), ''), 'Bạn đi cùng')
                    || ' đã đồng ý ghép xe. Mở chuyến để xem điểm đón và liên hệ.',
                false
            );
        elsif new.status = 'REJECTED' then
            perform private.notify_ride_event(
                new.requester_id,
                new.id,
                'Lời mời ghép xe chưa phù hợp',
                'Yêu cầu ghép chuyến'
                    || case when nullif(btrim(v_area), '') is not null then ' gần ' || btrim(v_area) else '' end
                    || ' đã bị từ chối hoặc chuyến đã đủ chỗ.',
                false
            );
        elsif new.status = 'CANCELLED' then
            if new.cancelled_by is not null then
                v_counterpart := case
                    when new.cancelled_by = new.requester_id then v_target_author
                    else new.requester_id
                end;
                perform private.notify_ride_event(
                    v_counterpart,
                    new.id,
                    'Chuyến ghép xe đã bị hủy',
                    'Một phía đã hủy yêu cầu hoặc chuyến ghép xe.',
                    false
                );
            else
                perform private.notify_ride_event(
                    new.requester_id,
                    new.id,
                    'Chuyến ghép xe đã hết hạn',
                    'Yêu cầu ghép xe đã tự đóng do quá giờ khởi hành.',
                    false
                );
            end if;
        end if;
    end if;

    return new;
end;
$$;

create or replace function private.trg_notify_ride_message()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_requester uuid;
    v_target_author uuid;
    v_recipient uuid;
begin
    if coalesce(current_setting('ride_share.suppress_message_notif', true), '') = 'on' then
        return new;
    end if;

    select m.requester_id, tp.author_id
    into v_requester, v_target_author
    from public.ride_matches m
    join public.ride_posts tp on tp.id = m.target_post_id
    where m.id = new.match_id;

    if not found then
        return new;
    end if;

    v_recipient := case
        when new.sender_id = v_requester then v_target_author
        else v_requester
    end;

    perform private.notify_ride_event(
        v_recipient,
        new.match_id,
        'Tin nhắn ghép xe mới',
        new.content,
        true
    );

    return new;
end;
$$;

revoke all on function private.notify_ride_event(uuid, uuid, text, text, boolean) from public, anon, authenticated;
revoke all on function private.trg_notify_ride_match() from public, anon, authenticated;
revoke all on function private.trg_notify_ride_message() from public, anon, authenticated;

drop trigger if exists notify_ride_match on public.ride_matches;
create trigger notify_ride_match
    after insert or update of status on public.ride_matches
    for each row
    execute function private.trg_notify_ride_match();

drop trigger if exists notify_ride_message on public.ride_messages;
create trigger notify_ride_message
    after insert on public.ride_messages
    for each row
    execute function private.trg_notify_ride_message();

commit;

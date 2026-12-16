-- Reject duplicate chains at the workflow boundary.
create or replace function public.transition_incident_report(
    p_incident_id uuid,
    p_expected_version integer,
    p_target_status text,
    p_note text default null,
    p_duplicate_of_id uuid default null
) returns integer
language plpgsql security definer set search_path = '' as $$
declare
    v_user_id uuid := auth.uid();
    v_report public.incident_reports%rowtype;
    v_is_admin boolean;
    v_owner_action boolean;
    v_admin_action boolean;
    v_type text;
begin
    if v_user_id is null or coalesce((auth.jwt() ->> 'is_anonymous')::boolean, false) then
        raise exception 'INCIDENT_UNAUTHENTICATED' using errcode = '42501';
    end if;
    v_is_admin := coalesce(public.is_admin(), false);
    select * into v_report from public.incident_reports r where r.id = p_incident_id for update;
    if not found or (v_report.reporter_id <> v_user_id and not v_is_admin) then
        raise exception 'INCIDENT_NOT_FOUND' using errcode = 'P0002';
    end if;
    if p_expected_version is null or v_report.row_version <> p_expected_version then
        raise exception 'INCIDENT_CONFLICT' using errcode = 'P0001';
    end if;

    v_owner_action := v_report.reporter_id = v_user_id and (
        (v_report.status = 'SUBMITTED' and p_target_status = 'CANCELLED') or
        (v_report.status = 'RESOLVED' and p_target_status = 'CLOSED') or
        (v_report.status = 'RESOLVED' and p_target_status = 'REOPENED'
            and v_report.resolved_at is not null and now() <= v_report.resolved_at + interval '72 hours')
    );
    v_admin_action := v_is_admin and (
        (v_report.status = 'SUBMITTED' and p_target_status in ('ACKNOWLEDGED', 'REJECTED', 'DUPLICATE')) or
        (v_report.status in ('ACKNOWLEDGED', 'REOPENED') and p_target_status = 'IN_PROGRESS') or
        (v_report.status = 'IN_PROGRESS' and p_target_status = 'RESOLVED')
    );
    if not coalesce(v_owner_action, false) and not coalesce(v_admin_action, false) then
        raise exception 'INCIDENT_INVALID_TRANSITION' using errcode = '22023';
    end if;
    if p_note is not null and char_length(btrim(p_note)) > 1000 then
        raise exception 'INCIDENT_NOTE_TOO_LONG' using errcode = '22023';
    end if;
    if p_target_status in ('REJECTED', 'DUPLICATE', 'RESOLVED', 'REOPENED') and nullif(btrim(p_note), '') is null then
        raise exception 'INCIDENT_NOTE_REQUIRED' using errcode = '22023';
    end if;
    if p_target_status = 'DUPLICATE' then
        if p_duplicate_of_id is null or p_duplicate_of_id = p_incident_id then
            raise exception 'INCIDENT_INVALID_DUPLICATE' using errcode = '22023';
        end if;
        -- A referenced original cannot itself become a duplicate. Locking the
        -- target also serializes concurrent attempts to build a duplicate chain.
        if exists (select 1 from public.incident_reports r where r.duplicate_of_id = p_incident_id) then
            raise exception 'INCIDENT_INVALID_DUPLICATE' using errcode = '22023';
        end if;
        perform 1 from public.incident_reports r
          where r.id = p_duplicate_of_id and r.status <> 'DUPLICATE' for share;
        if not found then
            raise exception 'INCIDENT_INVALID_DUPLICATE' using errcode = '22023';
        end if;
    elsif p_duplicate_of_id is not null then
        raise exception 'INCIDENT_INVALID_DUPLICATE' using errcode = '22023';
    end if;

    update public.incident_reports
       set status = p_target_status,
           row_version = row_version + 1,
           updated_at = now(),
           resolved_at = case when p_target_status = 'RESOLVED' then now() else resolved_at end,
           closed_at = case when p_target_status = 'CLOSED' then now() else closed_at end,
           resolution_note = case when p_target_status = 'RESOLVED' then btrim(p_note) else resolution_note end,
           rejection_reason = case when p_target_status in ('REJECTED', 'DUPLICATE') then btrim(p_note) else rejection_reason end,
           duplicate_of_id = case when p_target_status = 'DUPLICATE' then p_duplicate_of_id else duplicate_of_id end
     where id = p_incident_id;
    insert into public.incident_status_logs (incident_id, from_status, to_status, actor_id, note)
      values (p_incident_id, v_report.status, p_target_status, v_user_id, nullif(btrim(p_note), ''));

    if v_admin_action then
        v_type := case
            when p_target_status = 'RESOLVED' then 'INCIDENT_RESOLVED'
            when p_target_status in ('REJECTED', 'DUPLICATE') then 'INCIDENT_REJECTED'
            else 'INCIDENT_STATUS_UPDATED'
        end;
        insert into public.notifications (recipient_id, title, content, type)
          values (v_report.reporter_id, 'Cập nhật báo cáo sự cố',
                  'Phiếu ' || v_report.code || ' đã chuyển sang ' || p_target_status || '.', v_type);
    end if;
    return v_report.row_version + 1;
end;
$$;

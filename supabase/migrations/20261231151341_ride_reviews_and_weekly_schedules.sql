-- Only verified student accounts can take part in student ride sharing.
create or replace function private.require_verified_student()
returns uuid language plpgsql stable security definer set search_path = '' as $$
declare
    v_uid uuid := auth.uid();
begin
    if not exists (
        select 1 from public.profiles
        where id = v_uid and student_id_verified and role = 'student'
    ) then
        raise exception 'STUDENT_NOT_VERIFIED' using errcode = '42501';
    end if;
    return v_uid;
end;
$$;

create table private.ride_reviews (
    match_id uuid references public.ride_matches on delete cascade,
    reviewer_id uuid references public.profiles on delete cascade,
    recipient_id uuid not null references public.profiles on delete cascade,
    stars smallint not null check (stars between 1 and 5),
    created_at timestamptz not null default now(),
    primary key (match_id, reviewer_id),
    check (recipient_id <> reviewer_id)
);
create index ride_reviews_recipient_idx on private.ride_reviews (recipient_id);
alter table private.ride_reviews enable row level security;
revoke all on private.ride_reviews from public, anon, authenticated;

-- A null score reads the counterpart's aggregate. The server derives both identities.
create function public.ride_match_rating(p_match_id uuid, p_stars integer default null)
returns jsonb language plpgsql security definer set search_path = '' as $$
declare
    v_uid uuid := private.require_verified_student();
    v_peer uuid;
    v_status public.ride_match_status;
begin
    select case when m.requester_id = v_uid then p.author_id else m.requester_id end, m.status
    into v_peer, v_status
    from public.ride_matches m join public.ride_posts p on p.id = m.target_post_id
    where m.id = p_match_id and v_uid in (m.requester_id, p.author_id);

    if v_peer is null or private.is_ride_blocked(v_uid, v_peer) then
        raise exception 'RIDE_MATCH_FORBIDDEN' using errcode = '42501';
    end if;
    if p_stars is not null then
        if v_status <> 'COMPLETED' or p_stars not between 1 and 5 then
            raise exception 'RIDE_INVALID_REVIEW';
        end if;
        -- Keep the first rating even if the client retries a lost response.
        insert into private.ride_reviews(match_id, reviewer_id, recipient_id, stars)
        values (p_match_id, v_uid, v_peer, p_stars)
        on conflict (match_id, reviewer_id) do nothing;
    end if;
    return (
        select jsonb_build_object(
            'average', round(avg(stars), 1), 'count', count(*),
            'mine', max(stars) filter (where match_id = p_match_id and reviewer_id = v_uid)
        )
        from private.ride_reviews where recipient_id = v_peer
    );
end;
$$;

-- Keep only a reference to the user's original post, never copy phone/coordinates to the schedule.
create table private.ride_weekly_schedules (
    post_id uuid primary key references public.ride_posts on delete cascade,
    weekdays integer[] not null,
    last_date date not null
);
alter table private.ride_weekly_schedules enable row level security;
revoke all on private.ride_weekly_schedules from public, anon, authenticated;

create function public.set_ride_weekdays(p_post_id uuid, p_days integer[])
returns void language plpgsql security definer set search_path = '' as $$
declare
    v_uid uuid := private.require_verified_student();
    v_first date;
begin
    select (departure_at at time zone 'Asia/Ho_Chi_Minh')::date into v_first
    from public.ride_posts where id = p_post_id and author_id = v_uid;
    if not found then
        raise exception 'RIDE_MATCH_FORBIDDEN' using errcode = '42501';
    end if;
    if p_days is null or cardinality(p_days) > 7 or not (p_days <@ array[1,2,3,4,5,6,7]) then
        raise exception 'RIDE_INVALID_WEEKDAYS';
    end if;
    if cardinality(p_days) = 0 then
        delete from private.ride_weekly_schedules where post_id = p_post_id;
    else
        insert into private.ride_weekly_schedules(post_id, weekdays, last_date)
        values (p_post_id, array(select distinct d from unnest(p_days) d order by d), v_first)
        on conflict (post_id) do update set weekdays = excluded.weekdays;
    end if;
end;
$$;

-- Only the next occurrence is offered. No cron job publishes a ride without confirmation.
create function private.next_weekly_ride(p_post_id uuid)
returns timestamptz language sql stable set search_path = '' as $$
    select min(candidate.departure)
    from private.ride_weekly_schedules s
    join public.ride_posts p on p.id = s.post_id
    cross join generate_series(0, 7) as days(n)
    cross join lateral (
        select greatest((now() at time zone 'Asia/Ho_Chi_Minh')::date, s.last_date + 1) + days.n as d
    ) as dates
    cross join lateral (
        select (dates.d + (p.departure_at at time zone 'Asia/Ho_Chi_Minh')::time)
            at time zone 'Asia/Ho_Chi_Minh' as departure
    ) as candidate
    where s.post_id = p_post_id and extract(isodow from dates.d)::integer = any(s.weekdays)
        and candidate.departure > now();
$$;
revoke all on function private.next_weekly_ride(uuid) from public, anon, authenticated;

create function public.my_ride_schedules()
returns table(post_id uuid, weekdays integer[], area_label text, direction public.ride_direction,
    origin_campus text, destination_campus text, role public.ride_role, next_departure timestamptz)
language sql stable security definer set search_path = '' as $$
    select p.id, s.weekdays, p.area_label, p.direction, p.origin_campus, p.destination_campus,
           p.role, private.next_weekly_ride(s.post_id)
    from private.ride_weekly_schedules s join public.ride_posts p on p.id = s.post_id
    where p.author_id = (select private.require_verified_student())
    order by 8, p.id;
$$;

create function public.confirm_weekly_ride(p_post_id uuid, p_departure timestamptz)
returns uuid language plpgsql security definer set search_path = '' as $$
declare
    v_uid uuid := private.require_verified_student();
    v_payload jsonb;
    v_new uuid;
begin
    select jsonb_build_object(
        'role', p.role, 'direction', p.direction, 'origin_campus', p.origin_campus,
        'destination_campus', p.destination_campus, 'area_label', p.area_label,
        'timing', 'SCHEDULED', 'departure_at', p_departure, 'seats_total', p.seats_total,
        'cost', p.cost, 'author_gender', p.author_gender, 'gender_preference', p.gender_preference,
        'vehicle', p.vehicle, 'has_spare_helmet', p.has_spare_helmet, 'note', p.note,
        'exact_lat', d.exact_lat, 'exact_lng', d.exact_lng, 'exact_address', d.exact_address,
        'contact_phone', d.contact_phone, 'vehicle_plate', d.vehicle_plate,
        'contact_zalo_enabled', d.contact_zalo_enabled
    ) into v_payload
    from private.ride_weekly_schedules s
    join public.ride_posts p on p.id = s.post_id
    join public.ride_post_private_details d on d.post_id = p.id
    where p.id = p_post_id and p.author_id = v_uid
    for update of s;
    if not found or p_departure is null or p_departure is distinct from private.next_weekly_ride(p_post_id) then
        raise exception 'RIDE_INVALID_DEPARTURE';
    end if;
    -- Keep the existing daily quota, time window, conflict check and randomized public pin.
    v_new := public.create_ride_post(v_payload);
    update private.ride_weekly_schedules set last_date = (p_departure at time zone 'Asia/Ho_Chi_Minh')::date
    where post_id = p_post_id;
    return v_new;
end;
$$;

revoke all on function public.ride_match_rating(uuid, integer), public.my_ride_schedules(),
    public.set_ride_weekdays(uuid, integer[]), public.confirm_weekly_ride(uuid, timestamptz) from public, anon;
grant execute on function public.ride_match_rating(uuid, integer), public.my_ride_schedules(),
    public.set_ride_weekdays(uuid, integer[]), public.confirm_weekly_ride(uuid, timestamptz) to authenticated;

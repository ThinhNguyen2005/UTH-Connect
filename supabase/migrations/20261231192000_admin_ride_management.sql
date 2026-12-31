-- The admin worklists only expose profile identifiers and public route data.
create or replace function public.admin_list_rides(
    p_kind text, p_search text default '', p_campus text default null,
    p_status text default null, p_day date default null,
    p_offset integer default 0, p_limit integer default 20
) returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
    v_query text := lower(btrim(coalesce(p_search, '')));
    v_start timestamptz := p_day::timestamp at time zone 'Asia/Ho_Chi_Minh';
begin
    if not coalesce(public.is_admin(), false) then
        raise exception 'ADMIN_REQUIRED' using errcode = '42501';
    end if;
    if p_kind is null or p_kind not in ('posts', 'matches') or length(v_query) > 254
        or p_offset is null or p_offset < 0 or p_limit is null or p_limit not between 1 and 100 then
        raise exception 'RIDE_INVALID_INPUT';
    end if;

    return (
        with filtered as (
            select p.id as post_id, m.id as match_id, p.departure_at
            from public.ride_posts p
            left join public.ride_matches m on p_kind = 'matches' and m.target_post_id = p.id
            join public.profiles a on a.id = p.author_id
            left join public.profiles b on b.id = m.requester_id
            where (p_kind = 'posts' or m.id is not null)
              and (p_campus is null or p_campus in (p.origin_campus, p.destination_campus))
              and (p_status is null or coalesce(m.status::text, p.status::text) = p_status)
              and (v_start is null or (p.departure_at >= v_start and p.departure_at < v_start + interval '24 hours'))
              and (v_query = '' or strpos(lower(concat_ws(chr(10),
                  a.display_name, a.email, a.student_id, b.display_name, b.email, b.student_id)), v_query) > 0)
        ), page_rows as (
            select * from filtered
            order by departure_at desc, post_id, match_id
            limit p_limit offset p_offset
        ), items as (
            select coalesce(m.id, p.id) as id, p.role, p.direction, p.origin_campus, p.destination_campus,
                   p.area_label, p.departure_at, p.seats_total, p.seats_filled, m.seats_requested,
                   coalesce(m.status::text, p.status::text) as status,
                   coalesce(m.updated_at, p.updated_at) as updated_at,
                   jsonb_build_object('display_name', a.display_name, 'email', a.email, 'student_id', a.student_id) as author,
                   case when b.id is not null then
                       jsonb_build_object('display_name', b.display_name, 'email', b.email, 'student_id', b.student_id)
                   end as requester
            from page_rows r
            join public.ride_posts p on p.id = r.post_id
            join public.profiles a on a.id = p.author_id
            left join public.ride_matches m on m.id = r.match_id
            left join public.profiles b on b.id = m.requester_id
            order by r.departure_at desc, r.post_id, r.match_id
        )
        select jsonb_build_object('total', (select count(*) from filtered),
            'rows', coalesce((select jsonb_agg(i) from items i), '[]'::jsonb))
    );
end;
$$;

-- Require the version shown in the confirmation dialog. A stale action must not
-- cancel a request that has since been accepted or a ride that has finished.
create or replace function public.admin_moderate_ride(
    p_kind text, p_id uuid, p_updated_at timestamptz
) returns void
language plpgsql security definer set search_path = ''
as $$
declare
    v_actor uuid := auth.uid();
    v_match public.ride_matches%rowtype;
begin
    if v_actor is null or not coalesce(public.is_admin(), false) then
        raise exception 'ADMIN_REQUIRED' using errcode = '42501';
    end if;
    if p_kind = 'posts' then
        -- Lock linked posts in the same order as private.close_ride_post.
        perform 1 from public.ride_posts p
        where p.id = p_id or p.id in (
            select case when m.target_post_id = p_id then m.requester_post_id else m.target_post_id end
            from public.ride_matches m
            where m.status = 'CONFIRMED' and p_id in (m.target_post_id, m.requester_post_id)
        ) order by p.id for update;
        if not exists (select 1 from public.ride_posts where id = p_id
            and updated_at = p_updated_at and status in ('OPEN', 'MATCHED')) then
            raise exception 'RIDE_CHANGED';
        end if;
        perform private.close_ride_post(p_id, v_actor, 'ADMIN_CLOSED');
        return;
    elsif p_kind is distinct from 'matches' then
        raise exception 'RIDE_INVALID_INPUT';
    end if;

    perform 1 from public.ride_posts p
    join public.ride_matches m on p.id in (m.target_post_id, m.requester_post_id)
    where m.id = p_id order by p.id for update of p;
    select * into v_match from public.ride_matches
    where id = p_id and updated_at = p_updated_at and status in ('PENDING', 'CONFIRMED')
    for update;
    if not found then
        raise exception 'RIDE_CHANGED';
    end if;

    if v_match.status = 'CONFIRMED' then
        -- Mirror the seat accounting in cancel_ride_match, including passenger posts.
        update public.ride_posts
        set seats_filled = greatest(0, seats_filled - case
                when id = v_match.requester_post_id and role = 'PASSENGER' then 1
                else v_match.seats_requested end),
            status = case when status = 'MATCHED' and expires_at > now() then 'OPEN' else status end,
            updated_at = now()
        where id in (v_match.target_post_id, v_match.requester_post_id) and status in ('OPEN', 'MATCHED');
    end if;
    update public.ride_matches
    set status = 'CANCELLED', cancelled_by = v_actor, cancel_reason = 'ADMIN_CANCELLED',
        chat_closes_at = now() + interval '24 hours', updated_at = now()
    where id = p_id;
end;
$$;

revoke all on function public.admin_list_rides(text,text,text,text,date,integer,integer) from public, anon;
revoke all on function public.admin_moderate_ride(text,uuid,timestamptz) from public, anon;
grant execute on function public.admin_list_rides(text,text,text,text,date,integer,integer) to authenticated;
grant execute on function public.admin_moderate_ride(text,uuid,timestamptz) to authenticated;

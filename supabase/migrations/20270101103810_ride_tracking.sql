-- Location is opt-in. Only the latest fix exists, never a trajectory.
begin;

create view private.ride_pairs as
select m.id, m.status, m.seats_requested, p.departure_at,
       case when p.role='DRIVER' then p.author_id else m.requester_id end driver,
       case when p.role='DRIVER' then m.requester_id else p.author_id end rider,
       case when p.role='DRIVER' then p.id else m.requester_post_id end car,
       p.origin_campus, p.destination_campus, p.direction,
       p.public_lat, p.public_lng
from public.ride_matches m join public.ride_posts p on p.id=m.target_post_id;

create table private.ride_legs (
    id uuid primary key references public.ride_matches on delete cascade,
    driver uuid not null references public.profiles on delete cascade,
    rider uuid not null references public.profiles on delete cascade,
    journey uuid not null,
    phase text not null default 'PICKUP' check (phase in
        ('PICKUP','WAITING','RIDING','ENDING','DONE','UNCONFIRMED','NO_SHOW','CANCELLED','EXPIRED')),
    started timestamptz not null default now(),
    deadline timestamptz not null default now()+interval '3 hours',
    ended timestamptz,
    arrived timestamptz,
    pin text, pin_until timestamptz, failures int not null default 0,
    end_by uuid, end_at timestamptz, reminded boolean not null default false,
    gps boolean not null default false, forward boolean not null default false,
    identify boolean not null default false,
    fix jsonb, fixed_at timestamptz
);
create unique index ride_one_passenger_leg on private.ride_legs(rider) where ended is null;
create index ride_driver_active on private.ride_legs(driver) where ended is null;

create table private.ride_invites (
    id uuid primary key default gen_random_uuid(),
    parent uuid not null references public.ride_matches on delete cascade,
    guest uuid not null references public.profiles on delete cascade,
    until_at timestamptz not null default now()+interval '15 minutes',
    unique(parent,guest)
);

create table private.ride_links (
    digest bytea primary key,
    link_id uuid not null default gen_random_uuid(),
    leg uuid not null references private.ride_legs on delete cascade,
    owner_id uuid not null references public.profiles on delete cascade,
    created timestamptz not null default now(),
    expires timestamptz not null,
    revoked timestamptz, opened int not null default 0,
    with_gps boolean not null, with_driver boolean not null
);
create unique index ride_one_live_link on private.ride_links(leg,owner_id) where revoked is null;

create table private.ride_incidents (
    id uuid primary key default gen_random_uuid(),
    leg uuid not null references private.ride_legs on delete cascade,
    reporter uuid not null references public.profiles on delete cascade,
    category text not null check(category in ('DANGER','ACCIDENT','ROUTE','OTHER')),
    details text not null check(length(details) between 1 and 500),
    created timestamptz not null default now(),
    assigned uuid references public.profiles on delete set null,
    consent_until timestamptz, once_only boolean not null default false,
    fix jsonb, fixed_at timestamptz, access_until timestamptz,
    closed timestamptz, resolution text
);
create unique index ride_active_case on private.ride_incidents(leg, reporter) where closed is null;
create table private.ride_log (
    leg uuid references private.ride_legs on delete cascade,
    at_time timestamptz not null default clock_timestamp(),
    actor uuid, action text not null, reason text, incident uuid, until_at timestamptz
);
create index ride_log_leg on private.ride_log(leg, at_time);
alter table private.ride_legs enable row level security;
alter table private.ride_links enable row level security;
alter table private.ride_incidents enable row level security;
alter table private.ride_invites enable row level security;
alter table private.ride_log enable row level security;
revoke all on private.ride_pairs, private.ride_legs, private.ride_links, private.ride_incidents,
    private.ride_invites, private.ride_log from public, anon, authenticated;

-- Keep the old, direct completion endpoint from bypassing the two confirmations.
revoke execute on function public.complete_ride_match(uuid) from authenticated, anon, public;

create function private.ride_motorbike_capacity() returns trigger language plpgsql set search_path='' as $$
begin
    if new.vehicle='MOTORBIKE' and new.seats_total>1 then raise exception 'RIDE_POST_FULL'; end if;
    return new;
end $$;
revoke all on function private.ride_motorbike_capacity() from public,anon,authenticated;
create trigger ride_motorbike_capacity before insert or update of seats_total,vehicle on public.ride_posts
for each row execute function private.ride_motorbike_capacity();

create function private.end_tracking() returns trigger language plpgsql security definer set search_path='' as $$
begin
    if new.status='CONFIRMED' and exists (
        select from private.ride_pairs pair join public.ride_posts car on car.id=pair.car
        where pair.id=new.id and (select sum(other.seats_requested) from private.ride_pairs other
            where other.status='CONFIRMED' and other.car=car.id)>
            case when car.vehicle='MOTORBIKE' then 1 else car.seats_total end
    ) then raise exception 'RIDE_POST_FULL'; end if;
    if new.status='CONFIRMED' and new.seats_requested>1 and not exists (
        select from public.ride_posts where id=new.target_post_id and role='DRIVER' and vehicle='CAR'
    ) then raise exception 'RIDE_CAR_REQUIRED'; end if;
    if new.status in ('COMPLETED','CANCELLED') then
        delete from private.ride_invites where parent=new.id;
        update private.ride_legs set phase='CANCELLED', ended=now()
            where id=new.id and ended is null;
    end if;
    return new;
end $$;
create trigger end_tracking after insert or update of status on public.ride_matches
for each row execute function private.end_tracking();

create function private.clear_leg_data() returns trigger language plpgsql security definer set search_path='' as $$
begin
    if new.ended is not null and old.ended is null then
        new.pin=null; new.pin_until=null; new.gps=false; new.forward=false;
        new.fix=null; new.fixed_at=null;
        update private.ride_links set revoked=now() where leg=new.id and revoked is null;
        update private.ride_incidents set fix=null, fixed_at=null, access_until=null, consent_until=null
            where leg=new.id and closed is null;
    end if;
    if new.phase<>old.phase then
        insert into private.ride_log(leg, actor, action) values(new.id,auth.uid(),new.phase);
        update public.ride_matches set updated_at=clock_timestamp() where id=new.id;
    end if;
    return new;
end $$;
create trigger clear_leg_data before update on private.ride_legs for each row execute function private.clear_leg_data();

-- Split each reserved car seat into a separate match only on its owner's acceptance.
-- The seat is already charged to the driver's post, never increment it twice.
create function private.ride_invitation(p_id uuid, op text, val text) returns uuid
language plpgsql set search_path='' as $$
declare
    u uuid:=private.require_verified_student();
    pair private.ride_pairs;
    person uuid;
    child uuid;
begin
    perform 1 from public.ride_matches where id=p_id for update;
    select * into pair from private.ride_pairs where id=p_id;
    if pair.status is distinct from 'CONFIRMED' or pair.seats_requested<2
        or not exists(select from public.ride_posts where id=pair.car and vehicle='CAR')
        or exists(select from private.ride_legs where id=p_id) then raise exception 'RIDE_UNAVAILABLE'; end if;
    if op='INVITE' then
        if u<>pair.rider or (select count(*) from private.ride_invites where parent=p_id)>=pair.seats_requested-1
            then raise exception 'RIDE_NO_SEAT'; end if;
        select id into person from public.profiles where student_id=btrim(val)
            and role='student' and student_id_verified;
        if person is null or person in (u,pair.driver) or private.is_ride_blocked(u,person)
           or private.is_ride_blocked(person,pair.driver) then raise exception 'RIDE_UNAVAILABLE'; end if;
        insert into private.ride_invites(parent,guest) values(p_id,person);
        perform private.notify_ride_event(person,p_id,'Lời mời đi chung xe','Xác nhận chỗ của bạn trong 15 phút.');
    elsif op='RELEASE' and u=pair.rider then
        delete from private.ride_invites where parent=p_id;
        update public.ride_posts set seats_filled=seats_filled-pair.seats_requested+1,
            status=case when status='MATCHED' then 'OPEN' else status end, updated_at=now() where id=pair.car;
        update public.ride_matches set seats_requested=1, updated_at=now() where id=p_id;
    else
        delete from private.ride_invites where parent=p_id and guest=u and until_at>now();
        if not found then raise exception 'RIDE_UNAVAILABLE'; end if;
        update public.ride_matches set seats_requested=seats_requested-1,updated_at=now() where id=p_id;
        if op='ACCEPT' then
            if private.is_ride_blocked(u,pair.driver) or private.is_ride_blocked(u,pair.rider)
               then raise exception 'RIDE_UNAVAILABLE'; end if;
            insert into public.ride_matches(target_post_id,requester_id,status,confirmed_at)
                values(pair.car,u,'CONFIRMED',now()) returning id into child;
            perform private.notify_ride_event(pair.driver,child,'Đã xác nhận thêm hành khách','Mở chuyến để đón khách.');
        else
            update public.ride_posts set seats_filled=seats_filled-1,
                status=case when status='MATCHED' then 'OPEN' else status end,updated_at=now() where id=pair.car;
        end if;
        perform private.notify_ride_event(pair.rider,p_id,'Lời mời đi chung xe',
            case when child is null then 'Đã trả lại chỗ.' else 'Hành khách đã nhận lời.' end);
    end if;
    return child;
end $$;

create function private.start_ride_leg(p_id uuid) returns void language plpgsql set search_path='' as $$
declare
    u uuid:=private.require_verified_student();
    pair private.ride_pairs;
    group_id uuid;
begin
    select * into pair from private.ride_pairs where id=p_id;
    if pair.driver is distinct from u or pair.status<>'CONFIRMED' or pair.seats_requested<>1
       or now() not between pair.departure_at-interval '30 min' and pair.departure_at+interval '3 hours'
       or private.is_ride_blocked(u,pair.rider)
       or not exists(select from public.profiles where id=pair.rider and role='student' and student_id_verified)
       then raise exception 'RIDE_UNAVAILABLE'; end if;
    group_id:=coalesce(pair.car,p_id);
    perform 1 from public.profiles where id in (u,pair.rider) order by id for update;
    if exists(select from private.ride_legs where ended is null and
        (rider in (u,pair.rider) or driver=pair.rider or (driver=u and journey<>group_id)))
       then raise exception 'RIDE_BUSY'; end if;
    insert into private.ride_legs(id,driver,rider,journey) values(p_id,u,pair.rider,group_id);
    insert into private.ride_log(leg,actor,action) values(p_id,u,'PICKUP');
    perform private.notify_ride_event(pair.rider,p_id,'Đang đến đón','Mở chuyến để xem trạng thái.');
end $$;

-- An estimate from the public destination or campus only, never the private pickup address.
create function private.ride_estimate(l private.ride_legs) returns jsonb
language plpgsql stable set search_path='' as $$
declare
    p private.ride_pairs;
    lat float8;
    lng float8;
    km float8;
begin
    if l.fix is null or not l.gps or l.fixed_at<=now()-interval '2 minutes'
        or l.phase not in ('PICKUP','RIDING') or l.deadline<=now() then return null; end if;
    select * into p from private.ride_pairs where id=l.id;
    if (l.phase='PICKUP' and p.origin_campus is not null)
        or (l.phase='RIDING' and p.destination_campus is not null) then
        select pos.lat,pos.lng into lat,lng from private.ride_campus_coords(
            case when l.phase='PICKUP' then p.origin_campus else p.destination_campus end
        ) pos;
    else
        lat:=p.public_lat;
        lng:=p.public_lng;
    end if;
    km:=111.195 * sqrt(power(lat-(l.fix->>'lat')::float8,2) +
        power((lng-(l.fix->>'lng')::float8)*cos(radians(lat)),2));
    return jsonb_build_object('distance',round(km::numeric,1),'minutes',ceil(km*3));
end $$;
revoke all on function private.ride_estimate(private.ride_legs) from public,anon,authenticated;

-- One common allow-list for the public link, preview and administrative summary.
-- Never copy a free-text address, contact, passenger list or PIN into this payload.
create function private.ride_preview(p_leg uuid, gps_ok boolean, identity_ok boolean) returns jsonb
language sql stable set search_path='' as $$
    select jsonb_strip_nulls(jsonb_build_object(
        'phase',l.phase,'started',l.started,'direction',p.direction,
        'estimate',case when gps_ok and l.forward then private.ride_estimate(l) end,
        'origin',p.origin_campus,'destination',p.destination_campus,
        'vehicle',car.vehicle,
        'driver', case when identity_ok and l.identify then d.display_name end,
        'plate', case when identity_ok and l.identify then details.vehicle_plate end,
        'location', case when gps_ok and l.gps and l.forward and l.fixed_at>now()-interval '2 minutes'
            and l.ended is null and l.deadline>now() and l.phase<>'ENDING' then l.fix end,
        'updated',case when gps_ok and l.gps and l.forward then l.fixed_at end
    ))
    from private.ride_legs l join private.ride_pairs p using(id)
    join public.profiles d on d.id=l.driver
    left join public.ride_posts car on car.id=p.car
    left join public.ride_post_private_details details on details.post_id=p.car
    where l.id=p_leg
$$;

create function public.shared_ride(p_token text,p_open boolean default false) returns jsonb
language plpgsql security definer set search_path='' as $$
declare link private.ride_links;
begin
    if p_token is null or length(p_token)<>64 then return null; end if;
    select k.* into link from private.ride_links k join private.ride_legs l on l.id=k.leg
        where k.digest=sha256(convert_to(p_token,'UTF8')) and k.revoked is null and k.expires>now()
            and l.ended is null and l.deadline>now() and l.phase<>'ENDING'
            and not private.is_ride_blocked(l.driver,l.rider);
    if not found then return null; end if;
    if p_open then update private.ride_links set opened=opened+1 where digest=link.digest; end if;
    return private.ride_preview(link.leg,link.with_gps,link.with_driver)
           || jsonb_build_object('expires',link.expires);
end $$;

create function private.ride_publish(l private.ride_legs, op text, val text) returns jsonb
language plpgsql set search_path='' as $$
declare
    u uuid:=auth.uid();
    token text;
    gps_ok boolean:=l.forward and l.gps and position('G' in val)>0;
    identity_ok boolean:=l.identify and position('I' in val)>0;
begin
    if op='PREVIEW' then return private.ride_preview(l.id,gps_ok,identity_ok); end if;
    if (select count(*) from private.ride_links where leg=l.id and owner_id=u
        and created>now()-interval '1 minute')>=5 then raise exception 'RIDE_SHARE_LIMIT'; end if;
    update private.ride_links set revoked=now() where leg=l.id and owner_id=u and revoked is null
        and (op='SHARE' or link_id::text=val);
    if op='SHARE' then
        token:=replace(gen_random_uuid()::text||gen_random_uuid()::text,'-','');
        insert into private.ride_links(digest,leg,owner_id,expires,with_gps,with_driver)
        values(sha256(convert_to(token,'UTF8')),l.id,u,least(l.deadline,now()+interval '3 hours'),gps_ok,identity_ok);
    end if;
    return jsonb_build_object('token',token);
end $$;

create function private.ride_safety(l private.ride_legs,op text,val text,info text) returns void
language plpgsql set search_path='' as $$
declare
    u uuid:=auth.uid();
    issue uuid;
    admin_id uuid;
begin
    if op='REPORT' then
        insert into private.ride_incidents(leg,reporter,category,details)
            values(l.id,u,val,btrim(info)) returning id into issue;
        for admin_id in select id from public.profiles where role='admin' loop
            perform private.notify_ride_event(admin_id,l.id,'Sự cố ghép xe','Kiểm tra mục Sự cố trong Quản lý ghép xe.');
        end loop;
    else
        update private.ride_incidents set
            consent_until=case when op<>'STOP_HELP' then now()+interval '15 minutes' end,
            once_only=op='ONCE', fix=null, fixed_at=null, access_until=null
        where leg=l.id and reporter=u and closed is null returning id into issue;
        if issue is null then raise exception 'RIDE_NO_INCIDENT'; end if;
    end if;
    insert into private.ride_log(leg,actor,action,incident) values(l.id,u,op,issue);
end $$;

create function public.ride_point(p_id uuid, p_help boolean, p_lat float8,p_lng float8,p_time timestamptz)
returns boolean language plpgsql security definer set search_path='' as $$
declare
    u uuid:=private.require_verified_student();
    l private.ride_legs;
    point jsonb;
begin
    select * into l from private.ride_legs where id=p_id and ended is null and deadline>now() for update;
    if not found or p_time is null or p_time not between now()-interval '2 min' and now()+interval '10 sec'
        or p_lat is null or p_lng is null or p_lat not between -90 and 90 or p_lng not between -180 and 180
        then return false; end if;
    point:=jsonb_build_object('lat',p_lat,'lng',p_lng,'at',p_time);
    if p_help then
        update private.ride_incidents set fix=point,fixed_at=p_time
            where leg=p_id and reporter=u and consent_until>now() and closed is null
              and (fixed_at is null or (not once_only and fixed_at<p_time));
    else
        update private.ride_legs set fix=point,fixed_at=p_time
            where id=p_id and driver=u and gps and phase<>'ENDING'
              and (fixed_at is null or fixed_at<p_time) and not private.is_ride_blocked(driver,rider);
    end if;
    return found;
end $$;

create function private.finish_leg(l private.ride_legs, outcome text) returns void
language plpgsql set search_path='' as $$
begin
    update private.ride_legs set ended=now(),phase=outcome where id=l.id and ended is null;
    if not found then return; end if;
    update public.ride_matches set status='COMPLETED', completed_at=now(), chat_closes_at=now()+interval '24 hours',
        updated_at=now() where id=l.id and status='CONFIRMED';
    update public.ride_posts p set status='COMPLETED',updated_at=now()
        from public.ride_matches m where m.id=l.id and p.id in (m.target_post_id,m.requester_post_id)
        and p.status='MATCHED' and not exists(select from public.ride_matches active
            where active.status='CONFIRMED' and p.id in (active.target_post_id,active.requester_post_id));
    perform private.notify_ride_event(l.driver,l.id,'Kết thúc lượt đi','Xem lại trạng thái chuyến.');
    perform private.notify_ride_event(l.rider,l.id,'Kết thúc lượt đi','Xem lại trạng thái chuyến.');
end $$;

create function public.ride_action(p_id uuid,p_op text,p_val text default '',p_info text default '')
returns jsonb language plpgsql security definer set search_path='' as $$
declare
    u uuid:=private.require_verified_student();
    l private.ride_legs;
    other_id uuid;
    code text;
begin
    if p_op='REVOKE' then
        update private.ride_links set revoked=now() where leg=p_id and owner_id=u
            and link_id::text=p_val and revoked is null;
        return '{}'::jsonb;
    end if;
    perform 1 from public.ride_matches where id=p_id and status='CONFIRMED' for update;
    if not found then raise exception 'RIDE_UNAVAILABLE'; end if;
    if p_op in ('INVITE','ACCEPT','DECLINE','RELEASE') then
        return jsonb_build_object('child',private.ride_invitation(p_id,p_op,p_val));
    elsif p_op='START' then
        perform private.start_ride_leg(p_id);
        return '{}'::jsonb;
    end if;
    select * into l from private.ride_legs where id=p_id and ended is null and deadline>now()
        and u in (driver,rider) for update;
    if not found then raise exception 'RIDE_UNAVAILABLE'; end if;
    other_id:=case when u=l.driver then l.rider else l.driver end;
    if p_op in ('REPORT','HELP','ONCE','STOP_HELP') then
        perform private.ride_safety(l,p_op,p_val,p_info);
    elsif p_op='STOP_GPS' and u=l.driver then
        update private.ride_legs set gps=false, forward=false, fix=null,fixed_at=null where id=p_id;
        update private.ride_links set with_gps=false where leg=p_id;
    elsif p_op='END' and l.phase='ENDING' and u<>l.end_by and now()<l.end_at+interval '15 minutes' then
        perform private.finish_leg(l,'DONE');
    elsif l.phase='ENDING' or private.is_ride_blocked(u,other_id) then
        raise exception 'RIDE_UNAVAILABLE';
    elsif p_op in ('SHARE','PREVIEW') then
        return private.ride_publish(l,p_op,p_val);
    elsif p_op='OPTIONS' and u=l.driver then
        update private.ride_legs set forward=gps and position('G' in p_val)>0,
            identify=position('I' in p_val)>0 where id=p_id;
        update private.ride_links set with_gps=with_gps and position('G' in p_val)>0,
            with_driver=with_driver and position('I' in p_val)>0 where leg=p_id and revoked is null;
    elsif p_op='GPS' and u=l.driver then
        update private.ride_legs set gps=true where id=p_id;
    elsif p_op='EXTEND' and u=l.driver and l.deadline<now()+interval '30 minutes' then
        update private.ride_legs set deadline=now()+interval '3 hours' where id=p_id;
        perform private.notify_ride_event(other_id,p_id,'Đã gia hạn chuyến','Liên kết cũ vẫn hết hạn đúng giờ.');
    elsif (p_op='ARRIVE' and u=l.driver and l.phase='PICKUP')
        or (p_op='RENEW' and u=l.rider and l.phase='WAITING' and l.pin_until<=now()) then
        code:=lpad(((('x'||left(gen_random_uuid()::text,7))::bit(28)::integer)%10000)::text,4,'0');
        update private.ride_legs set phase='WAITING',arrived=coalesce(arrived,now()),pin=code,
            pin_until=now()+interval '10 min',failures=0 where id=p_id;
        perform private.notify_ride_event(l.rider,p_id,'Xe đã đến','Kiểm tra xe trước khi đưa mã đón.');
    elsif p_op='PIN' and u=l.driver and l.phase='WAITING' and l.pin_until>now() and l.failures<5 then
        if l.pin is null or p_val is distinct from l.pin then
            update private.ride_legs set failures=failures+1 where id=p_id;
            return jsonb_build_object('wrong',true,'remaining',4-l.failures);
        end if;
        update private.ride_legs set phase='RIDING',pin=null,pin_until=null where id=p_id;
        perform private.notify_ride_event(other_id,p_id,'Đã đón khách','Chuyến đi đã bắt đầu.');
    elsif p_op='NO_SHOW' and l.phase='WAITING' and l.arrived<=now()-interval '10 minutes'
        and length(btrim(p_val)) between 1 and 250 then
        insert into private.ride_log(leg,actor,action,reason) values(p_id,u,'REASON',btrim(p_val));
        update private.ride_legs set ended=now(),phase='NO_SHOW' where id=p_id;
        perform public.cancel_ride_match(p_id,'NO_SHOW');
    elsif p_op='END' and l.phase='RIDING' then
        update private.ride_legs set phase='ENDING',end_by=u,end_at=now(),gps=false,forward=false,
            fix=null,fixed_at=null where id=p_id;
        update private.ride_links set revoked=now() where leg=p_id and revoked is null;
        perform private.notify_ride_event(other_id,p_id,'Xác nhận đến nơi','Mở chuyến để xác nhận kết thúc hoặc báo sự cố.');
    else raise exception 'RIDE_UNAVAILABLE'; end if;
    return '{}'::jsonb;
end $$;

create function public.my_ride_tracking(p_id uuid default null) returns jsonb
language plpgsql stable security definer set search_path='' as $$
declare
    u uuid:=private.require_verified_student();
    pair private.ride_pairs;
    l private.ride_legs;
begin
    if p_id is null then
        return jsonb_build_object('items',coalesce((
            select jsonb_agg(jsonb_build_object('id',e.id,'name',pr.display_name,'phase',e.phase))
            from (
                select id,case when driver=u then rider else driver end peer,phase
                from private.ride_legs where u in (driver,rider) and ended is null and deadline>now()
                union all
                select i.parent,p.driver,'INVITED' from private.ride_invites i join private.ride_pairs p on p.id=i.parent
                    where guest=u and until_at>now()
            ) e join public.profiles pr on pr.id=e.peer
        ),'[]'::jsonb));
    end if;
    select * into pair from private.ride_pairs where id=p_id;
    if exists(select from private.ride_invites where guest=u and parent=p_id and until_at>now()) then
        return jsonb_build_object('phase','INVITED','name',(select display_name from public.profiles where id=pair.driver),
            'campus',coalesce(pair.destination_campus,pair.origin_campus),'departure',pair.departure_at);
    end if;
    if pair.id is null or u not in (pair.driver,pair.rider) then raise exception 'RIDE_UNAVAILABLE'; end if;
    select * into l from private.ride_legs where id=p_id;
    return jsonb_strip_nulls(jsonb_build_object(
        'phase',case when l.ended is null and l.deadline<=now() then 'EXPIRED' else coalesce(l.phase,pair.status::text) end,
        'driver',u=pair.driver,'seats',pair.seats_requested,
        'name',(select display_name from public.profiles
            where id=case when u=pair.driver then pair.rider else pair.driver end),
        'campus',coalesce(pair.destination_campus,pair.origin_campus),
        'pending',(select count(*) from private.ride_invites where parent=p_id),
        'canStart',now() between pair.departure_at-interval '30 minutes' and pair.departure_at+interval '3 hours',
        'deadline',l.deadline,'extend',l.deadline<now()+interval '30 minutes',
        'canEnd',l.end_by<>u,'noShow',l.arrived<=now()-interval '10 minutes',
        'pin',case when u=l.rider and l.pin_until>now() and l.failures<5 and l.deadline>now() then l.pin end,
        'renew',l.pin_until<=now(),'locked',l.failures>=5,
        'gps',l.gps,'forward',l.forward,'identify',l.identify,
        'location',case when l.gps and l.fixed_at>now()-interval '2 min' and l.deadline>now()
            and not private.is_ride_blocked(l.driver,l.rider) then l.fix end,
        'updated',l.fixed_at,'estimate',case when not private.is_ride_blocked(l.driver,l.rider)
            then private.ride_estimate(l) end,
        'link',(select jsonb_build_object('opened',opened,'expires',expires,'key',link_id) from private.ride_links
            where leg=p_id and owner_id=u and revoked is null and expires>now()),
        'incident',(select jsonb_build_object('until',consent_until,'viewing',access_until>now(),
            'assigned',assigned is not null,'sharing',consent_until>now()) from private.ride_incidents
            where leg=p_id and reporter=u and closed is null),
        'timeline',(select jsonb_agg(jsonb_build_object('action',action,'time',at_time) order by at_time)
            from private.ride_log where leg=p_id and incident is null and reason is null)
    ));
end $$;

-- Admin searches are scoped to the ride desk. A case is the only route to a reporter fix.
create function public.ride_desk(p_kind text,p_search text default '',p_day date default null,
    p_status text default '',p_page int default 0) returns jsonb
language plpgsql stable security definer set search_path='' as $$
begin
    if public.is_admin() is not true or auth.uid() is null then raise exception 'ADMIN_REQUIRED'; end if;
    return coalesce((select jsonb_agg(item) from (
        select jsonb_build_object(
            'id',l.id,'journey',l.journey,'phase',l.phase,'started',l.started,'ended',l.ended,
            'driver',d.display_name,'driverCode',d.student_id,'rider',r.display_name,'riderCode',r.student_id,
            'verified',d.student_id_verified and r.student_id_verified,
            'origin',p.origin_campus,'destination',p.destination_campus,
            'shares',(select jsonb_agg(jsonb_build_object('driver',k.owner_id=l.driver,
                'created',k.created,'expires',k.expires,'revoked',k.revoked,'opened',k.opened,
                'gps',k.with_gps,'content',private.ride_preview(l.id,false,k.with_driver)))
                from private.ride_links k where k.leg=l.id),
            'events',(select jsonb_agg(jsonb_build_object('action',a.action,'at',a.at_time,
                'actor',pr.display_name,'reason',a.reason,'until',a.until_at) order by a.at_time)
                from private.ride_log a left join public.profiles pr on pr.id=a.actor
                where a.leg=l.id and (a.incident is null or a.incident=c.id)),
            'incident',case when c.id is not null then jsonb_build_object('id',c.id,'created',c.created,
                'category',c.category,'details',c.details,'reporter',case when c.reporter=l.driver then d.display_name else r.display_name end,
                'assigned',admin.display_name,'mine',c.assigned=auth.uid(),'closed',c.closed,'resolution',c.resolution,
                'consent',c.consent_until,'until',c.access_until,'once',c.once_only,
                'location',case when c.assigned=auth.uid() and c.access_until>now() and c.consent_until>now()
                    and c.closed is null and l.ended is null and l.deadline>now()
                    and (c.once_only or c.fixed_at>now()-interval '2 minutes') then c.fix end) end
        ) item
        from private.ride_legs l join private.ride_pairs p using(id)
        join public.profiles d on d.id=l.driver join public.profiles r on r.id=l.rider
        left join private.ride_incidents c on c.leg=l.id and p_kind='cases'
        left join public.profiles admin on admin.id=c.assigned
        where ((p_kind='cases' and c.id is not null) or (p_kind='live' and l.ended is null and l.deadline>now())
            or (p_kind='history' and l.ended is not null))
        and (p_day is null or (l.started at time zone 'Asia/Ho_Chi_Minh')::date=p_day)
        and (p_status='' or l.phase=p_status)
        and strpos(lower(concat_ws(' ',l.id,l.journey,d.display_name,r.display_name,d.student_id,r.student_id,
            p.origin_campus,p.destination_campus)),lower(btrim(p_search)))>0
        order by (c.closed is null) desc,c.created desc,l.journey,l.started desc,l.id
        limit 51 offset greatest(0,p_page)*50
    ) results),'[]'::jsonb);
end $$;

create function public.ride_case(p_case uuid,p_op text,p_reason text default '') returns void
language plpgsql security definer set search_path='' as $$
declare
    u uuid:=auth.uid();
    c private.ride_incidents;
    expiry timestamptz;
begin
    if u is null or public.is_admin() is not true then raise exception 'ADMIN_REQUIRED'; end if;
    select * into c from private.ride_incidents where id=p_case and closed is null for update;
    if not found or c.reporter=u then raise exception 'RIDE_CASE_UNAVAILABLE'; end if;
    if p_op='ASSIGN' and c.assigned is null then
        update private.ride_incidents set assigned=u where id=p_case;
    elsif c.assigned is distinct from u or coalesce(length(btrim(p_reason)),0) not between 5 and 300 then
        raise exception 'RIDE_REASON_REQUIRED';
    elsif p_op='ACCESS' and c.consent_until>now() and c.fix is not null then
        expiry:=least(now()+interval '15 minutes',c.consent_until);
        update private.ride_incidents set access_until=expiry where id=p_case;
        perform private.notify_ride_event(c.reporter,c.leg,'Hỗ trợ sự cố','Quản trị viên phụ trách đã mở vị trí bạn chia sẻ.');
    elsif p_op='CLOSE' then
        update private.ride_incidents set closed=now(),resolution=btrim(p_reason),consent_until=null,
            access_until=null,fix=null,fixed_at=null where id=p_case;
        perform private.notify_ride_event(c.reporter,c.leg,'Sự cố đã xử lý','Quyền xem vị trí đã kết thúc.');
    else raise exception 'RIDE_CASE_UNAVAILABLE'; end if;
    insert into private.ride_log(leg,actor,action,reason,incident,until_at)
        values(c.leg,u,p_op,btrim(p_reason),p_case,expiry);
end $$;

-- A block must not silently re-enable a previously issued link if unblocked later.
create function private.block_ride_tracking() returns trigger language plpgsql security definer set search_path='' as $$
begin
    update private.ride_legs set gps=false,forward=false,identify=false,fix=null,fixed_at=null
        where ended is null and (driver,rider) in ((new.blocker_id,new.blocked_id),(new.blocked_id,new.blocker_id));
    update private.ride_links k set revoked=now() from private.ride_legs l where k.leg=l.id
        and k.revoked is null and (l.driver,l.rider) in ((new.blocker_id,new.blocked_id),(new.blocked_id,new.blocker_id));
    return new;
end $$;
revoke all on function private.block_ride_tracking() from public,anon,authenticated;
create trigger block_ride_tracking after insert on public.ride_user_blocks
for each row execute function private.block_ride_tracking();

create function private.expire_ride_tracking() returns void
language plpgsql security definer set search_path='' as $$
declare item record; l private.ride_legs;
begin
    for item in select i.id,i.parent,p.car from private.ride_invites i join private.ride_pairs p on p.id=i.parent
        where i.until_at<=now() loop
        perform 1 from public.ride_matches where id=item.parent for update;
        delete from private.ride_invites where id=item.id;
        if found then
            update public.ride_matches set seats_requested=seats_requested-1,updated_at=now() where id=item.parent;
            update public.ride_posts set seats_filled=seats_filled-1,
                status=case when status='MATCHED' then 'OPEN' else status end,updated_at=now() where id=item.car;
        end if;
    end loop;
    for l in select * from private.ride_legs where ended is null and
        (deadline<=now() or end_at<=now()-interval '10 minutes') for update skip locked loop
        if l.deadline<=now() or l.end_at<=now()-interval '15 minutes' then
            if l.phase in ('ENDING','RIDING') then
                perform private.finish_leg(l,'UNCONFIRMED');
            else
                update private.ride_legs set phase='EXPIRED',ended=now() where id=l.id;
                update public.ride_matches set status='CANCELLED',cancel_reason='EXPIRED',
                    updated_at=now(),chat_closes_at=now()+interval '24 hours' where id=l.id;
            end if;
        elsif not l.reminded then
            perform private.notify_ride_event(case when l.end_by=l.rider then l.driver else l.rider end,
                l.id,'Xác nhận đến nơi','Còn 5 phút để xác nhận kết thúc chuyến.');
            update private.ride_legs set reminded=true where id=l.id;
        end if;
    end loop;
    update private.ride_legs set pin=null where pin is not null and pin_until<=now();
    update private.ride_legs set fix=null where fix is not null and fixed_at<now()-interval '2 minutes';
    update private.ride_incidents set fix=null,fixed_at=null,access_until=null,consent_until=null
        where consent_until<=now();
    delete from private.ride_links where created<now()-interval '30 days';
    delete from private.ride_legs old_leg where ended<now()-interval '90 days'
        and not exists(select from private.ride_incidents c where c.leg=old_leg.id and c.closed is null);
end $$;

do $$ begin
    if exists(select from pg_extension where extname='pg_cron') then
        perform cron.schedule('ride-tracking-expire','* * * * *','select private.expire_ride_tracking()');
    end if;
end $$;

revoke all on function private.expire_ride_tracking(), private.clear_leg_data(), private.end_tracking(),
    private.ride_invitation(uuid,text,text),private.start_ride_leg(uuid),private.ride_preview(uuid,boolean,boolean),
    private.ride_publish(private.ride_legs,text,text),private.ride_safety(private.ride_legs,text,text,text),
    private.finish_leg(private.ride_legs,text) from public,anon,authenticated;
revoke all on function public.my_ride_tracking(uuid),public.ride_action(uuid,text,text,text),
    public.ride_point(uuid,boolean,float8,float8,timestamptz),public.ride_desk(text,text,date,text,int),
    public.ride_case(uuid,text,text),public.shared_ride(text,boolean) from public,anon,authenticated;
grant execute on function public.my_ride_tracking(uuid),public.ride_action(uuid,text,text,text),
    public.ride_point(uuid,boolean,float8,float8,timestamptz),public.ride_desk(text,text,date,text,int),
    public.ride_case(uuid,text,text) to authenticated;
grant execute on function public.shared_ride(text,boolean) to anon,authenticated;
commit;

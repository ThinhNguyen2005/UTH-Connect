-- ============================================================================
-- UTH Connect — Ghép xe (Ride-Sharing): schema lõi, index, RLS và Realtime
-- Migration: 20261231100000_ride_share_core.sql
-- ----------------------------------------------------------------------------
-- Bảng ride_posts chỉ lưu tọa độ làm mờ 200–300m (public_lat/lng).
-- Tọa độ chính xác, địa chỉ cụ thể, SĐT và biển số tách sang bảng
-- ride_post_private_details (RLS default-deny, chỉ mở qua RPC sau CONFIRMED).
-- Mọi thao tác ghi đi qua RPC security definer; client chỉ có quyền SELECT.
-- Idempotent: chạy lại an toàn trên Preview branch và local PGlite.
-- ============================================================================

begin;

-- 1. Schema nội bộ -----------------------------------------------------------
create schema if not exists private;
revoke all on schema private from public, anon, authenticated;

-- 2. Enum --------------------------------------------------------------------
do $$
begin
    if not exists (
        select 1 from pg_type t
        join pg_namespace n on n.oid = t.typnamespace
        where n.nspname = 'public' and t.typname = 'ride_role'
    ) then
        create type public.ride_role as enum ('DRIVER', 'PASSENGER');
    end if;

    if not exists (
        select 1 from pg_type t
        join pg_namespace n on n.oid = t.typnamespace
        where n.nspname = 'public' and t.typname = 'ride_direction'
    ) then
        create type public.ride_direction as enum ('TO_CAMPUS', 'FROM_CAMPUS', 'CAMPUS_TO_CAMPUS');
    end if;

    if not exists (
        select 1 from pg_type t
        join pg_namespace n on n.oid = t.typnamespace
        where n.nspname = 'public' and t.typname = 'ride_timing'
    ) then
        create type public.ride_timing as enum ('NOW', 'SCHEDULED');
    end if;

    if not exists (
        select 1 from pg_type t
        join pg_namespace n on n.oid = t.typnamespace
        where n.nspname = 'public' and t.typname = 'ride_cost'
    ) then
        create type public.ride_cost as enum ('FREE', 'SPLIT_FUEL');
    end if;

    if not exists (
        select 1 from pg_type t
        join pg_namespace n on n.oid = t.typnamespace
        where n.nspname = 'public' and t.typname = 'ride_vehicle'
    ) then
        create type public.ride_vehicle as enum ('MOTORBIKE', 'CAR');
    end if;

    if not exists (
        select 1 from pg_type t
        join pg_namespace n on n.oid = t.typnamespace
        where n.nspname = 'public' and t.typname = 'ride_post_status'
    ) then
        create type public.ride_post_status as enum ('OPEN', 'MATCHED', 'COMPLETED', 'CANCELLED', 'EXPIRED');
    end if;

    if not exists (
        select 1 from pg_type t
        join pg_namespace n on n.oid = t.typnamespace
        where n.nspname = 'public' and t.typname = 'ride_match_status'
    ) then
        create type public.ride_match_status as enum ('PENDING', 'CONFIRMED', 'REJECTED', 'CANCELLED', 'COMPLETED');
    end if;
end $$;

-- 3. Bảng --------------------------------------------------------------------
create table if not exists public.ride_posts (
    id uuid primary key default gen_random_uuid(),
    author_id uuid not null references public.profiles(id) on delete cascade,
    role public.ride_role not null,
    direction public.ride_direction not null,
    origin_campus text check (
        origin_campus is null
        or origin_campus in ('CS1_QUANG_TRUNG', 'CS2_THU_DUC', 'CS3_TO_KY')
    ),
    destination_campus text check (
        destination_campus is null
        or destination_campus in ('CS1_QUANG_TRUNG', 'CS2_THU_DUC', 'CS3_TO_KY')
    ),
    public_lat double precision not null check (public_lat between -90 and 90),
    public_lng double precision not null check (public_lng between -180 and 180),
    area_label text not null default '' check (length(area_label) <= 120),
    timing public.ride_timing not null,
    departure_at timestamptz not null,
    expires_at timestamptz not null,
    seats_total smallint not null default 1 check (seats_total between 1 and 4),
    seats_filled smallint not null default 0 check (seats_filled between 0 and seats_total),
    cost public.ride_cost not null default 'FREE',
    author_gender text not null check (author_gender in ('MALE', 'FEMALE')),
    gender_preference text not null default 'ANY' check (gender_preference in ('ANY', 'MALE', 'FEMALE')),
    vehicle public.ride_vehicle,
    has_spare_helmet boolean not null default false,
    note text not null default '' check (length(note) <= 300),
    status public.ride_post_status not null default 'OPEN',
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    constraint ride_posts_direction_campus_check check (
        (direction = 'TO_CAMPUS' and origin_campus is null and destination_campus is not null)
        or (direction = 'FROM_CAMPUS' and origin_campus is not null and destination_campus is null)
        or (
            direction = 'CAMPUS_TO_CAMPUS'
            and origin_campus is not null
            and destination_campus is not null
            and origin_campus <> destination_campus
        )
    ),
    constraint ride_posts_driver_vehicle_check check (role = 'PASSENGER' or vehicle is not null)
);

create table if not exists public.ride_post_private_details (
    post_id uuid primary key references public.ride_posts(id) on delete cascade,
    exact_lat double precision not null check (exact_lat between -90 and 90),
    exact_lng double precision not null check (exact_lng between -180 and 180),
    exact_address text not null default '' check (length(exact_address) <= 300),
    contact_phone text not null default '' check (length(contact_phone) <= 30),
    contact_zalo_enabled boolean not null default true,
    vehicle_plate text check (vehicle_plate is null or length(vehicle_plate) <= 20)
);

create table if not exists public.ride_matches (
    id uuid primary key default gen_random_uuid(),
    target_post_id uuid not null references public.ride_posts(id) on delete cascade,
    requester_id uuid not null references public.profiles(id) on delete cascade,
    requester_post_id uuid references public.ride_posts(id) on delete set null,
    seats_requested smallint not null default 1 check (seats_requested between 1 and 4),
    status public.ride_match_status not null default 'PENDING',
    cancelled_by uuid references public.profiles(id) on delete set null,
    cancel_reason text check (cancel_reason is null or length(cancel_reason) <= 300),
    confirmed_at timestamptz,
    completed_at timestamptz,
    chat_closes_at timestamptz,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table if not exists public.ride_messages (
    id uuid primary key default gen_random_uuid(),
    match_id uuid not null references public.ride_matches(id) on delete cascade,
    sender_id uuid not null references public.profiles(id) on delete cascade,
    content text not null check (length(btrim(content)) > 0 and length(content) <= 500),
    quick_reply_code text check (quick_reply_code is null or length(quick_reply_code) <= 40),
    created_at timestamptz not null default now()
);

create table if not exists public.ride_reports (
    id uuid primary key default gen_random_uuid(),
    reporter_id uuid not null references public.profiles(id) on delete cascade,
    reported_user_id uuid not null references public.profiles(id) on delete cascade,
    post_id uuid references public.ride_posts(id) on delete set null,
    match_id uuid references public.ride_matches(id) on delete set null,
    reason text not null check (
        reason in ('HARASSMENT', 'NO_SHOW', 'UNSAFE_DRIVING', 'FAKE_INFO', 'COMMERCIAL', 'OTHER')
    ),
    details text not null default '' check (length(details) <= 1000),
    status text not null default 'OPEN' check (status in ('OPEN', 'REVIEWED', 'DISMISSED')),
    admin_note text not null default '' check (length(admin_note) <= 1000),
    resolved_by uuid references public.profiles(id) on delete set null,
    resolved_at timestamptz,
    created_at timestamptz not null default now()
);

create table if not exists public.ride_user_blocks (
    blocker_id uuid not null references public.profiles(id) on delete cascade,
    blocked_id uuid not null references public.profiles(id) on delete cascade,
    created_at timestamptz not null default now(),
    primary key (blocker_id, blocked_id),
    check (blocker_id <> blocked_id)
);

-- 4. Index -------------------------------------------------------------------
create index if not exists ride_posts_browse_idx
    on public.ride_posts (status, direction, destination_campus, origin_campus, departure_at);
create index if not exists ride_posts_author_status_idx
    on public.ride_posts (author_id, status, departure_at);

create index if not exists ride_matches_requester_status_idx
    on public.ride_matches (requester_id, status);
create index if not exists ride_matches_target_status_idx
    on public.ride_matches (target_post_id, status);
create unique index if not exists ride_matches_active_uniq
    on public.ride_matches (target_post_id, requester_id)
    where status in ('PENDING', 'CONFIRMED');

create index if not exists ride_messages_match_created_idx
    on public.ride_messages (match_id, created_at);

create index if not exists ride_reports_status_created_idx
    on public.ride_reports (status, created_at desc);

create index if not exists ride_user_blocks_blocked_idx
    on public.ride_user_blocks (blocked_id, blocker_id);

-- 5. Helper RLS tránh recursion 42P17 ----------------------------------------
create or replace function public.ride_is_blocked_with(p_other_id uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
    select exists (
        select 1
        from public.ride_user_blocks b
        where (b.blocker_id = (select auth.uid()) and b.blocked_id = p_other_id)
           or (b.blocker_id = p_other_id and b.blocked_id = (select auth.uid()))
    );
$$;

create or replace function public.ride_is_post_match_participant(p_post_id uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
    select exists (
        select 1
        from public.ride_matches m
        join public.ride_posts tp on tp.id = m.target_post_id
        where (m.target_post_id = p_post_id or m.requester_post_id = p_post_id)
          and (m.requester_id = (select auth.uid()) or tp.author_id = (select auth.uid()))
    );
$$;

create or replace function public.ride_is_match_participant(p_match_id uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
    select exists (
        select 1
        from public.ride_matches m
        join public.ride_posts tp on tp.id = m.target_post_id
        where m.id = p_match_id
          and (m.requester_id = (select auth.uid()) or tp.author_id = (select auth.uid()))
    );
$$;

revoke all on function public.ride_is_blocked_with(uuid) from public, anon;
revoke all on function public.ride_is_post_match_participant(uuid) from public, anon;
revoke all on function public.ride_is_match_participant(uuid) from public, anon;
grant execute on function public.ride_is_blocked_with(uuid) to authenticated;
grant execute on function public.ride_is_post_match_participant(uuid) to authenticated;
grant execute on function public.ride_is_match_participant(uuid) to authenticated;

-- 6. RLS & Quyền bảng --------------------------------------------------------
alter table public.ride_posts enable row level security;
alter table public.ride_post_private_details enable row level security;
alter table public.ride_matches enable row level security;
alter table public.ride_messages enable row level security;
alter table public.ride_reports enable row level security;
alter table public.ride_user_blocks enable row level security;

revoke all on table
    public.ride_posts,
    public.ride_post_private_details,
    public.ride_matches,
    public.ride_messages,
    public.ride_reports,
    public.ride_user_blocks
from public, anon, authenticated;

-- Giữ SELECT grant để RLS trả 0 hàng cho bảng private thay vì lỗi permission,
-- còn INSERT/UPDATE/DELETE/TRUNCATE bị thu hồi hoàn toàn.
grant select on table
    public.ride_posts,
    public.ride_post_private_details,
    public.ride_matches,
    public.ride_messages,
    public.ride_reports,
    public.ride_user_blocks
to authenticated;

drop policy if exists ride_posts_select on public.ride_posts;
create policy ride_posts_select on public.ride_posts
    for select to authenticated
    using (
        author_id = (select auth.uid())
        or (select public.is_admin())
        or (
            not public.ride_is_blocked_with(author_id)
            and (
                status = 'OPEN'
                or public.ride_is_post_match_participant(id)
            )
        )
    );

-- ride_post_private_details cố ý KHÔNG có policy SELECT nào (default-deny).
drop policy if exists ride_post_private_details_select on public.ride_post_private_details;

drop policy if exists ride_matches_select on public.ride_matches;
create policy ride_matches_select on public.ride_matches
    for select to authenticated
    using (
        requester_id = (select auth.uid())
        or public.ride_is_match_participant(id)
        or (select public.is_admin())
    );

drop policy if exists ride_messages_select on public.ride_messages;
create policy ride_messages_select on public.ride_messages
    for select to authenticated
    using (
        public.ride_is_match_participant(match_id)
        or (select public.is_admin())
    );

drop policy if exists ride_reports_select on public.ride_reports;
create policy ride_reports_select on public.ride_reports
    for select to authenticated
    using (
        reporter_id = (select auth.uid())
        or (select public.is_admin())
    );

drop policy if exists ride_user_blocks_select on public.ride_user_blocks;
create policy ride_user_blocks_select on public.ride_user_blocks
    for select to authenticated
    using (blocker_id = (select auth.uid()));

-- 7. Realtime ----------------------------------------------------------------
do $$
begin
    if exists (select 1 from pg_publication where pubname = 'supabase_realtime') then
        if not exists (
            select 1 from pg_publication_tables
            where pubname = 'supabase_realtime'
              and schemaname = 'public'
              and tablename = 'ride_matches'
        ) then
            alter publication supabase_realtime add table public.ride_matches;
        end if;

        if not exists (
            select 1 from pg_publication_tables
            where pubname = 'supabase_realtime'
              and schemaname = 'public'
              and tablename = 'ride_messages'
        ) then
            alter publication supabase_realtime add table public.ride_messages;
        end if;
    end if;
end $$;

commit;

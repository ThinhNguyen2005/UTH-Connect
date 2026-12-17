-- ============================================================================
-- UTH Connect — Ghép trọ: lưu sẵn quãng đường đi xe ước tính (OSRM) trong DB
-- Migration: 20261216000000_housing_road_distance.sql
-- ----------------------------------------------------------------------------
-- Lưu `road_distance_m` một lần khi đăng/sửa tin có tọa độ thật để danh sách,
-- bộ lọc khoảng cách, sắp xếp và màn chi tiết dùng thống nhất quãng đường đi xe
-- thực tế mà không cần gọi OSRM lúc tải danh sách. NULL = tin chưa gắn tọa độ
-- thật hoặc chưa định tuyến được.
--
-- Trigger BEFORE INSERT OR UPDATE tự làm sạch `road_distance_m` về NULL nếu:
--   1. Tin không có tọa độ thật (0,0 hoặc trùng điểm chuẩn hiện tại/cũ của cơ sở).
--   2. Client cũ/Web UPDATE thay đổi campus hoặc tọa độ mà không gửi giá trị mới
--      cho `road_distance_m` (tránh giữ số km cũ sai lệch).
-- ============================================================================

begin;

alter table public.housing_posts
    add column if not exists road_distance_m integer;

do $$
begin
    if not exists (
        select 1 from pg_constraint
        where conname = 'housing_posts_road_distance_m_check'
            and conrelid = 'public.housing_posts'::regclass
    ) then
        alter table public.housing_posts
            add constraint housing_posts_road_distance_m_check
            check (road_distance_m is null or (road_distance_m > 0 and road_distance_m <= 200000));
    end if;
end $$;

create or replace function public.trg_housing_sanitize_road_distance()
returns trigger
language plpgsql
set search_path = ''
as $$
declare
    v_has_real_location boolean;
begin
    v_has_real_location :=
        new.latitude is not null
        and new.longitude is not null
        and (new.latitude <> 0 or new.longitude <> 0)
        and not (
            (new.latitude = 10.8049 and new.longitude = 106.7168)
            or (new.latitude = 10.7921 and new.longitude = 106.7317)
            or (new.latitude = 10.8657 and new.longitude = 106.6187)
            or (new.latitude = 10.8332 and new.longitude = 106.6533)
            or (new.latitude = 10.8698 and new.longitude = 106.7176)
            or (new.latitude = 10.8738 and new.longitude = 106.6369)
        );

    if not v_has_real_location then
        new.road_distance_m := null;
    elsif tg_op = 'UPDATE'
        and (
            new.campus is distinct from old.campus
            or new.latitude is distinct from old.latitude
            or new.longitude is distinct from old.longitude
        )
        and new.road_distance_m is not distinct from old.road_distance_m then
        new.road_distance_m := null;
    end if;

    return new;
end;
$$;

revoke all on function public.trg_housing_sanitize_road_distance() from public, anon, authenticated;

drop trigger if exists housing_sanitize_road_distance on public.housing_posts;
create trigger housing_sanitize_road_distance
    before insert or update on public.housing_posts
    for each row execute function public.trg_housing_sanitize_road_distance();

commit;

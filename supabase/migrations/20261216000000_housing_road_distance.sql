-- ============================================================================
-- UTH Connect — Ghép trọ: lưu sẵn quãng đường đi xe ước tính (OSRM) trong DB
-- Migration: 20261216000000_housing_road_distance.sql
-- ----------------------------------------------------------------------------
-- Lưu `road_distance_m` một lần khi đăng/sửa tin có tọa độ thật để danh sách,
-- bộ lọc khoảng cách, sắp xếp và màn chi tiết dùng thống nhất quãng đường đi xe
-- thực tế mà không cần gọi OSRM lúc tải danh sách. NULL = tin chưa gắn tọa độ
-- thật hoặc chưa định tuyến được.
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

commit;

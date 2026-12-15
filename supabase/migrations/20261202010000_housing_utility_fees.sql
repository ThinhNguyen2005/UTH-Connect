-- ============================================================================
-- UTH Connect — Ghép trọ: bổ sung chi phí điện, nước, dịch vụ (wifi, rác...)
-- Migration: 20261202010000_housing_utility_fees.sql
-- ============================================================================

begin;

alter table public.housing_posts
    add column if not exists electricity_price text not null default '',
    add column if not exists water_price text not null default '',
    add column if not exists service_fee text not null default '';

commit;

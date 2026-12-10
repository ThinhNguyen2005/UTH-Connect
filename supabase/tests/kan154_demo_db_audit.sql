-- KAN-154 READ ONLY. Run on confirmed demo/staging DB; whole-table inventory (NOT proof of 18 demo UUIDs).
select 'book_total' metric, count(*)::text value from public.book_listings
union all select 'book_available',count(*)::text from public.book_listings where status='AVAILABLE'
union all select 'book_sold',count(*)::text from public.book_listings where status='SOLD'
union all select 'book_exchange_bad_price',count(*)::text from public.book_listings where deal_type='EXCHANGE' and price_vnd is not null
union all select 'housing_total',count(*)::text from public.housing_posts
union all select 'housing_open',count(*)::text from public.housing_posts where status='OPEN'
union all select 'housing_pending',count(*)::text from public.housing_posts where status='PENDING'
union all select 'housing_invalid_coords',count(*)::text from public.housing_posts where latitude is null or longitude is null or latitude=0 or longitude=0
union all select 'housing_owner_active_overlimit',count(*)::text from (select author_id from public.housing_posts where status in ('OPEN','PENDING') group by author_id having count(*)>2) a
union all select 'prohibited_book_title',count(*)::text from public.book_listings where title ilike '%ygjj%' or title ilike '%lorem ipsum%'
union all select 'prohibited_housing_title',count(*)::text from public.housing_posts where title ilike '%cs1 uth%' or title ilike '%thích trọng nghĩa%' or title ilike '%lorem ipsum%';
-- JSON inspection survives an images/image_urls column mismatch; verify against DB's current contract.
select id,title,status,campus,address_label,latitude,longitude,
  case
    when jsonb_array_length(coalesce(to_jsonb(h)->'images','[]'::jsonb)) > 0
      then to_jsonb(h)->'images'
    else coalesce(to_jsonb(h)->'image_urls','[]'::jsonb)
  end as housing_images,
  to_jsonb(h)->>'electricity_price' as electricity_price,
  to_jsonb(h)->>'water_price' as water_price
from public.housing_posts h order by created_at desc;
select id,title,subject,deal_type,price_vnd,status,image_path from public.book_listings order by created_at desc;

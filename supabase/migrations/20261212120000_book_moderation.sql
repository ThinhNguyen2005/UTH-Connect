-- Moderation is separate from the seller's AVAILABLE/SOLD transaction status.
alter table public.book_listings add column if not exists is_hidden boolean not null default false;

drop policy if exists book_listings_read on public.book_listings;
create policy book_listings_read on public.book_listings for select to authenticated
  using (not is_hidden or (select public.is_admin()));

create table if not exists public.book_moderation_log (
  id bigint generated always as identity primary key,
  listing_id uuid not null,
  actor_id uuid not null,
  action text not null check (action in ('HIDE', 'RESTORE', 'MARK_SOLD', 'MARK_AVAILABLE')),
  created_at timestamptz not null default now()
);
alter table public.book_moderation_log enable row level security;
revoke all on public.book_moderation_log from public, anon, authenticated;
grant select on public.book_moderation_log to authenticated;
create policy book_moderation_log_admin_read on public.book_moderation_log for select to authenticated
  using ((select public.is_admin()));

create or replace function public.admin_moderate_book(p_listing_id uuid, p_action text)
returns void language plpgsql security definer set search_path = pg_catalog, public as $$
declare
  v_actor uuid := auth.uid();
  v_listing public.book_listings%rowtype;
begin
  if v_actor is null or not coalesce(public.is_admin(), false) then
    raise exception 'admin_required' using errcode = '42501';
  end if;
  if p_action is null or p_action not in ('HIDE', 'RESTORE', 'MARK_SOLD', 'MARK_AVAILABLE') then
    raise exception 'invalid_action' using errcode = '22023';
  end if;
  select * into v_listing from public.book_listings where id = p_listing_id for update;
  if not found then raise exception 'listing_not_found' using errcode = 'P0002'; end if;
  if (p_action = 'HIDE' and v_listing.is_hidden)
    or (p_action = 'RESTORE' and not v_listing.is_hidden)
    or (p_action = 'MARK_SOLD' and v_listing.status = 'SOLD')
    or (p_action = 'MARK_AVAILABLE' and v_listing.status = 'AVAILABLE') then
    raise exception 'listing_state_changed' using errcode = '40001';
  end if;
  update public.book_listings set
    is_hidden = case when p_action = 'HIDE' then true when p_action = 'RESTORE' then false else is_hidden end,
    status = case when p_action = 'MARK_SOLD' then 'SOLD' when p_action = 'MARK_AVAILABLE' then 'AVAILABLE' else status end,
    updated_at = now()
  where id = p_listing_id;
  insert into public.book_moderation_log(listing_id, actor_id, action) values (p_listing_id, v_actor, p_action);
end;
$$;
revoke all on function public.admin_moderate_book(uuid, text) from public, anon, authenticated;
grant execute on function public.admin_moderate_book(uuid, text) to authenticated;

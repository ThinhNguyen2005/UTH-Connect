begin;

alter table public.lost_found_items
  add column if not exists is_hidden boolean not null default false;

grant update (is_hidden) on public.lost_found_items to authenticated;

create index if not exists idx_lost_found_visibility_created
  on public.lost_found_items (is_hidden, created_at desc);

drop policy if exists "lost_found_select_all" on public.lost_found_items;
create policy "lost_found_select_all"
  on public.lost_found_items
  for select
  using (not is_hidden);

drop policy if exists lost_found_owner_admin_hidden_read on public.lost_found_items;
create policy lost_found_owner_admin_hidden_read
  on public.lost_found_items
  for select to authenticated
  using (user_id = (select auth.uid()) or (select public.is_admin()));

drop policy if exists "lost_found_insert_all" on public.lost_found_items;
create policy "lost_found_insert_all"
  on public.lost_found_items
  for insert to authenticated
  with check (user_id = (select auth.uid()) and not is_hidden);

drop policy if exists "lost_found_update_all" on public.lost_found_items;
create policy "lost_found_update_all"
  on public.lost_found_items
  for update to authenticated
  using (user_id = (select auth.uid()) or (select public.is_admin()))
  with check (user_id = (select auth.uid()) or (select public.is_admin()));

drop policy if exists "lost_found_delete_all" on public.lost_found_items;
create policy "lost_found_delete_all"
  on public.lost_found_items
  for delete to authenticated
  using (user_id = (select auth.uid()) or (select public.is_admin()));

create or replace function public.protect_lost_found_moderation_fields()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  if new.user_id is distinct from old.user_id and not (select public.is_admin()) then
    raise exception 'Only administrators may change lost and found ownership'
      using errcode = '42501';
  end if;

  if new.is_hidden is distinct from old.is_hidden and not (select public.is_admin()) then
    raise exception 'Only administrators may change lost and found visibility'
      using errcode = '42501';
  end if;

  return new;
end;
$$;

drop trigger if exists protect_lost_found_moderation_fields on public.lost_found_items;
create trigger protect_lost_found_moderation_fields
  before update of user_id, is_hidden on public.lost_found_items
  for each row execute function public.protect_lost_found_moderation_fields();

revoke all on function public.protect_lost_found_moderation_fields() from public, anon, authenticated;

drop policy if exists lost_found_storage_admin_delete on storage.objects;
create policy lost_found_storage_admin_delete
  on storage.objects for delete to authenticated
  using (bucket_id = 'lost-found' and (select public.is_admin()));

commit;

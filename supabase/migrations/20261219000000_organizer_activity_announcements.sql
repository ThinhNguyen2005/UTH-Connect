-- Organizers may publish campus-wide activity notices only.
alter policy notifications_insert on public.notifications
  with check (
    (select public.is_admin())
    or (select public.is_lecturer())
    or (
      exists (
        select 1 from public.profiles p
        where p.id = (select auth.uid()) and p.role::text = 'organizer'
      )
      and user_id is null
      and recipient_id is null
      and category = 'ACTIVITIES'
      and is_pinned is false
      and type = 'SYSTEM'
      and target_id is null
      and is_read is false
    )
  );

create policy media_uploads_announcement_cover_insert_organizer on storage.objects
  for insert to authenticated
  with check (
    bucket_id = 'media_uploads'
    and (storage.foldername(name))[1] = (select auth.uid())::text
    and name ~ '^[^/]+/announcement-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\.webp$'
    and exists (
      select 1 from public.profiles p
      where p.id = (select auth.uid()) and p.role::text = 'organizer'
    )
  );

create policy media_uploads_unused_announcement_cover_delete_organizer on storage.objects
  for delete to authenticated
  using (
    bucket_id = 'media_uploads'
    and owner_id = (select auth.uid())::text
    and (storage.foldername(name))[1] = (select auth.uid())::text
    and name ~ '^[^/]+/announcement-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\.webp$'
    and exists (
      select 1 from public.profiles p
      where p.id = (select auth.uid()) and p.role::text = 'organizer'
    )
    and not exists (
      select 1 from public.notifications n
      where n.id = substring(storage.objects.name from '/announcement-([0-9a-f-]{36})\.webp$')::uuid
    )
  );

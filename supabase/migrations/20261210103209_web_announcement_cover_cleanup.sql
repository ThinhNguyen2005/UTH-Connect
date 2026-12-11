begin;

-- Keep Web announcement covers identifiable without enabling deletion of shared event media.
create policy media_uploads_announcement_cover_insert on storage.objects
  for insert to authenticated
  with check (
    bucket_id = 'media_uploads'
    and (storage.foldername(name))[1] = (select auth.uid())::text
    and name ~ '^[^/]+/announcement-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\.webp$'
    and (select public.is_admin() or public.is_lecturer())
  );

create policy media_uploads_unused_announcement_cover_delete on storage.objects
  for delete to authenticated
  using (
    bucket_id = 'media_uploads'
    and owner_id = (select auth.uid())::text
    and (select public.is_admin() or public.is_lecturer())
    and (storage.foldername(name))[1] = (select auth.uid())::text
    and name ~ '^[^/]+/announcement-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\.webp$'
    and not exists (
      select 1 from public.notifications n
      where n.id = substring(
        storage.objects.name from '/announcement-([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})\.webp$'
      )::uuid
    )
  );

commit;

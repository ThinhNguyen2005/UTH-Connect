alter table public.reels_videos
  add column if not exists direct_video_url text
  constraint reels_direct_video_url_https
  check (
    direct_video_url is null
    or direct_video_url ~ '^https://[A-Za-z0-9._~:/?#\[\]@!$&''()*+,;=%-]+$'
  );

grant insert (
  youtube_video_id, title, description, author_name, campus,
  aspect_ratio, is_published, sort_order, created_by, direct_video_url
) on public.reels_videos to authenticated;

grant update (
  youtube_video_id, title, description, author_name, campus,
  aspect_ratio, is_published, sort_order, direct_video_url
) on public.reels_videos to authenticated;

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('reels', 'reels', true, 52428800, array['video/mp4', 'video/webm'])
on conflict (id) do update
set public = excluded.public,
    file_size_limit = excluded.file_size_limit,
    allowed_mime_types = excluded.allowed_mime_types;

create policy reels_storage_public_read
  on storage.objects for select to public
  using (bucket_id = 'reels');

create policy reels_storage_admin_insert
  on storage.objects for insert to authenticated
  with check (bucket_id = 'reels' and public.is_admin());

create policy reels_storage_admin_update
  on storage.objects for update to authenticated
  using (bucket_id = 'reels' and public.is_admin())
  with check (bucket_id = 'reels' and public.is_admin());

create policy reels_storage_admin_delete
  on storage.objects for delete to authenticated
  using (bucket_id = 'reels' and public.is_admin());

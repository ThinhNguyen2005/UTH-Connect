-- Optional LOCAL/TEST demo catalogue of embeddable 9:16 YouTube Shorts.
-- Metadata (title, channel name, channel avatar) is auto-resolved from YouTube by youtube_video_id.
insert into public.reels_videos (
 id, youtube_video_id, aspect_ratio, is_published, sort_order
) values
 ('11111111-1111-1111-1111-111111111111', 'naeaYcV18wc', '9:16', true, 1),
 ('22222222-2222-2222-2222-222222222222', 'wb8-3c1F57A', '9:16', true, 2),
 ('33333333-3333-3333-3333-333333333333', 'AzbOuE8u090', '9:16', true, 3),
 ('44444444-4444-4444-4444-444444444444', 'wh4Mn3fpJrE', '9:16', true, 4)
on conflict (youtube_video_id) do update
set
 title = '',
 description = '',
 author_name = '',
 aspect_ratio = excluded.aspect_ratio,
 is_published = excluded.is_published,
 sort_order = excluded.sort_order;

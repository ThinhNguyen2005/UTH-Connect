-- Optional LOCAL/TEST demo catalogue; never identifies these public videos as UTH content.
-- Draft until a reviewer verifies playback and suitability in the target environment.
insert into public.reels_videos (
 id, youtube_video_id, title, description, author_name, aspect_ratio, is_published, sort_order
) values
 ('11111111-1111-1111-1111-111111111111', 'M7lc1UVf-VE', 'YouTube Developers Live: Embedded Web Player Customization', 'Public API demonstration; not UTH content.', 'Google for Developers', '16:9', false, 1),
 ('22222222-2222-2222-2222-222222222222', 'aqz-KE-bpKQ', 'Big Buck Bunny', 'Open animation demo; not UTH content. Verify embedding before publishing.', 'Blender', '16:9', false, 2),
 ('33333333-3333-3333-3333-333333333333', 'jNQXAC9IVRw', 'Me at the zoo', 'Public short video demo; not UTH content. Verify embedding before publishing.', 'jawed', '16:9', false, 3)
on conflict (youtube_video_id) do nothing;

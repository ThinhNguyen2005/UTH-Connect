alter table public.reels_videos
    alter column title set default '';

alter table public.reels_videos
    drop constraint if exists reels_videos_title_check;

alter table public.reels_videos
    add constraint reels_videos_title_check check (char_length(title) <= 200);

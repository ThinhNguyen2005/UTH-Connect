alter table public.notifications add column if not exists target_id uuid;

comment on column public.notifications.target_id is
  'Housing post ID for HOUSING_APPROVED and HOUSING_REJECTED, or event ID for EVENT_REMINDER.';

create schema if not exists private;
revoke all on schema private from public, anon, authenticated;

create or replace function private.notify_housing_moderation()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  insert into public.notifications (recipient_id, user_id, title, content, type, target_id)
  values (
    new.author_id,
    new.author_id,
    case new.status
      when 'OPEN' then 'Tin trọ đã được duyệt'
      else 'Tin trọ cần cập nhật'
    end,
    case new.status
      when 'OPEN' then new.title
      else coalesce(nullif(btrim(new.rejection_reason), ''), new.title)
    end,
    case new.status
      when 'OPEN' then 'HOUSING_APPROVED'
      else 'HOUSING_REJECTED'
    end,
    new.id
  );
  return new;
end
$$;

revoke execute on function private.notify_housing_moderation() from public, anon, authenticated;

drop trigger if exists notify_housing_moderation on public.housing_posts;
create trigger notify_housing_moderation
  after update of status on public.housing_posts
  for each row
  when (old.status = 'PENDING' and new.status in ('OPEN', 'REJECTED'))
  execute function private.notify_housing_moderation();

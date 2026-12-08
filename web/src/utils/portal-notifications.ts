import { useEffect, useState } from "react";
import type { NotificationListItem } from "@/types/notifications";
import { supabaseBrowserClient } from "@/utils/supabase-client";

export type NotificationAudience = "general" | "personal" | "other";
type SourceTable = "notifications" | "notification_inbox";

type NotificationContent = Pick<NotificationListItem, "id" | "title" | "summary" | "category" | "author" | "published_at"> & {
  content: string;
};

type SourceNotice = NotificationContent & {
  user_id: string | null;
  recipient_id: string | null;
  is_read: boolean;
  is_pinned: boolean;
};

type InboxRow = NotificationContent & {
  source_table: string;
  source_id: string;
  read_at: string | null;
};

export type PortalNotification = NotificationContent & {
  table: SourceTable;
  audience: NotificationAudience;
  isRead: boolean;
  isPinned: boolean;
};

const CONTENT_COLUMNS = "id,title,summary,content,category,author,published_at";
const PAGE_SIZE = 500;
const MAX_PAGES = 100;
const SOURCE_ID_BATCH_SIZE = 100;
export const notificationBadgeKey = (userId: string | null) => ["portal-notification-badge", userId] as const;
export const notificationInboxKey = (userId: string | null) => ["portal-notification-inbox", userId] as const;
export const notificationKey = (table: SourceTable, id: string) => `${table}:${id}`;

export function useNotificationAccount() {
  const [userId, setUserId] = useState<string | null | undefined>(undefined);

  useEffect(() => {
    const { data: { subscription } } = supabaseBrowserClient.auth.onAuthStateChange((_, session) => {
      setUserId(session && !session.user.is_anonymous ? session.user.id : null);
    });
    return () => subscription.unsubscribe();
  }, []);

  return userId;
}

async function accountAuthorization(userId: string) {
  const { data: { session }, error } = await supabaseBrowserClient.auth.getSession();
  if (error) throw error;
  if (!session || session.user.id !== userId || session.user.is_anonymous) {
    throw new Error("Phiên đăng nhập đã thay đổi.");
  }
  return `Bearer ${session.access_token}`;
}

export async function loadUnreadNotificationCount(userId: string, signal?: AbortSignal) {
  const authorization = await accountAuthorization(userId);
  const query = supabaseBrowserClient.rpc("count_unread_user_notifications")
    .setHeader("Authorization", authorization);
  const { data, error } = await (signal ? query.abortSignal(signal) : query);
  if (error) throw error;
  const unread = Number(data) || 0;
  if (unread === 0) return 0;
  // Staff RLS can expose scheduled notices to the shared badge RPC.
  const scheduled = await countUnreadScheduledNotices(userId, authorization, signal);
  return Math.max(0, unread - scheduled);
}

async function countUnreadScheduledNotices(userId: string, authorization: string, signal?: AbortSignal) {
  const scheduled = await readPages<Pick<SourceNotice, "id" | "user_id" | "recipient_id">>((from, to) => {
    const query = supabaseBrowserClient.from("notifications").select("id,user_id,recipient_id")
      .gt("published_at", "now")
      .or(`and(user_id.is.null,recipient_id.is.null),and(is_read.is.false,or(user_id.eq.${userId},recipient_id.eq.${userId}))`)
      .order("id").range(from, to).setHeader("Authorization", authorization);
    return signal ? query.abortSignal(signal) : query;
  });

  let count = 0;
  for (let from = 0; from < scheduled.length; from += SOURCE_ID_BATCH_SIZE) {
    const batch = scheduled.slice(from, from + SOURCE_ID_BATCH_SIZE);
    const ids = batch.map(({ id }) => id);
    const campusIds = new Set(batch.filter(({ user_id, recipient_id }) => user_id === null && recipient_id === null)
      .map(({ id }) => id));
    const copiesQuery = supabaseBrowserClient.from("notification_inbox").select("source_id")
      .eq("recipient_id", userId).eq("source_table", "notifications").in("source_id", ids)
      .setHeader("Authorization", authorization);
    const dismissalsQuery = supabaseBrowserClient.from("notification_dismissals").select("source_id")
      .eq("user_id", userId).eq("source_table", "notifications").in("source_id", ids)
      .setHeader("Authorization", authorization);
    const readsQuery = supabaseBrowserClient.from("notification_read_states").select("notification_id")
      .eq("user_id", userId).in("notification_id", ids).setHeader("Authorization", authorization);
    const [copies, dismissals, reads] = await Promise.all([
      signal ? copiesQuery.abortSignal(signal) : copiesQuery,
      signal ? dismissalsQuery.abortSignal(signal) : dismissalsQuery,
      signal ? readsQuery.abortSignal(signal) : readsQuery,
    ]);
    const error = copies.error ?? dismissals.error ?? reads.error;
    if (error) throw error;
    const excluded = new Set([
      ...(copies.data ?? []).map(({ source_id }) => source_id),
      ...(dismissals.data ?? []).map(({ source_id }) => source_id),
      ...(reads.data ?? []).map(({ notification_id }) => notification_id).filter((id) => campusIds.has(id)),
    ]);
    count += ids.filter((id) => !excluded.has(id)).length;
  }
  return count;
}

async function readPages<T>(read: (from: number, to: number) => PromiseLike<{
  data: T[] | null;
  error: unknown;
}>): Promise<T[]> {
  const items: T[] = [];
  for (let page = 0; page < MAX_PAGES; page++) {
    const from = items.length;
    const { data, error } = await read(from, from + PAGE_SIZE - 1);
    if (error) throw error;
    if (!data?.length) return items;
    items.push(...data);
  }
  throw new Error("Danh sách thông báo vượt quá giới hạn tải.");
}

function toPortalNotifications(
  sources: SourceNotice[],
  inbox: InboxRow[],
  dismissed: Set<string>,
  readCampus: Set<string>,
): PortalNotification[] {
  const sourceById = new Map(sources.map((row) => [row.id, row]));
  const copiedSourceIds = new Set(inbox.filter((row) => row.source_table === "notifications").map((row) => row.source_id));
  const audience = (source: SourceNotice): NotificationAudience =>
    source.user_id === null && source.recipient_id === null ? "general" : "personal";
  const sourceRead = (source: SourceNotice) =>
    audience(source) === "general" ? readCampus.has(source.id) : source.is_read;
  const direct: PortalNotification[] = sources.flatMap((source) => {
    if (copiedSourceIds.has(source.id) || dismissed.has(notificationKey("notifications", source.id))) return [];
    return [{ ...source, table: "notifications", audience: audience(source), isRead: sourceRead(source), isPinned: source.is_pinned }];
  });

  const delivered: PortalNotification[] = inbox.flatMap((row) => {
    if (dismissed.has(notificationKey("notification_inbox", row.id))) return [];
    const sourceIsNotice = row.source_table === "notifications";
    if (sourceIsNotice && dismissed.has(notificationKey("notifications", row.source_id))) return [];
    const source = sourceIsNotice ? sourceById.get(row.source_id) : undefined;
    const isBroadcast = row.source_table === "events" || row.source_table === "housing_posts";
    // The delivery is still owned by this account even when the source is no longer visible.
    return [{
      ...(source ?? row),
      id: row.id,
      table: "notification_inbox",
      audience: source ? audience(source) : isBroadcast ? "general" : "other",
      isRead: row.read_at !== null || (source ? sourceRead(source) : false),
      isPinned: source?.is_pinned ?? false,
    }];
  });

  return [...direct, ...delivered].sort((a, b) =>
    Number(b.isPinned) - Number(a.isPinned) || Date.parse(b.published_at) - Date.parse(a.published_at),
  );
}

export async function loadPortalNotifications(userId: string | null, signal?: AbortSignal) {
  const authorization = userId ? await accountAuthorization(userId) : null;
  const own = userId ? `user_id.eq.${userId},recipient_id.eq.${userId}` : null;
  const sourceNotices = readPages<SourceNotice>((from, to) => {
    let query = supabaseBrowserClient.from("notifications")
      .select(`${CONTENT_COLUMNS},user_id,recipient_id,is_read,is_pinned`)
      .lte("published_at", "now").order("id").range(from, to);
    query = own ? query.or(`and(user_id.is.null,recipient_id.is.null),${own}`)
      : query.is("user_id", null).is("recipient_id", null);
    if (authorization) query.setHeader("Authorization", authorization);
    return (signal ? query.abortSignal(signal) : query).returns<SourceNotice[]>();
  });
  if (!authorization || !userId) {
    return toPortalNotifications(await sourceNotices, [], new Set(), new Set());
  }

  const [sources, inbox, dismissals, readStates] = await Promise.all([
    sourceNotices,
    readPages<InboxRow>((from, to) => {
      const query = supabaseBrowserClient.from("notification_inbox")
        .select(`${CONTENT_COLUMNS},source_table,source_id,read_at`)
        .eq("recipient_id", userId).order("id").range(from, to).setHeader("Authorization", authorization);
      return (signal ? query.abortSignal(signal) : query).returns<InboxRow[]>();
    }),
    readPages<{ source_table: SourceTable; source_id: string }>((from, to) => {
      const query = supabaseBrowserClient.from("notification_dismissals").select("source_table,source_id")
        .eq("user_id", userId).order("source_table").order("source_id").range(from, to)
        .setHeader("Authorization", authorization);
      return signal ? query.abortSignal(signal) : query;
    }),
    readPages<{ notification_id: string }>((from, to) => {
      const query = supabaseBrowserClient.from("notification_read_states").select("notification_id")
        .eq("user_id", userId).order("notification_id").range(from, to).setHeader("Authorization", authorization);
      return signal ? query.abortSignal(signal) : query;
    }),
  ]);
  return toPortalNotifications(
    sources,
    inbox,
    new Set(dismissals.map((row) => notificationKey(row.source_table, row.source_id))),
    new Set(readStates.map((row) => row.notification_id)),
  );
}

export async function markPortalNotificationRead(userId: string, item: PortalNotification) {
  const authorization = await accountAuthorization(userId);
  if (item.table === "notification_inbox") {
    const { error } = await supabaseBrowserClient.from("notification_inbox")
      .update({ read_at: new Date().toISOString() }).eq("recipient_id", userId).eq("id", item.id)
      .is("read_at", null).setHeader("Authorization", authorization);
    if (error) throw error;
  } else if (item.audience === "general") {
    const { error } = await supabaseBrowserClient.rpc("mark_campus_notifications_read", { p_notification_ids: [item.id] })
      .setHeader("Authorization", authorization);
    if (error) throw error;
  } else {
    const { error } = await supabaseBrowserClient.from("notifications").update({ is_read: true })
      .eq("id", item.id).eq("is_read", false).or(`user_id.eq.${userId},recipient_id.eq.${userId}`)
      .setHeader("Authorization", authorization);
    if (error) throw error;
  }
}

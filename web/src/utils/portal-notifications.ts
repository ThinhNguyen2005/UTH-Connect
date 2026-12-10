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
  image_url: string | null;
  attachment_url: string | null;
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
  sourceId: string | null;
  coverUrl: string | null;
  attachmentUrl: string | null;
};

const CONTENT_COLUMNS = "id,title,summary,content,category,author,published_at";
const SOURCE_COLUMNS = CONTENT_COLUMNS + ",user_id,recipient_id,is_read,is_pinned,image_url,attachment_url";
const INBOX_COLUMNS = CONTENT_COLUMNS + ",source_table,source_id,read_at";
export const latestAnnouncementsKey = ["latest-campus-announcements"] as const;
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
    return [{
      ...source, table: "notifications", audience: audience(source), isRead: sourceRead(source),
      isPinned: source.is_pinned, sourceId: source.id, coverUrl: source.image_url, attachmentUrl: source.attachment_url,
    }];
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
      sourceId: source?.id ?? null,
      coverUrl: source?.image_url ?? null,
      attachmentUrl: source?.attachment_url ?? null,
    }];
  });

  return [...direct, ...delivered].sort((a, b) =>
    Number(b.isPinned) - Number(a.isPinned) || Date.parse(b.published_at) - Date.parse(a.published_at),
  );
}

type PageFilters = { audience: NotificationAudience; category: string; search: string };
type Cursor = { id: string; publishedAt: string; pinned: boolean };
type StreamPosition = Cursor | null | "end";
type PagePosition = { source: StreamPosition; delivery: StreamPosition };
type StreamRow = { item: PortalNotification; cursor: Cursor };
export type PortalNotificationPage = { items: PortalNotification[]; next: PagePosition | undefined };
const VISIBLE_PAGE_SIZE = 12;

function cursorCondition(cursor: Cursor) {
  const time = "\"" + cursor.publishedAt + "\"";
  return "published_at.lt." + time + ",and(published_at.eq." + time + ",id.lt." + cursor.id + ")";
}

function searchCondition(search: string) {
  const literal = search.trim().slice(0, 160).replace(/[\\%_*]/g, (character) => "\\" + character);
  const quoted = "\"%" + literal.replace(/["\\]/g, (character) => "\\" + character) + "%\"";
  return ["title", "summary", "content"].map((column) => column + ".ilike." + quoted).join(",");
}

function compareItems(a: PortalNotification, b: PortalNotification) {
  return Number(b.isPinned) - Number(a.isPinned) || Date.parse(b.published_at) - Date.parse(a.published_at);
}

async function collectStream<T>(
  initial: StreamPosition,
  read: (after: Cursor | null) => Promise<{ entries: T[]; visible: PortalNotification[] }>,
  cursorFor: (entry: T) => Cursor,
) {
  const rows: StreamRow[] = [];
  let position = initial;
  while (position !== "end" && rows.length <= VISIBLE_PAGE_SIZE) {
    const { entries, visible } = await read(position);
    const bySource = new Map(visible.map((item) => [item.sourceId ?? item.id, item]));
    for (const entry of entries) {
      const cursor = cursorFor(entry);
      const item = bySource.get(cursor.id);
      if (item) rows.push({ item, cursor });
    }
    position = entries.length < VISIBLE_PAGE_SIZE ? "end" : cursorFor(entries[entries.length - 1]);
  }
  return { rows, position };
}

async function hydrateSourcePage(
  entries: SourceNotice[],
  userId: string | null,
  authorization: string | null,
  signal?: AbortSignal,
) {
  if (!userId || !authorization || entries.length === 0) {
    return toPortalNotifications(entries, [], new Set(), new Set());
  }
  const ids = entries.map(({ id }) => id);
  const copiesQuery = supabaseBrowserClient.from("notification_inbox").select(INBOX_COLUMNS)
    .eq("recipient_id", userId).eq("source_table", "notifications").in("source_id", ids)
    .setHeader("Authorization", authorization);
  const readsQuery = supabaseBrowserClient.from("notification_read_states").select("notification_id")
    .eq("user_id", userId).in("notification_id", ids).setHeader("Authorization", authorization);
  const [copies, reads] = await Promise.all([
    (signal ? copiesQuery.abortSignal(signal) : copiesQuery).returns<InboxRow[]>(),
    signal ? readsQuery.abortSignal(signal) : readsQuery,
  ]);
  if (copies.error || reads.error) throw copies.error ?? reads.error;
  const dismissed = await loadPageDismissals(userId, authorization, [
    ...ids, ...(copies.data ?? []).map(({ id }) => id),
  ], signal);
  return toPortalNotifications(entries, copies.data ?? [], dismissed, new Set((reads.data ?? []).map((row) => row.notification_id)));
}

async function loadPageDismissals(userId: string, authorization: string, ids: string[], signal?: AbortSignal) {
  if (!ids.length) return new Set<string>();
  const query = supabaseBrowserClient.from("notification_dismissals").select("source_table,source_id")
    .eq("user_id", userId).in("source_id", ids).setHeader("Authorization", authorization);
  const { data, error } = await (signal ? query.abortSignal(signal) : query)
    .returns<Array<{ source_table: SourceTable; source_id: string }>>();
  if (error) throw error;
  return new Set((data ?? []).map((row) => notificationKey(row.source_table, row.source_id)));
}

async function readSourceBatch(
  filters: PageFilters, cursor: Cursor | null, userId: string | null, authorization: string | null, signal?: AbortSignal,
) {
  let query = supabaseBrowserClient.from("notifications").select(SOURCE_COLUMNS).lte("published_at", "now")
    .order("is_pinned", { ascending: false }).order("published_at", { ascending: false })
    .order("id", { ascending: false }).limit(VISIBLE_PAGE_SIZE);
  if (filters.audience === "personal" && userId) {
    query = query.or("user_id.eq." + userId + ",recipient_id.eq." + userId);
  } else {
    query = query.is("user_id", null).is("recipient_id", null);
  }
  if (filters.category !== "ALL") query = query.eq("category", filters.category);
  if (filters.search) query = query.or(searchCondition(filters.search));
  if (cursor) {
    const same = "and(is_pinned.eq." + cursor.pinned + ",or(" + cursorCondition(cursor) + "))";
    query = query.or(cursor.pinned ? "is_pinned.eq.false," + same : same);
  }
  if (authorization) query = query.setHeader("Authorization", authorization);
  const { data, error } = await (signal ? query.abortSignal(signal) : query).returns<SourceNotice[]>();
  if (error) throw error;
  const entries = data ?? [];
  return { entries, visible: await hydrateSourcePage(entries, userId, authorization, signal) };
}

async function readDeliveryBatch(
  filters: PageFilters, cursor: Cursor | null, userId: string, authorization: string, signal?: AbortSignal,
) {
  let query = supabaseBrowserClient.from("notification_inbox").select(INBOX_COLUMNS)
    .eq("recipient_id", userId).setHeader("Authorization", authorization)
    .order("published_at", { ascending: false }).order("id", { ascending: false }).limit(VISIBLE_PAGE_SIZE);
  query = filters.audience === "general"
    ? query.in("source_table", ["events", "housing_posts"])
    : query.not("source_table", "in", "(events,housing_posts)");
  if (filters.category !== "ALL") query = query.eq("category", filters.category);
  if (filters.search) query = query.or(searchCondition(filters.search));
  if (cursor) query = query.or(cursorCondition(cursor));
  const { data, error } = await (signal ? query.abortSignal(signal) : query).returns<InboxRow[]>();
  if (error) throw error;
  const entries = data ?? [];
  const sourceIds = [...new Set(entries.filter((row) => row.source_table === "notifications").map((row) => row.source_id))];
  let deliveryOnly = entries;
  if (sourceIds.length > 0) {
    const sourceQuery = supabaseBrowserClient.from("notifications").select("id").in("id", sourceIds)
      .lte("published_at", "now")
      .or("and(user_id.is.null,recipient_id.is.null),user_id.eq." + userId + ",recipient_id.eq." + userId)
      .setHeader("Authorization", authorization);
    const sources = await (signal ? sourceQuery.abortSignal(signal) : sourceQuery);
    if (sources.error) throw sources.error;
    const known = new Set((sources.data ?? []).map(({ id }) => id));
    deliveryOnly = entries.filter((row) => row.source_table !== "notifications" || !known.has(row.source_id));
  }
  const dismissed = await loadPageDismissals(userId, authorization, [
    ...deliveryOnly.map(({ id }) => id), ...sourceIds,
  ], signal);
  return { entries, visible: toPortalNotifications([], deliveryOnly, dismissed, new Set()) };
}

export async function loadPortalNotificationPage(
  userId: string | null,
  filters: PageFilters,
  position?: PagePosition,
  signal?: AbortSignal,
): Promise<PortalNotificationPage> {
  const authorization = userId ? await accountAuthorization(userId) : null;
  const hasSource = filters.audience === "general" || (filters.audience === "personal" && userId !== null);
  const [source, delivery] = await Promise.all([
    collectStream(
      hasSource ? position?.source ?? null : "end",
      (after) => readSourceBatch(filters, after, userId, authorization, signal),
      (row) => ({ id: row.id, publishedAt: row.published_at, pinned: row.is_pinned }),
    ),
    userId && authorization && filters.audience !== "personal"
      ? collectStream(
        position?.delivery ?? null,
        (after) => readDeliveryBatch(filters, after, userId, authorization, signal),
        (row) => ({ id: row.id, publishedAt: row.published_at, pinned: false }),
      )
      : { rows: [], position: "end" as const },
  ]);
  const items: PortalNotification[] = [];
  let s = 0;
  let d = 0;
  while (items.length < VISIBLE_PAGE_SIZE && (s < source.rows.length || d < delivery.rows.length)) {
    const a = source.rows[s];
    const b = delivery.rows[d];
    if (a && (!b || compareItems(a.item, b.item) <= 0)) {
      items.push(a.item);
      s++;
    } else {
      items.push(b.item);
      d++;
    }
  }
  const next: PagePosition = {
    source: s === source.rows.length ? source.position : source.rows[s - 1]?.cursor ?? position?.source ?? null,
    delivery: d === delivery.rows.length ? delivery.position : delivery.rows[d - 1]?.cursor ?? position?.delivery ?? null,
  };
  return { items, next: next.source === "end" && next.delivery === "end" ? undefined : next };
}

export async function loadCampusNotification(id: string, userId: string | null, signal?: AbortSignal) {
  if (!/^[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}$/i.test(id)) return null;
  const authorization = userId ? await accountAuthorization(userId) : null;
  let query = supabaseBrowserClient.from("notifications").select(SOURCE_COLUMNS)
    .eq("id", id).is("user_id", null).is("recipient_id", null).lte("published_at", "now").limit(1);
  if (authorization) query = query.setHeader("Authorization", authorization);
  const { data, error } = await (signal ? query.abortSignal(signal) : query).returns<SourceNotice[]>();
  if (error) throw error;
  return (await hydrateSourcePage(data ?? [], userId, authorization, signal))[0] ?? null;
}

export async function setCampusNotificationPinned(userId: string, sourceId: string, pinned: boolean) {
  const authorization = await accountAuthorization(userId);
  const { data, error } = await supabaseBrowserClient.from("notifications")
    .update({ is_pinned: pinned }).eq("id", sourceId).is("user_id", null).is("recipient_id", null)
    .lte("published_at", "now").setHeader("Authorization", authorization).select("id").single();
  if (error) throw error;
  if (data?.id !== sourceId) throw new Error("Không tìm thấy thông báo để cập nhật.");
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

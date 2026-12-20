import type { SupabaseClient } from "@supabase/supabase-js";
import type { LostFoundFilters, LostFoundItem } from "@/types/lostFound";
import { invalidateSessionCaches } from "@/utils/sessionCacheCoordinator";
import { lostFoundStoragePath, sanitizeLostFoundSearch, validateLostFoundDraft, isLostFoundImage, type LostFoundDraft } from "@/utils/lostFound";

export const LOST_FOUND_PAGE_SIZE = 25;
export const LOST_FOUND_PUBLIC_COLUMNS = "id,title,description,kind,category,location,date,image_url,is_resolved,is_hidden,user_id,created_at,updated_at";
export const LOST_FOUND_MARKET_COLUMNS = "id,title,kind,category,location,date,image_url,is_resolved";
export const LOST_FOUND_DETAIL_COLUMNS = `${LOST_FOUND_PUBLIC_COLUMNS},contact_name,contact_phone`;
const LEGACY_PUBLIC_COLUMNS = LOST_FOUND_PUBLIC_COLUMNS.replace(",is_hidden", "");
const LEGACY_DETAIL_COLUMNS = LOST_FOUND_DETAIL_COLUMNS.replace(",is_hidden", "");

type Client = Pick<SupabaseClient, "from" | "storage" | "auth">;
export type LostFoundMarketItem = Pick<LostFoundItem, "id" | "title" | "kind" | "category" | "location" | "date" | "image_url" | "is_resolved">;

type LostFoundPageResult<T> = { items: T[]; total: number; hasMore: boolean };
type LostFoundPageOptions = { page: number; filters?: LostFoundFilters; userId?: string | null; admin?: boolean };

export function fetchLostFoundPage(client: Client, options: LostFoundPageOptions & { includeDescription: false }): Promise<LostFoundPageResult<LostFoundMarketItem>>;
export function fetchLostFoundPage(client: Client, options: LostFoundPageOptions): Promise<LostFoundPageResult<LostFoundItem>>;

export async function fetchLostFoundPage(
  client: Client,
  options: LostFoundPageOptions & { includeDescription?: boolean },
): Promise<LostFoundPageResult<LostFoundItem | LostFoundMarketItem>> {
  const page = Math.max(0, Math.floor(options.page));
  const filters = options.filters ?? {};
  const queryPage = (withVisibility: boolean) => {
    const baseColumns = options.admin ? LOST_FOUND_DETAIL_COLUMNS : options.includeDescription === false ? LOST_FOUND_MARKET_COLUMNS : LOST_FOUND_PUBLIC_COLUMNS;
    const legacyColumns = options.admin ? LEGACY_DETAIL_COLUMNS : options.includeDescription === false ? LOST_FOUND_MARKET_COLUMNS : LEGACY_PUBLIC_COLUMNS;
    const columns = withVisibility ? baseColumns : legacyColumns;
    let query = client.from("lost_found_items").select(columns, { count: "exact" });
    if (withVisibility) {
      if (!options.admin) query = query.eq("is_hidden", false);
      else if (filters.status === "HIDDEN") query = query.eq("is_hidden", true);
      else if (filters.status !== "ALL") query = query.eq("is_hidden", false);
    }
    if (filters.kind && filters.kind !== "ALL") query = query.eq("kind", filters.kind);
    if (filters.category && filters.category !== "ALL") query = query.eq("category", filters.category);
    if (filters.status === "OPEN") query = query.eq("is_resolved", false);
    if (filters.status === "RESOLVED") query = query.eq("is_resolved", true);
    if (filters.onlyMine && options.userId) query = query.eq("user_id", options.userId);
    const term = sanitizeLostFoundSearch(filters.search ?? "");
    if (term) query = query.or(`title.ilike.%${term}%,description.ilike.%${term}%,location.ilike.%${term}%`);
    return query.order("created_at", { ascending: false }).order("id", { ascending: true })
      .range(page * LOST_FOUND_PAGE_SIZE, (page + 1) * LOST_FOUND_PAGE_SIZE - 1);
  };
  let result = await queryPage(true);
  const legacySchema = Boolean(result.error && isUndefinedColumn(result.error, "is_hidden"));
  if (legacySchema && filters.status === "HIDDEN") return { items: [], total: 0, hasMore: false };
  if (legacySchema) result = await queryPage(false);
  if (result.error) { invalidateOnAuthError(result.error); throw new Error("Không tải được danh sách đồ thất lạc."); }
  const rows = (result.data ?? []) as unknown as Array<LostFoundItem | LostFoundMarketItem>;
  const items = rows.map((item) => legacySchema && options.includeDescription !== false ? { ...item, is_hidden: false } : item);
  const total = result.count ?? items.length;
  return { items, total, hasMore: (page + 1) * LOST_FOUND_PAGE_SIZE < total };
}

export async function fetchAdminLostFoundStats(client: Client): Promise<{ total: number; open: number; resolved: number; hidden: number }> {
  const count = async (filter?: { column: string; value: boolean }) => {
    let query = client.from("lost_found_items").select("id", { count: "exact", head: true });
    if (filter) query = query.eq(filter.column, filter.value);
    const result = await query;
    if (result.error) { invalidateOnAuthError(result.error); throw new Error("Không tải được thống kê đồ thất lạc."); }
    return result.count ?? 0;
  };
  const [total, open, resolved] = await Promise.all([
    count(), count({ column: "is_resolved", value: false }), count({ column: "is_resolved", value: true }),
  ]);
  let hidden = 0;
  const hiddenResult = await client.from("lost_found_items").select("id", { count: "exact", head: true }).eq("is_hidden", true);
  if (hiddenResult.error && !isUndefinedColumn(hiddenResult.error, "is_hidden")) {
    invalidateOnAuthError(hiddenResult.error);
    throw new Error("Không tải được thống kê đồ thất lạc.");
  }
  if (!hiddenResult.error) hidden = hiddenResult.count ?? 0;
  return { total, open, resolved, hidden };
}

export async function fetchLostFoundItem(client: Client, id: string): Promise<LostFoundItem | null> {
  let { data, error } = await client.from("lost_found_items").select(LOST_FOUND_DETAIL_COLUMNS).eq("id", id).maybeSingle();
  let legacySchema = false;
  if (error && isUndefinedColumn(error, "is_hidden")) {
    legacySchema = true;
    ({ data, error } = await client.from("lost_found_items").select(LEGACY_DETAIL_COLUMNS).eq("id", id).maybeSingle());
  }
  if (error) { invalidateOnAuthError(error); throw new Error("Không tải được tin đồ thất lạc."); }
  return data ? { ...(data as LostFoundItem), is_hidden: legacySchema ? false : (data as LostFoundItem).is_hidden } : null;
}

export async function uploadLostFoundImage(client: Client, userId: string, file: File): Promise<string> {
  if (!isLostFoundImage(file)) throw new Error("Ảnh phải là JPG, PNG hoặc WebP và không quá 5 MB.");
  const extension = file.type === "image/jpeg" ? "jpg" : file.type.slice("image/".length);
  const path = `items/${userId}/${crypto.randomUUID()}.${extension}`;
  const { error } = await client.storage.from("lost-found").upload(path, file, { contentType: file.type, upsert: false });
  if (error) { invalidateOnAuthError(error); throw new Error("Không tải được ảnh."); }
  return client.storage.from("lost-found").getPublicUrl(path).data.publicUrl;
}

export async function createLostFoundItem(client: Client, userId: string, draft: LostFoundDraft, file?: File | null): Promise<LostFoundItem> {
  const validation = validateLostFoundDraft(draft);
  if (validation) throw new Error(validation);
  let imageUrl: string | null = null;
  let imagePath: string | null = null;
  if (file) {
    imageUrl = await uploadLostFoundImage(client, userId, file);
    imagePath = lostFoundStoragePath(imageUrl, process.env.NEXT_PUBLIC_SUPABASE_URL ?? "");
  }
  let { data, error } = await client.from("lost_found_items")
    .insert({ ...draft, user_id: userId, image_url: imageUrl, is_resolved: false })
    .select(LOST_FOUND_DETAIL_COLUMNS).single();
  if (error && isUndefinedColumn(error, "is_hidden")) {
    ({ data, error } = await client.from("lost_found_items")
      .insert({ ...draft, user_id: userId, image_url: imageUrl, is_resolved: false })
      .select(LEGACY_DETAIL_COLUMNS).single());
  }
  if (error) {
    if (imagePath && isKnownClientFailure(error)) await removeImage(client, imagePath);
    invalidateOnAuthError(error);
    throw new Error("Không đăng được tin đồ thất lạc.");
  }
  return { ...(data as LostFoundItem), is_hidden: false };
}

export async function updateLostFoundItem(
  client: Client,
  userId: string,
  id: string,
  draft: LostFoundDraft,
  file?: File | null,
  removeCurrentImage = false,
  options: { admin?: boolean } = {},
): Promise<LostFoundItem> {
  const validation = validateLostFoundDraft(draft);
  if (validation) throw new Error(validation);
  const current = await fetchLostFoundItem(client, id);
  if (!current || (!options.admin && current.user_id !== userId)) throw new Error("Bạn không có quyền sửa tin này.");
  let imageUrl = removeCurrentImage ? null : current.image_url;
  let newPath: string | null = null;
  if (file) {
    imageUrl = await uploadLostFoundImage(client, userId, file);
    newPath = lostFoundStoragePath(imageUrl, process.env.NEXT_PUBLIC_SUPABASE_URL ?? "");
  }
  let query = client.from("lost_found_items").update({ ...draft, image_url: imageUrl }).eq("id", id);
  query = current.user_id ? query.eq("user_id", current.user_id) : query.is("user_id", null);
  query = current.image_url === null ? query.is("image_url", null) : query.eq("image_url", current.image_url);
  let { data, error } = await query.select(LOST_FOUND_DETAIL_COLUMNS).maybeSingle();
  if (error && isUndefinedColumn(error, "is_hidden")) {
    let legacyQuery = client.from("lost_found_items").update({ ...draft, image_url: imageUrl }).eq("id", id);
    legacyQuery = current.user_id ? legacyQuery.eq("user_id", current.user_id) : legacyQuery.is("user_id", null);
    legacyQuery = current.image_url === null ? legacyQuery.is("image_url", null) : legacyQuery.eq("image_url", current.image_url);
    ({ data, error } = await legacyQuery.select(LEGACY_DETAIL_COLUMNS).maybeSingle());
  }
  if (error || !data) {
    if (newPath && error && isKnownClientFailure(error)) await removeImage(client, newPath);
    if (error) invalidateOnAuthError(error);
    throw new Error("Không cập nhật được tin đồ thất lạc.");
  }
  const oldPath = ownedImagePath(current.image_url, current.user_id, process.env.NEXT_PUBLIC_SUPABASE_URL ?? "");
  if ((file || removeCurrentImage) && oldPath) await removeImage(client, oldPath);
  return { ...(data as LostFoundItem), is_hidden: (data as LostFoundItem).is_hidden ?? false };
}

export async function setLostFoundStatus(client: Client, id: string, isResolved: boolean): Promise<void> {
  const { data, error } = await client.from("lost_found_items").update({ is_resolved: isResolved }).eq("id", id).select("id").maybeSingle();
  if (error || !data) { if (error) invalidateOnAuthError(error); throw new Error("Không cập nhật được trạng thái tin."); }
}

export async function moderateLostFoundItem(
  client: Client,
  id: string,
  change: { is_hidden?: boolean; is_resolved?: boolean },
): Promise<{ id: string; is_hidden?: boolean | null; is_resolved?: boolean }> {
  if (Object.keys(change).some((key) => !["is_hidden", "is_resolved"].includes(key))) throw new Error("Trường kiểm duyệt không hợp lệ.");
  const columns = ["id", ...(change.is_hidden === undefined ? [] : ["is_hidden"]), ...(change.is_resolved === undefined ? [] : ["is_resolved"])].join(",");
  const { data, error } = await client.from("lost_found_items").update(change).eq("id", id).select(columns).maybeSingle();
  if (error || !data) { if (error) invalidateOnAuthError(error); throw new Error("Không cập nhật được tin."); }
  return data as unknown as { id: string; is_hidden?: boolean | null; is_resolved?: boolean };
}

export async function deleteLostFoundItem(client: Client, id: string, projectUrl: string): Promise<void> {
  const { data: deleted, error } = await client.from("lost_found_items").delete().eq("id", id).select("id,image_url,user_id").maybeSingle();
  if (error || !deleted) { if (error) invalidateOnAuthError(error); throw new Error("Không xóa được tin đồ thất lạc."); }
  const path = ownedImagePath(deleted.image_url, deleted.user_id, projectUrl);
  if (path) await removeImage(client, path);
}

async function removeImage(client: Client, path: string): Promise<void> {
  await client.storage.from("lost-found").remove([path]);
}

function ownedImagePath(imageUrl: string | null, userId: string | null, projectUrl: string): string | null {
  if (!userId) return null;
  const path = lostFoundStoragePath(imageUrl, projectUrl);
  if (!path || !path.startsWith(`items/${userId}/`) || !/^items\/[^/]+\/[0-9a-f-]{36}\.(?:jpg|jpeg|png|webp)$/i.test(path)) return null;
  return path;
}

function isUndefinedColumn(error: { code?: string; message?: string }, column: string): boolean {
  return error.code === "42703" && new RegExp(`\\b${column}\\b`, "i").test(error.message ?? "");
}

function invalidateOnAuthError(error: { status?: number; code?: string }): void {
  const status = getHttpStatus(error);
  if (status === 401 || status === 403 || error.code === "42501") {
    invalidateSessionCaches(status === 401 ? "session-expired" : "permission-revoked");
  }
}

function getHttpStatus(error: unknown): number | undefined {
  return error && typeof error === "object" && "status" in error && typeof error.status === "number"
    ? error.status
    : undefined;
}

function isKnownClientFailure(error: unknown): boolean {
  const status = getHttpStatus(error);
  return status !== undefined && status >= 400 && status < 500 && status !== 409;
}

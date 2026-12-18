import * as React from "react";
import { defaultContext, type QueryClient } from "@tanstack/react-query";
import type { BookListingItem, BookListingSummary } from "@/types/books";
import {
  getAdjustedBookPage,
  getBookPageRange,
  isBookRangeNotSatisfiableError,
} from "@/utils/bookAdminPagination";
import {
  getSessionEpoch,
  invalidateSessionCaches,
  isSessionEpochCurrent,
  subscribeSessionInvalidation,
  syncSessionOwner,
  type SessionEpoch,
} from "@/utils/sessionCacheCoordinator";

export function captureBookSessionEpoch(userId?: string | null): SessionEpoch {
  const current = getSessionEpoch();
  if (current.generation === 0 && current.userId === null && userId) {
    return syncSessionOwner(userId, "user", { initialHydration: true, broadcast: false });
  }
  return current;
}

export const BOOK_MARKET_PAGE_SIZE = 25;

export const BOOK_LIST_COLUMNS =
  "id,owner_user_id,title,subject,condition,deal_type,price_vnd,description,seller_name,image_path,status,created_at";

export const BOOK_MUTATION_RETURN_COLUMNS =
  "id,owner_user_id,title,subject,condition,deal_type,price_vnd,description,seller_name,contact,image_path,status,created_at,updated_at";

export const BOOK_DETAIL_SELECT =
  "*, profiles:owner_user_id(display_name, email, student_id)";

export const POPULAR_SUBJECTS = [
  "Tất cả",
  "Công nghệ thông tin",
  "Kinh tế vận tải",
  "Cơ khí - Ô tô",
  "Hàng hải & Cảng",
  "Điện - Điện tử",
  "Toán & Khoa học cơ bản",
  "Ngoại ngữ",
  "Giáo trình Đại cương",
] as const;

export const SUBJECT_KEYWORDS: Readonly<Record<string, readonly string[]>> = {
  "Công nghệ thông tin": [
    "công nghệ thông tin",
    "cntt",
    "lập trình",
    "cấu trúc dữ liệu",
    "mạng máy tính",
    "cơ sở dữ liệu",
    "phần mềm",
  ],
  "Kinh tế vận tải": ["kinh tế", "vận tải", "logistics", "xuất nhập khẩu", "quản trị"],
  "Cơ khí - Ô tô": ["cơ khí", "ô tô", "động cơ", "sức bền", "vẽ kỹ thuật"],
  "Hàng hải & Cảng": ["hàng hải", "cảng", "tàu thủy", "điều khiển tàu"],
  "Điện - Điện tử": ["điện", "điện tử", "tự động hóa", "mạch", "vi điều khiển"],
  "Toán & Khoa học cơ bản": [
    "toán",
    "giải tích",
    "đại số",
    "xác suất",
    "vật lý",
    "hóa học",
    "khoa học cơ bản",
  ],
  "Ngoại ngữ": ["ngoại ngữ", "tiếng anh", "anh văn", "toeic", "ielts"],
  "Giáo trình Đại cương": [
    "đại cương",
    "triết học",
    "pháp luật",
    "chủ nghĩa",
    "tư tưởng",
    "lịch sử đảng",
  ],
};

export interface BookMarketFilters {
  readonly searchQuery: string;
  readonly selectedSubject: string;
  readonly dealFilter: "ALL" | "SALE" | "EXCHANGE";
  readonly conditionFilter: "ALL" | "NEW" | "GOOD" | "USED";
  readonly statusFilter: "AVAILABLE" | "SOLD" | "ALL";
  readonly activeTab: "all" | "mine";
  readonly sortBy: "newest" | "price_asc" | "price_desc";
}

export const DEFAULT_BOOK_MARKET_FILTERS: BookMarketFilters = {
  searchQuery: "",
  selectedSubject: "Tất cả",
  dealFilter: "ALL",
  conditionFilter: "ALL",
  statusFilter: "AVAILABLE",
  activeTab: "all",
  sortBy: "newest",
};

export interface BookMarketPageResult {
  readonly items: BookListingSummary[];
  readonly totalCount: number;
  readonly page: number;
  readonly adjustedPage?: number;
}

export function normalizeBookMarketFilters(filters: BookMarketFilters): BookMarketFilters {
  return {
    ...filters,
    searchQuery: filters.searchQuery.trim(),
    selectedSubject: filters.selectedSubject.trim() || "Tất cả",
  };
}

export function isDefaultBookMarketQuery(filters: BookMarketFilters, page: number): boolean {
  const normalized = normalizeBookMarketFilters(filters);
  return (
    page === 0 &&
    normalized.searchQuery === "" &&
    normalized.selectedSubject === "Tất cả" &&
    normalized.dealFilter === "ALL" &&
    normalized.conditionFilter === "ALL" &&
    normalized.statusFilter === "AVAILABLE" &&
    normalized.activeTab === "all" &&
    normalized.sortBy === "newest"
  );
}

export function sanitizeBookSearchTerm(raw: string): string {
  return raw
    .trim()
    .replace(/[%_*,()]/g, " ")
    .replace(/\s+/g, " ")
    .trim();
}

export function getSubjectFilterKeywords(chip: string): string[] {
  if (!chip || chip === "Tất cả") return [];
  const mapped = SUBJECT_KEYWORDS[chip];
  if (mapped) return mapped.map((keyword) => sanitizeBookSearchTerm(keyword)).filter(Boolean);
  return chip
    .toLowerCase()
    .replace(/^giáo trình\s+/, "")
    .split(/[&-]/)
    .map((part) => sanitizeBookSearchTerm(part))
    .filter(Boolean);
}

export function matchesSubjectChip(rawSubject: string | null | undefined, chip: string): boolean {
  const subject = (rawSubject ?? "").trim().toLowerCase();
  if (!subject) return false;
  return getSubjectFilterKeywords(chip).some((keyword) => subject.includes(keyword));
}

export const bookKeys = {
  all: (userId: string | null) => ["books", userId ?? "guest"] as const,
  lists: (userId: string | null) => [...bookKeys.all(userId), "list"] as const,
  list: (userId: string | null, filters: BookMarketFilters, page: number) =>
    [...bookKeys.lists(userId), normalizeBookMarketFilters(filters), page] as const,
  myCount: (userId: string | null) => [...bookKeys.all(userId), "my-count"] as const,
  details: (userId: string | null) => [...bookKeys.all(userId), "detail"] as const,
  detail: (userId: string | null, id: string) => [...bookKeys.details(userId), id] as const,
  related: (userId: string | null, id: string) => [...bookKeys.details(userId), id, "related"] as const,
  adminAll: (userId: string | null) => [...bookKeys.all(userId), "admin"] as const,
  adminLists: (userId: string | null) => [...bookKeys.adminAll(userId), "list"] as const,
  adminList: (userId: string | null, filters: Record<string, unknown>, page: number) =>
    [...bookKeys.adminLists(userId), filters, page] as const,
  adminStats: (userId: string | null) => [...bookKeys.adminAll(userId), "stats"] as const,
};

export function useOptionalQueryClient(): QueryClient | null {
  return React.useContext(defaultContext) ?? null;
}

export function isAuthStatusFailure(
  error: { status?: number | null; code?: string | null; message?: string | null } | null | undefined,
  httpStatus?: number | null,
): "session-expired" | "permission-revoked" | null {
  const status = httpStatus ?? error?.status ?? null;
  if (status === 401 || error?.code === "PGRST301") return "session-expired";
  if (status === 403 || error?.code === "42501") return "permission-revoked";
  return null;
}

let mutationCounter = 0;
let bookMutationRevision = 0;
const latestMutationTokenById = new Map<string, number>();
interface ReconciledListingRecord {
  rev: number;
  userId: string;
  deleted: boolean;
  summary: BookListingSummary | null;
}
const reconciledListings = new Map<string, ReconciledListingRecord>();
const MAX_RECONCILED_CACHE_ENTRIES = 256;

function recordReconciledListing(
  listingId: string,
  entry: Omit<ReconciledListingRecord, "rev">,
): void {
  reconciledListings.delete(listingId);
  reconciledListings.set(listingId, { ...entry, rev: ++bookMutationRevision });
  while (reconciledListings.size > MAX_RECONCILED_CACHE_ENTRIES) {
    const oldestKey = reconciledListings.keys().next().value;
    if (oldestKey === undefined) break;
    reconciledListings.delete(oldestKey);
  }
}

subscribeSessionInvalidation(() => {
  latestMutationTokenById.clear();
  reconciledListings.clear();
});

export function allocateBookMutationToken(listingId: string): number {
  const next = ++mutationCounter;
  latestMutationTokenById.set(listingId, next);
  return next;
}

export function isLatestBookMutationToken(listingId: string, token: number): boolean {
  return (latestMutationTokenById.get(listingId) ?? 0) <= token &&
    latestMutationTokenById.get(listingId) === token;
}

export function resetBookMutationTokensForTests(): void {
  mutationCounter = 0;
  bookMutationRevision = 0;
  latestMutationTokenById.clear();
  reconciledListings.clear();
}

export function isNonStructuralBookEdit(
  previous: Partial<BookListingSummary> | null | undefined,
  updated: Partial<BookListingSummary> | null | undefined,
): boolean {
  if (!previous || !updated) return false;
  return (
    previous.owner_user_id === updated.owner_user_id &&
    previous.status === updated.status &&
    previous.deal_type === updated.deal_type &&
    (previous.price_vnd ?? null) === (updated.price_vnd ?? null) &&
    previous.condition === updated.condition &&
    previous.subject === updated.subject
  );
}

export function toBookSummary(item: Partial<BookListingItem> & { id: string }): BookListingSummary {
  return {
    id: item.id,
    owner_user_id: item.owner_user_id ?? "",
    title: item.title ?? "",
    subject: item.subject ?? "",
    condition: item.condition ?? "GOOD",
    deal_type: item.deal_type ?? "SALE",
    price_vnd: item.price_vnd ?? null,
    description: item.description ?? "",
    seller_name: item.seller_name ?? "",
    image_path: item.image_path ?? null,
    status: item.status ?? "AVAILABLE",
    created_at: item.created_at ?? new Date().toISOString(),
  };
}

function listMatchesSearch(summary: BookListingSummary, searchQuery: string): boolean {
  const clean = sanitizeBookSearchTerm(searchQuery).toLowerCase();
  if (!clean) return true;
  return (
    summary.title.toLowerCase().includes(clean) ||
    summary.subject.toLowerCase().includes(clean) ||
    summary.description.toLowerCase().includes(clean) ||
    summary.seller_name.toLowerCase().includes(clean)
  );
}

function searchFilterGroupKey(filters: BookMarketFilters): string {
  const normalized = normalizeBookMarketFilters(filters);
  return JSON.stringify([
    normalized.searchQuery,
    normalized.selectedSubject,
    normalized.dealFilter,
    normalized.conditionFilter,
    normalized.statusFilter,
    normalized.activeTab,
    normalized.sortBy,
  ]);
}

function patchCachedListPages(
  queryClient: QueryClient,
  userId: string,
  listingId: string,
  summary: BookListingSummary,
): void {
  const cachedQueries = queryClient.getQueryCache().findAll({ queryKey: bookKeys.lists(userId) });
  for (const query of cachedQueries) {
    const key = query.queryKey as readonly unknown[];
    const filters = key[3] as BookMarketFilters | undefined;
    const search = filters?.searchQuery ? sanitizeBookSearchTerm(filters.searchQuery) : "";
    if (search && !listMatchesSearch(summary, search)) {
      // Defer to reconcileSearchFiltersAfterEdit so we never reset dataUpdatedAt before evicting/invalidating.
      continue;
    }
    queryClient.setQueryData<BookMarketPageResult>(query.queryKey, (existing) => {
      if (!existing) return existing;
      const idx = existing.items.findIndex((row) => row.id === listingId);
      if (idx === -1) return existing;
      const nextItems = [...existing.items];
      nextItems[idx] = { ...nextItems[idx], ...summary };
      return { ...existing, items: nextItems };
    });
  }
}

async function reconcileSearchFiltersAfterEdit(
  queryClient: QueryClient,
  userId: string,
  listingId: string,
  previous: Partial<BookListingItem> | null | undefined,
  updated: Partial<BookListingItem> & { id: string },
  summary: BookListingSummary,
): Promise<void> {
  const cachedQueries = queryClient.getQueryCache().findAll({ queryKey: bookKeys.lists(userId) });
  const groups = new Map<string, { filters: BookMarketFilters; queries: typeof cachedQueries }>();

  for (const query of cachedQueries) {
    const key = query.queryKey as readonly unknown[];
    const filters = key[3] as BookMarketFilters | undefined;
    if (!filters?.searchQuery || !sanitizeBookSearchTerm(filters.searchQuery)) continue;
    const groupKey = searchFilterGroupKey(filters);
    const bucket = groups.get(groupKey);
    if (bucket) bucket.queries.push(query);
    else groups.set(groupKey, { filters, queries: [query] });
  }

  const previousSummary = previous
    ? toBookSummary({ ...updated, ...previous, id: listingId })
    : null;

  for (const { filters, queries } of groups.values()) {
    const matchesNow = listMatchesSearch(summary, filters.searchQuery);
    const matchedBefore = previousSummary
      ? listMatchesSearch(previousSummary, filters.searchQuery)
      : null;
    const anyPageHasItem = queries.some((query) => {
      const data = query.state.data as BookMarketPageResult | undefined;
      return data?.items.some((row) => row.id === listingId) ?? false;
    });
    const isMultiPageGroup =
      queries.length > 1 ||
      queries.some((query) => {
        const pageIndex = (query.queryKey as readonly unknown[])[4];
        const data = query.state.data as BookMarketPageResult | undefined;
        return (
          (typeof pageIndex === "number" && pageIndex > 0) ||
          (data?.totalCount ?? 0) > BOOK_MARKET_PAGE_SIZE
        );
      });

    if (anyPageHasItem && !matchesNow) {
      for (const query of queries) {
        queryClient.setQueryData<BookMarketPageResult>(query.queryKey, (cur) =>
          cur
            ? {
                ...cur,
                items: cur.items.filter((row) => row.id !== listingId),
                totalCount: Math.max(0, cur.totalCount - 1),
              }
            : cur,
        );
      }
      if (isMultiPageGroup) {
        for (const query of queries) {
          await queryClient.invalidateQueries({
            queryKey: query.queryKey,
            exact: true,
            refetchType: "active",
          });
        }
      }
      continue;
    }

    const newlyMatched = !anyPageHasItem && matchesNow && matchedBefore !== true;
    const unobservedEviction = !anyPageHasItem && matchedBefore === true && !matchesNow;
    if (newlyMatched || unobservedEviction) {
      for (const query of queries) {
        await queryClient.invalidateQueries({
          queryKey: query.queryKey,
          exact: true,
          refetchType: "active",
        });
      }
    }
  }
}

export async function reconcileBookMutation(params: {
  queryClient: QueryClient | null;
  userId: string;
  epoch: SessionEpoch;
  mutationToken: number;
  kind: "edit" | "create" | "delete" | "hide" | "restore";
  listingId: string;
  previous?: Partial<BookListingItem> | null;
  updated?: (Partial<BookListingItem> & { id: string }) | null;
  onAdminInvalidate?: () => void;
}): Promise<boolean> {
  const { queryClient, userId, epoch, mutationToken, kind, listingId, previous, updated, onAdminInvalidate } = params;
  const isStillAuthorized = () =>
    isSessionEpochCurrent(epoch, userId) && isLatestBookMutationToken(listingId, mutationToken);
  if (!isStillAuthorized()) return false;
  if (!queryClient) return true;

  if (kind === "delete" || kind === "hide") {
    await queryClient.cancelQueries({ queryKey: bookKeys.all(userId) });
    if (!isStillAuthorized()) return false;
    const summary = kind === "hide" && updated ? toBookSummary(updated) : null;
    recordReconciledListing(listingId, {
      userId,
      deleted: kind === "delete" || !summary,
      summary,
    });
    if (kind === "delete") {
      queryClient.removeQueries({ queryKey: bookKeys.detail(userId, listingId), exact: true });
    }
    queryClient.setQueriesData<BookMarketPageResult>(
      { queryKey: bookKeys.lists(userId) },
      (existing) => {
        if (!existing) return existing;
        const nextItems = existing.items.filter((row) => row.id !== listingId);
        if (nextItems.length === existing.items.length) return existing;
        return { ...existing, items: nextItems, totalCount: Math.max(0, existing.totalCount - 1) };
      },
    );
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: bookKeys.lists(userId), refetchType: "active" }),
      queryClient.invalidateQueries({ queryKey: bookKeys.myCount(userId), refetchType: "active" }),
      queryClient.invalidateQueries({ queryKey: bookKeys.adminAll(userId), refetchType: "active" }),
    ]);
    onAdminInvalidate?.();
    return true;
  }

  if (kind === "edit" && updated && isNonStructuralBookEdit(previous, updated)) {
    const summary = toBookSummary(updated);
    await Promise.all([
      queryClient.cancelQueries({ queryKey: bookKeys.detail(userId, listingId), exact: true }),
      queryClient.cancelQueries({ queryKey: bookKeys.lists(userId) }),
    ]);
    if (!isStillAuthorized()) return false;
    recordReconciledListing(listingId, { userId, deleted: false, summary });

    queryClient.setQueryData<BookListingItem | null>(
      bookKeys.detail(userId, listingId),
      (prevDetail) =>
        prevDetail
          ? { ...prevDetail, ...updated, profiles: prevDetail.profiles ?? updated.profiles }
          : (updated as BookListingItem),
    );
    patchCachedListPages(queryClient, userId, listingId, summary);
    await reconcileSearchFiltersAfterEdit(queryClient, userId, listingId, previous, updated, summary);
    return true;
  }

  await queryClient.cancelQueries({ queryKey: bookKeys.all(userId) });
  if (!isStillAuthorized()) return false;
  if (updated) {
    recordReconciledListing(listingId, {
      userId,
      deleted: false,
      summary: toBookSummary(updated),
    });
    queryClient.setQueryData<BookListingItem | null>(
      bookKeys.detail(userId, listingId),
      (prevDetail) =>
        prevDetail
          ? { ...prevDetail, ...updated, profiles: prevDetail.profiles ?? updated.profiles }
          : (updated as BookListingItem),
    );
  }
  await Promise.all([
    queryClient.invalidateQueries({ queryKey: bookKeys.lists(userId), refetchType: "active" }),
    queryClient.invalidateQueries({ queryKey: bookKeys.myCount(userId), refetchType: "active" }),
    queryClient.invalidateQueries({ queryKey: bookKeys.adminAll(userId), refetchType: "active" }),
  ]);
  onAdminInvalidate?.();
  return true;
}

export interface SupabaseLikeQueryBuilder {
  select: (columns: string, options?: { count?: "exact"; head?: boolean }) => SupabaseLikeQueryBuilder;
  eq: (column: string, value: unknown) => SupabaseLikeQueryBuilder;
  or: (expression: string) => SupabaseLikeQueryBuilder;
  order: (column: string, options?: { ascending?: boolean; nullsFirst?: boolean }) => SupabaseLikeQueryBuilder;
  range: (from: number, to: number) => SupabaseLikeQueryBuilder;
  returns: <T>() => Promise<{
    data: T | null;
    error: { code?: string | null; status?: number | null; message?: string | null } | null;
    count?: number | null;
    status?: number | null;
  }>;
}

export interface SupabaseLikeClient {
  from: (table: string) => SupabaseLikeQueryBuilder;
}

export async function fetchBookMarketPage(
  client: SupabaseLikeClient,
  userId: string | null,
  rawFilters: BookMarketFilters,
  page: number,
  epoch?: SessionEpoch,
): Promise<BookMarketPageResult> {
  const filters = normalizeBookMarketFilters(rawFilters);
  if (filters.activeTab === "mine" && !userId) {
    return { items: [], totalCount: 0, page: 0 };
  }

  let query = client.from("book_listings").select(BOOK_LIST_COLUMNS, { count: "exact" });

  if (filters.activeTab === "mine" && userId) {
    query = query.eq("owner_user_id", userId);
  }
  if (filters.statusFilter !== "ALL") {
    query = query.eq("status", filters.statusFilter);
  }
  if (filters.dealFilter !== "ALL") {
    query = query.eq("deal_type", filters.dealFilter);
  }
  if (filters.conditionFilter !== "ALL") {
    query = query.eq("condition", filters.conditionFilter);
  }
  if (filters.selectedSubject !== "Tất cả") {
    const keywords = getSubjectFilterKeywords(filters.selectedSubject);
    if (keywords.length > 0) {
      query = query.or(keywords.map((kw) => `subject.ilike.%${kw}%`).join(","));
    }
  }
  if (filters.searchQuery) {
    const clean = sanitizeBookSearchTerm(filters.searchQuery);
    if (clean) {
      query = query.or(
        ["title", "subject", "description", "seller_name"]
          .map((field) => `${field}.ilike.%${clean}%`)
          .join(","),
      );
    }
  }

  if (filters.sortBy === "price_asc") {
    query = query
      .order("price_vnd", { ascending: true, nullsFirst: false })
      .order("id", { ascending: true });
  } else if (filters.sortBy === "price_desc") {
    query = query
      .order("price_vnd", { ascending: false, nullsFirst: false })
      .order("id", { ascending: true });
  } else {
    query = query
      .order("created_at", { ascending: false })
      .order("id", { ascending: true });
  }

  const { from, to } = getBookPageRange(page, BOOK_MARKET_PAGE_SIZE);
  const startMutationRev = bookMutationRevision;
  const { data, error, count, status } = await query
    .range(from, to)
    .returns<BookListingSummary[]>();

  if (epoch && !isSessionEpochCurrent(epoch, userId ?? undefined)) {
    throw new Error("Phiên đăng nhập đã thay đổi, bỏ qua phản hồi cũ.");
  }

  if (error) {
    const authIssue = isAuthStatusFailure(error, status);
    if (authIssue) {
      invalidateSessionCaches(authIssue, { broadcast: false });
      throw new Error(
        authIssue === "session-expired"
          ? "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại."
          : "Bạn không còn quyền truy cập dữ liệu này.",
      );
    }
    if (page > 0 && isBookRangeNotSatisfiableError(error, status)) {
      const targetPage =
        getAdjustedBookPage(page, BOOK_MARKET_PAGE_SIZE, count) ?? Math.max(0, page - 1);
      return { items: [], totalCount: count ?? 0, page: targetPage, adjustedPage: targetPage };
    }
    throw new Error(error.message || "Không tải được danh sách sách.");
  }

  const reconciled = reconcileFetchedPageItems(
    data ?? [],
    count ?? 0,
    filters,
    userId,
    startMutationRev,
  );
  const adjusted = getAdjustedBookPage(page, BOOK_MARKET_PAGE_SIZE, reconciled.totalCount);
  if (adjusted !== null) {
    return {
      items: reconciled.items,
      totalCount: reconciled.totalCount,
      page: adjusted,
      adjustedPage: adjusted,
    };
  }

  return {
    items: reconciled.items,
    totalCount: reconciled.totalCount,
    page,
  };
}

function matchesFetchedFilters(
  summary: BookListingSummary,
  filters: ReturnType<typeof normalizeBookMarketFilters>,
  userId: string | null,
): boolean {
  if (filters.activeTab === "mine" && userId && summary.owner_user_id !== userId) return false;
  if (filters.statusFilter !== "ALL" && summary.status !== filters.statusFilter) return false;
  if (filters.dealFilter !== "ALL" && summary.deal_type !== filters.dealFilter) return false;
  if (filters.conditionFilter !== "ALL" && summary.condition !== filters.conditionFilter) return false;
  if (filters.selectedSubject !== "Tất cả") {
    const keywords = getSubjectFilterKeywords(filters.selectedSubject);
    const subjectLower = summary.subject.toLowerCase();
    if (keywords.length > 0 && !keywords.some((kw) => subjectLower.includes(kw.toLowerCase()))) {
      return false;
    }
  }
  if (filters.searchQuery && !listMatchesSearch(summary, filters.searchQuery)) {
    return false;
  }
  return true;
}

function reconcileFetchedPageItems(
  items: BookListingSummary[],
  totalCount: number,
  filters: ReturnType<typeof normalizeBookMarketFilters>,
  userId: string | null,
  startMutationRev: number,
): { items: BookListingSummary[]; totalCount: number } {
  if (bookMutationRevision === startMutationRev || reconciledListings.size === 0) {
    return { items, totalCount };
  }
  let removed = 0;
  const nextItems: BookListingSummary[] = [];
  for (const item of items) {
    const entry = reconciledListings.get(item.id);
    if (!entry || entry.rev <= startMutationRev || (userId !== null && entry.userId !== userId)) {
      nextItems.push(item);
      continue;
    }
    if (entry.deleted) {
      removed += 1;
      continue;
    }
    const merged = entry.summary ? { ...item, ...entry.summary } : item;
    if (!matchesFetchedFilters(merged, filters, userId)) {
      removed += 1;
      continue;
    }
    nextItems.push(merged);
  }
  return { items: nextItems, totalCount: Math.max(0, totalCount - removed) };
}

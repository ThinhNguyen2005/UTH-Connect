"use client";

import React, { useEffect, useMemo, useRef, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useQuery, type QueryClient } from "@tanstack/react-query";
import { BookListingCard } from "@/components/books/BookListingCard";
import type { BookListingSummary } from "@/types/books";
import { getErrorMessage } from "@/utils/errorMessage";
import { useGetIdentity } from "@refinedev/core";
import { PortalLayout } from "@/components/layout/PortalLayout";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { deleteUnreferencedBookImage } from "@/utils/bookImages";
import type { AppUserIdentity } from "@/providers/auth-provider";
import { useBrowserSessionUserId } from "@/utils/browserSession";
import { invalidateSessionCaches, isSessionEpochCurrent } from "@/utils/sessionCacheCoordinator";
import {
  allocateBookMutationToken,
  BOOK_MARKET_PAGE_SIZE,
  BOOK_MUTATION_RETURN_COLUMNS,
  bookKeys,
  captureBookSessionEpoch,
  DEFAULT_BOOK_MARKET_FILTERS,
  fetchBookMarketPage,
  isAuthStatusFailure,
  isDefaultBookMarketQuery,
  matchesSubjectChip,
  POPULAR_SUBJECTS,
  reconcileBookMutation,
  useOptionalQueryClient,
  type BookMarketFilters,
  type BookMarketPageResult,
  type SupabaseLikeClient,
} from "@/features/books/queries";
import {
  Plus,
  Search,
  RefreshCw,
  BookMarked,
  X,
} from "lucide-react";

interface BookMarketProps {
  initialListings: BookListingSummary[];
  initialTotalCount?: number;
  initialError: boolean;
  initialUserId: string | null;
}

interface BookMarketViewProps {
  user: AppUserIdentity | undefined;
  listings: BookListingSummary[];
  totalCount: number;
  myBookCount: number | null;
  page: number;
  filters: BookMarketFilters;
  isLoading: boolean;
  isRefreshing: boolean;
  loadError: string | null;
  hasInitialError: boolean;
  mutatingId: { togglingId: string | null; deletingId: string | null };
  onFilterChange: (patch: Partial<BookMarketFilters>) => void;
  onPageChange: (nextPage: number) => void;
  onRefresh: () => void;
  onRetryInitial: () => void;
  onToggleStatus: (item: BookListingSummary) => Promise<void>;
  onDeleteListing: (item: BookListingSummary) => Promise<void>;
}

function BookMarketView({
  user,
  listings,
  totalCount,
  myBookCount,
  page,
  filters,
  isLoading,
  isRefreshing,
  loadError,
  hasInitialError,
  mutatingId,
  onFilterChange,
  onPageChange,
  onRefresh,
  onRetryInitial,
  onToggleStatus,
  onDeleteListing,
}: BookMarketViewProps) {
  const { searchQuery, selectedSubject, dealFilter, conditionFilter, statusFilter, activeTab, sortBy } = filters;
  const totalPages = Math.max(1, Math.ceil(totalCount / BOOK_MARKET_PAGE_SIZE));

  return (
    <PortalLayout>
      <div className="space-y-6">
        <div className="flex flex-col md:flex-row md:items-center md:justify-between gap-4">
          <div>
            <div className="flex items-center gap-2">
              <h1 className="text-2xl font-bold tracking-tight text-slate-900">
                Chợ Sách Giáo Trình & Tài Liệu UTH
              </h1>
            </div>
            <p className="text-sm text-slate-600 mt-1">
              Trao đổi, mua bán giáo trình và đề cương ôn tập giữa các khóa sinh viên UTH.
            </p>
          </div>

          <div className="flex items-center gap-3">
            {user && (
              <button
                type="button"
                onClick={() => onFilterChange({ activeTab: activeTab === "mine" ? "all" : "mine" })}
                className={`px-3 py-2 rounded-lg text-xs font-semibold transition active:scale-[0.98] ${
                  activeTab === "mine"
                    ? "bg-slate-900 text-white"
                    : "bg-white text-slate-700 shadow-subtle hover:bg-slate-100"
                }`}
              >
                Sách của tôi (<span className="tabular-nums">{myBookCount ?? 0}</span>)
              </button>
            )}

            <button
              type="button"
              onClick={onRefresh}
              disabled={isRefreshing}
              aria-label="Làm mới danh sách sách"
              className="inline-flex items-center gap-1.5 px-3 py-2 bg-white text-slate-700 shadow-subtle hover:bg-slate-100 disabled:opacity-50 rounded-lg text-xs font-semibold transition active:scale-[0.98]"
            >
              <RefreshCw className={`w-3.5 h-3.5 stroke-[1.75] ${isRefreshing ? "animate-spin" : ""}`} aria-hidden="true" />
              <span>Làm mới</span>
            </button>

            <Link
              href="/books/create"
              className="inline-flex items-center gap-1.5 px-4 py-2 bg-[#0F5FC2] hover:bg-[#0c4ea3] text-white rounded-lg text-xs font-semibold transition shadow-subtle active:scale-[0.98]"
            >
              <Plus className="w-4 h-4 stroke-[2]" />
              <span>Đăng sách mới</span>
            </Link>
          </div>
        </div>

        <div className="bg-white rounded-xl p-4 shadow-subtle space-y-4">
          <div className="grid grid-cols-1 md:grid-cols-12 gap-3">
            <div className="md:col-span-6 relative">
              <Search className="w-4 h-4 stroke-[1.5] text-slate-400 absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" />
              <input
                type="text"
                aria-label="Tìm tên giáo trình, môn học, tác giả"
                value={searchQuery}
                onChange={(e) => onFilterChange({ searchQuery: e.target.value })}
                placeholder="Tìm tên giáo trình, môn học, tác giả..."
                className="w-full pl-9 pr-8 py-2 bg-[#F1F5F9] rounded-lg text-xs text-slate-900 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-[#0F5FC2]"
              />
              {searchQuery && (
                <button
                  type="button"
                  aria-label="Xóa tìm kiếm"
                  onClick={() => onFilterChange({ searchQuery: "" })}
                  className="absolute right-2.5 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600"
                >
                  <X className="w-3.5 h-3.5" />
                </button>
              )}
            </div>

            <div className="md:col-span-3">
              <select
                aria-label="Lọc theo hình thức giao dịch"
                value={dealFilter}
                onChange={(e) => {
                  const value = e.target.value;
                  if (value === "ALL" || value === "SALE" || value === "EXCHANGE") {
                    onFilterChange({ dealFilter: value });
                  }
                }}
                className="w-full px-3 py-2 bg-[#F1F5F9] rounded-lg text-xs text-slate-700 font-medium focus:outline-none focus:ring-2 focus:ring-[#0F5FC2]"
              >
                <option value="ALL">Hình thức: Tất cả</option>
                <option value="SALE">Chỉ xem sách Bán lại</option>
                <option value="EXCHANGE">Chỉ xem sách Trao đổi</option>
              </select>
            </div>

            <div className="md:col-span-3">
              <select
                aria-label="Sắp xếp danh sách sách"
                value={sortBy}
                onChange={(e) => {
                  const value = e.target.value;
                  if (value === "newest" || value === "price_asc" || value === "price_desc") {
                    onFilterChange({ sortBy: value });
                  }
                }}
                className="w-full px-3 py-2 bg-[#F1F5F9] rounded-lg text-xs text-slate-700 font-medium focus:outline-none focus:ring-2 focus:ring-[#0F5FC2]"
              >
                <option value="newest">Sắp xếp: Mới nhất</option>
                <option value="price_asc">Giá: Thấp đến cao</option>
                <option value="price_desc">Giá: Cao đến thấp</option>
              </select>
            </div>
          </div>

          <div className="flex flex-wrap items-center justify-between gap-3 pt-1">
            <div className="flex flex-wrap items-center gap-1.5 text-xs">
              {POPULAR_SUBJECTS.map((subj) => {
                const isSelected = selectedSubject === subj;
                return (
                  <button
                    key={subj}
                    type="button"
                    onClick={() => onFilterChange({ selectedSubject: subj })}
                    className={`px-2.5 py-1.5 rounded-md transition active:scale-[0.98] ${
                      isSelected
                        ? "bg-slate-900 text-white font-medium"
                        : "bg-[#F1F5F9] text-slate-600 hover:bg-slate-200"
                    }`}
                  >
                    {subj}
                  </button>
                );
              })}
            </div>

            <div className="flex items-center gap-2 shrink-0">
              <select
                aria-label="Lọc theo tình trạng sách"
                value={conditionFilter}
                onChange={(e) => {
                  const value = e.target.value;
                  if (value === "ALL" || value === "NEW" || value === "GOOD" || value === "USED") {
                    onFilterChange({ conditionFilter: value });
                  }
                }}
                className="px-2.5 py-1.5 bg-[#F1F5F9] rounded-lg text-xs text-slate-600 focus:outline-none"
              >
                <option value="ALL">Tình trạng: Tất cả</option>
                <option value="NEW">Mới 100%</option>
                <option value="GOOD">Còn tốt</option>
                <option value="USED">Đã dùng</option>
              </select>

              <select
                aria-label="Lọc theo trạng thái còn sách"
                value={statusFilter}
                onChange={(e) => {
                  const value = e.target.value;
                  if (value === "AVAILABLE" || value === "SOLD" || value === "ALL") {
                    onFilterChange({ statusFilter: value });
                  }
                }}
                className="px-2.5 py-1.5 bg-[#F1F5F9] rounded-lg text-xs text-slate-600 focus:outline-none"
              >
                <option value="AVAILABLE">Còn sách</option>
                <option value="SOLD">Đã bán/xong</option>
                <option value="ALL">Mọi trạng thái</option>
              </select>
            </div>
          </div>
        </div>

        {activeTab === "mine" && (
          <div className="flex items-center justify-between bg-blue-50/70 rounded-xl px-4 py-2.5 text-xs text-blue-900">
            <span className="font-medium tabular-nums">
              Đang lọc các tin sách do bạn đăng ({totalCount} tin)
            </span>
            <button
              type="button"
              onClick={() => onFilterChange({ activeTab: "all" })}
              className="text-blue-700 underline font-medium hover:text-blue-900"
            >
              Xem tất cả sách trên chợ
            </button>
          </div>
        )}

        {(hasInitialError || (loadError && listings.length === 0)) && (
          <div role="alert" aria-live="polite" className="bg-red-50 rounded-xl p-5 text-center space-y-2">
            <p className="text-sm font-semibold text-red-800">
              {loadError ?? "Không tải được danh sách sách. Vui lòng thử lại."}
            </p>
            <button
              type="button"
              onClick={onRetryInitial}
              className="px-3 py-1.5 bg-red-100 hover:bg-red-200 text-red-800 text-xs font-semibold rounded-lg transition"
            >
              Tải lại danh sách
            </button>
          </div>
        )}

        {loadError && listings.length > 0 && (
          <div role="alert" aria-live="polite" className="flex items-center justify-between gap-3 bg-amber-50 rounded-xl px-4 py-2.5 text-xs text-amber-900">
            <span>Không làm mới được dữ liệu ({loadError}). Đang hiển thị bản đã lưu.</span>
            <button
              type="button"
              onClick={onRefresh}
              className="px-2.5 py-1 bg-amber-100 hover:bg-amber-200 text-amber-900 font-semibold rounded-lg transition"
            >
              Thử lại
            </button>
          </div>
        )}

        {!hasInitialError && !isLoading && listings.length === 0 && !loadError && (
          <div className="bg-white rounded-xl p-12 text-center shadow-subtle space-y-3 max-w-lg mx-auto">
            <div className="w-12 h-12 rounded-xl bg-slate-100 flex items-center justify-center mx-auto text-slate-400">
              <BookMarked className="w-6 h-6 stroke-[1.5]" />
            </div>
            <h3 className="text-base font-bold text-slate-900">
              Không tìm thấy sách giáo trình phù hợp
            </h3>
            <p className="text-xs text-slate-500 leading-relaxed">
              {activeTab === "mine"
                ? "Bạn chưa đăng bài chia sẻ sách nào. Đăng giáo trình cũ để giúp các khóa sau nhé!"
                : "Thử thay đổi từ khóa tìm kiếm hoặc chọn khoa/môn học khác."}
            </p>
            <div className="pt-2">
              <Link
                href="/books/create"
                className="inline-flex items-center gap-1.5 px-4 py-2 bg-slate-900 text-white rounded-lg text-xs font-semibold hover:bg-slate-800 transition active:scale-[0.98]"
              >
                <Plus className="w-3.5 h-3.5 stroke-[2]" />
                <span>Đăng bán hoặc trao đổi ngay</span>
              </Link>
            </div>
          </div>
        )}

        {isLoading && listings.length === 0 && !hasInitialError && (
          <div role="status" className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-5">
            {Array.from({ length: 6 }, (_, index) => (
              <div key={index} className="bg-white rounded-xl p-4 shadow-subtle h-64 animate-pulse" />
            ))}
          </div>
        )}

        {!hasInitialError && listings.length > 0 && (
          <>
            <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-5 items-start">
              {listings.map((item) => (
                <BookListingCard
                  key={item.id}
                  item={item}
                  isOwner={user?.id === item.owner_user_id}
                  togglingId={mutatingId.togglingId}
                  deletingId={mutatingId.deletingId}
                  refreshing={isRefreshing}
                  handleToggleStatus={onToggleStatus}
                  handleDeleteListing={onDeleteListing}
                />
              ))}
            </div>

            {totalCount > BOOK_MARKET_PAGE_SIZE && (
              <nav
                aria-label="Phân trang chợ sách"
                className="flex items-center justify-between bg-white rounded-xl px-4 py-3 text-xs text-slate-700 shadow-subtle tabular-nums"
              >
                <span>
                  {page * BOOK_MARKET_PAGE_SIZE + 1}–{Math.min((page + 1) * BOOK_MARKET_PAGE_SIZE, totalCount)} / {totalCount} tin (Trang {page + 1}/{totalPages})
                </span>
                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    onClick={() => onPageChange(Math.max(0, page - 1))}
                    disabled={page === 0 || isRefreshing}
                    className="min-h-10 rounded-lg border border-slate-200 px-3 py-1.5 font-semibold hover:bg-slate-50 disabled:opacity-40"
                  >
                    Trước
                  </button>
                  <button
                    type="button"
                    onClick={() => onPageChange(page + 1)}
                    disabled={(page + 1) * BOOK_MARKET_PAGE_SIZE >= totalCount || isRefreshing}
                    className="min-h-10 rounded-lg border border-slate-200 px-3 py-1.5 font-semibold hover:bg-slate-50 disabled:opacity-40"
                  >
                    Sau
                  </button>
                </div>
              </nav>
            )}
          </>
        )}
      </div>
    </PortalLayout>
  );
}

function BookMarketConnected({
  queryClient,
  initialListings,
  initialTotalCount,
  initialError,
  initialUserId,
  browserUserId,
}: BookMarketProps & {
  queryClient: QueryClient;
  browserUserId: string | null | undefined;
}) {
  const router = useRouter();
  const inFlight = useRef(false);
  const { data: user } = useGetIdentity<AppUserIdentity>();
  const activeUserId = browserUserId ?? user?.id ?? initialUserId ?? null;

  const [filters, setFilters] = useState<BookMarketFilters>(DEFAULT_BOOK_MARKET_FILTERS);
  const [searchInput, setSearchInput] = useState(DEFAULT_BOOK_MARKET_FILTERS.searchQuery);
  const [page, setPage] = useState(0);
  const [togglingId, setTogglingId] = useState<string | null>(null);
  const [deletingId, setDeletingId] = useState<string | null>(null);

  useEffect(() => {
    if (searchInput === filters.searchQuery) return;
    const timer = window.setTimeout(() => {
      setPage(0);
      setFilters((prev) =>
        prev.searchQuery === searchInput ? prev : { ...prev, searchQuery: searchInput },
      );
    }, 300);
    return () => window.clearTimeout(timer);
  }, [searchInput, filters.searchQuery]);

  const isDefault = isDefaultBookMarketQuery(filters, page);
  const ssrPageData: BookMarketPageResult | undefined =
    isDefault && !initialError && initialUserId === activeUserId
      ? {
          items: initialListings,
          totalCount: initialTotalCount ?? initialListings.length,
          page: 0,
        }
      : undefined;

  const listQuery = useQuery<BookMarketPageResult, Error>({
    queryKey: bookKeys.list(activeUserId, filters, page),
    queryFn: async () => {
      const epoch = captureBookSessionEpoch(activeUserId);
      return fetchBookMarketPage(
        supabaseBrowserClient as unknown as SupabaseLikeClient,
        activeUserId,
        filters,
        page,
        epoch,
      );
    },
    enabled: Boolean(activeUserId) && (!isDefault || !initialError),
    initialData: ssrPageData,
    keepPreviousData: true,
    staleTime: 30_000,
    cacheTime: 5 * 60_000,
    refetchOnWindowFocus: false,
  });

  useEffect(() => {
    if (listQuery.data?.adjustedPage !== undefined && listQuery.data.adjustedPage !== page) {
      setPage(listQuery.data.adjustedPage);
    }
  }, [listQuery.data?.adjustedPage, page]);

  const myCountQuery = useQuery<number, Error>({
    queryKey: bookKeys.myCount(activeUserId),
    queryFn: async () => {
      if (!activeUserId) return 0;
      const epoch = captureBookSessionEpoch(activeUserId);
      const { count, error, status } = await supabaseBrowserClient
        .from("book_listings")
        .select("id", { count: "exact", head: true })
        .eq("owner_user_id", activeUserId);
      if (!isSessionEpochCurrent(epoch, activeUserId)) {
        throw new Error("Phiên đăng nhập đã thay đổi.");
      }
      if (error) {
        const authIssue = isAuthStatusFailure(error, status);
        if (authIssue) {
          invalidateSessionCaches(authIssue, { broadcast: false });
        }
        throw error;
      }
      return count ?? 0;
    },
    enabled: Boolean(activeUserId),
    staleTime: 30_000,
    cacheTime: 5 * 60_000,
    refetchOnWindowFocus: false,
  });

  const handleFilterChange = (patch: Partial<BookMarketFilters>) => {
    if ("searchQuery" in patch) {
      const nextSearch = patch.searchQuery ?? "";
      setSearchInput(nextSearch);
      const { searchQuery: _ignored, ...rest } = patch;
      if (nextSearch === "") {
        setPage(0);
        setFilters((prev) => ({ ...prev, ...rest, searchQuery: "" }));
      } else if (Object.keys(rest).length > 0) {
        setPage(0);
        setFilters((prev) => ({ ...prev, ...rest }));
      }
      return;
    }
    setPage(0);
    setFilters((prev) => ({ ...prev, ...patch }));
  };

  const handleToggleStatus = async (item: BookListingSummary) => {
    if (inFlight.current || listQuery.isFetching || !activeUserId || activeUserId !== item.owner_user_id) return;
    inFlight.current = true;
    const epoch = captureBookSessionEpoch(activeUserId);
    const mutationToken = allocateBookMutationToken(item.id);
    const nextStatus = item.status === "AVAILABLE" ? "SOLD" : "AVAILABLE";
    setTogglingId(item.id);

    try {
      const { data, error: updateErr } = await supabaseBrowserClient
        .from("book_listings")
        .update({ status: nextStatus })
        .eq("id", item.id)
        .eq("owner_user_id", activeUserId)
        .select(BOOK_MUTATION_RETURN_COLUMNS)
        .maybeSingle();

      if (updateErr) throw updateErr;
      if (!data) throw new Error("Tin không còn tồn tại hoặc bạn không có quyền sửa.");

      await reconcileBookMutation({
        queryClient,
        userId: activeUserId,
        epoch,
        mutationToken,
        kind: "edit",
        listingId: item.id,
        previous: item,
        updated: data as BookListingSummary,
      });
    } catch (err: unknown) {
      alert("Không thể cập nhật trạng thái: " + getErrorMessage(err, "Đã xảy ra lỗi"));
    } finally {
      setTogglingId(null);
      inFlight.current = false;
    }
  };

  const handleDeleteListing = async (item: BookListingSummary) => {
    if (inFlight.current || listQuery.isFetching || !activeUserId || activeUserId !== item.owner_user_id) return;
    const confirmDelete = window.confirm(
      `Bạn có chắc chắn muốn xóa tin sách "${item.title}" không? Thao tác này không thể hoàn tác.`
    );
    if (!confirmDelete) return;

    inFlight.current = true;
    const epoch = captureBookSessionEpoch(activeUserId);
    const mutationToken = allocateBookMutationToken(item.id);
    setDeletingId(item.id);
    try {
      const { data, error: delErr } = await supabaseBrowserClient
        .from("book_listings")
        .delete()
        .eq("id", item.id)
        .eq("owner_user_id", activeUserId)
        .select("id")
        .maybeSingle();

      if (delErr) throw delErr;
      if (!data) throw new Error("Tin không còn tồn tại hoặc bạn không có quyền xóa.");

      await reconcileBookMutation({
        queryClient,
        userId: activeUserId,
        epoch,
        mutationToken,
        kind: "delete",
        listingId: item.id,
        previous: item,
      });

      if (
        item.image_path?.startsWith(`${activeUserId}/${item.id}/`) &&
        !(await deleteUnreferencedBookImage(item.image_path))
      ) {
        alert("Đã xóa tin, nhưng chưa dọn được ảnh. Vui lòng liên hệ quản trị viên.");
      }
    } catch (err: unknown) {
      alert("Không thể xóa tin sách: " + getErrorMessage(err, "Đã xảy ra lỗi"));
    } finally {
      setDeletingId(null);
      inFlight.current = false;
    }
  };

  const resolvedListings = useMemo(
    () => listQuery.data?.items ?? (isDefault ? initialListings : []),
    [listQuery.data?.items, isDefault, initialListings],
  );
  const resolvedTotalCount =
    listQuery.data?.totalCount ?? (isDefault ? (initialTotalCount ?? initialListings.length) : 0);
  const fallbackMyCount = useMemo(
    () => (activeUserId ? resolvedListings.filter((l) => l.owner_user_id === activeUserId).length : 0),
    [resolvedListings, activeUserId],
  );

  return (
    <BookMarketView
      user={user}
      listings={resolvedListings}
      totalCount={resolvedTotalCount}
      myBookCount={myCountQuery.data ?? fallbackMyCount}
      page={page}
      filters={{ ...filters, searchQuery: searchInput }}
      isLoading={listQuery.isLoading && !listQuery.data}
      isRefreshing={listQuery.isFetching}
      loadError={listQuery.error ? listQuery.error.message : null}
      hasInitialError={initialError && resolvedListings.length === 0}
      mutatingId={{ togglingId, deletingId }}
      onFilterChange={handleFilterChange}
      onPageChange={setPage}
      onRefresh={() => {
        if (!listQuery.isFetching) void listQuery.refetch();
      }}
      onRetryInitial={() => {
        if (initialError) router.refresh();
        else if (!listQuery.isFetching) void listQuery.refetch();
      }}
      onToggleStatus={handleToggleStatus}
      onDeleteListing={handleDeleteListing}
    />
  );
}

function BookMarketStandalone({
  initialListings,
  initialTotalCount,
  initialError,
}: BookMarketProps) {
  const router = useRouter();
  const { data: user } = useGetIdentity<AppUserIdentity>();
  const [filters, setFilters] = useState<BookMarketFilters>(DEFAULT_BOOK_MARKET_FILTERS);
  const [page, setPage] = useState(0);

  const filtered = useMemo(() => {
    let result = [...initialListings];
    if (filters.activeTab === "mine") {
      if (!user?.id) return [];
      result = result.filter((l) => l.owner_user_id === user.id);
    }
    if (filters.statusFilter !== "ALL") result = result.filter((l) => l.status === filters.statusFilter);
    if (filters.dealFilter !== "ALL") result = result.filter((l) => l.deal_type === filters.dealFilter);
    if (filters.conditionFilter !== "ALL") result = result.filter((l) => l.condition === filters.conditionFilter);
    if (filters.selectedSubject !== "Tất cả") {
      result = result.filter((l) => matchesSubjectChip(l.subject, filters.selectedSubject));
    }
    if (filters.searchQuery.trim()) {
      const q = filters.searchQuery.toLowerCase().trim();
      result = result.filter(
        (l) =>
          l.title.toLowerCase().includes(q) ||
          l.subject.toLowerCase().includes(q) ||
          l.description.toLowerCase().includes(q) ||
          l.seller_name.toLowerCase().includes(q),
      );
    }
    return result;
  }, [initialListings, filters, user?.id]);

  const myBookCount = useMemo(
    () => (user?.id ? initialListings.filter((l) => l.owner_user_id === user.id).length : 0),
    [initialListings, user?.id],
  );

  return (
    <BookMarketView
      user={user}
      listings={filtered}
      totalCount={initialTotalCount ?? filtered.length}
      myBookCount={myBookCount}
      page={page}
      filters={filters}
      isLoading={false}
      isRefreshing={false}
      loadError={null}
      hasInitialError={initialError}
      mutatingId={{ togglingId: null, deletingId: null }}
      onFilterChange={(patch) => {
        setPage(0);
        setFilters((prev) => ({ ...prev, ...patch }));
      }}
      onPageChange={setPage}
      onRefresh={() => router.refresh()}
      onRetryInitial={() => router.refresh()}
      onToggleStatus={async () => {}}
      onDeleteListing={async () => {}}
    />
  );
}

export default function BookMarket(props: BookMarketProps) {
  const { initialError, initialUserId } = props;
  const router = useRouter();
  const browserUserId = useBrowserSessionUserId();
  const queryClient = useOptionalQueryClient();
  const sessionMismatch =
    !initialError && browserUserId !== undefined && browserUserId !== initialUserId;
  const [sessionRetryNeeded, setSessionRetryNeeded] = useState(false);

  useEffect(() => {
    if (!sessionMismatch) {
      setSessionRetryNeeded(false);
      return;
    }
    router.refresh();
    const timeout = window.setTimeout(() => setSessionRetryNeeded(true), 5000);
    return () => window.clearTimeout(timeout);
  }, [router, sessionMismatch, browserUserId]);

  if (sessionMismatch) {
    return (
      <PortalLayout>
        <div role="status" className="py-12 text-center text-slate-500">
          {sessionRetryNeeded ? (
            <>
              <p>Chưa thể đồng bộ phiên. Vui lòng thử lại.</p>
              <button type="button" onClick={() => window.location.reload()}>
                Thử lại
              </button>
            </>
          ) : (
            <p>Đang xác minh phiên...</p>
          )}
        </div>
      </PortalLayout>
    );
  }

  if (queryClient) {
    return <BookMarketConnected {...props} queryClient={queryClient} browserUserId={browserUserId} />;
  }

  return <BookMarketStandalone {...props} />;
}

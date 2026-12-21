"use client";

import React, { useCallback, useEffect, useRef, useState } from "react";
import Link from "next/link";
import { AdminLayout } from "@/components/layout/AdminLayout";
import { AdminWorklistToolbar } from "@/components/admin/AdminWorklistToolbar";
import { AdminRowActions } from "@/components/admin/AdminRowActions";
import { FullImageFrame } from "@/components/ui/FullImageFrame";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { getBookImageUrl, deleteUnreferencedBookImage } from "@/utils/bookImages";
import type { BookListingItem } from "@/types/books";
import { getErrorMessage } from "@/utils/errorMessage";
import { needsContactReview } from "@/utils/bookAdmin";
import {
  getAdjustedBookPage,
  getBookPageRange,
  isBookRangeNotSatisfiableError,
} from "@/utils/bookAdminPagination";
import { sanitizePostgrestSearchTerm } from "@/utils/adminUsers";
import { clearClientBriefingCache } from "@/features/admin-briefing/clientCache";
import {
  allocateBookMutationToken,
  bookKeys,
  captureBookSessionEpoch,
  isAuthStatusFailure,
  reconcileBookMutation,
  useOptionalQueryClient,
} from "@/features/books/queries";
import {
  invalidateSessionCaches,
  isSessionEpochCurrent,
  subscribeSessionInvalidation,
} from "@/utils/sessionCacheCoordinator";
import {
  BookOpen,
  ExternalLink,
  Loader2,
  RefreshCw,
} from "lucide-react";

const CONDITION_LABEL: Record<string, string> = {
  NEW: "Mới 100%",
  GOOD: "Còn tốt",
  USED: "Đã qua sử dụng",
};

const PAGE_SIZE = 25;

export default function AdminBookManagementPage() {
  const queryClient = useOptionalQueryClient();
  const queryClientRef = useRef(queryClient);
  queryClientRef.current = queryClient;
  const [listings, setListings] = useState<BookListingItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [searchQuery, setSearchQuery] = useState("");
  const [searchInput, setSearchInput] = useState("");
  const [statusFilter, setStatusFilter] = useState<"ALL" | "AVAILABLE" | "SOLD" | "HIDDEN">("ALL");
  const [dealFilter, setDealFilter] = useState<"ALL" | "SALE" | "EXCHANGE">("ALL");
  const [busyId, setBusyId] = useState<string | null>(null);
  const [page, setPage] = useState(0);
  const [totalCount, setTotalCount] = useState(0);
  const [stats, setStats] = useState({ total: 0, available: 0, sold: 0, exchange: 0 });
  const requestId = useRef(0);
  const [refreshNonce, setRefreshNonce] = useState(0);

  useEffect(() => {
    return subscribeSessionInvalidation(() => {
      requestId.current += 1;
      setListings([]);
      setTotalCount(0);
      setStats({ total: 0, available: 0, sold: 0, exchange: 0 });
      setError(null);
    });
  }, []);

  const loadData = useCallback(async () => {
    const currentRequest = ++requestId.current;
    const epoch = captureBookSessionEpoch();
    setLoading(true);
    setError(null);
    try {
      const search = sanitizePostgrestSearchTerm(searchQuery);
      let query = supabaseBrowserClient.from("book_listings")
        .select(`*, profiles:owner_user_id(display_name, student_id)${search ? ", matched_owner:owner_user_id(student_id)" : ""}`, { count: "exact" });
      if (statusFilter === "HIDDEN") query = query.eq("is_hidden", true);
      else if (statusFilter !== "ALL") query = query.eq("is_hidden", false).eq("status", statusFilter);
      if (dealFilter !== "ALL") query = query.eq("deal_type", dealFilter);
      if (search) {
        const matches = ["title", "subject", "seller_name", "contact"].map((field) => `${field}.ilike.%${search}%`);
        matches.push("matched_owner.not.is.null");
        query = query.ilike("matched_owner.student_id", `%${search}%`);
        query = query.or(matches.join(","));
      }
      const { from, to } = getBookPageRange(page, PAGE_SIZE);
      const { data, error: err, count, status } = await query
        .order("created_at", { ascending: false }).order("id", { ascending: true })
        .range(from, to).returns<BookListingItem[]>();

      if (currentRequest !== requestId.current) return;
      if (epoch.userId && !isSessionEpochCurrent(epoch)) return;
      if (err) {
        const authIssue = isAuthStatusFailure(err, status);
        if (authIssue) {
          invalidateSessionCaches(authIssue, { broadcast: false });
          setListings([]);
          setTotalCount(0);
          throw new Error(
            authIssue === "session-expired"
              ? "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại."
              : "Quyền quản trị đã thay đổi hoặc bị thu hồi.",
          );
        }
        if (page > 0 && isBookRangeNotSatisfiableError(err, status)) {
          setPage(getAdjustedBookPage(page, PAGE_SIZE, count) ?? Math.max(0, page - 1));
          return;
        }
        throw err;
      }
      const adjustedPage = getAdjustedBookPage(page, PAGE_SIZE, count);
      if (adjustedPage !== null) {
        setPage(adjustedPage);
        return;
      }
      const nextRows = data || [];
      setListings(nextRows);
      setTotalCount(count ?? 0);
      const qc = queryClientRef.current;
      if (qc && epoch.userId && isSessionEpochCurrent(epoch)) {
        qc.setQueryData(
          bookKeys.adminList(epoch.userId, { statusFilter, dealFilter, searchQuery }, page),
          { items: nextRows, totalCount: count ?? 0 },
        );
      }
    } catch (err: unknown) {
      if (currentRequest !== requestId.current) return;
      setError(getErrorMessage(err, "Không thể tải danh sách sách giáo trình."));
    } finally {
      if (currentRequest === requestId.current) setLoading(false);
    }
  }, [statusFilter, dealFilter, searchQuery, page]);

  const loadStats = useCallback(async () => {
    const epoch = captureBookSessionEpoch();
    const [all, available, sold, exchange] = await Promise.all([
      supabaseBrowserClient.from("book_listings").select("id", { count: "exact", head: true }),
      supabaseBrowserClient.from("book_listings").select("id", { count: "exact", head: true }).eq("is_hidden", false).eq("status", "AVAILABLE"),
      supabaseBrowserClient.from("book_listings").select("id", { count: "exact", head: true }).eq("is_hidden", false).eq("status", "SOLD"),
      supabaseBrowserClient.from("book_listings").select("id", { count: "exact", head: true }).eq("deal_type", "EXCHANGE"),
    ]);
    if (epoch.userId && !isSessionEpochCurrent(epoch)) return;
    const failedRes = [all, available, sold, exchange].find((res) => res.error);
    if (failedRes?.error) {
      const authIssue = isAuthStatusFailure(failedRes.error, failedRes.status);
      if (authIssue) {
        invalidateSessionCaches(authIssue, { broadcast: false });
        setStats({ total: 0, available: 0, sold: 0, exchange: 0 });
      }
      return;
    }
    const nextStats = {
      total: all.count || 0,
      available: available.count || 0,
      sold: sold.count || 0,
      exchange: exchange.count || 0,
    };
    setStats(nextStats);
    const qc = queryClientRef.current;
    if (qc && epoch.userId) {
      qc.setQueryData(bookKeys.adminStats(epoch.userId), nextStats);
    }
  }, []);

  useEffect(() => { void loadStats(); }, [loadStats]);

  useEffect(() => {
    const timeout = window.setTimeout(() => {
      setPage(0);
      setSearchQuery(searchInput);
    }, 300);
    return () => window.clearTimeout(timeout);
  }, [searchInput]);

  useEffect(() => {
    loadData();
  }, [loadData, refreshNonce]);

  // Filtered listings
  const filteredListings = listings;

  // Admin action: Toggle status
  const handleToggleStatus = async (item: BookListingItem) => {
    if (busyId) return;
    const epoch = captureBookSessionEpoch();
    const mutationToken = allocateBookMutationToken(item.id);
    const nextStatus = item.status === "AVAILABLE" ? "SOLD" : "AVAILABLE";
    setBusyId(item.id);

    try {
      const { error: updErr } = await supabaseBrowserClient.rpc("admin_moderate_book", {
        p_listing_id: item.id,
        p_action: nextStatus === "SOLD" ? "MARK_SOLD" : "MARK_AVAILABLE",
      });

      if (updErr) throw updErr;

      clearClientBriefingCache();
      if (epoch.userId) {
        await reconcileBookMutation({
          queryClient,
          userId: epoch.userId,
          epoch,
          mutationToken,
          kind: "edit",
          listingId: item.id,
          previous: item,
          updated: { ...item, status: nextStatus },
        });
      }
      await loadStats();
      setRefreshNonce((value) => value + 1);
    } catch (err: unknown) {
      alert("Lỗi khi cập nhật trạng thái: " + getErrorMessage(err, "Thao tác thất bại"));
    } finally {
      setBusyId(null);
    }
  };

  const handleToggleHidden = async (item: BookListingItem) => {
    if (busyId) return;
    const epoch = captureBookSessionEpoch();
    const mutationToken = allocateBookMutationToken(item.id);
    const isHidden = !item.is_hidden;
    if (!window.confirm(`${isHidden ? "Ẩn" : "Hiện lại"} tin sách "${item.title}"?`)) return;
    setBusyId(item.id);
    try {
      const { error: rpcError } = await supabaseBrowserClient.rpc("admin_moderate_book", {
        p_listing_id: item.id, p_action: isHidden ? "HIDE" : "RESTORE",
      });
      if (rpcError) throw rpcError;
      clearClientBriefingCache();
      if (epoch.userId) {
        await reconcileBookMutation({
          queryClient,
          userId: epoch.userId,
          epoch,
          mutationToken,
          kind: isHidden ? "hide" : "restore",
          listingId: item.id,
          previous: item,
          updated: { ...item, is_hidden: isHidden },
        });
      }
      await loadStats();
      setRefreshNonce((value) => value + 1);
    } catch (err: unknown) {
      alert("Không thể thay đổi hiển thị: " + getErrorMessage(err, "Vui lòng thử lại"));
    } finally {
      setBusyId(null);
    }
  };

  // Admin action: Delete listing
  const handleDeleteListing = async (item: BookListingItem) => {
    if (busyId) return;
    const epoch = captureBookSessionEpoch();
    const mutationToken = allocateBookMutationToken(item.id);
    const confirmDel = window.confirm(
      `[ADMIN ACTION] Bạn có chắc muốn xóa tin sách "${item.title}" của người bán "${item.seller_name}" không? Thao tác này sẽ xóa vĩnh viễn bài đăng.`
    );
    if (!confirmDel) return;

    setBusyId(item.id);
    try {
      const { data, error: delErr } = await supabaseBrowserClient
        .from("book_listings")
        .delete()
        .eq("id", item.id)
        .select("id")
        .maybeSingle();

      if (delErr) throw delErr;
      if (!data) throw new Error("Tin không còn tồn tại hoặc bạn không có quyền xóa.");

      clearClientBriefingCache();
      if (epoch.userId) {
        await reconcileBookMutation({
          queryClient,
          userId: epoch.userId,
          epoch,
          mutationToken,
          kind: "delete",
          listingId: item.id,
          previous: item,
        });
      }
      await loadStats();
      if (listings.length === 1 && page > 0) setPage((current) => current - 1);
      else setRefreshNonce((value) => value + 1);
      if (item.image_path && !(await deleteUnreferencedBookImage(item.image_path))) {
        alert("Đã xóa tin, nhưng chưa dọn được ảnh. Vui lòng liên hệ quản trị viên.");
      }
    } catch (err: unknown) {
      alert("Không thể xóa bài đăng: " + getErrorMessage(err, "Đã xảy ra lỗi"));
    } finally {
      setBusyId(null);
    }
  };

  const rowActions = (item: BookListingItem) => ({
    label: item.title,
    busy: busyId !== null,
    primary: { label: item.is_hidden ? "Hiện lại" : "Ẩn tin", onClick: () => void handleToggleHidden(item) },
    actions: [
      { label: "Xem tin", href: `/books/${item.id}` },
      { label: item.status === "SOLD" ? "Mở bán lại" : "Đánh dấu đã bán", onClick: () => void handleToggleStatus(item) },
      { label: "Xóa tin", onClick: () => void handleDeleteListing(item), destructive: true },
    ],
  });

  return (
    <AdminLayout>
      <div className="space-y-6">
        {/* Top Header */}
        <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
          <div>
            <h1 className="admin-heading">
              Chợ sách
            </h1>
            <p className="mt-1 text-sm leading-6 text-slate-600">
              Kiểm tra tin đăng và xử lý vi phạm.
            </p>
          </div>

          <div className="flex items-center gap-2">
            <Link
              href="/books"
              target="_blank"
              className="inline-flex items-center gap-1.5 px-3 py-2 bg-white text-slate-700 hover:bg-slate-100 rounded-lg text-xs font-semibold transition"
            >
              <span>Xem trang Sinh viên</span>
              <ExternalLink className="w-3.5 h-3.5 stroke-[1.5]" aria-hidden="true" />
            </Link>

            <button
              type="button"
              onClick={loadData}
              disabled={loading}
              aria-label="Làm mới dữ liệu"
              className="p-2 bg-white text-slate-600 hover:text-slate-900 hover:bg-slate-100 rounded-lg transition"
              title="Làm mới dữ liệu"
            >
              <RefreshCw className={`w-4 h-4 stroke-[1.5] ${loading ? "animate-spin" : ""}`} aria-hidden="true" />
            </button>
          </div>
        </div>

        <p className="text-sm text-slate-600 tabular-nums">Tổng tin {stats.total} · Đang rao {stats.available} · Đã bán {stats.sold} · Trao đổi {stats.exchange}</p>
        <AdminWorklistToolbar searchLabel="Tìm tin sách" searchValue={searchInput} onSearchChange={setSearchInput} searchPlaceholder="Tên sách, môn, người bán, SĐT" filters={<>
          <label className="text-sm text-slate-700">Trạng thái
            <select value={statusFilter} onChange={(e) => { const value = e.target.value; if (value === "ALL" || value === "AVAILABLE" || value === "SOLD" || value === "HIDDEN") { setPage(0); setStatusFilter(value); } }} className="mt-1 block min-h-11 rounded-lg border border-slate-300 bg-white px-3 text-sm">
              <option value="ALL">Tất cả</option><option value="AVAILABLE">Còn sách</option><option value="SOLD">Đã bán</option><option value="HIDDEN">Đã ẩn</option>
            </select>
          </label>
          <label className="text-sm text-slate-700">Hình thức
            <select value={dealFilter} onChange={(e) => { const value = e.target.value; if (value === "ALL" || value === "SALE" || value === "EXCHANGE") { setPage(0); setDealFilter(value); } }} className="mt-1 block min-h-11 rounded-lg border border-slate-300 bg-white px-3 text-sm">
              <option value="ALL">Tất cả</option><option value="SALE">Bán lại</option><option value="EXCHANGE">Trao đổi</option>
            </select>
          </label>
        </>} />

        {/* Error message */}
        {error && (
          <div role="alert" aria-live="polite" className="bg-red-50 text-red-800 rounded-xl p-4 text-sm font-medium flex items-center justify-between gap-3">
            <span>{error}</span>
            <button
              type="button"
              onClick={() => void loadData()}
              className="px-3 py-1.5 rounded-lg bg-red-100 hover:bg-red-200 text-xs font-semibold shrink-0"
            >
              Thử lại
            </button>
          </div>
        )}

        {loading && filteredListings.length === 0 ? (
          <div role="status" className="bg-white rounded-xl border border-slate-200 shadow-subtle p-12 text-center text-slate-600 space-y-2">
            <Loader2 className="w-6 h-6 animate-spin mx-auto text-slate-500 stroke-[1.5]" aria-hidden="true" />
            <p className="text-sm">Đang tải dữ liệu chợ sách...</p>
          </div>
        ) : filteredListings.length === 0 ? (
          <div className="bg-white rounded-xl border border-slate-200 shadow-subtle p-12 text-center text-slate-600 space-y-1">
            <BookOpen className="w-8 h-8 stroke-[1.5] mx-auto text-slate-400" aria-hidden="true" />
            <p className="text-sm font-semibold text-slate-800">Không có bài đăng nào</p>
            <p className="text-sm">Thử điều chỉnh bộ lọc hoặc từ khóa tìm kiếm.</p>
          </div>
        ) : (
          <>
            {/* Mobile & Tablet Card List */}
            <div className="lg:hidden space-y-3">
              {filteredListings.map((item) => {
                const imageUrl = getBookImageUrl(item.image_path);
                const isSold = item.status === "SOLD";

                return (
                  <div
                    key={item.id}
                    className={`${
                      isSold ? "bg-slate-50/70" : "bg-white"
                    } rounded-xl p-4 shadow-subtle space-y-3`}
                  >
                    <div className="flex gap-3 min-w-0">
                      <FullImageFrame
                        src={imageUrl}
                        alt={item.title}
                        className="w-14 h-14 rounded-lg p-0.5 shrink-0"
                        fallback={
                          <BookOpen className="w-5 h-5 text-slate-400 stroke-[1.5]" aria-hidden="true" />
                        }
                      />

                      <div className="min-w-0 flex-1 space-y-1">
                        <div className="flex flex-wrap items-center gap-1.5">
                          <span
                            className={`px-2 py-0.5 rounded text-xs font-bold uppercase ${
                              isSold
                                ? "bg-slate-100 text-slate-600"
                                : "bg-emerald-50 text-emerald-800"
                            }`}
                          >
                            {isSold ? "Đã bán" : "Đang rao"}
                          </span>
                          {item.is_hidden && <span className="rounded bg-amber-100 px-2 py-0.5 text-xs font-semibold text-amber-900">Đã ẩn</span>}
                          <span
                            className={`px-1.5 py-0.5 rounded text-xs font-semibold ${
                              item.deal_type === "SALE"
                                ? "bg-amber-50 text-amber-800"
                                : "bg-teal-50 text-teal-800"
                            }`}
                          >
                            {item.deal_type === "SALE" ? "Bán lại" : "Trao đổi"}
                          </span>
                        </div>

                        <Link
                          href={`/books/${item.id}`}
                          className="block text-sm font-bold text-slate-900 hover:text-blue-600 break-words leading-snug"
                        >
                          {item.title}
                        </Link>
                        <div className="text-xs text-slate-600 truncate">{item.subject}</div>
                        {!item.image_path && <div className="text-xs font-medium text-amber-700">Thiếu ảnh bìa</div>}
                        {needsContactReview(item.contact) && <div className="text-xs font-medium text-amber-700">Kiểm tra thông tin liên hệ</div>}
                      </div>
                    </div>

                    <div className="bg-slate-50 rounded-lg p-3 grid grid-cols-2 gap-2.5 text-xs">
                      <div className="min-w-0">
                        <div className="text-xs text-slate-500 font-medium">Giá bán</div>
                        <div className="mt-0.5 font-bold text-slate-900 tabular-nums">
                          {item.deal_type === "SALE" && item.price_vnd
                            ? `${new Intl.NumberFormat("vi-VN").format(item.price_vnd)} đ`
                            : "Trao đổi"}
                        </div>
                      </div>

                      <div className="min-w-0">
                        <div className="text-xs text-slate-500 font-medium">Tình trạng</div>
                        <div className="mt-0.5 text-slate-700">
                          {CONDITION_LABEL[item.condition] || item.condition}
                        </div>
                      </div>

                      <div className="min-w-0">
                        <div className="text-xs text-slate-500 font-medium">Người đăng</div>
                        <div className="mt-0.5 font-medium text-slate-900 break-words">
                          {item.seller_name}
                        </div>
                        <div className="text-xs text-slate-600 font-mono tabular-nums break-all">
                          {item.contact}
                        </div>
                      </div>

                      <div className="min-w-0">
                        <div className="text-xs text-slate-500 font-medium">Ngày đăng</div>
                        <div className="mt-0.5 text-slate-600 tabular-nums">
                          {new Date(item.created_at).toLocaleDateString("vi-VN")}
                        </div>
                        {item.profiles?.student_id && (
                          <div className="text-xs text-blue-700 font-medium tabular-nums mt-0.5">
                            MSSV: {item.profiles.student_id}
                          </div>
                        )}
                      </div>
                    </div>

                    <AdminRowActions {...rowActions(item)} />
                  </div>
                );
              })}
            </div>

            {/* Data-Dense Table (Pure White Card, No heavy borders, Subtle Rows) */}
            <div className="hidden lg:block bg-white rounded-xl border border-slate-200 shadow-subtle overflow-hidden">
              <div className="overflow-x-auto">
                <table className="w-full text-left text-sm border-collapse">
                  <thead>
                    <tr className="bg-slate-50 text-slate-700 font-semibold text-xs">
                      <th className="py-3 px-4">Ảnh</th>
                      <th className="py-3 px-4">Tên sách và môn học</th>
                      <th className="py-3 px-4">Người đăng</th>
                      <th className="py-3 px-4">Hình thức và tình trạng</th>
                      <th className="py-3 px-4 text-right">Giá bán</th>
                      <th className="py-3 px-4">Trạng thái</th>
                      <th className="py-3 px-4">Ngày đăng</th>
                      <th className="sticky right-0 z-10 bg-[#F8FAFC] py-3 px-4 text-right shadow-[-4px_0_8px_-6px_rgba(15,23,42,0.35)]">Thao tác</th>
                    </tr>
                  </thead>
                  <tbody>
                    {filteredListings.map((item) => {
                      const imageUrl = getBookImageUrl(item.image_path);
                      const isSold = item.status === "SOLD";

                      return (
                        <tr
                          key={item.id}
                          className={`transition-colors ${
                            isSold
                              ? "bg-slate-50/80 hover:bg-slate-100/70"
                              : "even:bg-slate-50/60 hover:bg-slate-100/70"
                          }`}
                        >
                          {/* Ảnh thu nhỏ */}
                          <td className="py-3 px-4">
                            <FullImageFrame
                              src={imageUrl}
                              alt={item.title}
                              className="w-12 h-12 rounded-lg p-0.5 shrink-0"
                              fallback={
                                <BookOpen className="w-4 h-4 text-slate-400 stroke-[1.5]" aria-hidden="true" />
                              }
                            />
                          </td>

                          {/* Tên sách và môn học */}
                          <td className="py-3 px-4 max-w-xs">
                            <Link
                              href={`/books/${item.id}`}
                              className="font-bold text-slate-900 hover:text-blue-600 line-clamp-1 block"
                              title={item.title}
                            >
                              {item.title}
                            </Link>
                            <div className="text-xs text-slate-600 truncate mt-0.5">{item.subject}</div>
                            {!item.image_path && <div className="text-xs font-medium text-amber-700">Thiếu ảnh bìa</div>}
                            {needsContactReview(item.contact) && <div className="text-xs font-medium text-amber-700">Kiểm tra thông tin liên hệ</div>}
                          </td>

                          {/* Người đăng */}
                          <td className="py-3 px-4">
                            <div className="font-semibold text-slate-900">
                              {item.seller_name}
                            </div>
                            <div className="text-xs text-slate-500 font-mono tabular-nums">
                              {item.contact}
                            </div>
                            {item.profiles?.student_id && (
                              <div className="text-xs text-blue-700 font-medium tabular-nums">
                                MSSV: {item.profiles.student_id}
                              </div>
                            )}
                          </td>

                          {/* Hình thức & Tình trạng */}
                          <td className="py-3 px-4">
                            <div className="flex flex-col gap-1 items-start">
                              <span
                                className={`px-1.5 py-0.5 rounded text-xs font-semibold ${
                                  item.deal_type === "SALE"
                                    ? "bg-amber-50 text-amber-800"
                                    : "bg-teal-50 text-teal-800"
                                }`}
                              >
                                {item.deal_type === "SALE" ? "Bán lại" : "Trao đổi"}
                              </span>
                              <span className="text-xs text-slate-600">
                                {CONDITION_LABEL[item.condition] || item.condition}
                              </span>
                            </div>
                          </td>

                          {/* Giá bán */}
                          <td className="py-3 px-4 text-right">
                            {item.deal_type === "SALE" && item.price_vnd ? (
                              <span className="font-bold text-slate-900 tabular-nums whitespace-nowrap">
                                {new Intl.NumberFormat("vi-VN").format(item.price_vnd)} đ
                              </span>
                            ) : (
                              <span className="text-teal-800 font-medium text-xs">
                                Trao đổi
                              </span>
                            )}
                          </td>

                          {/* Trạng thái */}
                          <td className="py-3 px-4">
                            {item.is_hidden && <span className="block mb-1 text-xs font-semibold text-amber-800">Đã ẩn</span>}
                            {isSold ? (
                              <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded text-xs font-semibold bg-slate-100 text-slate-700">
                                Đã bán
                              </span>
                            ) : (
                              <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded text-xs font-semibold bg-emerald-50 text-emerald-800">
                                Đang rao
                              </span>
                            )}
                          </td>

                          {/* Ngày đăng */}
                          <td className="py-3 px-4 text-slate-600 tabular-nums text-xs">
                            {new Date(item.created_at).toLocaleDateString("vi-VN")}
                          </td>

                          {/* Thao tác Admin */}
                          <td className="sticky right-0 bg-white py-3 px-4 text-right shadow-[-4px_0_8px_-6px_rgba(15,23,42,0.35)]">
                            <AdminRowActions {...rowActions(item)} />
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            </div>
            <div className="flex items-center justify-between bg-white rounded-xl border border-slate-200 px-4 py-3 text-sm text-slate-700 shadow-subtle tabular-nums">
              <span>{totalCount === 0 ? "0 tin" : `${page * PAGE_SIZE + 1}–${Math.min((page + 1) * PAGE_SIZE, totalCount)} / ${totalCount} tin`}</span>
              <div className="flex items-center gap-2">
                <button type="button" onClick={() => setPage((current) => Math.max(0, current - 1))} disabled={page === 0 || loading} className="min-h-10 rounded-lg border border-slate-300 px-3 py-1.5 font-medium hover:bg-slate-50 disabled:opacity-40">Trước</button>
                <button type="button" onClick={() => setPage((current) => current + 1)} disabled={(page + 1) * PAGE_SIZE >= totalCount || loading} className="min-h-10 rounded-lg border border-slate-300 px-3 py-1.5 font-medium hover:bg-slate-50 disabled:opacity-40">Sau</button>
              </div>
            </div>
          </>
        )}
      </div>
    </AdminLayout>
  );
}

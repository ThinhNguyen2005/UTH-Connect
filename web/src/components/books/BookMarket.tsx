"use client";

import { getErrorMessage } from "@/utils/errorMessage";
import React, { useEffect, useState, useMemo, useCallback, useRef } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { BookListingCard } from "./BookListingCard";
import type { BookListItem } from "@/types/books";
import { fetchBookListings } from "@/utils/bookListings";
import { useGetIdentity } from "@refinedev/core";
import { PortalLayout } from "@/components/layout/PortalLayout";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { deleteBookImage } from "@/utils/bookImages";
import type { AppUserIdentity } from "@/providers/auth-provider";
import {
  Plus,
  Search,
  ArrowUpDown,
  RefreshCw,
  BookMarked,
  X,
} from "lucide-react";


const POPULAR_SUBJECTS = [
  "Tất cả",
  "Công nghệ thông tin",
  "Kinh tế vận tải",
  "Cơ khí - Ô tô",
  "Hàng hải & Cảng",
  "Điện - Điện tử",
  "Toán & Khoa học cơ bản",
  "Ngoại ngữ",
  "Giáo trình Đại cương",
];

interface Props {
  initialListings: BookListItem[];
  initialError: string | null;
  initialUserId: string | null;
}

export default function BookMarket({ initialListings, initialError, initialUserId }: Props) {
  const router = useRouter();
  const { data: identity, refetch: refetchIdentity } = useGetIdentity<AppUserIdentity>();

  const [listings, setListings] = useState<BookListItem[]>(initialListings);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(initialError);
  const requestId = useRef(0);
  const mutationInFlight = useRef(false);
  const sessionUserId = useRef(initialUserId);
  const [confirmedUserId, setConfirmedUserId] = useState<string | null>(null);
  const user = identity?.id === confirmedUserId ? identity : null;

  // Filters & State
  const [searchQuery, setSearchQuery] = useState("");
  const [selectedSubject, setSelectedSubject] = useState("Tất cả");
  const [dealFilter, setDealFilter] = useState<"ALL" | "SALE" | "EXCHANGE">("ALL");
  const [conditionFilter, setConditionFilter] = useState<"ALL" | "NEW" | "GOOD" | "USED">("ALL");
  const [statusFilter, setStatusFilter] = useState<"AVAILABLE" | "SOLD" | "ALL">("AVAILABLE");
  const [activeTab, setActiveTab] = useState<"all" | "mine">("all");
  const [sortBy, setSortBy] = useState<"newest" | "price_asc" | "price_desc">("newest");
  const [togglingId, setTogglingId] = useState<string | null>(null);
  const [deletingId, setDeletingId] = useState<string | null>(null);

  const fetchListings = useCallback(async () => {
    const currentRequest = ++requestId.current;
    setLoading(true);
    setError(null);
    try {
      const data = await fetchBookListings(supabaseBrowserClient);
      if (currentRequest === requestId.current) setListings(data);
    } catch (err: unknown) {
      if (currentRequest === requestId.current) {
        setError(getErrorMessage(err, "Không thể tải danh sách sách giáo trình. Vui lòng thử lại."));
      }
    } finally {
      if (currentRequest === requestId.current) setLoading(false);
    }
  }, []);

  useEffect(() => {
    const pendingRequest = requestId;
    let timer: ReturnType<typeof setTimeout> | undefined;
    const { data: { subscription } } = supabaseBrowserClient.auth.onAuthStateChange((_event, session) => {
      const nextUserId = session?.user.id ?? null;
      setConfirmedUserId(nextUserId);
      if (nextUserId === sessionUserId.current) {
        setLoading(false);
        return;
      }
      sessionUserId.current = nextUserId;
      ++requestId.current;
      setListings([]);
      setError(null);
      setLoading(true);
      clearTimeout(timer);
      // Defer Supabase calls until its auth callback has released the session lock.
      timer = setTimeout(() => { void refetchIdentity(); void fetchListings(); }, 0);
    });
    return () => {
      subscription.unsubscribe();
      clearTimeout(timer);
      ++pendingRequest.current;
    };
  }, [fetchListings, refetchIdentity]);

  // Toggle status AVAILABLE <-> SOLD for owner
  const handleToggleStatus = async (item: BookListItem) => {
    if (mutationInFlight.current || togglingId) return;
    mutationInFlight.current = true;
    const nextStatus = item.status === "AVAILABLE" ? "SOLD" : "AVAILABLE";
    setTogglingId(item.id);

    try {
      const { error: updateErr, count } = await supabaseBrowserClient
        .from("book_listings")
        .update({
          status: nextStatus,
          updated_at: new Date().toISOString(),
        }, { count: "exact" })
        .eq("id", item.id);

      if (updateErr) throw updateErr;
      if (count !== 1) throw new Error("Book listing was not updated.");

      setListings((prev) =>
        prev.map((l) => (l.id === item.id ? { ...l, status: nextStatus } : l))
      );
      router.refresh();
    } catch (err: unknown) {
      alert("Không thể cập nhật trạng thái: " + (getErrorMessage(err, "Đã xảy ra lỗi")));
    } finally {
      mutationInFlight.current = false;
      setTogglingId(null);
    }
  };

  // Delete listing for owner
  const handleDeleteListing = async (item: BookListItem) => {
    if (mutationInFlight.current || deletingId) return;
    const confirmDelete = window.confirm(
      `Bạn có chắc chắn muốn xóa tin sách "${item.title}" không? Thao tác này không thể hoàn tác.`
    );
    if (!confirmDelete) return;

    mutationInFlight.current = true;
    setDeletingId(item.id);
    try {
      const { error: delErr, count } = await supabaseBrowserClient
        .from("book_listings")
        .delete({ count: "exact" })
        .eq("id", item.id);

      if (delErr) throw delErr;
      if (count !== 1) throw new Error("Book listing was not deleted.");

      setListings((prev) => prev.filter((l) => l.id !== item.id));
      router.refresh();
      if (item.image_path) {
        try {
          await deleteBookImage(item.image_path);
        } catch {
          alert("Book deleted, but image cleanup failed.");
        }
      }
    } catch (err: unknown) {
      alert("Không thể xóa tin sách: " + (getErrorMessage(err, "Đã xảy ra lỗi")));
    } finally {
      mutationInFlight.current = false;
      setDeletingId(null);
    }
  };

  // Filtered & Sorted listings
  const filteredListings = useMemo(() => {
    let result = [...listings];

    // Tab "Tin của tôi"
    if (activeTab === "mine") {
      if (!user?.id) return [];
      result = result.filter((l) => l.owner_user_id === user.id);
    }

    // Status filter
    if (statusFilter !== "ALL") {
      result = result.filter((l) => l.status === statusFilter);
    }

    // Deal type filter
    if (dealFilter !== "ALL") {
      result = result.filter((l) => l.deal_type === dealFilter);
    }

    // Condition filter
    if (conditionFilter !== "ALL") {
      result = result.filter((l) => l.condition === conditionFilter);
    }

    // Subject filter
    if (selectedSubject !== "Tất cả") {
      result = result.filter(
        (l) =>
          l.subject.toLowerCase().includes(selectedSubject.toLowerCase()) ||
          selectedSubject.toLowerCase().includes(l.subject.toLowerCase())
      );
    }

    // Search query
    if (searchQuery.trim()) {
      const q = searchQuery.toLowerCase().trim();
      result = result.filter(
        (l) =>
          l.title.toLowerCase().includes(q) ||
          l.subject.toLowerCase().includes(q) ||
          l.description.toLowerCase().includes(q) ||
          l.seller_name.toLowerCase().includes(q)
      );
    }

    // Sorting
    result.sort((a, b) => {
      if (sortBy === "price_asc") {
        return (a.price_vnd || 0) - (b.price_vnd || 0);
      }
      if (sortBy === "price_desc") {
        return (b.price_vnd || 0) - (a.price_vnd || 0);
      }
      return new Date(b.created_at).getTime() - new Date(a.created_at).getTime();
    });

    return result;
  }, [
    listings,
    activeTab,
    user?.id,
    statusFilter,
    dealFilter,
    conditionFilter,
    selectedSubject,
    searchQuery,
    sortBy,
  ]);

  const myBookCount = useMemo(() => {
    if (!user?.id) return 0;
    return listings.filter((l) => l.owner_user_id === user.id).length;
  }, [listings, user?.id]);

  return (
    <PortalLayout>
      <div className="space-y-6">
        {/* Header Block: Tonal Layering, No Borders */}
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
                onClick={() => setActiveTab(activeTab === "mine" ? "all" : "mine")}
                className={`px-3 py-2 rounded-lg text-xs font-semibold transition active:scale-[0.98] ${
                  activeTab === "mine"
                    ? "bg-slate-900 text-white"
                    : "bg-white text-slate-700 shadow-subtle hover:bg-slate-100"
                }`}
              >
                Sách của tôi (<span className="tabular-nums">{myBookCount}</span>)
              </button>
            )}

            <Link
              href="/books/create"
              className="inline-flex items-center gap-1.5 px-4 py-2 bg-[#0F5FC2] hover:bg-[#0c4ea3] text-white rounded-lg text-xs font-semibold transition shadow-subtle active:scale-[0.98]"
            >
              <Plus className="w-4 h-4 stroke-[2]" />
              <span>Đăng sách mới</span>
            </Link>
          </div>
        </div>

        {/* Filter & Search Bar Card (White Surface on Slate 50) */}
        <div className="bg-white rounded-xl p-4 shadow-subtle space-y-4">
          {/* Top Row: Search Input + Deal Type + Sort */}
          <div className="grid grid-cols-1 md:grid-cols-12 gap-3">
            {/* Search Input */}
            <div className="md:col-span-6 relative">
              <Search className="w-4 h-4 stroke-[1.5] text-slate-400 absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" />
              <input
                type="text"
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
                placeholder="Tìm tên giáo trình, môn học, tác giả..."
                className="w-full pl-9 pr-8 py-2 bg-[#F1F5F9] rounded-lg text-xs text-slate-900 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-[#0F5FC2]"
              />
              {searchQuery && (
                <button
                  onClick={() => setSearchQuery("")}
                  className="absolute right-2.5 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600"
                >
                  <X className="w-3.5 h-3.5" />
                </button>
              )}
            </div>

            {/* Deal Type Filter */}
            <div className="md:col-span-3">
              <select
                value={dealFilter}
                onChange={(e) => {
                    const value = e.target.value;
                    if (value === "ALL" || value === "SALE" || value === "EXCHANGE") setDealFilter(value);
                  }}
                className="w-full px-3 py-2 bg-[#F1F5F9] rounded-lg text-xs text-slate-700 font-medium focus:outline-none focus:ring-2 focus:ring-[#0F5FC2]"
              >
                <option value="ALL">Hình thức: Tất cả</option>
                <option value="SALE">Chỉ xem sách Bán lại</option>
                <option value="EXCHANGE">Chỉ xem sách Trao đổi</option>
              </select>
            </div>

            {/* Sort Options */}
            <div className="md:col-span-3">
              <select
                value={sortBy}
                onChange={(e) => {
                    const value = e.target.value;
                    if (value === "newest" || value === "price_asc" || value === "price_desc") setSortBy(value);
                  }}
                className="w-full px-3 py-2 bg-[#F1F5F9] rounded-lg text-xs text-slate-700 font-medium focus:outline-none focus:ring-2 focus:ring-[#0F5FC2]"
              >
                <option value="newest">Sắp xếp: Mới nhất</option>
                <option value="price_asc">Giá: Thấp đến cao</option>
                <option value="price_desc">Giá: Cao đến thấp</option>
              </select>
            </div>
          </div>

          {/* Bottom Row: Subject Filter Pills + Status Filter */}
          <div className="flex flex-wrap items-center justify-between gap-3 pt-1">
            {/* Subject filter tags (wrapped cleanly, no raw scrollbar or clipped text) */}
            <div className="flex flex-wrap items-center gap-1.5 text-xs">
              {POPULAR_SUBJECTS.map((subj) => {
                const isSelected = selectedSubject === subj;
                return (
                  <button
                    key={subj}
                    type="button"
                    onClick={() => setSelectedSubject(subj)}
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

            {/* Status & Condition dropdowns */}
            <div className="flex items-center gap-2 shrink-0">
              <select
                value={conditionFilter}
                onChange={(e) => {
                    const value = e.target.value;
                    if (value === "ALL" || value === "NEW" || value === "GOOD" || value === "USED") setConditionFilter(value);
                  }}
                className="px-2.5 py-1.5 bg-[#F1F5F9] rounded-lg text-xs text-slate-600 focus:outline-none"
              >
                <option value="ALL">Tình trạng: Tất cả</option>
                <option value="NEW">Mới 100%</option>
                <option value="GOOD">Còn tốt</option>
                <option value="USED">Đã dùng</option>
              </select>

              <select
                value={statusFilter}
                onChange={(e) => {
                    const value = e.target.value;
                    if (value === "AVAILABLE" || value === "SOLD" || value === "ALL") setStatusFilter(value);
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

        {/* Tab Indicator if filtering "mine" */}
        {activeTab === "mine" && (
          <div className="flex items-center justify-between bg-blue-50/70 rounded-xl px-4 py-2.5 text-xs text-blue-900">
            <span className="font-medium tabular-nums">
              Đang lọc các tin sách do bạn đăng ({filteredListings.length} tin)
            </span>
            <button
              onClick={() => setActiveTab("all")}
              className="text-blue-700 underline font-medium hover:text-blue-900"
            >
              Xem tất cả sách trên chợ
            </button>
          </div>
        )}

        {/* State 1: Error State */}
        {error && (
          <div className="bg-red-50 rounded-xl p-5 text-center space-y-2">
            <p className="text-sm font-semibold text-red-800">{error}</p>
            <button
              onClick={fetchListings}
              className="px-3 py-1.5 bg-red-100 hover:bg-red-200 text-red-800 text-xs font-semibold rounded-lg transition"
            >
              Tải lại danh sách
            </button>
          </div>
        )}

        {/* State 2: Loading Skeleton Grid */}
        {loading && !error && (
          <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-5">
            {[1, 2, 3, 4, 5, 6].map((k) => (
              <div key={k} className="bg-white rounded-xl p-4 shadow-subtle space-y-3 animate-pulse">
                <div className="w-full aspect-[16/10] bg-slate-100 rounded-lg" />
                <div className="h-4 bg-slate-100 rounded w-3/4" />
                <div className="h-3 bg-slate-100 rounded w-1/2" />
                <div className="h-6 bg-slate-100 rounded w-1/3" />
              </div>
            ))}
          </div>
        )}

        {/* State 3: Empty State */}
        {!loading && !error && filteredListings.length === 0 && (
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

        {/* State 4: Content Grid */}
        {!loading && !error && filteredListings.length > 0 && (
          <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-5 items-start">
            {filteredListings.map((item) => (
              <BookListingCard
                key={item.id}
                item={item}
                isOwner={user?.id === item.owner_user_id}
                togglingId={togglingId}
                deletingId={deletingId}
                handleToggleStatus={handleToggleStatus}
                handleDeleteListing={handleDeleteListing}
              />
            ))}
          </div>
        )}
      </div>
    </PortalLayout>
  );
}

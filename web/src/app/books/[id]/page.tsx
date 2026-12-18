"use client";

import { getErrorMessage } from "@/utils/errorMessage";
import React, { useEffect, useState, useCallback, useRef } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useGetIdentity } from "@refinedev/core";
import { PortalLayout } from "@/components/layout/PortalLayout";
import { FullImageFrame } from "@/components/ui/FullImageFrame";
import { BookListingCard } from "@/components/books/BookListingCard";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { getBookImageUrl, deleteUnreferencedBookImage } from "@/utils/bookImages";
import {
  isMissingIsHiddenColumnError,
  RELATED_BOOK_BASE_COLUMNS,
  RELATED_BOOK_COLUMNS_WITH_HIDDEN,
  selectRelatedBooks,
  type RelatedBookCandidate,
} from "@/utils/relatedBooks";
import { extractPhoneForTel, resolveBookZaloUrl } from "@/utils/zaloUrl";
import {
  invalidateSessionCaches,
  isSessionEpochCurrent,
  subscribeSessionInvalidation,
} from "@/utils/sessionCacheCoordinator";
import {
  allocateBookMutationToken,
  BOOK_DETAIL_SELECT,
  BOOK_MUTATION_RETURN_COLUMNS,
  bookKeys,
  captureBookSessionEpoch,
  isAuthStatusFailure,
  reconcileBookMutation,
  useOptionalQueryClient,
} from "@/features/books/queries";
import type { AppUserIdentity } from "@/providers/auth-provider";
import type { BookListingItem, BookListingSummary } from "@/types/books";
import {
  ArrowLeft,
  ArrowRight,
  BookOpen,
  Phone,
  MessageCircle,
  Copy,
  Check,
  ShieldCheck,
  Trash2,
  Edit3,
  Calendar,
  Loader2,
  X,
} from "lucide-react";

const CONDITION_MAP: Record<string, { label: string; badgeClass: string; desc: string }> = {
  NEW: {
    label: "Mới 100%",
    badgeClass: "bg-emerald-50 text-emerald-700",
    desc: "Chưa qua sử dụng, sách nguyên vẹn như lúc mua từ nhà xuất bản.",
  },
  GOOD: {
    label: "Còn tốt",
    badgeClass: "bg-blue-50 text-blue-700",
    desc: "Gáy sách chắc chắn, trang sách sạch sẽ, ít nếp gấp.",
  },
  USED: {
    label: "Đã qua sử dụng",
    badgeClass: "bg-slate-100 text-slate-700",
    desc: "Có thể có bút chì, highlight hoặc ghi chú bài tập trên các trang.",
  },
};

const DEAL_TYPE_MAP: Record<string, { label: string; badgeClass: string }> = {
  SALE: { label: "Bán lại", badgeClass: "bg-amber-50 text-amber-800" },
  EXCHANGE: { label: "Trao đổi sách", badgeClass: "bg-purple-50 text-purple-700" },
};

export default function BookDetailPage({ params }: { params: { id: string } }) {
  const router = useRouter();
  const queryClient = useOptionalQueryClient();
  const inFlight = useRef(false);
  const loadSeq = useRef(0);
  const { data: user } = useGetIdentity<AppUserIdentity>();
  const queryClientRef = useRef(queryClient);
  queryClientRef.current = queryClient;
  const userRef = useRef(user);
  userRef.current = user;

  // Preserve exact useState slot order (0: book, 1: relatedBooks, 2: loading) for unit harness compatibility.
  const [book, setBook] = useState<BookListingItem | null>(() =>
    queryClient && user?.id
      ? (queryClient.getQueryData<BookListingItem>(bookKeys.detail(user.id, params.id)) ?? null)
      : null,
  );
  const [relatedBooks, setRelatedBooks] = useState<BookListingSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [copied, setCopied] = useState(false);
  const [actionBusy, setActionBusy] = useState(false);

  // Edit Modal State (cho Người đăng)
  const [isEditOpen, setIsEditOpen] = useState(false);
  const [editTitle, setEditTitle] = useState("");
  const [editSubject, setEditSubject] = useState("");
  const [editCondition, setEditCondition] = useState<"NEW" | "GOOD" | "USED">("GOOD");
  const [editDealType, setEditDealType] = useState<"SALE" | "EXCHANGE">("SALE");
  const [editPriceVnd, setEditPriceVnd] = useState<string>("");
  const [editDescription, setEditDescription] = useState("");
  const [editContact, setEditContact] = useState("");
  const [editError, setEditError] = useState<string | null>(null);
  const [editSaving, setEditSaving] = useState(false);

  const loadRelatedBooks = useCallback(async (item: BookListingItem, seq: number) => {
    const queryPair = async (withHiddenFilter: boolean) => {
      const cols = withHiddenFilter
        ? RELATED_BOOK_COLUMNS_WITH_HIDDEN
        : RELATED_BOOK_BASE_COLUMNS;
      let sameSubjectQuery = supabaseBrowserClient
        .from("book_listings")
        .select(cols)
        .eq("status", "AVAILABLE")
        .eq("subject", item.subject)
        .neq("id", item.id);
      let recentQuery = supabaseBrowserClient
        .from("book_listings")
        .select(cols)
        .eq("status", "AVAILABLE")
        .neq("id", item.id);

      if (withHiddenFilter) {
        sameSubjectQuery = sameSubjectQuery.eq("is_hidden", false);
        recentQuery = recentQuery.eq("is_hidden", false);
      }

      return Promise.all([
        sameSubjectQuery.order("created_at", { ascending: false }).limit(8),
        recentQuery.order("created_at", { ascending: false }).limit(16),
      ]);
    };

    try {
      let [sameSubjectRes, recentRes] = await queryPair(true);
      if (
        isMissingIsHiddenColumnError(sameSubjectRes.error) ||
        isMissingIsHiddenColumnError(recentRes.error)
      ) {
        [sameSubjectRes, recentRes] = await queryPair(false);
      }

      if (seq !== loadSeq.current) return;
      const mergedMap = new Map<string, RelatedBookCandidate>();
      for (const row of [...(sameSubjectRes.data ?? []), ...(recentRes.data ?? [])]) {
        const candidate = row as unknown as RelatedBookCandidate;
        if (!mergedMap.has(candidate.id)) {
          mergedMap.set(candidate.id, candidate);
        }
      }
      setRelatedBooks(selectRelatedBooks(item, Array.from(mergedMap.values()), 4));
    } catch {
      // Related books are supplemental; keep main book detail visible on failure.
    }
  }, []);

  const syncEditFields = useCallback((item: BookListingItem) => {
    setEditTitle(item.title);
    setEditSubject(item.subject);
    setEditCondition(item.condition);
    setEditDealType(item.deal_type);
    setEditPriceVnd(item.price_vnd ? String(item.price_vnd) : "");
    setEditDescription(item.description || "");
    setEditContact(item.contact);
  }, []);

  const loadBook = useCallback(async () => {
    const seq = ++loadSeq.current;
    const activeUid = userRef.current?.id;
    const qc = queryClientRef.current;
    const epoch = captureBookSessionEpoch(activeUid);
    const cachedDetail =
      qc && activeUid
        ? (qc.getQueryData<BookListingItem>(bookKeys.detail(activeUid, params.id)) ?? null)
        : null;
    if (cachedDetail) {
      setBook(cachedDetail);
      syncEditFields(cachedDetail);
      setLoading(false);
    } else {
      setLoading(true);
      setBook(null);
    }
    setError(null);
    setRelatedBooks([]);
    let loadedItem: BookListingItem | null = null;
    let responseStatus: number | undefined;
    try {
      const { data, error: err, status } = await supabaseBrowserClient
        .from("book_listings")
        .select(BOOK_DETAIL_SELECT)
        .eq("id", params.id)
        .maybeSingle();
      responseStatus = status;

      if (seq !== loadSeq.current) return;
      if (epoch.userId && !isSessionEpochCurrent(epoch)) return;
      if (err) throw err;
      if (!data) {
        setError("Không tìm thấy sách giáo trình hoặc tin đã bị xóa.");
        setBook(null);
        return;
      }

      const item = data as BookListingItem;
      loadedItem = item;
      setBook(item);
      const latestUid = userRef.current?.id ?? activeUid;
      const latestQc = queryClientRef.current;
      if (latestQc && latestUid && isSessionEpochCurrent(epoch, latestUid)) {
        latestQc.setQueryData(bookKeys.detail(latestUid, params.id), item);
      }
      syncEditFields(item);
    } catch (err: unknown) {
      if (seq !== loadSeq.current) return;
      const typedErr =
        err && typeof err === "object"
          ? (err as { status?: number | null; code?: string | null; message?: string | null })
          : null;
      const authIssue = isAuthStatusFailure(typedErr, responseStatus);
      if (authIssue) {
        invalidateSessionCaches(authIssue, { broadcast: false });
        setBook(null);
        setRelatedBooks([]);
        setError(
          authIssue === "session-expired"
            ? "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại."
            : "Bạn không còn quyền truy cập tin sách này.",
        );
      } else if (!cachedDetail) {
        setError(getErrorMessage(err, "Lỗi khi tải thông tin sách giáo trình."));
      }
    } finally {
      if (seq === loadSeq.current) setLoading(false);
    }

    if (loadedItem && seq === loadSeq.current) {
      void loadRelatedBooks(loadedItem, seq);
    }
  }, [params.id, loadRelatedBooks, syncEditFields]);

  useEffect(() => {
    loadBook();
  }, [loadBook]);

  useEffect(() => {
    return subscribeSessionInvalidation(() => {
      loadSeq.current += 1;
      inFlight.current = false;
      setBook(null);
      setRelatedBooks([]);
      setIsEditOpen(false);
      setEditError(null);
      setError(null);
      setLoading(false);
    });
  }, []);

  useEffect(() => {
    if (!isEditOpen) return;
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") {
        setIsEditOpen(false);
      }
    };
    window.addEventListener("keydown", handleKeyDown);
    return () => window.removeEventListener("keydown", handleKeyDown);
  }, [isEditOpen]);

  const isOwner = user?.id && book?.owner_user_id === user.id;
  const imageUrl = getBookImageUrl(book?.image_path);

  // Copy contact to clipboard
  const handleCopyContact = async () => {
    if (!book?.contact) return;
    try {
      await navigator.clipboard.writeText(book.contact);
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch {
      // Fallback
    }
  };

  // Toggle status AVAILABLE <-> SOLD
  const handleToggleStatus = async () => {
    if (!book || !user?.id || user.id !== book.owner_user_id || inFlight.current) return;
    inFlight.current = true;
    const epoch = captureBookSessionEpoch(user.id);
    const mutationToken = allocateBookMutationToken(book.id);
    const nextStatus = book.status === "AVAILABLE" ? "SOLD" : "AVAILABLE";
    setActionBusy(true);

    try {
      const { data, error: updateErr } = await supabaseBrowserClient
        .from("book_listings")
        .update({
          status: nextStatus,
        })
        .eq("id", book.id)
        .eq("owner_user_id", user.id)
        .select(BOOK_MUTATION_RETURN_COLUMNS)
        .maybeSingle();

      if (updateErr) throw updateErr;
      if (!data) throw new Error("Tin không còn tồn tại hoặc bạn không có quyền sửa.");

      const authoritative = { ...book, ...(data as Partial<BookListingItem>) } as BookListingItem;
      const applied = await reconcileBookMutation({
        queryClient,
        userId: user.id,
        epoch,
        mutationToken,
        kind: "edit",
        listingId: book.id,
        previous: book,
        updated: authoritative,
      });
      if (applied) {
        setBook(authoritative);
      }
    } catch (err: unknown) {
      alert("Lỗi cập nhật: " + (getErrorMessage(err, "Thao tác thất bại")));
    } finally {
      setActionBusy(false);
      inFlight.current = false;
    }
  };

  // Delete listing
  const handleDelete = async () => {
    if (!book || !user?.id || user.id !== book.owner_user_id || inFlight.current) return;
    const confirmDel = window.confirm(
      "Bạn có chắc muốn xóa tin đăng này? Thao tác này sẽ xóa vĩnh viễn dữ liệu và ảnh sách."
    );
    if (!confirmDel) return;

    inFlight.current = true;
    const epoch = captureBookSessionEpoch(user.id);
    const mutationToken = allocateBookMutationToken(book.id);
    setActionBusy(true);
    try {
      const { data, error: delErr } = await supabaseBrowserClient
        .from("book_listings")
        .delete()
        .eq("id", book.id)
        .eq("owner_user_id", user.id)
        .select("id")
        .maybeSingle();

      if (delErr) throw delErr;
      if (!data) throw new Error("Tin không còn tồn tại hoặc bạn không có quyền xóa.");

      await reconcileBookMutation({
        queryClient,
        userId: user.id,
        epoch,
        mutationToken,
        kind: "delete",
        listingId: book.id,
        previous: book,
      });

      if (book.image_path?.startsWith(`${user.id}/${book.id}/`) &&
          !(await deleteUnreferencedBookImage(book.image_path))) {
        alert("Đã xóa tin, nhưng chưa dọn được ảnh. Vui lòng liên hệ quản trị viên.");
      }
      router.push("/books");
    } catch (err: unknown) {
      alert("Không thể xóa: " + (getErrorMessage(err, "Đã xảy ra lỗi")));
    } finally {
      setActionBusy(false);
      inFlight.current = false;
    }
  };

  // Submit Edit form
  const handleSaveEdit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!book || !user?.id || user.id !== book.owner_user_id || inFlight.current) return;
    setEditError(null);

    const cleanTitle = editTitle.trim();
    if (!cleanTitle || cleanTitle.length > 160) {
      setEditError("Tiêu đề sách phải từ 1 đến 160 ký tự.");
      return;
    }

    const cleanSubject = editSubject.trim();
    if (!cleanSubject || cleanSubject.length > 100) {
      setEditError("Môn học / Ngành phải từ 1 đến 100 ký tự.");
      return;
    }

    const cleanContact = editContact.trim();
    if (!cleanContact || cleanContact.length < 5) {
      setEditError("Thông tin liên hệ phải từ 5 ký tự trở lên.");
      return;
    }

    let parsedPrice: number | null = null;
    if (editDealType === "SALE") {
      parsedPrice = parseInt(editPriceVnd.replace(/\D/g, ""), 10);
      if (isNaN(parsedPrice) || parsedPrice <= 0) {
        setEditError("Vui lòng nhập giá bán hợp lệ lớn hơn 0 VNĐ.");
        return;
      }
    }

    inFlight.current = true;
    const epoch = captureBookSessionEpoch(user.id);
    const mutationToken = allocateBookMutationToken(book.id);
    setEditSaving(true);
    try {
      const { data, error: updErr } = await supabaseBrowserClient
        .from("book_listings")
        .update({
          title: cleanTitle,
          subject: cleanSubject,
          condition: editCondition,
          deal_type: editDealType,
          price_vnd: editDealType === "SALE" ? parsedPrice : null,
          description: editDescription.trim(),
          contact: cleanContact,
        })
        .eq("id", book.id)
        .eq("owner_user_id", user.id)
        .select(BOOK_MUTATION_RETURN_COLUMNS)
        .maybeSingle();

      if (updErr) throw updErr;
      if (!data) throw new Error("Tin không còn tồn tại hoặc bạn không có quyền sửa.");

      const authoritative = { ...book, ...(data as Partial<BookListingItem>) } as BookListingItem;
      const applied = await reconcileBookMutation({
        queryClient,
        userId: user.id,
        epoch,
        mutationToken,
        kind: "edit",
        listingId: book.id,
        previous: book,
        updated: authoritative,
      });
      if (applied) {
        setBook(authoritative);
      }
      setIsEditOpen(false);
    } catch (err: unknown) {
      setEditError(getErrorMessage(err, "Lỗi khi cập nhật thông tin sách."));
    } finally {
      setEditSaving(false);
      inFlight.current = false;
    }
  };

  // Trích xuất SĐT an toàn cho tel: và URL chuẩn hóa cho Zalo
  const telPhone = extractPhoneForTel(book?.contact);
  const zaloUrl = resolveBookZaloUrl(book?.contact);

  return (
    <PortalLayout>
      <div className="max-w-4xl mx-auto space-y-6">
        {/* Navigation Breadcrumb */}
        <Link
          href="/books"
          className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-500 hover:text-slate-900 transition"
        >
          <ArrowLeft className="w-3.5 h-3.5 stroke-[1.5]" />
          <span>Quay lại Chợ sách giáo trình</span>
        </Link>

        {/* Loading State */}
        {loading && (
          <div role="status" className="bg-white rounded-xl p-12 text-center shadow-subtle space-y-3">
            <Loader2 className="w-6 h-6 animate-spin mx-auto text-slate-400 stroke-[1.5]" aria-hidden="true" />
            <p className="text-xs text-slate-500 font-medium">Đang tải thông tin sách...</p>
          </div>
        )}

        {/* Error State */}
        {!loading && error && (
          <div role="alert" className="bg-white rounded-xl p-10 text-center shadow-subtle space-y-3">
            <h2 className="text-base font-bold text-slate-900">{error}</h2>
            <Link
              href="/books"
              className="inline-block px-4 py-2 bg-slate-900 text-white rounded-lg text-xs font-semibold transition active:scale-[0.98]"
            >
              Về trang Chợ sách
            </Link>
          </div>
        )}

        {/* Content State */}
        {!loading && !error && book && (
          <div className="space-y-6">
            {/* Top Bar dành riêng cho Người đăng (Owner Banner) */}
            {isOwner && (
              <div className="bg-blue-50/70 rounded-xl p-4 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3 text-xs">
                <div className="flex items-center gap-2 text-blue-900 font-semibold">
                  <span>Bạn là người đăng bài viết này.</span>
                  {book.status === "SOLD" ? (
                    <span className="px-2 py-0.5 rounded bg-red-100 text-red-700 font-bold uppercase text-[10px]">
                      Đã bán xong
                    </span>
                  ) : (
                    <span className="px-2 py-0.5 rounded bg-emerald-100 text-emerald-800 font-bold uppercase text-[10px]">
                      Đang hiển thị trên chợ
                    </span>
                  )}
                </div>

                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    onClick={handleToggleStatus}
                    disabled={actionBusy}
                    className="px-3 py-1.5 bg-white hover:bg-slate-100 text-slate-800 rounded-lg font-semibold transition active:scale-[0.98]"
                  >
                    {book.status === "SOLD" ? "Mở lại (Còn sách)" : "Đánh dấu Đã bán"}
                  </button>

                  <button
                    type="button"
                    onClick={() => {
                      syncEditFields(book);
                      setIsEditOpen(true);
                    }}
                    className="inline-flex items-center gap-1 px-3 py-1.5 bg-white hover:bg-slate-100 text-slate-800 rounded-lg font-semibold transition active:scale-[0.98]"
                  >
                    <Edit3 className="w-3.5 h-3.5 stroke-[1.5]" />
                    <span>Sửa tin</span>
                  </button>

                  <button
                    type="button"
                    onClick={handleDelete}
                    disabled={actionBusy}
                    title="Xóa bài đăng"
                    aria-label="Xóa bài đăng"
                    className="p-1.5 bg-white hover:bg-red-50 text-slate-500 hover:text-red-600 rounded-lg transition active:scale-[0.98]"
                  >
                    <Trash2 className="w-4 h-4 stroke-[1.5]" />
                  </button>
                </div>
              </div>
            )}

            {/* Main Details Grid: 2 Columns (Image + Content) */}
            <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
              {/* Left Column: Book Image (5 cols) */}
              <div className="lg:col-span-5 bg-white rounded-xl p-4 shadow-subtle space-y-3">
                <FullImageFrame
                  src={imageUrl}
                  alt={book.title}
                  zoomable
                  zoomLabel="Phóng to ảnh bìa sách"
                  className="w-full aspect-[4/3] min-h-[240px] max-h-[440px] rounded-lg p-2"
                  fallback={
                    <div className="flex flex-col items-center justify-center text-slate-400 gap-2">
                      <BookOpen className="w-12 h-12 stroke-[1.5]" />
                      <span className="text-xs font-medium">Người bán chưa đính kèm ảnh</span>
                    </div>
                  }
                  overlay={
                    book.status === "SOLD" ? (
                      <div className="absolute inset-0 bg-slate-900/50 backdrop-blur-[1px] flex items-center justify-center pointer-events-none">
                        <span className="px-4 py-1.5 bg-red-600 text-white rounded text-sm font-bold uppercase tracking-wider">
                          Đã giao dịch xong
                        </span>
                      </div>
                    ) : null
                  }
                />

                {/* Badges info row */}
                <div className="flex flex-wrap gap-2 pt-1">
                  <span
                    className={`px-2.5 py-1 rounded text-xs font-semibold ${
                      DEAL_TYPE_MAP[book.deal_type]?.badgeClass || "bg-slate-100"
                    }`}
                  >
                    {DEAL_TYPE_MAP[book.deal_type]?.label || book.deal_type}
                  </span>

                  <span
                    className={`px-2.5 py-1 rounded text-xs font-semibold ${
                      CONDITION_MAP[book.condition]?.badgeClass || "bg-slate-100"
                    }`}
                  >
                    {CONDITION_MAP[book.condition]?.label || book.condition}
                  </span>
                </div>
              </div>

              {/* Right Column: Book Info & Contact (7 cols) */}
              <div className="lg:col-span-7 space-y-5">
                {/* Book Header Card */}
                <div className="bg-white rounded-xl p-6 shadow-subtle space-y-3">
                  <div className="text-xs font-semibold text-slate-500 uppercase tracking-wider">
                    {book.subject}
                  </div>

                  <h1 className="text-xl sm:text-2xl font-bold tracking-tight text-slate-900 leading-tight">
                    {book.title}
                  </h1>

                  {/* Price */}
                  <div className="pt-1 flex items-baseline gap-2">
                    {book.deal_type === "SALE" && book.price_vnd ? (
                      <>
                        <span className="text-2xl sm:text-3xl font-bold text-slate-900 tabular-nums">
                          {new Intl.NumberFormat("vi-VN").format(book.price_vnd)}
                        </span>
                        <span className="text-sm font-semibold text-slate-500">VNĐ</span>
                      </>
                    ) : (
                      <span className="text-lg font-bold text-purple-700">
                        Trao đổi sách giáo trình / Cho tặng
                      </span>
                    )}
                  </div>

                  {/* Condition Explainer */}
                  <div className="pt-2">
                    <p className="text-xs text-slate-600 bg-[#F1F5F9] rounded-lg p-3 leading-relaxed">
                      <strong>Tình trạng sách ({CONDITION_MAP[book.condition]?.label}):</strong>{" "}
                      {CONDITION_MAP[book.condition]?.desc}
                    </p>
                  </div>

                  {/* Description */}
                  {book.description && (
                    <div className="bg-[#F8FAFC] rounded-lg p-3.5">
                      <h3 className="text-xs font-semibold text-slate-700 uppercase tracking-wider mb-1.5">
                        Mô tả chi tiết từ người bán
                      </h3>
                      <p className="text-xs text-slate-700 whitespace-pre-wrap leading-relaxed">
                        {book.description}
                      </p>
                    </div>
                  )}

                  <div className="pt-2 text-[11px] text-slate-400 flex items-center gap-1.5 tabular-nums">
                    <Calendar className="w-3.5 h-3.5 stroke-[1.5]" />
                    <span>
                      Đăng ngày {new Date(book.created_at).toLocaleDateString("vi-VN")}
                    </span>
                  </div>
                </div>

                {/* Contact Box (White Card) */}
                <div className="bg-white rounded-xl p-6 shadow-subtle space-y-4">
                  <div className="flex items-center justify-between">
                    <div>
                      <h3 className="text-xs font-semibold text-slate-500 uppercase tracking-wider">
                        Thông tin người bán
                      </h3>
                      <div className="text-base font-bold text-slate-900 mt-0.5">
                        {book.seller_name}
                      </div>
                      {book.profiles?.student_id && (
                        <div className="text-xs text-slate-500 tabular-nums">
                          MSSV: {book.profiles.student_id}
                        </div>
                      )}
                    </div>

                    <div className="w-10 h-10 rounded-lg bg-[#F1F5F9] text-slate-700 flex items-center justify-center font-bold text-sm">
                      {book.seller_name.charAt(0).toUpperCase()}
                    </div>
                  </div>

                  {/* Contact Methods */}
                  <div className="bg-[#F8FAFC] rounded-lg p-3 space-y-2">
                    <div className="text-xs font-medium text-slate-500">
                      Số điện thoại / Zalo:
                    </div>
                    <div className="text-sm font-bold text-slate-900 tracking-wide font-mono tabular-nums break-all">
                      {book.contact}
                    </div>
                  </div>

                  {/* Quick Action Buttons for Buyer */}
                  <div className="grid grid-cols-1 sm:grid-cols-3 gap-2">
                    {/* Call Button */}
                    {telPhone && (
                      <a
                        href={`tel:${telPhone}`}
                        className="inline-flex items-center justify-center gap-1.5 py-2 px-3 bg-slate-900 hover:bg-slate-800 text-white rounded-lg text-xs font-semibold transition active:scale-[0.98]"
                      >
                        <Phone className="w-3.5 h-3.5 stroke-[1.5]" />
                        <span>Gọi điện</span>
                      </a>
                    )}

                    {/* Zalo Button */}
                    {zaloUrl && (
                      <a
                        href={zaloUrl}
                        target="_blank"
                        rel="noopener noreferrer"
                        className="inline-flex items-center justify-center gap-1.5 py-2 px-3 bg-[#0F5FC2] hover:bg-[#0c4ea3] text-white rounded-lg text-xs font-semibold transition active:scale-[0.98]"
                      >
                        <MessageCircle className="w-3.5 h-3.5 stroke-[1.5]" />
                        <span>Mở Zalo</span>
                      </a>
                    )}

                    {/* Copy Button */}
                    <button
                      type="button"
                      onClick={handleCopyContact}
                      className="inline-flex items-center justify-center gap-1.5 py-2 px-3 bg-[#F1F5F9] hover:bg-slate-200 text-slate-700 rounded-lg text-xs font-semibold transition active:scale-[0.98]"
                    >
                      {copied ? (
                        <>
                          <Check className="w-3.5 h-3.5 text-emerald-600 stroke-[1.5]" />
                          <span className="text-emerald-700">Đã sao chép</span>
                        </>
                      ) : (
                        <>
                          <Copy className="w-3.5 h-3.5 stroke-[1.5]" />
                          <span>Sao chép liên hệ</span>
                        </>
                      )}
                    </button>
                  </div>

                  {/* Safe Trading Notice for UTH Students */}
                  <div className="bg-[#F8FAFC] rounded-lg p-3 flex items-start gap-2 text-[11px] text-slate-500 leading-relaxed">
                    <ShieldCheck className="w-4 h-4 text-emerald-600 shrink-0 mt-0.5 stroke-[1.5]" />
                    <span>
                      <strong>Mẹo an toàn:</strong> Nên hẹn gặp nhận sách trực tiếp tại sảnh các cơ sở
                      UTH (CS1 Võ Oanh, CS2 Thủ Đức, CS3 Tô Ký) và kiểm tra kỹ sách trước khi thanh toán.
                    </span>
                  </div>
                </div>
              </div>
            </div>

            {/* Related Books Recommendations (Reuses BookListingCard) */}
            {relatedBooks.length > 0 && (
              <section aria-labelledby="related-books-heading" className="pt-2 space-y-4">
                <div className="flex items-center justify-between gap-3">
                  <div>
                    <h2
                      id="related-books-heading"
                      className="text-base sm:text-lg font-bold tracking-tight text-slate-900"
                    >
                      Sách giáo trình liên quan & đề xuất
                    </h2>
                    <p className="text-xs text-slate-500 mt-0.5">
                      Gợi ý cùng môn {book.subject} và các đầu sách khác đang mở trên chợ.
                    </p>
                  </div>
                  <Link
                    href="/books"
                    className="inline-flex items-center gap-1 text-xs font-semibold text-[#0F5FC2] hover:text-[#0c4ea3] shrink-0 transition"
                  >
                    <span>Xem tất cả</span>
                    <ArrowRight className="w-3.5 h-3.5 stroke-[1.75]" aria-hidden="true" />
                  </Link>
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                  {relatedBooks.map((item) => (
                    <BookListingCard
                      key={item.id}
                      item={item}
                      isOwner={Boolean(user?.id && item.owner_user_id === user.id)}
                    />
                  ))}
                </div>
              </section>
            )}
          </div>
        )}

        {/* Modal Chỉnh Sửa Dành Cho Người Đăng (Owner Edit Modal) */}
        {isEditOpen && (
          <div
            className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 backdrop-blur-sm p-4"
            role="dialog"
            aria-modal="true"
            aria-labelledby="edit-book-modal-title"
          >
            <div className="bg-white rounded-xl p-6 shadow-ambient max-w-lg w-full space-y-4 max-h-[90vh] overflow-y-auto">
              <div className="flex items-center justify-between pb-2">
                <h3 id="edit-book-modal-title" className="text-sm font-bold text-slate-900">
                  Chỉnh sửa thông tin sách
                </h3>
                <button
                  type="button"
                  onClick={() => setIsEditOpen(false)}
                  aria-label="Đóng hộp thoại"
                  className="text-slate-400 hover:text-slate-600 p-1 rounded-lg transition active:scale-[0.98]"
                >
                  <X className="w-4 h-4 stroke-[1.5]" />
                </button>
              </div>

              {editError && (
                <div className="bg-red-50 text-red-800 rounded-lg p-2.5 text-xs">
                  {editError}
                </div>
              )}

              <form onSubmit={handleSaveEdit} className="space-y-4 text-xs">
                <div>
                  <label className="block font-semibold text-slate-700 mb-1">
                    Tên sách / Giáo trình
                  </label>
                  <input
                    type="text"
                    required
                    maxLength={160}
                    value={editTitle}
                    onChange={(e) => setEditTitle(e.target.value)}
                    className="w-full px-3 py-2 bg-[#F1F5F9] rounded-lg text-slate-900 focus:outline-none focus:ring-2 focus:ring-[#0F5FC2]"
                  />
                </div>

                <div>
                  <label className="block font-semibold text-slate-700 mb-1">
                    Môn học / Ngành
                  </label>
                  <input
                    type="text"
                    required
                    maxLength={100}
                    value={editSubject}
                    onChange={(e) => setEditSubject(e.target.value)}
                    className="w-full px-3 py-2 bg-[#F1F5F9] rounded-lg text-slate-900 focus:outline-none focus:ring-2 focus:ring-[#0F5FC2]"
                  />
                </div>

                <div className="grid grid-cols-2 gap-3">
                  <div>
                    <label className="block font-semibold text-slate-700 mb-1">
                      Hình thức
                    </label>
                    <select
                      value={editDealType}
                      onChange={(e) => {
                    const value = e.target.value;
                    if (value === "SALE" || value === "EXCHANGE") setEditDealType(value);
                  }}
                      className="w-full px-3 py-2 bg-[#F1F5F9] rounded-lg text-slate-900 focus:outline-none focus:ring-2 focus:ring-[#0F5FC2]"
                    >
                      <option value="SALE">Bán lại</option>
                      <option value="EXCHANGE">Trao đổi sách</option>
                    </select>
                  </div>

                  <div>
                    <label className="block font-semibold text-slate-700 mb-1">
                      Tình trạng
                    </label>
                    <select
                      value={editCondition}
                      onChange={(e) => {
                    const value = e.target.value;
                    if (value === "NEW" || value === "GOOD" || value === "USED") setEditCondition(value);
                  }}
                      className="w-full px-3 py-2 bg-[#F1F5F9] rounded-lg text-slate-900 focus:outline-none focus:ring-2 focus:ring-[#0F5FC2]"
                    >
                      <option value="GOOD">Còn tốt</option>
                      <option value="NEW">Mới 100%</option>
                      <option value="USED">Đã dùng</option>
                    </select>
                  </div>
                </div>

                {editDealType === "SALE" && (
                  <div>
                    <label className="block font-semibold text-slate-700 mb-1">
                      Giá bán (VNĐ)
                    </label>
                    <input
                      type="number"
                      min={1000}
                      step={1000}
                      required
                      value={editPriceVnd}
                      onChange={(e) => setEditPriceVnd(e.target.value)}
                      className="w-full px-3 py-2 bg-[#F1F5F9] rounded-lg text-slate-900 tabular-nums focus:outline-none focus:ring-2 focus:ring-[#0F5FC2]"
                    />
                  </div>
                )}

                <div>
                  <label className="block font-semibold text-slate-700 mb-1">
                    Số điện thoại / Zalo liên hệ
                  </label>
                  <input
                    type="text"
                    required
                    value={editContact}
                    onChange={(e) => setEditContact(e.target.value)}
                    className="w-full px-3 py-2 bg-[#F1F5F9] rounded-lg text-slate-900 tabular-nums focus:outline-none focus:ring-2 focus:ring-[#0F5FC2]"
                  />
                </div>

                <div>
                  <label className="block font-semibold text-slate-700 mb-1">
                    Mô tả thêm
                  </label>
                  <textarea
                    rows={3}
                    maxLength={2000}
                    value={editDescription}
                    onChange={(e) => setEditDescription(e.target.value)}
                    className="w-full px-3 py-2 bg-[#F1F5F9] rounded-lg text-slate-900 focus:outline-none focus:ring-2 focus:ring-[#0F5FC2]"
                  />
                </div>

                <div className="pt-3 flex items-center justify-end gap-2">
                  <button
                    type="button"
                    onClick={() => setIsEditOpen(false)}
                    className="px-3 py-1.5 bg-[#F1F5F9] hover:bg-slate-200 text-slate-700 rounded-lg font-semibold transition active:scale-[0.98]"
                  >
                    Hủy
                  </button>
                  <button
                    type="submit"
                    disabled={editSaving}
                    className="px-4 py-1.5 bg-[#0F5FC2] hover:bg-[#0c4ea3] text-white rounded-lg font-semibold transition active:scale-[0.98]"
                  >
                    {editSaving ? "Đang lưu..." : "Lưu thay đổi"}
                  </button>
                </div>
              </form>
            </div>
          </div>
        )}
      </div>
    </PortalLayout>
  );
}

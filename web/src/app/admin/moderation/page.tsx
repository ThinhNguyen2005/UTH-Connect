"use client";

import React, { useCallback, useEffect, useRef, useState } from "react";
import { useRouter } from "next/navigation";
import { AdminLayout } from "@/components/layout/AdminLayout";
import { AdminPagination } from "@/components/admin/AdminPagination";
import {
  HousingReviewDrawer,
  type HousingModerationAction as Action,
  type HousingReportEntry as Report,
} from "@/components/admin/HousingReviewDrawer";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { parseHousingModerationTab, type HousingModerationTab } from "@/utils/adminWorklistFilters";
import { deleteListingWithImages } from "@/utils/housingImages";
import { restoreFocus } from "@/utils/modalFocus";
import { HOUSING_CAMPUS_LABELS as CAMPUS_LABEL } from "@/utils/campuses";
import { isTriageCacheFresh, type ModerationTriageResult } from "@/features/moderation-triage/model";
import { useModerationTriageQueue } from "@/features/moderation-triage/useModerationTriageQueue";
import { subscribeSessionInvalidation } from "@/utils/sessionCacheCoordinator";
import type { HousingModerationItem } from "@/types/housing";

const STATUS_LABEL: Record<string, string> = {
  PENDING: "Chờ duyệt",
  OPEN: "Đang hiện",
  REJECTED: "Bị từ chối",
  FULFILLED: "Hết phòng",
  HIDDEN_BY_REPORTS: "Bị ẩn",
};
const AI_BADGE: Record<ModerationTriageResult["recommendation"], { label: string; className: string }> = {
  likely_safe: { label: "AI: Ổn", className: "bg-emerald-50 text-emerald-700" },
  needs_review: { label: "AI: Cần xem", className: "bg-amber-50 text-amber-800" },
  likely_reject: { label: "AI: Rủi ro cao", className: "bg-red-50 text-red-700" },
};
const PAGE_SIZE = 50;

export default function AdminModerationPage() {
  const router = useRouter();
  const [posts, setPosts] = useState<HousingModerationItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [toast, setToast] = useState("");
  const [selected, setSelected] = useState<HousingModerationItem | null>(null);
  const [reports, setReports] = useState<Report[]>([]);
  const [reportError, setReportError] = useState("");
  const [reportsLoading, setReportsLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [reason, setReason] = useState("");
  const [intent, setIntent] = useState<Action | null>(null);
  const [tab, setTab] = useState<HousingModerationTab>("pending");
  const [pendingPosts, setPendingPosts] = useState<HousingModerationItem[]>([]);
  const [pendingCount, setPendingCount] = useState(0);
  const [pendingPage, setPendingPage] = useState(0);
  const [openPosts, setOpenPosts] = useState<HousingModerationItem[]>([]);
  const [openCount, setOpenCount] = useState(0);
  const [openPage, setOpenPage] = useState(0);
  const [reportedPosts, setReportedPosts] = useState<HousingModerationItem[]>([]);
  const [reportedCount, setReportedCount] = useState(0);
  const [reportedPage, setReportedPage] = useState(0);
  const [imageIndex, setImageIndex] = useState(0);
  const [allCount, setAllCount] = useState(0);
  const [allPage, setAllPage] = useState(0);
  const drawer = useRef<HTMLDialogElement>(null);
  const triggerRef = useRef<HTMLElement | null>(null);
  const mutationRunning = useRef(false);

  useEffect(() => {
    if (typeof window === "undefined") return;
    const syncTab = () => {
      setTab(parseHousingModerationTab(window.location.search));
    };
    syncTab();
    window.addEventListener("popstate", syncTab);
    return () => window.removeEventListener("popstate", syncTab);
  }, []);

  useEffect(() => {
    return subscribeSessionInvalidation(() => {
      if (drawer.current?.open) drawer.current.close();
      setSelected(null);
      setReports([]);
      setReportError("");
      setIntent(null);
      setReason("");
      setToast("");
      setPosts([]);
      setAllCount(0);
      setPendingPosts([]);
      setPendingCount(0);
      setOpenPosts([]);
      setOpenCount(0);
      setReportedPosts([]);
      setReportedCount(0);
    });
  }, []);

  const fetchPosts = useCallback(async () => {
    setLoading(true);
    try {
      const [allResult, pendingResult, openResult, reportedResult] = await Promise.all([
        supabaseBrowserClient.from("housing_posts")
          .select("*, profiles:author_id(display_name, email)", { count: "exact" })
          .order("created_at", { ascending: false }).order("id", { ascending: true })
          .range(allPage * PAGE_SIZE, (allPage + 1) * PAGE_SIZE - 1).returns<HousingModerationItem[]>(),
        supabaseBrowserClient.from("housing_posts")
          .select("*, profiles:author_id(display_name, email)", { count: "exact" })
          .eq("status", "PENDING").order("created_at", { ascending: false }).order("id", { ascending: true })
          .range(pendingPage * PAGE_SIZE, (pendingPage + 1) * PAGE_SIZE - 1).returns<HousingModerationItem[]>(),
        supabaseBrowserClient.from("housing_posts")
          .select("*, profiles:author_id(display_name, email)", { count: "exact" })
          .eq("status", "OPEN").order("created_at", { ascending: false }).order("id", { ascending: true })
          .range(openPage * PAGE_SIZE, (openPage + 1) * PAGE_SIZE - 1).returns<HousingModerationItem[]>(),
        supabaseBrowserClient.from("housing_posts")
          .select("*, profiles:author_id(display_name, email)", { count: "exact" })
          .gt("report_count", 0).order("created_at", { ascending: false }).order("id", { ascending: true })
          .range(reportedPage * PAGE_SIZE, (reportedPage + 1) * PAGE_SIZE - 1).returns<HousingModerationItem[]>(),
      ]);
      if (allResult.error) throw allResult.error;
      if (pendingResult.error) throw pendingResult.error;
      if (openResult.error) throw openResult.error;
      if (reportedResult.error) throw reportedResult.error;
      const lastAllPage = Math.max(0, Math.ceil((allResult.count || 0) / PAGE_SIZE) - 1);
      if (allPage > lastAllPage) {
        setAllPage(lastAllPage);
        return;
      }
      const lastPendingPage = Math.max(0, Math.ceil((pendingResult.count || 0) / PAGE_SIZE) - 1);
      if (pendingPage > lastPendingPage) {
        setPendingPage(lastPendingPage);
        return;
      }
      const lastOpenPage = Math.max(0, Math.ceil((openResult.count || 0) / PAGE_SIZE) - 1);
      if (openPage > lastOpenPage) {
        setOpenPage(lastOpenPage);
        return;
      }
      const lastReportedPage = Math.max(0, Math.ceil((reportedResult.count || 0) / PAGE_SIZE) - 1);
      if (reportedPage > lastReportedPage) {
        setReportedPage(lastReportedPage);
        return;
      }
      setPosts(allResult.data || []);
      setAllCount(allResult.count || 0);
      setPendingPosts(pendingResult.data || []);
      setPendingCount(pendingResult.count || 0);
      setOpenPosts(openResult.data || []);
      setOpenCount(openResult.count || 0);
      setReportedPosts(reportedResult.data || []);
      setReportedCount(reportedResult.count || 0);
    } catch {
      setPosts([]);
      setAllCount(0);
      setPendingPosts([]);
      setPendingCount(0);
      setOpenPosts([]);
      setOpenCount(0);
      setReportedPosts([]);
      setReportedCount(0);
      setToast("Không tải được tin trọ. Vui lòng thử làm mới.");
    } finally { setLoading(false); }
  }, [allPage, pendingPage, openPage, reportedPage]);

  useEffect(() => { void fetchPosts(); }, [fetchPosts]);

  useEffect(() => {
    if (!selected) return;
    if (drawer.current && !drawer.current.open && typeof drawer.current.showModal === "function") {
      drawer.current.showModal();
    }
    let active = true;
    setReports([]);
    setReportError("");
    setReportsLoading(true);
    supabaseBrowserClient.rpc("get_housing_reports", { p_listing_id: selected.id })
      .then(({ data, error }) => {
        if (!active) return;
        if (error) setReportError("Không tải được lý do báo cáo. Vui lòng đóng và mở lại chi tiết.");
        else setReports(data || []);
        setReportsLoading(false);
      });
    return () => { active = false; };
  }, [selected]);

  function openPost(post: HousingModerationItem) {
    triggerRef.current = typeof document !== "undefined" ? (document.activeElement as HTMLElement | null) : null;
    setSelected(post);
    setIntent(null);
    setReason("");
    setToast("");
    setImageIndex(0);
  }

  function closePost() {
    if (mutationRunning.current) return;
    if (drawer.current?.open) drawer.current.close();
    setSelected(null);
    setIntent(null);
    restoreFocus(triggerRef.current);
    triggerRef.current = null;
  }

  async function act(action: Action) {
    if (!selected || mutationRunning.current) return;
    if (action === "reject" && !reason.trim()) { setToast("Vui lòng nhập lý do từ chối."); return; }
    mutationRunning.current = true;
    setBusy(true);
    setToast("");
    try {
      if (action === "delete") {
        const { data: current, error: readError } = await supabaseBrowserClient
          .from("housing_posts").select("images").eq("id", selected.id).single();
        if (readError) throw readError;
        await deleteListingWithImages(supabaseBrowserClient, selected.id, current?.images);
      } else {
        const args = action === "reject" ? { p_listing_id: selected.id, p_reason: reason.trim() } : action === "approve" ? { p_listing_id: selected.id, p_reviewed_updated_at: selected.updated_at } : { p_listing_id: selected.id };
        const { error } = await supabaseBrowserClient.rpc(`${action}_housing_listing`, args);
        if (error) throw error;
      }
      setSelected(null);
      setIntent(null);
      if (drawer.current?.open) drawer.current.close();
      restoreFocus(triggerRef.current);
      triggerRef.current = null;
      setToast(action === "delete" ? "Đã xóa tin, báo cáo và tệp ảnh." : action === "hide" ? "Đã ẩn tin khỏi bảng tin sinh viên." : action === "approve" ? "Đã duyệt tin." : "Đã từ chối tin.");
      await fetchPosts();
      router.refresh();
    } catch {
      setToast("Không thực hiện được thao tác. Hãy làm mới để kiểm tra trạng thái tin trước khi thử lại.");
    } finally { mutationRunning.current = false; setBusy(false); }
  }

  const visible = tab === "pending" ? pendingPosts : tab === "open" ? openPosts : tab === "reported" ? reportedPosts : posts;
  const {
    triageById,
    activeListingId,
    backgroundRunning,
    backgroundError,
    uncachedPendingCount,
    runMoreBackgroundTriage,
    recordTriageResult,
  } = useModerationTriageQueue({ visiblePosts: visible, pendingPosts });
  const selectedTriage = selected
    ? (() => {
        const entry = triageById[selected.id];
        return entry && isTriageCacheFresh(entry.listingUpdatedAt, selected.updated_at) ? entry : null;
      })()
    : null;
  function renderAiBadge(post: HousingModerationItem) {
    const entry = triageById[post.id];
    if (entry && isTriageCacheFresh(entry.listingUpdatedAt, post.updated_at)) {
      const badge = AI_BADGE[entry.recommendation];
      return (
        <span className={`inline-block px-2 py-0.5 rounded text-xs font-medium whitespace-nowrap ${badge.className}`}>
          {badge.label}
        </span>
      );
    }
    if (activeListingId === post.id) {
      return (
        <span className="inline-block px-2 py-0.5 rounded text-xs font-medium whitespace-nowrap bg-slate-100 text-slate-600">
          Đang quét AI...
        </span>
      );
    }
    return null;
  }
  const activePagination =
    tab === "all"
      ? { label: "Trang tất cả tin trọ", page: allPage, count: allCount, onChange: setAllPage }
      : tab === "pending"
      ? { label: "Trang chờ duyệt", page: pendingPage, count: pendingCount, onChange: setPendingPage }
      : tab === "open"
      ? { label: "Trang tin đang hiện", page: openPage, count: openCount, onChange: setOpenPage }
      : { label: "Trang tin có báo cáo", page: reportedPage, count: reportedCount, onChange: setReportedPage };

  return (
    <AdminLayout>
      <div aria-busy={loading} className="flex flex-wrap items-center justify-between gap-4 mb-6">
        <div>
          <h1 className="admin-heading">Kiểm duyệt tin trọ</h1>
          <p className="mt-1 text-sm leading-6 text-slate-600">
            Xem nội dung, kiểm tra báo cáo và quyết định hiển thị tin.
          </p>
        </div>
        <button
          type="button"
          onClick={fetchPosts}
          disabled={loading}
          className="bg-white hover:bg-slate-100 px-4 py-2 rounded-lg text-sm font-medium text-slate-700 transition"
        >
          Làm mới
        </button>
      </div>
      {!selected && toast && (
        <p role="status" className="bg-blue-50 text-blue-900 p-3 rounded-lg text-sm mb-4">
          {toast}
        </p>
      )}
      {(backgroundRunning || backgroundError || (tab === "pending" && uncachedPendingCount > 0)) && (
        <div className="flex flex-wrap items-center justify-between gap-2 bg-white border border-slate-200 rounded-lg px-4 py-2.5 text-xs text-slate-700 mb-4">
          <span>
            {backgroundError
              ? backgroundError
              : backgroundRunning
                ? "Đang tự động sơ duyệt nền tin chờ duyệt bằng Gemini..."
                : `Còn ${uncachedPendingCount} tin chờ duyệt chưa quét AI.`}
          </span>
          {tab === "pending" && uncachedPendingCount > 0 && !backgroundRunning && (
            <button
              type="button"
              onClick={runMoreBackgroundTriage}
              className="rounded-md bg-slate-100 hover:bg-slate-200 text-slate-800 px-3 py-1 font-medium transition tabular-nums"
            >
              Quét thêm tin chờ duyệt ({uncachedPendingCount})
            </button>
          )}
        </div>
      )}
      <div role="group" aria-label="Lọc trạng thái kiểm duyệt" className="flex flex-wrap gap-2 mb-5">
        {[["pending", `Chờ duyệt (${pendingCount})`], ["open", `Đang hiện (${openCount})`], ["reported", `Có báo cáo (${reportedCount})`], ["all", `Tất cả (${allCount})`]].map(([value, label]) => (
          <button
            key={value}
            type="button"
            onClick={() => {
              setTab(value as HousingModerationTab);
              const url = new URL(window.location.href);
              url.searchParams.set("tab", value);
              window.history.replaceState(window.history.state, "", `${url.pathname}${url.search}${url.hash}`);
            }}
            aria-pressed={tab === value}
            className={`px-4 py-2 rounded-lg text-sm font-medium tabular-nums transition ${
              tab === value ? "bg-teal-700 text-white" : "bg-white text-slate-600 hover:bg-slate-100"
            }`}
          >
            {label}
          </button>
        ))}
      </div>
      <AdminPagination
        ariaLabel={activePagination.label}
        page={activePagination.page}
        pageSize={PAGE_SIZE}
        totalCount={activePagination.count}
        disabled={loading}
        onPageChange={activePagination.onChange}
      />
      <div className="md:hidden space-y-3">
        {loading ? (
          <div className="bg-white rounded-xl border border-slate-200 p-6 text-center text-sm text-slate-500 shadow-subtle">
            Đang tải danh sách tin...
          </div>
        ) : !visible.length ? (
          <div className="bg-white rounded-xl border border-slate-200 p-6 text-center text-sm text-slate-500 shadow-subtle">
            Không có tin nào trong mục này.
          </div>
        ) : (
          visible.map((post) => (
            <div key={post.id} className="bg-white rounded-xl border border-slate-200 p-4 shadow-subtle space-y-2.5">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex flex-wrap items-center gap-1.5">
                  <span
                    className={`inline-block px-2 py-0.5 rounded text-xs font-medium whitespace-nowrap ${
                      post.status === "PENDING"
                        ? "bg-amber-50 text-amber-700"
                        : post.status === "OPEN"
                        ? "bg-emerald-50 text-emerald-700"
                        : "bg-slate-100 text-slate-600"
                    }`}
                  >
                    {STATUS_LABEL[post.status]}
                  </span>
                  <span className="inline-block px-2 py-0.5 rounded text-xs font-medium bg-uth-navy-subtle text-uth-navy whitespace-nowrap">
                    {CAMPUS_LABEL[post.campus] || post.campus || "Chưa rõ cơ sở"}
                  </span>
                  {renderAiBadge(post)}
                </div>
                <span
                  className={`text-xs tabular-nums px-2 py-0.5 rounded ${
                    post.report_count
                      ? "bg-red-50 font-semibold text-red-700"
                      : "bg-slate-50 text-slate-600"
                  }`}
                >
                  Báo cáo: {post.report_count || 0}
                </span>
              </div>

              <button
                type="button"
                onClick={() => openPost(post)}
                className="w-full text-left text-sm font-semibold text-slate-900 hover:underline break-words"
              >
                {post.title}
              </button>

              <p className="text-xs text-slate-500 break-words">
                {post.profiles?.display_name || post.host_name}{post.campus ? ` · ${CAMPUS_LABEL[post.campus] || post.campus}` : ""}
              </p>

              <div className="flex items-center justify-between gap-2 pt-1">
                <span className="text-sm font-bold text-slate-900 tabular-nums">
                  {new Intl.NumberFormat("vi-VN").format(post.monthly_rent_vnd)} đ / tháng
                </span>
                <button
                  type="button"
                  onClick={() => openPost(post)}
                  className="rounded-lg bg-slate-100 hover:bg-slate-200 px-3 py-1.5 text-xs font-semibold text-slate-800 shrink-0 transition"
                >
                  Xem chi tiết
                </button>
              </div>
            </div>
          ))
        )}
      </div>

      <div className="hidden md:block bg-white rounded-xl border border-slate-200 overflow-x-auto shadow-subtle">
        <table className="w-full text-left text-sm">
          <thead className="bg-slate-50 text-slate-500"><tr><th className="p-4">Tin đăng</th><th className="p-4">Cơ sở</th><th className="p-4">Giá / tháng</th><th className="p-4">Trạng thái</th><th className="p-4">Báo cáo</th><th className="p-4"><span className="sr-only">Thao tác</span></th></tr></thead>
          <tbody>{loading ? <tr><td colSpan={6} className="p-8 text-center text-slate-500">Đang tải danh sách tin...</td></tr> : !visible.length ? <tr><td colSpan={6} className="p-8 text-center text-slate-500">Không có tin nào trong mục này.</td></tr> : visible.map(post => (
            <tr key={post.id} className="even:bg-slate-50/60 hover:bg-slate-100/70 transition-colors align-top">
              <td className="p-4"><button type="button" onClick={() => openPost(post)} className="text-left font-semibold text-slate-900 hover:underline max-w-sm break-words">{post.title}</button><p className="text-xs text-slate-500 mt-1">{post.profiles?.display_name || post.host_name}</p></td>
              <td className="p-4 whitespace-nowrap"><span className="inline-block px-2 py-0.5 rounded text-xs font-medium bg-uth-navy-subtle text-uth-navy">{CAMPUS_LABEL[post.campus] || post.campus || "Chưa rõ"}</span></td>
              <td className="p-4 tabular-nums whitespace-nowrap text-slate-900">{new Intl.NumberFormat("vi-VN").format(post.monthly_rent_vnd)} đ</td>
              <td className="p-4"><span className={`inline-block px-2 py-0.5 rounded text-xs font-medium whitespace-nowrap ${post.status === "PENDING" ? "bg-amber-50 text-amber-700" : post.status === "OPEN" ? "bg-emerald-50 text-emerald-700" : "bg-slate-100 text-slate-600"}`}>{STATUS_LABEL[post.status]}</span>{renderAiBadge(post) && <div className="mt-1.5">{renderAiBadge(post)}</div>}</td>
              <td className="p-4 tabular-nums"><button type="button" onClick={() => openPost(post)} className={post.report_count ? "font-semibold text-red-700 underline" : "text-slate-600"}>{post.report_count || 0}</button></td>
              <td className="p-4"><button type="button" onClick={() => openPost(post)} className="rounded-lg bg-slate-100 hover:bg-slate-200 text-slate-800 px-3 py-2 whitespace-nowrap text-xs font-medium transition">Xem chi tiết</button></td>
            </tr>
          ))}</tbody>
        </table>
      </div>
      {selected && (
        <HousingReviewDrawer
          drawerRef={drawer}
          post={selected}
          imageIndex={imageIndex}
          onImageIndexChange={setImageIndex}
          toast={toast}
          busy={busy}
          intent={intent}
          reason={reason}
          reports={reports}
          reportsLoading={reportsLoading}
          reportError={reportError}
          onReasonChange={setReason}
          onIntentChange={setIntent}
          onAction={act}
          onClose={closePost}
          triageResult={selectedTriage}
          onTriageResult={recordTriageResult}
        />
      )}
    </AdminLayout>
  );
}

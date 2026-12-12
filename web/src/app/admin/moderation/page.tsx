"use client";

import React, { useCallback, useEffect, useRef, useState } from "react";
import { useRouter } from "next/navigation";
import { AdminLayout } from "@/components/layout/AdminLayout";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { parseHousingModerationTab, type HousingModerationTab } from "@/utils/adminWorklistFilters";
import { deleteListingWithImages } from "@/utils/housingImages";
import { isReferencePoint } from "@/utils/campusReference";
import { getSafeHttpsImages, resolveHousingZaloUrl } from "@/utils/zaloUrl";
import type { HousingModerationItem } from "@/types/housing";

const STATUS_LABEL: Record<string, string> = { PENDING: "Chờ duyệt", OPEN: "Đang hiện", REJECTED: "Bị từ chối", FULFILLED: "Hết phòng", HIDDEN_BY_REPORTS: "Bị ẩn" };
const CAMPUS_LABEL: Record<string, string> = {
  CS1: "CS1 Võ Oanh", CS1_QUANG_TRUNG: "CS1 Võ Oanh",
  CS2: "CS2 Thủ Đức", CS2_THU_DUC: "CS2 Thủ Đức",
  CS3: "CS3 Tô Ký", CS3_TO_KY: "CS3 Tô Ký",
};
const TYPE_LABEL: Record<string, string> = { ROOM_FOR_RENT: "Phòng cho thuê", LOOKING_FOR_ROOMMATE: "Tìm người ở ghép", LOOKING_FOR_ROOM: "Tìm phòng" };

function SafeModerationImage({ src, alt }: { src: string; alt: string }) {
  const [failed, setFailed] = useState(false);
  if (failed) {
    return (
      <div className="w-full h-56 sm:h-64 rounded-xl bg-[#F1F5F9] flex items-center justify-center text-sm text-slate-500">
        Không thể tải ảnh phòng.
      </div>
    );
  }
  return (
    // eslint-disable-next-line @next/next/no-img-element
    <img src={src} alt={alt} onError={() => setFailed(true)} className="w-full h-56 sm:h-64 object-contain rounded-xl bg-[#F1F5F9]" />
  );
}
const AMENITY_LABEL: Record<string, string> = {
  MEZZANINE: "Gác lửng", AIR_CONDITIONER: "Điều hòa", MACHINE_WASH: "Máy giặt",
  FREE_HOURS: "Giờ giấc tự do", GOVERNMENT_UTILITY_RATES: "Điện nước giá nhà nước",
  SECURED_PARKING: "Chỗ để xe an toàn", COOKING: "Được nấu ăn", HIGH_SPEED_WIFI: "Wi-Fi tốc độ cao",
  HOT_WATER: "Nước nóng", BALCONY: "Ban công", KEY_CARD: "Thẻ ra vào",
};
const GENDER_LABEL: Record<string, string> = { ANY: "Bất kỳ", MALE: "Nam", FEMALE: "Nữ" };
const PAGE_SIZE = 50;
type Action = "approve" | "reject" | "hide" | "delete";
type Report = { reason: string; created_at: string };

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
    drawer.current?.showModal();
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
    setSelected(post);
    setIntent(null);
    setReason("");
    setToast("");
    setImageIndex(0);
  }

  function closePost() {
    if (mutationRunning.current) return;
    drawer.current?.close();
    setSelected(null);
    setIntent(null);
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
      drawer.current?.close();
      setToast(action === "delete" ? "Đã xóa tin, báo cáo và tệp ảnh." : action === "hide" ? "Đã ẩn tin khỏi bảng tin sinh viên." : action === "approve" ? "Đã duyệt tin." : "Đã từ chối tin.");
      await fetchPosts();
      router.refresh();
    } catch {
      setToast("Không thực hiện được thao tác. Hãy làm mới để kiểm tra trạng thái tin trước khi thử lại.");
    } finally { mutationRunning.current = false; setBusy(false); }
  }

  const visible = tab === "pending" ? pendingPosts : tab === "open" ? openPosts : tab === "reported" ? reportedPosts : posts;
  const p = selected;
  const mapDestination = p ? (isReferencePoint(p.latitude, p.longitude) ? p.address_label : p.latitude || p.longitude ? `${p.latitude},${p.longitude}` : p.address_label) : "";
  const selectedImages = p ? getSafeHttpsImages(p.images) : [];
  const activeSelectedImage = selectedImages[imageIndex] ?? selectedImages[0] ?? null;
  const safeSelectedZaloUrl = p
    ? resolveHousingZaloUrl(p.contact_zalo_enabled, p.contact_zalo_url, p.contact_phone)
    : null;
  return (
    <AdminLayout>
      <div aria-busy={loading} className="flex flex-wrap items-center justify-between gap-4 mb-6">
        <div><h1 className="text-xl font-bold tracking-tight text-slate-900">Kiểm duyệt tin trọ</h1><p className="text-sm text-slate-500 mt-1">Xem nội dung, kiểm tra báo cáo và quyết định hiển thị tin.</p></div>
        <button type="button" onClick={fetchPosts} disabled={loading} className="bg-white hover:bg-[#F1F5F9] px-4 py-2 rounded-lg text-sm font-medium text-slate-700 transition active:scale-[0.98]">Làm mới</button>
      </div>
      {!selected && toast && <p role="status" className="bg-blue-50 text-blue-900 p-3 rounded-lg text-sm mb-4">{toast}</p>}
      <div role="group" aria-label="Lọc trạng thái kiểm duyệt" className="flex flex-wrap gap-2 mb-5">
        {[["pending", `Chờ duyệt (${pendingCount})`], ["open", `Đang hiện (${openCount})`], ["reported", `Có báo cáo (${reportedCount})`], ["all", `Tất cả (${allCount})`]].map(([value, label]) => (
          <button key={value} type="button" onClick={() => {
            setTab(value as HousingModerationTab);
            const url = new URL(window.location.href);
            url.searchParams.set("tab", value);
            window.history.replaceState(window.history.state, "", `${url.pathname}${url.search}${url.hash}`);
          }} aria-pressed={tab === value} className={`px-4 py-2 rounded-lg text-sm font-medium tabular-nums transition active:scale-[0.98] ${tab === value ? "bg-slate-900 text-white" : "bg-white text-slate-600 hover:bg-[#F1F5F9]"}`}>{label}</button>
        ))}
      </div>
      {tab === "all" && allCount > PAGE_SIZE && <nav aria-label="Trang tất cả tin trọ" className="flex items-center justify-end gap-3 mb-4 text-sm"><button type="button" disabled={allPage === 0 || loading} onClick={() => setAllPage(page => page - 1)} className="rounded-lg bg-white hover:bg-[#F1F5F9] px-3 py-2 transition active:scale-[0.98] disabled:opacity-50">Trước</button><span className="tabular-nums text-slate-600">Trang {allPage + 1} / {Math.ceil(allCount / PAGE_SIZE)}</span><button type="button" disabled={(allPage + 1) * PAGE_SIZE >= allCount || loading} onClick={() => setAllPage(page => page + 1)} className="rounded-lg bg-white hover:bg-[#F1F5F9] px-3 py-2 transition active:scale-[0.98] disabled:opacity-50">Tiếp</button></nav>}
      {tab === "pending" && pendingCount > PAGE_SIZE && <nav aria-label="Trang chờ duyệt" className="flex items-center justify-end gap-3 mb-4 text-sm"><button type="button" disabled={pendingPage === 0 || loading} onClick={() => setPendingPage(page => page - 1)} className="rounded-lg bg-white hover:bg-[#F1F5F9] px-3 py-2 transition active:scale-[0.98] disabled:opacity-50">Trước</button><span className="tabular-nums text-slate-600">Trang {pendingPage + 1} / {Math.ceil(pendingCount / PAGE_SIZE)}</span><button type="button" disabled={(pendingPage + 1) * PAGE_SIZE >= pendingCount || loading} onClick={() => setPendingPage(page => page + 1)} className="rounded-lg bg-white hover:bg-[#F1F5F9] px-3 py-2 transition active:scale-[0.98] disabled:opacity-50">Tiếp</button></nav>}
      {tab === "open" && openCount > PAGE_SIZE && <nav aria-label="Trang tin đang hiện" className="flex items-center justify-end gap-3 mb-4 text-sm"><button type="button" disabled={openPage === 0 || loading} onClick={() => setOpenPage(page => page - 1)} className="rounded-lg bg-white hover:bg-[#F1F5F9] px-3 py-2 transition active:scale-[0.98] disabled:opacity-50">Trước</button><span className="tabular-nums text-slate-600">Trang {openPage + 1} / {Math.ceil(openCount / PAGE_SIZE)}</span><button type="button" disabled={(openPage + 1) * PAGE_SIZE >= openCount || loading} onClick={() => setOpenPage(page => page + 1)} className="rounded-lg bg-white hover:bg-[#F1F5F9] px-3 py-2 transition active:scale-[0.98] disabled:opacity-50">Tiếp</button></nav>}
      {tab === "reported" && reportedCount > PAGE_SIZE && <nav aria-label="Trang tin có báo cáo" className="flex items-center justify-end gap-3 mb-4 text-sm"><button type="button" disabled={reportedPage === 0 || loading} onClick={() => setReportedPage(page => page - 1)} className="rounded-lg bg-white hover:bg-[#F1F5F9] px-3 py-2 transition active:scale-[0.98] disabled:opacity-50">Trước</button><span className="tabular-nums text-slate-600">Trang {reportedPage + 1} / {Math.ceil(reportedCount / PAGE_SIZE)}</span><button type="button" disabled={(reportedPage + 1) * PAGE_SIZE >= reportedCount || loading} onClick={() => setReportedPage(page => page + 1)} className="rounded-lg bg-white hover:bg-[#F1F5F9] px-3 py-2 transition active:scale-[0.98] disabled:opacity-50">Tiếp</button></nav>}
      <div className="md:hidden space-y-3">
        {loading ? (
          <div className="bg-white rounded-xl p-6 text-center text-sm text-slate-500 shadow-subtle">
            Đang tải danh sách tin...
          </div>
        ) : !visible.length ? (
          <div className="bg-white rounded-xl p-6 text-center text-sm text-slate-500 shadow-subtle">
            Không có tin nào trong mục này.
          </div>
        ) : (
          visible.map((post) => (
            <div key={post.id} className="bg-white rounded-xl p-4 shadow-subtle space-y-2.5">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex flex-wrap items-center gap-1.5">
                  <span
                    className={`inline-block px-2 py-0.5 rounded text-xs font-medium whitespace-nowrap ${
                      post.status === "PENDING"
                        ? "bg-amber-50 text-amber-700"
                        : post.status === "OPEN"
                        ? "bg-emerald-50 text-emerald-700"
                        : "bg-[#F1F5F9] text-slate-600"
                    }`}
                  >
                    {STATUS_LABEL[post.status]}
                  </span>
                  <span className="inline-block px-2 py-0.5 rounded text-xs font-medium bg-uth-navy-subtle text-uth-navy whitespace-nowrap">
                    {CAMPUS_LABEL[post.campus] || post.campus || "Chưa rõ cơ sở"}
                  </span>
                </div>
                <span
                  className={`text-xs tabular-nums px-2 py-0.5 rounded ${
                    post.report_count
                      ? "bg-red-50 font-semibold text-red-700"
                      : "bg-[#F8FAFC] text-slate-600"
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
                  className="rounded-lg bg-[#F1F5F9] hover:bg-slate-200 px-3 py-1.5 text-xs font-semibold text-slate-800 shrink-0 transition active:scale-[0.98]"
                >
                  Xem chi tiết
                </button>
              </div>
            </div>
          ))
        )}
      </div>

      <div className="hidden md:block bg-white rounded-xl overflow-x-auto shadow-subtle">
        <table className="w-full text-left text-sm">
          <thead className="bg-[#F8FAFC] text-slate-500"><tr><th className="p-4">Tin đăng</th><th className="p-4">Cơ sở</th><th className="p-4">Giá / tháng</th><th className="p-4">Trạng thái</th><th className="p-4">Báo cáo</th><th className="p-4"><span className="sr-only">Thao tác</span></th></tr></thead>
          <tbody>{loading ? <tr><td colSpan={6} className="p-8 text-center text-slate-500">Đang tải danh sách tin...</td></tr> : !visible.length ? <tr><td colSpan={6} className="p-8 text-center text-slate-500">Không có tin nào trong mục này.</td></tr> : visible.map(post => (
            <tr key={post.id} className="even:bg-[#F8FAFC]/60 hover:bg-[#F1F5F9]/70 transition-colors align-top">
              <td className="p-4"><button type="button" onClick={() => openPost(post)} className="text-left font-semibold text-slate-900 hover:underline max-w-sm break-words">{post.title}</button><p className="text-xs text-slate-500 mt-1">{post.profiles?.display_name || post.host_name}</p></td>
              <td className="p-4 whitespace-nowrap"><span className="inline-block px-2 py-0.5 rounded text-xs font-medium bg-uth-navy-subtle text-uth-navy">{CAMPUS_LABEL[post.campus] || post.campus || "Chưa rõ"}</span></td>
              <td className="p-4 tabular-nums whitespace-nowrap text-slate-900">{new Intl.NumberFormat("vi-VN").format(post.monthly_rent_vnd)} đ</td>
              <td className="p-4"><span className={`inline-block px-2 py-0.5 rounded text-xs font-medium whitespace-nowrap ${post.status === "PENDING" ? "bg-amber-50 text-amber-700" : post.status === "OPEN" ? "bg-emerald-50 text-emerald-700" : "bg-[#F1F5F9] text-slate-600"}`}>{STATUS_LABEL[post.status]}</span></td>
              <td className="p-4 tabular-nums"><button type="button" onClick={() => openPost(post)} className={post.report_count ? "font-semibold text-red-700 underline" : "text-slate-600"}>{post.report_count || 0}</button></td>
              <td className="p-4"><button type="button" onClick={() => openPost(post)} className="rounded-lg bg-[#F1F5F9] hover:bg-slate-200 text-slate-800 px-3 py-2 whitespace-nowrap text-xs font-medium transition active:scale-[0.98]">Xem chi tiết</button></td>
            </tr>
          ))}</tbody>
        </table>
      </div>
      {p && <dialog ref={drawer} aria-labelledby="housing-review-title" onCancel={event => { event.preventDefault(); closePost(); }} className="fixed inset-0 sm:left-auto m-0 h-dvh max-h-none w-screen max-w-full sm:w-full sm:max-w-2xl overflow-x-hidden p-0 bg-[#F8FAFC] backdrop:bg-slate-900/40">
        <div className="flex flex-col h-full w-full min-w-0 overflow-hidden">
          <header className="bg-white px-4 sm:px-6 py-4 flex items-start justify-between gap-3 shrink-0 min-w-0"><div className="min-w-0 flex-1"><p className="text-xs text-slate-500 mb-1">{STATUS_LABEL[p.status]} · {TYPE_LABEL[p.type]} · {CAMPUS_LABEL[p.campus] || p.campus || "Chưa rõ cơ sở"}</p><h2 id="housing-review-title" className="font-semibold text-base sm:text-lg tracking-tight text-slate-900 break-words">{p.title}</h2></div><button type="button" autoFocus onClick={closePost} disabled={busy} aria-label="Đóng chi tiết" className="shrink-0 rounded-lg bg-[#F1F5F9] hover:bg-slate-200 text-slate-700 px-3 py-2 text-xs sm:text-sm font-medium transition active:scale-[0.98]">Đóng</button></header>
          <div className="overflow-y-auto overflow-x-hidden flex-1 min-h-0 p-4 sm:p-6 space-y-4 sm:space-y-5">
            {toast && <p role="alert" className="bg-red-50 text-red-700 rounded-lg p-3 text-sm">{toast}</p>}
            <section className="space-y-3">
              {activeSelectedImage ? <>
                <SafeModerationImage key={activeSelectedImage} src={activeSelectedImage} alt={`Ảnh phòng ${imageIndex + 1}`} />
                {selectedImages.length > 1 && <div className="flex gap-2 overflow-x-auto">{selectedImages.map((image: string, index: number) => <button key={image} type="button" onClick={() => setImageIndex(index)} aria-pressed={imageIndex === index} aria-label={`Xem ảnh ${index + 1}`} className={`shrink-0 rounded-lg p-1 transition active:scale-[0.98] ${imageIndex === index ? "bg-slate-900" : "bg-white"}`}>
                  {/* eslint-disable-next-line @next/next/no-img-element */}
                  <img src={image} alt="" className="w-16 h-12 object-cover rounded-sm" />
                </button>)}</div>}
              </> : <p className="text-sm text-slate-500 bg-white p-5 rounded-xl">Chưa có ảnh phòng.</p>}
            </section>
            <section className="bg-white rounded-xl p-5 space-y-3 text-sm"><h3 className="font-semibold text-slate-900">Thông tin phòng</h3><p className="text-xl font-bold tabular-nums text-slate-900">{new Intl.NumberFormat("vi-VN").format(p.monthly_rent_vnd)} đ / tháng</p><p className="break-words text-slate-600">{p.address_label}{p.campus ? ` · ${CAMPUS_LABEL[p.campus] || p.campus}` : ""}</p><a className="inline-block underline" target="_blank" rel="noopener noreferrer" href={`https://www.google.com/maps/dir/?api=1&destination=${encodeURIComponent(mapDestination)}`}>Xem vị trí trên bản đồ</a>
              <dl className="grid grid-cols-2 gap-3 sm:gap-4 pt-2">
                <div className="min-w-0"><dt className="text-slate-500">Cơ sở</dt><dd className="mt-1 font-medium text-slate-900">{CAMPUS_LABEL[p.campus] || p.campus || "Chưa cung cấp"}</dd></div>
                <div className="min-w-0"><dt className="text-slate-500">Tiền cọc</dt><dd className="mt-1 tabular-nums">{new Intl.NumberFormat("vi-VN").format(p.deposit_vnd)} đ</dd></div>
                <div className="min-w-0"><dt className="text-slate-500">Diện tích</dt><dd className="mt-1 tabular-nums">{p.area_m2 == null ? "Chưa cung cấp" : `${p.area_m2} m²`}</dd></div>
                <div className="min-w-0"><dt className="text-slate-500">Chỗ còn trống</dt><dd className="mt-1 tabular-nums">{p.available_slots}</dd></div>
                <div className="min-w-0"><dt className="text-slate-500">Giới tính</dt><dd className="mt-1">{GENDER_LABEL[p.gender_preference]}</dd></div>
                <div className="min-w-0"><dt className="text-slate-500">Điện nước</dt><dd className="mt-1">{p.utilities_included ? "Đã gồm trong giá" : "Chưa gồm trong giá"}</dd></div>
                {!p.utilities_included && p.electricity_price && <div className="min-w-0"><dt className="text-slate-500">Tiền điện</dt><dd className="mt-1 tabular-nums">{p.electricity_price}</dd></div>}
                {!p.utilities_included && p.water_price && <div className="min-w-0"><dt className="text-slate-500">Tiền nước</dt><dd className="mt-1 tabular-nums">{p.water_price}</dd></div>}
                {!p.utilities_included && p.service_fee && <div className="min-w-0"><dt className="text-slate-500">Phí dịch vụ</dt><dd className="mt-1 tabular-nums">{p.service_fee}</dd></div>}
                <div className="min-w-0"><dt className="text-slate-500">Giờ giấc</dt><dd className="mt-1 break-words">{p.schedule_note || "Chưa cung cấp"}</dd></div>
              </dl>
            </section>
            <section className="bg-white rounded-xl p-5 text-sm"><h3 className="font-semibold text-slate-900 mb-3">Mô tả & tiện ích</h3><p className="whitespace-pre-wrap break-words leading-relaxed text-slate-600">{p.description || "Chưa có mô tả."}</p><div className="flex flex-wrap gap-2 mt-4">{(p.amenities || []).map((item: string) => <span key={item} className="bg-[#F1F5F9] rounded px-3 py-1.5 text-slate-700">{AMENITY_LABEL[item] || item}</span>)}</div></section>
            <section className="bg-white rounded-xl p-5 text-sm space-y-2 break-words"><h3 className="font-semibold text-slate-900 mb-3">Người đăng & liên hệ</h3><p className="tabular-nums">{p.host_name} · MSSV: {p.host_student_id}</p><p className="text-slate-500">{p.verified ? "Đã xác minh sinh viên" : "Chưa xác minh sinh viên"}</p><p className="select-text tabular-nums">Điện thoại: {p.contact_phone}</p><p>{p.profiles?.email}</p><p className="text-slate-500 tabular-nums">Đăng lúc {new Date(p.created_at).toLocaleString("vi-VN")}</p>{safeSelectedZaloUrl && <a href={safeSelectedZaloUrl} target="_blank" rel="noopener noreferrer" className="inline-block underline">Nhắn Zalo</a>}</section>
            <section className="bg-white rounded-xl p-5 text-sm"><h3 className="font-semibold text-slate-900 mb-2 tabular-nums">Báo cáo ({p.report_count || 0})</h3><p className="text-slate-500 mb-3">Tin tự ẩn khi có báo cáo từ 3 người khác nhau.</p>{reportsLoading ? <p role="status">Đang tải báo cáo...</p> : reportError ? <p role="alert" className="text-red-700">{reportError}</p> : reports.length ? <ul className="space-y-3">{reports.map((r, index) => <li key={index} className="rounded-lg bg-red-50 p-3"><p className="whitespace-pre-wrap break-words">{r.reason}</p><p className="text-xs text-slate-500 mt-1 tabular-nums">{new Date(r.created_at).toLocaleString("vi-VN")}</p></li>)}</ul> : <p className="text-slate-500">Chưa có lý do báo cáo được ghi nhận.</p>}</section>
            {p.rejection_reason && <p className="bg-red-50 p-4 rounded-xl text-sm break-words">Lý do từ chối: {p.rejection_reason}</p>}
          </div>
          <footer className="bg-white p-4 sm:p-5 shrink-0 space-y-3">
            {intent ? <div className="space-y-3"><p className="text-sm font-semibold text-slate-900">{intent === "delete" ? "Xóa vĩnh viễn tin, toàn bộ báo cáo và tệp ảnh? Không thể hoàn tác." : intent === "hide" ? "Ẩn tin khỏi bảng tin? Nội dung và báo cáo vẫn được giữ để kiểm tra." : "Nhập lý do từ chối để chủ tin có thể chỉnh sửa."}</p>
              {intent === "reject" && <textarea aria-label="Lý do từ chối" value={reason} onChange={e => setReason(e.target.value)} rows={2} disabled={busy} className="w-full bg-[#F1F5F9] rounded-lg p-3 text-sm focus:outline-none focus:ring-2 focus:ring-slate-900" />}
              <div className="flex justify-end gap-2"><button type="button" disabled={busy} onClick={() => setIntent(null)} className="px-4 py-2 rounded-lg bg-[#F1F5F9] hover:bg-slate-200 text-slate-700 text-sm font-medium transition active:scale-[0.98]">Hủy</button><button type="button" disabled={busy || (intent === "reject" && !reason.trim())} onClick={() => act(intent)} className="px-4 py-2 rounded-lg bg-red-700 hover:bg-red-800 text-white text-sm font-medium transition active:scale-[0.98] disabled:opacity-50">{busy ? "Đang xử lý..." : "Xác nhận"}</button></div>
            </div> : <div className="flex flex-wrap gap-2">
              {p.status === "PENDING" && <><button type="button" disabled={busy} onClick={() => act("approve")} className="rounded-lg bg-slate-900 hover:bg-slate-800 text-white px-4 py-2 text-sm font-medium transition active:scale-[0.98]">Duyệt tin</button><button type="button" disabled={busy} onClick={() => setIntent("reject")} className="rounded-lg bg-[#F1F5F9] hover:bg-slate-200 text-slate-800 px-4 py-2 text-sm font-medium transition active:scale-[0.98]">Từ chối</button></>}
              {p.status !== "HIDDEN_BY_REPORTS" && <button type="button" disabled={busy} onClick={() => setIntent("hide")} className="rounded-lg bg-amber-50 hover:bg-amber-100 text-amber-800 px-4 py-2 text-sm font-medium transition active:scale-[0.98]">Ẩn tin</button>}
              <button type="button" disabled={busy} onClick={() => setIntent("delete")} className="rounded-lg bg-red-50 hover:bg-red-100 text-red-700 px-4 py-2 text-sm font-medium transition active:scale-[0.98] ml-auto">Xóa tin</button>
            </div>}
          </footer>
        </div>
      </dialog>}
    </AdminLayout>
  );
}

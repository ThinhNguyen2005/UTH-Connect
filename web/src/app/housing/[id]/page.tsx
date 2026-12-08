"use client";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import type { HousingDetail } from "@/types/housing";
import { PortalLayout } from "@/components/layout/PortalLayout";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { isReferencePoint } from "@/utils/campusReference";
import { getSafeHttpsImages, resolveHousingZaloUrl } from "@/utils/zaloUrl";

const amenities: Record<string, string> = {
  MEZZANINE: "Gác lửng", AIR_CONDITIONER: "Điều hòa", MACHINE_WASH: "Máy giặt",
  FREE_HOURS: "Giờ giấc tự do", GOVERNMENT_UTILITY_RATES: "Điện nước giá nhà nước",
  SECURED_PARKING: "Chỗ để xe an toàn", COOKING: "Được nấu ăn", HIGH_SPEED_WIFI: "Wi-Fi tốc độ cao",
  HOT_WATER: "Nước nóng", BALCONY: "Ban công", KEY_CARD: "Thẻ ra vào",
};
const genders: Record<string, string> = { ANY: "Bất kỳ", MALE: "Nam", FEMALE: "Nữ" };
const campuses: Record<string, string> = {
  CS1: "CS1 Võ Oanh", CS1_QUANG_TRUNG: "CS1 Võ Oanh",
  CS2: "CS2 Thủ Đức", CS2_THU_DUC: "CS2 Thủ Đức",
  CS3: "CS3 Tô Ký", CS3_TO_KY: "CS3 Tô Ký",
};
const types: Record<string, string> = { ROOM_FOR_RENT: "Phòng cho thuê", LOOKING_FOR_ROOMMATE: "Tìm người ở ghép", LOOKING_FOR_ROOM: "Tìm phòng" };

function SafeGalleryImage({ src, alt, className }: { src: string; alt: string; className: string }) {
  const [failed, setFailed] = useState(false);
  if (failed) {
    return (
      <div className="aspect-[16/10] flex items-center justify-center text-sm text-slate-500">
        Không thể tải ảnh phòng
      </div>
    );
  }
  return (
    // eslint-disable-next-line @next/next/no-img-element
    <img src={src} alt={alt} onError={() => setFailed(true)} className={className} />
  );
}

export default function HousingDetailPage({ params }: { params: { id: string } }) {
  const router = useRouter();
  const [post, setPost] = useState<HousingDetail | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [imageIndex, setImageIndex] = useState(0);
  const [notice, setNotice] = useState("");
  const [viewer, setViewer] = useState<{ id: string; role: string; studentIdVerified: boolean } | null>(null);
  const [actionBusy, setActionBusy] = useState(false);
  const [reportOpen, setReportOpen] = useState(false);
  const [reportReason, setReportReason] = useState("");
  const [statusChanged, setStatusChanged] = useState<"fulfilled" | "deleted" | null>(null);

  useEffect(() => {
    let active = true;
    setLoading(true);
    setPost(null);
    setError("");
    setImageIndex(0);
    supabaseBrowserClient.from("housing_posts").select("*").eq("id", params.id).eq("status", "OPEN").maybeSingle<HousingDetail>()
      .then(({ data, error }) => {
        if (!active) return;
        setPost(error ? null : data);
        setError(error ? "Không tải được tin trọ. Vui lòng thử lại." : "");
        setLoading(false);
      });
    return () => { active = false; };
  }, [params.id]);

  useEffect(() => {
    if (!supabaseBrowserClient.auth?.getUser) return;
    let active = true;
    supabaseBrowserClient.auth.getUser().then(async ({ data }) => {
      const authUser = data?.user;
      if (!active || !authUser) return;
      const { data: profile } = await supabaseBrowserClient
        .from("profiles")
        .select("role, student_id_verified")
        .eq("id", authUser.id)
        .maybeSingle();
      if (!active) return;
      setViewer({
        id: authUser.id,
        role: profile?.role || "student",
        studentIdVerified: Boolean(profile?.student_id_verified),
      });
    });
    return () => { active = false; };
  }, []);

  async function copyPhone() {
    if (!post) return;
    try {
      await navigator.clipboard.writeText(post.contact_phone);
      setNotice("Đã sao chép số điện thoại.");
    } catch {
      setNotice("Không thể sao chép tự động. Bạn có thể chọn số điện thoại để sao chép.");
    }
  }

  async function handleMarkFulfilled() {
    if (!post || actionBusy) return;
    setActionBusy(true);
    setNotice("");
    const { error: rpcError } = await supabaseBrowserClient.rpc("mark_housing_listing_fulfilled", {
      p_listing_id: post.id,
    });
    setActionBusy(false);
    if (rpcError) {
      setNotice("Không thể đánh dấu hết phòng. Vui lòng thử lại.");
    } else {
      setStatusChanged("fulfilled");
      router.refresh();
      setNotice("Đã đánh dấu tin hết phòng và gỡ khỏi danh sách công khai.");
    }
  }

  async function handleDeletePost() {
    if (!post || !viewer || actionBusy) return;
    if (typeof window !== "undefined" && !window.confirm("Bạn chắc chắn muốn xóa tin ghép trọ này?")) {
      return;
    }
    setActionBusy(true);
    setNotice("");
    const { error: delError } = await supabaseBrowserClient
      .from("housing_posts")
      .delete()
      .eq("id", post.id)
      .eq("author_id", viewer.id);
    setActionBusy(false);
    if (delError) {
      setNotice("Không thể xóa tin. Vui lòng thử lại.");
    } else {
      setStatusChanged("deleted");
      router.refresh();
      setNotice("Đã xóa tin ghép trọ.");
    }
  }

  async function handleSubmitReport(e: React.FormEvent) {
    e.preventDefault();
    if (!post || actionBusy) return;
    const trimmed = reportReason.trim();
    if (!trimmed) {
      setNotice("Vui lòng nhập lý do báo cáo trước khi gửi.");
      return;
    }
    setActionBusy(true);
    setNotice("");
    const { error: rpcError } = await supabaseBrowserClient.rpc("report_housing_listing", {
      p_listing_id: post.id,
      p_reason: trimmed,
    });
    setActionBusy(false);
    if (rpcError) {
      const msg = rpcError.message || "";
      if (msg.includes("STUDENT_NOT_VERIFIED")) {
        setNotice("Chỉ sinh viên đã xác thực MSSV mới được báo cáo tin.");
      } else if (msg.includes("HOUSING_REPORT_SELF")) {
        setNotice("Bạn không thể tự báo cáo bài đăng của chính mình.");
      } else if (msg.includes("HOUSING_REPORT_REASON_REQUIRED")) {
        setNotice("Vui lòng nhập lý do báo cáo trước khi gửi.");
      } else {
        setNotice("Không gửi được báo cáo. Vui lòng thử lại.");
      }
    } else {
      setReportOpen(false);
      setReportReason("");
      setNotice("Đã ghi nhận báo cáo của bạn. Cảm ơn bạn đã đóng góp.");
    }
  }

  const isOwner = Boolean(viewer && post && viewer.id === post.author_id);
  const canReport = Boolean(
    viewer && post && viewer.id !== post.author_id && (viewer.role === "admin" || viewer.studentIdVerified)
  );

  const mapDestination = post && (isReferencePoint(post.latitude, post.longitude) ? post.address_label : post.latitude || post.longitude ? `${post.latitude},${post.longitude}` : post.address_label);
  const safeImages = post ? getSafeHttpsImages(post.images) : [];
  const activeImage = safeImages[imageIndex] ?? safeImages[0] ?? null;
  const campusLabel = post?.campus ? campuses[post.campus] || post.campus : "";
  const safeZaloUrl = post
    ? resolveHousingZaloUrl(post.contact_zalo_enabled, post.contact_zalo_url, post.contact_phone)
    : null;

  return (
    <PortalLayout>
      <Link href="/housing" className="inline-block text-sm text-slate-600 mb-6 hover:underline">← Quay lại danh sách trọ</Link>
      {loading ? <p role="status" className="text-sm text-slate-500">Đang tải tin trọ...</p> : error ? <p role="alert" className="rounded-xl bg-red-50 p-4 text-sm text-red-700">{error}</p> : !post ? (
        <div className="rounded-xl bg-white p-8 shadow-subtle"><h1 className="text-xl font-semibold tracking-tight text-slate-900">Tin không còn hiển thị</h1><p className="text-slate-500 mt-2">Tin đã bị ẩn, chưa được duyệt hoặc đã được xóa.</p></div>
      ) : (
        <div className="grid lg:grid-cols-[minmax(0,1fr)_320px] gap-8 items-start">
          <div className="min-w-0 space-y-6">
            <div className="bg-[#F1F5F9] rounded-xl overflow-hidden">
              {activeImage ? (
                <SafeGalleryImage key={activeImage} src={activeImage} alt={`Ảnh phòng ${imageIndex + 1}: ${post.title}`} className="w-full aspect-[16/10] object-contain max-h-[480px]" />
              ) : <div className="aspect-[16/10] flex items-center justify-center text-slate-500">Chưa có ảnh phòng</div>}
            </div>
            {safeImages.length > 1 && <div className="flex gap-3 overflow-x-auto pb-2">
              {safeImages.map((image: string, index: number) => (
                <button key={image} type="button" onClick={() => setImageIndex(index)} aria-label={`Xem ảnh ${index + 1}`} aria-pressed={imageIndex === index} className={`shrink-0 rounded-lg p-1 transition active:scale-[0.98] ${imageIndex === index ? "bg-slate-900" : "bg-[#F1F5F9]"}`}>
                  {/* eslint-disable-next-line @next/next/no-img-element */}
                  <img src={image} alt="" className="w-20 h-16 object-cover rounded-sm" />
                </button>
              ))}
            </div>}
            <header>
              <p className="text-sm text-slate-500">{types[post.type] || post.type}{campusLabel ? ` · ${campusLabel}` : ""}</p>
              <h1 className="text-2xl font-bold tracking-tight text-slate-900 mt-2 break-words">{post.title}</h1>
              <p className="text-slate-600 mt-3 break-words">{post.address_label}</p>
              <a className="inline-block text-sm underline mt-2" target="_blank" rel="noopener noreferrer" href={`https://www.google.com/maps/dir/?api=1&destination=${encodeURIComponent(mapDestination ?? "")}`}>Xem đường đi trên bản đồ</a>
            </header>
            <section className="bg-white p-6 rounded-xl space-y-4 shadow-subtle">
              <h2 className="font-semibold text-lg tracking-tight text-slate-900">Thông tin phòng</h2>
              <dl className="grid grid-cols-2 sm:grid-cols-3 gap-5 text-sm">
                <div><dt className="text-slate-500">Diện tích</dt><dd className="font-medium mt-1 tabular-nums">{post.area_m2 == null ? "Chưa cung cấp" : `${post.area_m2} m²`}</dd></div>
                <div><dt className="text-slate-500">Số chỗ còn trống</dt><dd className="font-medium mt-1 tabular-nums">{post.available_slots}</dd></div>
                <div><dt className="text-slate-500">Giới tính</dt><dd className="font-medium mt-1">{genders[post.gender_preference]}</dd></div>
                <div><dt className="text-slate-500">Tiền cọc</dt><dd className="font-medium mt-1 tabular-nums">{new Intl.NumberFormat("vi-VN").format(post.deposit_vnd)} đ</dd></div>
                <div><dt className="text-slate-500">Điện nước</dt><dd className="font-medium mt-1">{post.utilities_included ? "Đã gồm trong giá" : "Chưa gồm trong giá"}</dd></div>
                <div><dt className="text-slate-500">Giờ giấc</dt><dd className="font-medium mt-1 break-words">{post.schedule_note || "Chưa cung cấp"}</dd></div>
              </dl>
            </section>
            <section className="bg-white p-6 rounded-xl shadow-subtle"><h2 className="font-semibold text-lg tracking-tight text-slate-900 mb-3">Mô tả</h2><p className="whitespace-pre-wrap break-words text-slate-600 leading-relaxed">{post.description || "Chưa có mô tả."}</p></section>
            <section className="bg-white p-6 rounded-xl shadow-subtle"><h2 className="font-semibold text-lg tracking-tight text-slate-900 mb-3">Tiện ích</h2><div className="flex flex-wrap gap-2">{post.amenities?.length ? post.amenities.map((item: string) => <span key={item} className="bg-[#F1F5F9] rounded px-3 py-1.5 text-sm text-slate-700">{amenities[item] || item}</span>) : <p className="text-slate-500">Chưa cung cấp</p>}</div></section>
          </div>
          <aside className="bg-white rounded-xl p-6 shadow-subtle lg:sticky lg:top-6 space-y-5">
            <div><p className="text-sm text-slate-500">Giá thuê mỗi tháng</p><p className="text-2xl font-bold mt-1 tabular-nums text-slate-900">{new Intl.NumberFormat("vi-VN").format(post.monthly_rent_vnd)} đ</p></div>
            <div className="bg-[#F8FAFC] rounded-lg p-4 text-sm space-y-2 break-words"><p className="font-semibold text-slate-900">{post.host_name}</p><p className="tabular-nums text-slate-700">MSSV: {post.host_student_id}</p><p className="text-slate-500">{post.verified ? "Đã xác minh sinh viên" : "Chưa xác minh sinh viên"}</p></div>
            <p className="select-text text-lg font-semibold tabular-nums text-slate-900">{post.contact_phone}</p>
            <button type="button" onClick={copyPhone} className="w-full rounded-lg bg-slate-900 hover:bg-slate-800 text-white py-3 text-sm font-medium transition active:scale-[0.98]">Sao chép số điện thoại</button>
            {safeZaloUrl && <a className="block text-center rounded-lg bg-[#F1F5F9] hover:bg-slate-200 text-slate-800 py-3 text-sm font-medium transition active:scale-[0.98]" href={safeZaloUrl} target="_blank" rel="noopener noreferrer">Nhắn Zalo</a>}
            {isOwner && !statusChanged && (
              <div className="rounded-lg bg-[#F8FAFC] p-3.5 space-y-2">
                <p className="text-xs font-semibold text-slate-500">Quản lý tin của bạn</p>
                <button type="button" disabled={actionBusy} onClick={handleMarkFulfilled} className="w-full rounded-lg bg-emerald-50 hover:bg-emerald-100 text-emerald-800 py-2.5 text-sm font-medium transition active:scale-[0.98] disabled:opacity-50">
                  Đánh dấu hết phòng
                </button>
                <button type="button" disabled={actionBusy} onClick={handleDeletePost} className="w-full rounded-lg bg-red-50 hover:bg-red-100 text-red-700 py-2.5 text-sm font-medium transition active:scale-[0.98] disabled:opacity-50">
                  Xóa tin
                </button>
              </div>
            )}
            {canReport && (
              <div className="rounded-lg bg-[#F8FAFC] p-3.5 space-y-2">
                <button type="button" onClick={() => setReportOpen(!reportOpen)} className="w-full rounded-lg bg-[#F1F5F9] text-slate-600 py-2 text-xs font-medium hover:bg-slate-200 transition active:scale-[0.98]">
                  {reportOpen ? "Đóng mẫu báo cáo" : "Báo cáo tin không hợp lệ"}
                </button>
                {reportOpen && (
                  <form onSubmit={handleSubmitReport} className="space-y-2">
                    <textarea
                      rows={3}
                      value={reportReason}
                      onChange={(e) => setReportReason(e.target.value)}
                      placeholder="Nhập lý do (tin ảo, sai giá, đã cho thuê...)"
                      className="w-full rounded-lg bg-[#F1F5F9] p-2.5 text-xs focus:outline-none focus:ring-2 focus:ring-slate-900"
                    />
                    <button type="submit" disabled={actionBusy} className="w-full rounded-lg bg-red-600 hover:bg-red-700 text-white py-2 text-xs font-semibold transition active:scale-[0.98] disabled:opacity-50">
                      {actionBusy ? "Đang gửi..." : "Gửi báo cáo"}
                    </button>
                  </form>
                )}
              </div>
            )}
            <p role="status" className="text-sm text-slate-500">{notice}</p>
          </aside>
        </div>
      )}
    </PortalLayout>
  );
}

"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useGetIdentity } from "@refinedev/core";
import { PortalLayout } from "@/components/layout/PortalLayout";
import { deleteLostFoundItem, setLostFoundStatus } from "@/features/lost-found/queries";
import { LOST_FOUND_CATEGORY_LABEL, LOST_FOUND_KIND_LABEL, type LostFoundItem } from "@/types/lostFound";
import type { AppUserIdentity } from "@/providers/auth-provider";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { isValidLostFoundImageUrl } from "@/utils/lostFound";
import { useRef, useState } from "react";

export default function LostFoundDetail({ item, userId, initialError }: { item: LostFoundItem | null; userId: string; initialError: boolean }) {
  const router = useRouter();
  const { data: identity, isLoading } = useGetIdentity<AppUserIdentity>();
  const inFlight = useRef(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(initialError ? "Không tải được tin. Hãy thử tải lại trang." : null);
  const sameAccount = identity?.id === userId;
  const owner = Boolean(sameAccount && item && item.user_id === userId && (identity?.role === "organizer" || (identity?.role === "student" && identity.studentIdVerified)));
  const canManage = Boolean(sameAccount && (identity?.role === "admin" || owner));

  async function resolve() {
    if (!item || inFlight.current) return;
    inFlight.current = true; setBusy(true); setError(null);
    try { await setLostFoundStatus(supabaseBrowserClient, item.id, !item.is_resolved); router.refresh(); }
    catch (caught) { setError(caught instanceof Error ? caught.message : "Không cập nhật được trạng thái."); }
    finally { inFlight.current = false; setBusy(false); }
  }

  async function remove() {
    if (!item || inFlight.current || !window.confirm("Xóa tin này? Thao tác này không thể hoàn tác.")) return;
    inFlight.current = true; setBusy(true); setError(null);
    try {
      await deleteLostFoundItem(supabaseBrowserClient, item.id, process.env.NEXT_PUBLIC_SUPABASE_URL ?? "");
      router.replace("/lost-found"); router.refresh();
    } catch (caught) { setError(caught instanceof Error ? caught.message : "Không xóa được tin."); inFlight.current = false; setBusy(false); }
  }

  const image = item && isValidLostFoundImageUrl(item.image_url, process.env.NEXT_PUBLIC_SUPABASE_URL ?? "") ? item.image_url : null;
  if (isLoading) return <PortalLayout><p role="status" className="py-12 text-center">Đang tải tin…</p></PortalLayout>;
  if (!sameAccount) return <PortalLayout><div className="mx-auto max-w-xl py-12 text-center"><p role="status" className="text-sm text-slate-700">Phiên đăng nhập đã thay đổi. Hãy tải lại trang để xem tin.</p><button type="button" onClick={() => window.location.reload()} className="mt-3 inline-flex min-h-11 items-center px-3 font-semibold text-[#086F73] underline">Tải lại trang</button></div></PortalLayout>;
  return <PortalLayout><main className="mx-auto max-w-3xl">
    <Link href="/lost-found" className="inline-flex min-h-11 items-center text-sm font-semibold text-[#086F73] underline">← Danh sách đồ thất lạc</Link>
    {error && <p role="alert" className="mt-3 rounded-lg bg-red-50 p-3 text-sm text-red-800">{error}</p>}
    {!item ? <section className="mt-4 rounded-xl bg-white p-6 ring-1 ring-slate-200"><h1 className="text-lg font-semibold">Không tìm thấy tin</h1><p className="mt-2 text-sm text-slate-600">Tin có thể đã bị xóa hoặc bạn không có quyền xem.</p></section> : <article className="mt-4 rounded-xl bg-white p-5 ring-1 ring-slate-200 sm:p-7">
      <div className="flex flex-wrap items-center gap-2 text-sm"><span className="font-semibold text-[#086F73]">{LOST_FOUND_KIND_LABEL[item.kind]}</span><span className="text-slate-500">·</span><span>{item.is_resolved ? "Đã xử lý" : "Đang tìm"}</span><span className="text-slate-500">·</span><span>{item.category === "ALL" ? "Chưa phân loại" : LOST_FOUND_CATEGORY_LABEL[item.category]}</span></div>
      <h1 className="mt-2 text-2xl font-bold text-slate-900">{item.title}</h1>
      <p className="mt-3 whitespace-pre-wrap text-sm leading-6 text-slate-700">{item.description || "Chưa có mô tả."}</p>
      <dl className="mt-5 grid gap-3 border-t border-slate-100 pt-4 text-sm sm:grid-cols-2"><div><dt className="font-semibold text-slate-800">Địa điểm</dt><dd className="mt-1 text-slate-700">{item.location}</dd></div><div><dt className="font-semibold text-slate-800">Ngày xảy ra</dt><dd className="mt-1 text-slate-700">{formatDate(item.date)}</dd></div><div><dt className="font-semibold text-slate-800">Người liên hệ</dt><dd className="mt-1 text-slate-700">{item.contact_name}</dd></div><div><dt className="font-semibold text-slate-800">Số điện thoại</dt><dd className="mt-1"><a href={`tel:${item.contact_phone}`} className="text-[#086F73] underline">{item.contact_phone}</a></dd></div></dl>
      {image && <img src={image} alt={`Ảnh minh họa ${item.title}`} className="mt-5 max-h-[28rem] max-w-full rounded-lg object-contain"/>}
      {canManage && <div className="mt-6 flex flex-wrap gap-3 border-t border-slate-100 pt-4"><Link href={`/lost-found/${item.id}/edit`} className="inline-flex min-h-11 items-center rounded-lg border border-slate-300 px-4 text-sm font-semibold">Sửa tin</Link><button type="button" disabled={busy} onClick={() => void resolve()} className="min-h-11 rounded-lg border border-slate-300 px-4 text-sm font-semibold disabled:opacity-60">{busy ? "Đang lưu…" : item.is_resolved ? "Mở lại tin" : "Đánh dấu đã xử lý"}</button><button type="button" disabled={busy} onClick={() => void remove()} className="min-h-11 rounded-lg px-4 text-sm font-semibold text-red-700 underline disabled:opacity-60">Xóa tin</button></div>}
    </article>}
  </main></PortalLayout>;
}

function formatDate(value: string): string {
  const match = /^(\d{1,2})\/(\d{1,2})\/(\d{4})$/.exec(value);
  const date = /^\d{4}-\d{2}-\d{2}$/.test(value) ? new Date(`${value}T00:00:00`) : match ? new Date(Number(match[3]), Number(match[2]) - 1, Number(match[1])) : new Date(Number.NaN);
  return Number.isNaN(date.getTime()) ? value : new Intl.DateTimeFormat("vi-VN").format(date);
}

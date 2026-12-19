"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import Link from "next/link";
import { useGetIdentity } from "@refinedev/core";
import { Search, PackageSearch, CheckCircle2, Clock3 } from "lucide-react";
import { PortalLayout } from "@/components/layout/PortalLayout";
import { fetchLostFoundPage } from "@/features/lost-found/queries";
import { LOST_FOUND_CATEGORIES, LOST_FOUND_CATEGORY_LABEL, LOST_FOUND_KIND_LABEL, type LostFoundFilters, type LostFoundItem } from "@/types/lostFound";
import type { AppUserIdentity } from "@/providers/auth-provider";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { isValidLostFoundImageUrl } from "@/utils/lostFound";

export default function LostFoundMarket({
  initialItems,
  initialTotal,
  initialUserId,
  initialError = false,
}: {
  initialItems: LostFoundItem[];
  initialTotal: number;
  initialUserId: string | null;
  initialError?: boolean;
}) {
  const { data: user, isLoading: identityLoading } = useGetIdentity<AppUserIdentity>();
  const canUseMarket = user?.role === "admin" || user?.role === "organizer" || (user?.role === "student" && user.studentIdVerified === true);
  const userId = identityLoading ? initialUserId : user?.id ?? null;
  const [items, setItems] = useState(initialItems);
  const [itemsOwnerId, setItemsOwnerId] = useState(initialUserId);
  const [total, setTotal] = useState(initialTotal);
  const [page, setPage] = useState(0);
  const [search, setSearch] = useState("");
  const [kind, setKind] = useState<LostFoundFilters["kind"]>("ALL");
  const [category, setCategory] = useState<LostFoundFilters["category"]>("ALL");
  const [status, setStatus] = useState<LostFoundFilters["status"]>("OPEN");
  const [onlyMine, setOnlyMine] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(initialError);
  const requestSequence = useRef(0);
  const pendingAppend = useRef<string | null>(null);
  const skippedInitialFetch = useRef(false);

  const load = useCallback(async (nextPage: number, append = false) => {
    if (!userId) return;
    const requestKey = `${JSON.stringify([userId, search, kind, category, status, onlyMine])}:${nextPage}`;
    if (append && pendingAppend.current === requestKey) return;
    if (append) pendingAppend.current = requestKey;
    const requestId = ++requestSequence.current;
    setBusy(true);
    setError(false);
    try {
      const result = await fetchLostFoundPage(supabaseBrowserClient, {
        page: nextPage,
        userId,
        filters: { search, kind, category, status, onlyMine },
      });
      if (requestId === requestSequence.current) {
        setItems((previous) => append ? [...previous, ...result.items] : result.items);
        setItemsOwnerId(userId);
        setTotal(result.total);
        setPage(nextPage);
      }
    } catch {
      if (requestId === requestSequence.current) setError(true);
    } finally {
      if (requestId === requestSequence.current) setBusy(false);
      if (append && pendingAppend.current === requestKey) pendingAppend.current = null;
    }
  }, [userId, search, kind, category, status, onlyMine]);

  useEffect(() => {
    if (identityLoading || !canUseMarket || !userId) {
      if (!identityLoading) {
        requestSequence.current += 1;
        setBusy(false);
      }
      return;
    }
    if (!skippedInitialFetch.current) {
      skippedInitialFetch.current = true;
      if (initialUserId === userId && !initialError) return;
    }
    requestSequence.current += 1;
    const timer = window.setTimeout(() => { void load(0); }, 300);
    return () => window.clearTimeout(timer);
  }, [identityLoading, canUseMarket, userId, initialUserId, initialError, load]);

  useEffect(() => {
    if (identityLoading || !userId || userId === itemsOwnerId) return;
    requestSequence.current += 1;
    pendingAppend.current = null;
    setItems([]);
    setItemsOwnerId(userId);
    setTotal(0);
    setPage(0);
    setBusy(false);
    setError(false);
  }, [identityLoading, userId, itemsOwnerId]);

  if (identityLoading) return <PortalLayout><p role="status" className="py-12 text-center">Đang xác thực tài khoản…</p></PortalLayout>;
  if (!canUseMarket || !userId) return <PortalLayout><div className="mx-auto max-w-xl rounded-xl bg-white p-6 text-center ring-1 ring-slate-200"><h1 className="font-semibold text-slate-900">Cần tài khoản sinh viên đã xác minh</h1><p className="mt-2 text-sm text-slate-600">Đăng nhập bằng tài khoản sinh viên UTH đã xác minh MSSV để xem và đăng tin.</p><Link href="/login?redirect=%2Flost-found" className="mt-4 inline-flex min-h-11 items-center font-semibold text-[#086F73] underline">Đăng nhập</Link></div></PortalLayout>;
  if (itemsOwnerId !== userId) return <PortalLayout><p role="status" className="py-12 text-center">Đang cập nhật tin theo tài khoản…</p></PortalLayout>;

  const hasMore = items.length < total;
  return <PortalLayout><main className="mx-auto max-w-5xl">
    <header className="mb-6 flex flex-wrap items-end justify-between gap-3"><div><h1 className="text-2xl font-bold tracking-tight text-slate-900">Đồ thất lạc</h1><p className="mt-1 text-sm text-slate-600">Tìm đồ bị mất hoặc đăng món đồ bạn nhặt được tại UTH.</p></div><Link href="/lost-found/create" className="inline-flex min-h-11 items-center rounded-lg bg-[#086F73] px-4 text-sm font-semibold text-white focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#086F73]">Đăng tin</Link></header>

    <section aria-label="Tìm và lọc tin" className="mb-5 grid gap-3 rounded-xl bg-white p-4 ring-1 ring-slate-200 sm:grid-cols-2 lg:grid-cols-4">
      <label className="relative sm:col-span-2"><span className="sr-only">Tìm tin đồ thất lạc</span><Search aria-hidden="true" className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-500"/><input value={search} onChange={(e) => setSearch(e.target.value)} placeholder="Tìm theo món đồ hoặc địa điểm" className="min-h-11 w-full rounded-lg border border-slate-300 py-2 pl-10 pr-3 text-sm focus-visible:outline focus-visible:outline-2 focus-visible:outline-[#086F73]" /></label>
      <label className="text-sm font-medium text-slate-700">Loại tin<select value={kind} onChange={(e) => setKind(e.target.value as LostFoundFilters["kind"])} className="mt-1 min-h-11 w-full rounded-lg border border-slate-300 bg-white px-3"><option value="ALL">Tất cả</option><option value="LOST">Bị mất</option><option value="FOUND">Đã nhặt được</option></select></label>
      <label className="text-sm font-medium text-slate-700">Danh mục<select value={category} onChange={(e) => setCategory(e.target.value as LostFoundFilters["category"])} className="mt-1 min-h-11 w-full rounded-lg border border-slate-300 bg-white px-3"><option value="ALL">Tất cả danh mục</option>{LOST_FOUND_CATEGORIES.map((value) => <option key={value} value={value}>{LOST_FOUND_CATEGORY_LABEL[value]}</option>)}</select></label>
      <label className="text-sm font-medium text-slate-700">Trạng thái<select value={status} onChange={(e) => setStatus(e.target.value as LostFoundFilters["status"])} className="mt-1 min-h-11 w-full rounded-lg border border-slate-300 bg-white px-3"><option value="OPEN">Đang tìm</option><option value="RESOLVED">Đã xử lý</option><option value="ALL">Tất cả</option></select></label>
      <label className="flex min-h-11 items-center gap-2 text-sm text-slate-700"><input type="checkbox" checked={onlyMine} onChange={(e) => setOnlyMine(e.target.checked)} className="h-4 w-4 accent-[#086F73]"/>Tin của tôi</label>
    </section>

    {error ? <div className="rounded-xl bg-white p-8 text-center ring-1 ring-slate-200"><p role="alert" className="text-sm text-red-700">Không tải được tin đồ thất lạc.</p><button type="button" onClick={() => void load(0)} className="mt-3 inline-flex min-h-11 items-center px-3 font-semibold underline">Thử lại</button></div> : items.length === 0 && !busy ? <div className="rounded-xl bg-white px-4 py-12 text-center ring-1 ring-slate-200"><PackageSearch aria-hidden="true" className="mx-auto h-8 w-8 text-slate-500"/><p className="mt-2 text-sm font-medium text-slate-800">Chưa có tin phù hợp.</p></div> : <>
      <p className="mb-3 text-sm text-slate-600" aria-live="polite">{busy ? "Đang cập nhật…" : `${total} tin`}</p>
      <ul className="grid gap-3 sm:grid-cols-2">{items.map((item) => <li key={item.id}><Link href={`/lost-found/${item.id}`} className="block h-full rounded-xl bg-white p-4 ring-1 ring-slate-200 hover:ring-slate-400 focus-visible:outline focus-visible:outline-2 focus-visible:outline-[#086F73]">{item.image_url && isValidLostFoundImageUrl(item.image_url, process.env.NEXT_PUBLIC_SUPABASE_URL ?? "") && <img src={item.image_url} alt={`Ảnh ${item.title}`} loading="lazy" className="mb-3 max-h-48 w-full rounded-lg object-contain"/>}<div className="flex flex-wrap items-center gap-2 text-xs"><span className="font-semibold text-[#086F73]">{LOST_FOUND_KIND_LABEL[item.kind]}</span><span className="inline-flex items-center gap-1 text-slate-600">{item.is_resolved ? <CheckCircle2 aria-hidden="true" className="h-3.5 w-3.5"/> : <Clock3 aria-hidden="true" className="h-3.5 w-3.5"/>}{item.is_resolved ? "Đã xử lý" : "Đang tìm"}</span><span className="text-slate-500">{item.category === "ALL" ? "Chưa phân loại" : LOST_FOUND_CATEGORY_LABEL[item.category]}</span></div><h2 className="mt-2 font-semibold text-slate-900">{item.title}</h2><p className="mt-1 line-clamp-2 text-sm text-slate-600">{item.description}</p><p className="mt-3 text-sm text-slate-700">{item.location} · {formatDate(item.date)}</p></Link></li>)}</ul>
      {hasMore && <button type="button" disabled={busy} onClick={() => void load(page + 1, true)} className="mt-5 inline-flex min-h-11 items-center rounded-lg bg-white px-4 text-sm font-semibold text-slate-800 ring-1 ring-slate-300 disabled:opacity-60">{busy ? "Đang tải…" : "Tải thêm tin"}</button>}
    </>}
  </main></PortalLayout>;
}

function formatDate(value: string): string {
  const parsed = /^\d{4}-\d{2}-\d{2}$/.test(value) ? new Date(`${value}T00:00:00`) : parseVietnameseDate(value);
  return Number.isNaN(parsed.getTime()) ? value : new Intl.DateTimeFormat("vi-VN").format(parsed);
}

function parseVietnameseDate(value: string): Date {
  const match = /^(\d{1,2})\/(\d{1,2})\/(\d{4})$/.exec(value);
  return match ? new Date(Number(match[3]), Number(match[2]) - 1, Number(match[1])) : new Date(Number.NaN);
}

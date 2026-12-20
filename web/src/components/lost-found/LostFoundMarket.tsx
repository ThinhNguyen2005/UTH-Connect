"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import Link from "next/link";
import { useGetIdentity } from "@refinedev/core";
import { Search, PackageSearch, CheckCircle2, Clock3 } from "lucide-react";
import { PortalLayout } from "@/components/layout/PortalLayout";
import { fetchLostFoundPage, type LostFoundMarketItem } from "@/features/lost-found/queries";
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
  initialItems: LostFoundMarketItem[];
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
  const [hasMorePage, setHasMorePage] = useState(initialItems.length < initialTotal);
  const [page, setPage] = useState(0);
  const [search, setSearch] = useState("");
  const [kind, setKind] = useState<LostFoundFilters["kind"]>("ALL");
  const [category, setCategory] = useState<LostFoundFilters["category"]>("ALL");
  const [status, setStatus] = useState<LostFoundFilters["status"]>("OPEN");
  const [onlyMine, setOnlyMine] = useState(false);
  const [busy, setBusy] = useState(false);
  const [loadError, setLoadError] = useState(initialError);
  const [appendError, setAppendError] = useState(false);
  const [itemsQueryKey, setItemsQueryKey] = useState(() => makeQueryKey(initialUserId, "", "ALL", "ALL", "OPEN", false));
  const itemsQueryKeyRef = useRef(itemsQueryKey);
  const requestSequence = useRef(0);
  const pendingAppend = useRef<string | null>(null);
  const skippedInitialFetch = useRef(false);
  const queryKey = makeQueryKey(userId, search, kind, category, status, onlyMine);

  const invalidatePending = useCallback(() => {
    requestSequence.current += 1;
    pendingAppend.current = null;
    setBusy(false);
    setAppendError(false);
  }, []);

  const load = useCallback(async (nextPage: number, append = false) => {
    if (!userId) return;
    const requestKey = `${queryKey}:${nextPage}`;
    if (append && pendingAppend.current === requestKey) return;
    if (append) pendingAppend.current = requestKey;
    const requestId = ++requestSequence.current;
    setBusy(true);
    setLoadError(false);
    setAppendError(false);
    try {
      const result = await fetchLostFoundPage(supabaseBrowserClient, {
        page: nextPage,
        userId,
        filters: { search, kind, category, status, onlyMine },
        includeDescription: false,
      });
      if (requestId === requestSequence.current) {
        setItems((previous) => append && itemsQueryKeyRef.current === queryKey
          ? [...previous, ...result.items.filter((item) => !previous.some((current) => current.id === item.id))]
          : result.items);
        itemsQueryKeyRef.current = queryKey;
        setItemsQueryKey(queryKey);
        setItemsOwnerId(userId);
        setTotal(result.total);
        setHasMorePage(result.hasMore);
        setPage(nextPage);
      }
    } catch {
      if (requestId === requestSequence.current) {
        if (append) setAppendError(true);
        else setLoadError(true);
      }
    } finally {
      if (requestId === requestSequence.current) setBusy(false);
      if (append && pendingAppend.current === requestKey) pendingAppend.current = null;
    }
  }, [userId, search, kind, category, status, onlyMine, queryKey]);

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
    return () => {
      window.clearTimeout(timer);
      requestSequence.current += 1;
    };
  }, [identityLoading, canUseMarket, userId, initialUserId, initialError, load]);

  useEffect(() => {
    if (identityLoading || !userId || userId === itemsOwnerId) return;
    requestSequence.current += 1;
    pendingAppend.current = null;
    setItems([]);
    setItemsOwnerId(userId);
    setTotal(0);
    setHasMorePage(false);
    setPage(0);
    setBusy(false);
    setLoadError(false);
  }, [identityLoading, userId, itemsOwnerId]);

  if (identityLoading) return <PortalLayout><p role="status" className="py-12 text-center">Đang xác thực tài khoản…</p></PortalLayout>;
  if (!canUseMarket || !userId) return <PortalLayout><div className="mx-auto max-w-xl rounded-xl bg-white p-6 text-center ring-1 ring-slate-200"><h1 className="font-semibold text-slate-900">Cần tài khoản sinh viên đã xác minh</h1><p className="mt-2 text-sm text-slate-600">Đăng nhập bằng tài khoản sinh viên UTH đã xác minh MSSV để xem và đăng tin.</p><Link href="/login?redirect=%2Flost-found" className="mt-4 inline-flex min-h-11 items-center font-semibold text-[#086F73] underline">Đăng nhập</Link></div></PortalLayout>;
  if (itemsOwnerId !== userId) return <PortalLayout><p role="status" className="py-12 text-center">Đang cập nhật tin theo tài khoản…</p></PortalLayout>;

  const isCurrentList = itemsQueryKey === queryKey;
  const visibleItems = isCurrentList ? items : [];
  const hasMore = isCurrentList && hasMorePage;
  const hasFilters = Boolean(search.trim()) || kind !== "ALL" || category !== "ALL" || status !== "OPEN" || onlyMine;
  const clearFilters = () => {
    invalidatePending();
    setSearch("");
    setKind("ALL");
    setCategory("ALL");
    setStatus("OPEN");
    setOnlyMine(false);
  };
  return <PortalLayout><main className="mx-auto max-w-5xl">
    <header className="mb-6 flex flex-wrap items-end justify-between gap-3"><div><h1 className="text-2xl font-bold tracking-tight text-slate-900">Đồ thất lạc</h1><p className="mt-1 text-sm text-slate-600">Tìm đồ bị mất hoặc đăng món đồ bạn nhặt được tại UTH.</p></div><Link href="/lost-found/create" className="inline-flex min-h-11 items-center rounded-lg bg-[#086F73] px-4 text-sm font-semibold text-white focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#086F73]">Đăng tin</Link></header>

    <section aria-label="Tìm và lọc tin" className="mb-5 grid gap-3 rounded-xl bg-white p-3 ring-1 ring-slate-200 sm:grid-cols-2 sm:p-4 lg:grid-cols-4">
      <label className="relative sm:col-span-2"><span className="sr-only">Tìm tin đồ thất lạc</span><Search aria-hidden="true" className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-500"/><input value={search} onChange={(e) => { invalidatePending(); setSearch(e.target.value); }} placeholder="Tìm món đồ hoặc địa điểm" className="min-h-11 w-full rounded-lg border border-slate-300 py-2 pl-10 pr-3 text-sm focus-visible:outline focus-visible:outline-2 focus-visible:outline-[#086F73]" /></label>
      <div className="flex flex-wrap gap-2 sm:col-span-2" role="group" aria-label="Loại tin">
        {([["ALL", "Tất cả"], ["LOST", "Bị mất"], ["FOUND", "Đã nhặt được"]] as const).map(([value, label]) => <button key={value} type="button" aria-pressed={kind === value} onClick={() => { if (value === kind) return; invalidatePending(); setKind(value); }} className={`min-h-11 rounded-full border px-4 text-sm font-medium focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#086F73] ${kind === value ? "border-[#086F73] bg-[#086F73] text-white" : "border-slate-300 bg-white text-slate-700"}`}>{label}</button>)}
      </div>
      <label className="text-sm font-medium text-slate-700">Danh mục<select value={category} onChange={(e) => { invalidatePending(); setCategory(e.target.value as LostFoundFilters["category"]); }} className="mt-1 min-h-11 w-full rounded-lg border border-slate-300 bg-white px-3"><option value="ALL">Tất cả danh mục</option>{LOST_FOUND_CATEGORIES.map((value) => <option key={value} value={value}>{LOST_FOUND_CATEGORY_LABEL[value]}</option>)}</select></label>
      <label className="text-sm font-medium text-slate-700">Trạng thái<select value={status} onChange={(e) => { invalidatePending(); setStatus(e.target.value as LostFoundFilters["status"]); }} className="mt-1 min-h-11 w-full rounded-lg border border-slate-300 bg-white px-3"><option value="OPEN">Đang tìm</option><option value="RESOLVED">Đã xử lý</option><option value="ALL">Tất cả</option></select></label>
      <label className="flex min-h-11 items-center gap-2 text-sm text-slate-700"><input type="checkbox" checked={onlyMine} onChange={(e) => { invalidatePending(); setOnlyMine(e.target.checked); }} className="h-4 w-4 accent-[#086F73]"/>Tin của tôi</label>
      {hasFilters && <button type="button" onClick={clearFilters} className="min-h-11 justify-self-start px-1 text-sm font-semibold text-[#086F73] underline focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#086F73]">Xóa bộ lọc</button>}
    </section>

    <p className="mb-3 text-sm text-slate-600" role="status" aria-live="polite">{busy || !isCurrentList ? "Đang cập nhật tin…" : `${total} tin`}</p>
    {loadError && visibleItems.length === 0 ? <div className="rounded-xl bg-white p-8 text-center ring-1 ring-slate-200"><p role="alert" className="text-sm text-red-700">Không tải được danh sách tin.</p><button type="button" onClick={() => void load(0)} className="mt-3 inline-flex min-h-11 items-center px-3 font-semibold underline">Thử lại</button></div> : visibleItems.length === 0 && !busy && isCurrentList ? <div className="rounded-xl bg-white px-4 py-12 text-center ring-1 ring-slate-200"><PackageSearch aria-hidden="true" className="mx-auto h-8 w-8 text-slate-500"/><p className="mt-2 text-sm font-medium text-slate-800">Chưa có tin phù hợp.</p>{hasFilters && <button type="button" onClick={clearFilters} className="mt-2 min-h-11 px-2 text-sm font-semibold text-[#086F73] underline">Xóa bộ lọc</button>}</div> : visibleItems.length > 0 && <>
      <ul className="grid gap-3 sm:grid-cols-2">{visibleItems.map((item) => <li key={item.id}><Link href={`/lost-found/${item.id}`} className="block h-full rounded-xl bg-white p-3 ring-1 ring-slate-200 hover:ring-slate-400 focus-visible:outline focus-visible:outline-2 focus-visible:outline-[#086F73] sm:p-4">{item.image_url && isValidLostFoundImageUrl(item.image_url, process.env.NEXT_PUBLIC_SUPABASE_URL ?? "") && <img src={item.image_url} alt={`Ảnh ${item.title}`} width={640} height={360} loading="lazy" decoding="async" className="mb-3 aspect-video w-full rounded-lg bg-slate-100 object-contain"/>}<div className="flex flex-wrap items-center gap-2 text-sm"><span className="font-semibold text-[#086F73]">{LOST_FOUND_KIND_LABEL[item.kind]}</span><span className="inline-flex items-center gap-1 text-slate-600">{item.is_resolved ? <CheckCircle2 aria-hidden="true" className="h-4 w-4"/> : <Clock3 aria-hidden="true" className="h-4 w-4"/>}{item.is_resolved ? "Đã xử lý" : "Đang tìm"}</span><span className="text-slate-600">{item.category === "ALL" ? "Chưa phân loại" : LOST_FOUND_CATEGORY_LABEL[item.category]}</span></div><h2 className="mt-2 line-clamp-2 font-semibold text-slate-900">{item.title}</h2><p className="mt-2 text-sm text-slate-700">{item.location}</p><p className="mt-1 text-sm text-slate-500">{formatDate(item.date)}</p></Link></li>)}</ul>
      {appendError && <p role="alert" className="mt-4 rounded-lg bg-white p-4 text-sm text-red-700 ring-1 ring-red-200">Không tải thêm được tin.</p>}
      {hasMore && <button type="button" disabled={busy || !isCurrentList} onClick={() => void load(page + 1, true)} className="mt-5 inline-flex min-h-11 items-center rounded-lg bg-white px-4 text-sm font-semibold text-slate-800 ring-1 ring-slate-300 disabled:opacity-60">{busy ? "Đang tải…" : appendError ? "Thử tải thêm" : "Tải thêm tin"}</button>}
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

function makeQueryKey(
  userId: string | null,
  search: string,
  kind: LostFoundFilters["kind"],
  category: LostFoundFilters["category"],
  status: LostFoundFilters["status"],
  onlyMine: boolean,
): string {
  return JSON.stringify([userId, search, kind, category, status, onlyMine]);
}

"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { useGetIdentity } from "@refinedev/core";
import { AlertTriangle, Check, Eye, EyeOff, RotateCcw, Trash2 } from "lucide-react";
import { AdminGuard } from "@/components/auth/AdminGuard";
import { AdminLayout } from "@/components/layout/AdminLayout";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { fetchAdminLostFoundStats, fetchLostFoundPage, moderateLostFoundItem, deleteLostFoundItem, LOST_FOUND_PAGE_SIZE } from "@/features/lost-found/queries";
import { LOST_FOUND_CATEGORY_LABEL, LOST_FOUND_KIND_LABEL, type LostFoundFilters, type LostFoundItem } from "@/types/lostFound";

export default function AdminLostFoundPage() {
  return <AdminGuard><AdminLayout><AdminLostFoundWorkspace /></AdminLayout></AdminGuard>;
}

function AdminLostFoundWorkspace() {
  const { data: user } = useGetIdentity<{ id: string; role: string }>();
  const [items, setItems] = useState<LostFoundItem[]>([]);
  const [total, setTotal] = useState(0);
  const [page, setPage] = useState(0);
  const [filters, setFilters] = useState<LostFoundFilters>({ status: "ALL" });
  const [search, setSearch] = useState("");
  const [loading, setLoading] = useState(true);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [error, setError] = useState("");
  const [stats, setStats] = useState({ total: 0, open: 0, resolved: 0, hidden: 0 });
  const requestId = useRef(0);

  const load = useCallback(async () => {
    if (user?.role !== "admin") return;
    const currentRequest = ++requestId.current;
    setLoading(true);
    setError("");
    try {
      const result = await fetchLostFoundPage(supabaseBrowserClient, { page, admin: true, filters: { ...filters, search } });
      const nextStats = await fetchAdminLostFoundStats(supabaseBrowserClient);
      if (currentRequest === requestId.current) {
        setItems(result.items);
        setTotal(result.total);
        setStats(nextStats);
      }
    } catch {
      if (currentRequest === requestId.current) setError("Không tải được danh sách. Hãy thử lại.");
    } finally {
      if (currentRequest === requestId.current) setLoading(false);
    }
  }, [user?.role, page, filters, search]);

  useEffect(() => { void load(); }, [load]);

  async function update(item: LostFoundItem, change: { is_hidden?: boolean; is_resolved?: boolean }) {
    setBusyId(item.id);
    setError("");
    try {
      await moderateLostFoundItem(supabaseBrowserClient, item.id, change);
      await load();
    } catch {
      setError("Không cập nhật được tin.");
    } finally {
      setBusyId(null);
    }
  }

  async function remove(item: LostFoundItem) {
    if (!window.confirm(`Xóa vĩnh viễn tin “${item.title}”?`)) return;
    setBusyId(item.id);
    setError("");
    try {
      await deleteLostFoundItem(supabaseBrowserClient, item.id, process.env.NEXT_PUBLIC_SUPABASE_URL ?? "");
      await load();
    } catch {
      setError("Không xóa được tin.");
    } finally {
      setBusyId(null);
    }
  }

  function setFilter(next: Partial<LostFoundFilters>) {
    setPage(0);
    setFilters((current) => ({ ...current, ...next }));
  }

  return <section className="mx-auto max-w-7xl px-5 py-8">
    <header className="mb-6"><h1 className="text-2xl font-bold text-slate-900">Quản lý đồ thất lạc</h1><p className="mt-1 text-sm text-slate-600">Xem, xử lý và kiểm duyệt tin trong cộng đồng.</p></header>
    <div className="mb-6 grid grid-cols-2 gap-3 lg:grid-cols-4">
      {[{ label: "Tổng tin", value: stats.total }, { label: "Đang tìm", value: stats.open }, { label: "Đã trao trả", value: stats.resolved }, { label: "Đã ẩn", value: stats.hidden }].map((metric) => <div key={metric.label} className="rounded-lg bg-white p-4 ring-1 ring-slate-200"><p className="text-sm text-slate-600">{metric.label}</p><p className="mt-1 tabular-nums text-2xl font-semibold text-slate-900">{metric.value}</p></div>)}
    </div>
    <div className="mb-4 flex flex-wrap gap-2">
      <input aria-label="Tìm tin" value={search} onChange={(event) => { setPage(0); setSearch(event.target.value); }} placeholder="Tìm tiêu đề, mô tả, địa điểm" className="min-h-11 min-w-56 flex-1 rounded-lg border border-slate-300 px-3 text-sm focus-visible:outline focus-visible:outline-2 focus-visible:outline-[#086F73]" />
      <select aria-label="Loại tin" value={filters.kind ?? "ALL"} onChange={(event) => setFilter({ kind: event.target.value as LostFoundFilters["kind"] })} className="min-h-11 rounded-lg border border-slate-300 px-3 text-sm"><option value="ALL">Tất cả loại</option><option value="LOST">Mất đồ</option><option value="FOUND">Nhặt được</option></select>
      <select aria-label="Danh mục" value={filters.category ?? "ALL"} onChange={(event) => setFilter({ category: event.target.value as LostFoundFilters["category"] })} className="min-h-11 rounded-lg border border-slate-300 px-3 text-sm"><option value="ALL">Tất cả danh mục</option>{Object.entries(LOST_FOUND_CATEGORY_LABEL).map(([value, label]) => <option key={value} value={value}>{label}</option>)}</select>
      <select aria-label="Trạng thái" value={filters.status ?? "ALL"} onChange={(event) => setFilter({ status: event.target.value as LostFoundFilters["status"] })} className="min-h-11 rounded-lg border border-slate-300 px-3 text-sm"><option value="ALL">Tất cả trạng thái</option><option value="OPEN">Đang tìm</option><option value="RESOLVED">Đã giải quyết</option><option value="HIDDEN">Đã ẩn</option></select>
      <button type="button" onClick={() => void load()} className="min-h-11 rounded-lg bg-slate-900 px-4 text-sm font-semibold text-white">Tải lại</button>
    </div>
    {error && <p role="alert" className="mb-3 rounded-lg bg-red-50 p-3 text-sm text-red-800"><AlertTriangle className="mr-2 inline h-4 w-4" />{error}</p>}
    {loading ? <p role="status" className="py-12 text-center text-sm text-slate-600">Đang tải tin…</p> : items.length === 0 ? <p className="rounded-lg bg-white p-10 text-center text-sm text-slate-600 ring-1 ring-slate-200">Không có tin phù hợp.</p> : <>
    <div className="grid gap-3 md:hidden">{items.map((item) => <article key={item.id} className={`rounded-lg bg-white p-4 ring-1 ring-slate-200 ${item.is_hidden ? "opacity-70" : ""}`}>
      <div className="flex items-start justify-between gap-3"><div><a href={`/lost-found/${item.id}`} className="font-semibold text-slate-900 underline">{item.title}</a><p className="mt-1 text-xs text-slate-600">{LOST_FOUND_CATEGORY_LABEL[item.category as keyof typeof LOST_FOUND_CATEGORY_LABEL] ?? "Khác"} · {item.location}</p></div><span className="text-xs">{item.is_hidden ? "Đã ẩn" : item.is_resolved ? "Đã giải quyết" : "Đang tìm"}</span></div>
      <p className="mt-2 text-sm">{LOST_FOUND_KIND_LABEL[item.kind]} · {item.date}</p><p className="mt-1 text-sm text-slate-600">{item.contact_name} · {item.contact_phone}</p>
      <div className="mt-3 flex flex-wrap gap-2"><a href={`/lost-found/${item.id}/edit`} className="inline-flex min-h-11 items-center rounded px-3 text-sm font-semibold text-[#086F73] underline">Sửa tin</a><button disabled={busyId === item.id} type="button" onClick={() => void update(item, { is_hidden: !item.is_hidden })} aria-label={item.is_hidden ? "Hiện lại" : "Ẩn tin"} className="min-h-11 min-w-11 rounded p-2 hover:bg-slate-100 disabled:opacity-50">{item.is_hidden ? <Eye className="h-4 w-4" /> : <EyeOff className="h-4 w-4" />}</button><button disabled={busyId === item.id} type="button" onClick={() => void update(item, { is_resolved: !item.is_resolved })} aria-label={item.is_resolved ? "Mở lại tin" : "Đánh dấu đã trao trả"} className="min-h-11 min-w-11 rounded p-2 hover:bg-slate-100 disabled:opacity-50">{item.is_resolved ? <RotateCcw className="h-4 w-4" /> : <Check className="h-4 w-4" />}</button><button disabled={busyId === item.id} type="button" onClick={() => void remove(item)} aria-label="Xóa tin" className="min-h-11 min-w-11 rounded p-2 text-red-700 hover:bg-red-50 disabled:opacity-50"><Trash2 className="h-4 w-4" /></button></div>
    </article>)}</div>
    <div className="hidden overflow-x-auto rounded-lg bg-white ring-1 ring-slate-200 md:block"><table className="w-full min-w-[880px] text-left text-sm"><thead className="bg-slate-50 text-xs text-slate-600"><tr><th className="p-3">Tin</th><th className="p-3">Loại</th><th className="p-3">Đăng lúc</th><th className="p-3">Người liên hệ</th><th className="p-3">Trạng thái</th><th className="p-3">Thao tác</th></tr></thead><tbody className="divide-y divide-slate-100">{items.map((item) => <tr key={item.id} className={item.is_hidden ? "bg-slate-50 text-slate-500" : ""}>
      <td className="max-w-sm p-3"><a href={`/lost-found/${item.id}`} className="font-semibold text-slate-900 underline">{item.title}</a><p className="mt-1 text-xs">{LOST_FOUND_CATEGORY_LABEL[item.category as keyof typeof LOST_FOUND_CATEGORY_LABEL] ?? "Khác"} · {item.location}</p></td>
      <td className="p-3">{LOST_FOUND_KIND_LABEL[item.kind]}</td><td className="p-3 tabular-nums">{item.date}</td><td className="p-3">{item.contact_name}<br />{item.contact_phone}</td>
      <td className="p-3">{item.is_hidden ? "Đã ẩn" : item.is_resolved ? "Đã giải quyết" : "Đang tìm"}</td><td className="p-3"><div className="flex gap-2">
        <a href={`/lost-found/${item.id}/edit`} aria-label="Sửa tin" title="Sửa tin" className="inline-flex min-h-11 items-center rounded px-3 font-semibold text-[#086F73] underline">Sửa</a><button disabled={busyId === item.id} type="button" onClick={() => void update(item, { is_hidden: !item.is_hidden })} aria-label={item.is_hidden ? "Hiện lại" : "Ẩn tin"} title={item.is_hidden ? "Hiện lại" : "Ẩn tin"} className="min-h-11 min-w-11 rounded p-2 hover:bg-slate-100 disabled:opacity-50">{item.is_hidden ? <Eye className="h-4 w-4" /> : <EyeOff className="h-4 w-4" />}</button>
        <button disabled={busyId === item.id} type="button" onClick={() => void update(item, { is_resolved: !item.is_resolved })} aria-label={item.is_resolved ? "Mở lại tin" : "Đánh dấu đã trao trả"} title={item.is_resolved ? "Mở lại" : "Đã trao trả"} className="min-h-11 min-w-11 rounded p-2 hover:bg-slate-100 disabled:opacity-50">{item.is_resolved ? <RotateCcw className="h-4 w-4" /> : <Check className="h-4 w-4" />}</button>
        <button disabled={busyId === item.id} type="button" onClick={() => void remove(item)} aria-label="Xóa tin" title="Xóa tin" className="min-h-11 min-w-11 rounded p-2 text-red-700 hover:bg-red-50 disabled:opacity-50"><Trash2 className="h-4 w-4" /></button>
      </div></td></tr>)}</tbody></table></div></>}
    <footer className="mt-4 flex items-center justify-between text-sm"><span>{total} tin</span><div className="flex gap-2"><button type="button" disabled={page === 0 || loading} onClick={() => setPage((current) => current - 1)} className="min-h-10 rounded-lg border px-3 disabled:opacity-50">Trước</button><span className="flex items-center tabular-nums">{page + 1} / {Math.max(1, Math.ceil(total / LOST_FOUND_PAGE_SIZE))}</span><button type="button" disabled={(page + 1) * LOST_FOUND_PAGE_SIZE >= total || loading} onClick={() => setPage((current) => current + 1)} className="min-h-10 rounded-lg border px-3 disabled:opacity-50">Tiếp</button></div></footer>
  </section>;
}

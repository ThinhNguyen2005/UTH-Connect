"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { useGetIdentity } from "@refinedev/core";
import { AlertTriangle } from "lucide-react";
import { AdminGuard } from "@/components/auth/AdminGuard";
import { AdminLayout } from "@/components/layout/AdminLayout";
import { AdminWorklistToolbar } from "@/components/admin/AdminWorklistToolbar";
import { AdminRowActions } from "@/components/admin/AdminRowActions";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { fetchAdminLostFoundStats, fetchLostFoundPage, moderateLostFoundItem, deleteLostFoundItem, LOST_FOUND_PAGE_SIZE } from "@/features/lost-found/queries";
import { LOST_FOUND_CATEGORY_LABEL, LOST_FOUND_KIND_LABEL, type LostFoundFilters, type LostFoundItem } from "@/types/lostFound";
import { getSessionEpoch, isSessionEpochCurrent, subscribeSessionInvalidation } from "@/utils/sessionCacheCoordinator";
import { useQuery, useQueryClient } from "@tanstack/react-query";

export default function AdminLostFoundPage() {
  return <AdminGuard><AdminLayout><AdminLostFoundWorkspace /></AdminLayout></AdminGuard>;
}

function AdminLostFoundWorkspace() {
  const { data: user } = useGetIdentity<{ id: string; role: string }>();
  const [page, setPage] = useState(0);
  const [filters, setFilters] = useState<LostFoundFilters>({ status: "ALL" });
  const [search, setSearch] = useState("");
  const [appliedSearch, setAppliedSearch] = useState("");
  const [busyId, setBusyId] = useState<string | null>(null);
  const [error, setError] = useState("");
  const [, refreshSession] = useState(0);
  const queryClient = useQueryClient();
  const mutationLock = useRef(false);
  const epoch = getSessionEpoch();
  const sessionKey = [epoch.generation, epoch.userId, epoch.authScope];
  const listKey = ["admin", "lost-found", "list", ...sessionKey, page, filters, appliedSearch] as const;
  const statsKey = ["admin", "lost-found", "stats", ...sessionKey] as const;
  const list = useQuery({
    queryKey: listKey,
    enabled: user?.role === "admin" && Boolean(user.id),
    staleTime: 15_000,
    cacheTime: 60_000,
    queryFn: async () => {
      if (!isSessionEpochCurrent(epoch, user?.id)) throw new Error("Phiên đăng nhập đã thay đổi.");
      const result = await fetchLostFoundPage(supabaseBrowserClient, { page, admin: true, filters: { ...filters, search: appliedSearch } });
      if (!isSessionEpochCurrent(epoch, user?.id)) throw new Error("Phiên đăng nhập đã thay đổi.");
      return result;
    },
  });
  const statsQuery = useQuery({
    queryKey: statsKey,
    enabled: user?.role === "admin" && Boolean(user.id),
    staleTime: 30_000,
    cacheTime: 60_000,
    queryFn: async () => {
      if (!isSessionEpochCurrent(epoch, user?.id)) throw new Error("Phiên đăng nhập đã thay đổi.");
      const result = await fetchAdminLostFoundStats(supabaseBrowserClient);
      if (!isSessionEpochCurrent(epoch, user?.id)) throw new Error("Phiên đăng nhập đã thay đổi.");
      return result;
    },
  });
  const items = list.data?.items ?? [];
  const total = list.data?.total ?? 0;
  const visibleItems = items;
  const loading = list.isLoading;
  const stats = statsQuery.data ?? { total: 0, open: 0, resolved: 0, hidden: 0 };

  useEffect(() => subscribeSessionInvalidation(() => {
    setBusyId(null);
    setError("");
    refreshSession((value) => value + 1);
    void queryClient.cancelQueries({ queryKey: ["admin", "lost-found"] });
    queryClient.removeQueries({ queryKey: ["admin", "lost-found"] });
  }), [queryClient]);

  useEffect(() => {
    if (busyId) return;
    const timer = window.setTimeout(() => {
      setPage(0);
      setAppliedSearch(search);
    }, 300);
    return () => window.clearTimeout(timer);
  }, [search, busyId]);

  async function update(item: LostFoundItem, change: { is_hidden?: boolean; is_resolved?: boolean }) {
    if (mutationLock.current) return;
    const currentEpoch = epoch;
    if (!user?.id || !isSessionEpochCurrent(currentEpoch, user.id)) return;
    mutationLock.current = true;
    setBusyId(item.id);
    setError("");
    try {
      await queryClient.cancelQueries({ queryKey: ["admin", "lost-found", "list", ...sessionKey] });
      await queryClient.cancelQueries({ queryKey: statsKey, exact: true });
      if (!isSessionEpochCurrent(currentEpoch, user.id)) return;
      const updated = await moderateLostFoundItem(supabaseBrowserClient, item.id, change);
      if (!isSessionEpochCurrent(currentEpoch, user.id)) return;
      await queryClient.cancelQueries({ queryKey: listKey, exact: true });
      const membershipCanChange = filters.status === "HIDDEN"
        ? change.is_hidden !== undefined
        : filters.status === "ALL"
          ? false
          : change.is_hidden !== undefined || change.is_resolved !== undefined;
      await queryClient.invalidateQueries({ queryKey: ["admin", "lost-found", "list", ...sessionKey], refetchType: "none" });
      const nextHidden = updated.is_hidden ?? item.is_hidden;
      const nextResolved = updated.is_resolved ?? item.is_resolved;
      const leavesCurrentFilter = filters.status === "HIDDEN"
        ? !nextHidden
        : filters.status === "OPEN"
          ? nextHidden || nextResolved
          : filters.status === "RESOLVED"
            ? nextHidden || !nextResolved
            : false;
      if (membershipCanChange && leavesCurrentFilter && items.length === 1 && page > 0) {
        setPage(page - 1);
      } else if (membershipCanChange) {
        await queryClient.invalidateQueries({ queryKey: listKey, exact: true });
      } else {
        queryClient.setQueryData(listKey, (current: typeof list.data) => current && ({
          ...current,
          items: current.items.map((row) => row.id === updated.id ? { ...row, ...change, ...updated, is_hidden: updated.is_hidden ?? row.is_hidden } : row),
        }));
      }
      try {
        await queryClient.invalidateQueries({ queryKey: statsKey, exact: true });
      } catch {
        setError("Đã cập nhật tin nhưng không làm mới được thống kê.");
      }
    } catch {
      if (isSessionEpochCurrent(currentEpoch, user?.id)) setError("Không cập nhật được tin.");
    } finally {
      mutationLock.current = false;
      if (isSessionEpochCurrent(currentEpoch, user?.id)) setBusyId(null);
    }
  }

  async function remove(item: LostFoundItem) {
    if (mutationLock.current) return;
    if (!window.confirm(`Xóa vĩnh viễn tin “${item.title}”?`)) return;
    const currentEpoch = epoch;
    if (!user?.id || !isSessionEpochCurrent(currentEpoch, user.id)) return;
    mutationLock.current = true;
    setBusyId(item.id);
    setError("");
    try {
      await queryClient.cancelQueries({ queryKey: ["admin", "lost-found", "list", ...sessionKey] });
      await queryClient.cancelQueries({ queryKey: statsKey, exact: true });
      if (!isSessionEpochCurrent(currentEpoch, user.id)) return;
      await deleteLostFoundItem(supabaseBrowserClient, item.id, process.env.NEXT_PUBLIC_SUPABASE_URL ?? "");
      if (!isSessionEpochCurrent(currentEpoch, user.id)) return;
      const lastRowOnPage = items.length === 1 && page > 0;
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: statsKey, exact: true }),
        queryClient.invalidateQueries({ queryKey: ["admin", "lost-found", "list", ...sessionKey], refetchType: lastRowOnPage ? "none" : "active" }),
      ]);
      if (lastRowOnPage) setPage(page - 1);
    } catch {
      if (isSessionEpochCurrent(currentEpoch, user.id)) setError("Không xóa được tin.");
    } finally {
      mutationLock.current = false;
      if (isSessionEpochCurrent(currentEpoch, user.id)) setBusyId(null);
    }
  }

  function setFilter(next: Partial<LostFoundFilters>) {
    setPage(0);
    setFilters((current) => ({ ...current, ...next }));
  }

  const rowActions = (item: LostFoundItem) => ({
    label: item.title,
    busy: busyId !== null,
    primary: { label: "Sửa tin", href: `/lost-found/${item.id}/edit` },
    actions: [
      { label: "Xem tin", href: `/lost-found/${item.id}` },
      { label: item.is_hidden ? "Hiện lại tin" : "Ẩn tin", onClick: () => void update(item, { is_hidden: !item.is_hidden }) },
      { label: item.is_resolved ? "Mở lại tin" : "Đánh dấu đã trao trả", onClick: () => void update(item, { is_resolved: !item.is_resolved }) },
      { label: "Xóa tin", onClick: () => void remove(item), destructive: true },
    ],
  });

  return <section className="px-5 py-8">
    <header className="mb-5"><h1 className="admin-heading">Đồ thất lạc</h1><p className="mt-1 text-sm text-slate-600">Xem, xử lý và kiểm duyệt tin trong cộng đồng.</p></header>
    <p className="mb-5 text-sm text-slate-600 tabular-nums">Tổng tin {stats.total} · Đang tìm {stats.open} · Đã trao trả {stats.resolved} · Đã ẩn {stats.hidden}</p>
    <AdminWorklistToolbar searchLabel="Tìm tin" searchValue={search} onSearchChange={(value) => { setPage(0); setSearch(value); }} searchPlaceholder="Tiêu đề, mô tả, địa điểm" filters={<>
      <label className="text-sm text-slate-700">Loại tin<select disabled={busyId !== null} value={filters.kind ?? "ALL"} onChange={(event) => setFilter({ kind: event.target.value as LostFoundFilters["kind"] })} className="mt-1 block min-h-11 rounded-lg border border-slate-300 bg-white px-3 text-sm"><option value="ALL">Tất cả</option><option value="LOST">Mất đồ</option><option value="FOUND">Nhặt được</option></select></label>
      <label className="text-sm text-slate-700">Danh mục<select disabled={busyId !== null} value={filters.category ?? "ALL"} onChange={(event) => setFilter({ category: event.target.value as LostFoundFilters["category"] })} className="mt-1 block min-h-11 rounded-lg border border-slate-300 bg-white px-3 text-sm"><option value="ALL">Tất cả</option>{Object.entries(LOST_FOUND_CATEGORY_LABEL).map(([value, label]) => <option key={value} value={value}>{label}</option>)}</select></label>
      <label className="text-sm text-slate-700">Trạng thái<select disabled={busyId !== null} value={filters.status ?? "ALL"} onChange={(event) => setFilter({ status: event.target.value as LostFoundFilters["status"] })} className="mt-1 block min-h-11 rounded-lg border border-slate-300 bg-white px-3 text-sm"><option value="ALL">Tất cả</option><option value="OPEN">Đang tìm</option><option value="RESOLVED">Đã giải quyết</option><option value="HIDDEN">Đã ẩn</option></select></label>
    </>} />
    <button type="button" disabled={loading || busyId !== null} onClick={() => { void queryClient.invalidateQueries({ queryKey: listKey, exact: true }); void queryClient.invalidateQueries({ queryKey: statsKey, exact: true }); }} className="mb-4 min-h-11 rounded-lg border border-slate-300 bg-white px-4 text-sm font-semibold text-slate-700 disabled:opacity-60">Tải lại</button>
    {error && <p role="alert" className="mb-3 rounded-lg bg-red-50 p-3 text-sm text-red-800"><AlertTriangle className="mr-2 inline h-4 w-4" />{error}</p>}
    {list.isError && <p role="alert" className="mb-3 rounded-lg bg-red-50 p-3 text-sm text-red-800">Không tải được danh sách tin. <button type="button" onClick={() => void list.refetch()} className="font-semibold underline">Thử lại</button></p>}
    {statsQuery.isError && <p role="alert" className="mb-3 rounded-lg bg-amber-50 p-3 text-sm text-amber-900">Không tải được thống kê. <button type="button" onClick={() => void statsQuery.refetch()} className="font-semibold underline">Thử lại</button></p>}
    {loading && visibleItems.length === 0 ? <p role="status" className="py-12 text-center text-sm text-slate-600">Đang tải tin…</p> : visibleItems.length === 0 ? <p className="rounded-lg bg-white p-10 text-center text-sm text-slate-600 ring-1 ring-slate-200">Không có tin phù hợp.</p> : <div aria-busy={list.isFetching}>
    <div className="grid gap-3 md:hidden">{items.map((item) => <article key={item.id} className={`rounded-lg bg-white p-4 ring-1 ring-slate-200 ${item.is_hidden ? "opacity-70" : ""}`}>
      <div className="flex items-start justify-between gap-3"><div><a href={`/lost-found/${item.id}`} className="font-semibold text-slate-900 underline">{item.title}</a><p className="mt-1 text-xs text-slate-600">{LOST_FOUND_CATEGORY_LABEL[item.category as keyof typeof LOST_FOUND_CATEGORY_LABEL] ?? "Khác"} · {item.location}</p></div><span className="text-xs">{item.is_hidden ? "Đã ẩn" : item.is_resolved ? "Đã giải quyết" : "Đang tìm"}</span></div>
      <p className="mt-2 text-sm">{LOST_FOUND_KIND_LABEL[item.kind]} · {item.date}</p><p className="mt-1 text-sm text-slate-600">{item.contact_name} · {item.contact_phone}</p>
      <div className="mt-3"><AdminRowActions {...rowActions(item)} /></div>
    </article>)}</div>
    <div className="hidden overflow-x-auto rounded-lg bg-white ring-1 ring-slate-200 md:block"><table className="w-full min-w-[880px] text-left text-sm"><thead className="bg-slate-50 text-xs text-slate-600"><tr><th className="p-3">Tin</th><th className="p-3">Loại</th><th className="p-3">Đăng lúc</th><th className="p-3">Người liên hệ</th><th className="p-3">Trạng thái</th><th className="p-3 text-right">Thao tác</th></tr></thead><tbody className="divide-y divide-slate-100">{items.map((item) => <tr key={item.id} className={item.is_hidden ? "bg-slate-50 text-slate-500" : ""}>
      <td className="max-w-sm p-3"><a href={`/lost-found/${item.id}`} className="font-semibold text-slate-900 underline">{item.title}</a><p className="mt-1 text-xs">{LOST_FOUND_CATEGORY_LABEL[item.category as keyof typeof LOST_FOUND_CATEGORY_LABEL] ?? "Khác"} · {item.location}</p></td>
      <td className="p-3">{LOST_FOUND_KIND_LABEL[item.kind]}</td><td className="p-3 tabular-nums">{item.date}</td><td className="p-3">{item.contact_name}<br />{item.contact_phone}</td>
      <td className="p-3">{item.is_hidden ? "Đã ẩn" : item.is_resolved ? "Đã giải quyết" : "Đang tìm"}</td><td className="p-3"><AdminRowActions {...rowActions(item)} /></td></tr>)}</tbody></table></div></div>}
    <footer className="mt-4 flex items-center justify-between text-sm"><span>{total} tin</span><div className="flex gap-2"><button type="button" disabled={page === 0 || loading} onClick={() => setPage((current) => current - 1)} className="min-h-10 rounded-lg border px-3 disabled:opacity-50">Trước</button><span className="flex items-center tabular-nums">{page + 1} / {Math.max(1, Math.ceil(total / LOST_FOUND_PAGE_SIZE))}</span><button type="button" disabled={(page + 1) * LOST_FOUND_PAGE_SIZE >= total || loading} onClick={() => setPage((current) => current + 1)} className="min-h-10 rounded-lg border px-3 disabled:opacity-50">Tiếp</button></div></footer>
  </section>;
}

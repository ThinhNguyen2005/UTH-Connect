import { useEffect, useRef, useState } from "react";
import { AdminPagination } from "@/components/admin/AdminPagination";
import { AdminWorklistToolbar } from "@/components/admin/AdminWorklistToolbar";
import type { AdminRide } from "@/types/rideShare";
import { campusLabel, formatRideTripSummary, formatVietnamTimestamp, rideStatusOptions } from "@/utils/rideShareAdmin";
import { subscribeSessionInvalidation } from "@/utils/sessionCacheCoordinator";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { RideTable } from "./RideTable";
import type { RideTab } from "./RideTabs";

const PAGE_SIZE = 20;
const campuses = ["CS1_QUANG_TRUNG", "CS2_THU_DUC", "CS3_TO_KY"];
const fieldClass = "min-h-11 max-w-full rounded-lg border border-slate-300 bg-white px-3 text-sm text-slate-900";
const emptyFilters = { search: "", campus: "", day: "", status: "" };

type Props = {
  kind: Extract<RideTab, "posts" | "matches">;
  refresh: number;
  onChanged: () => void;
};

export function RideWorklist({ kind, refresh, onChanged }: Props) {
  const posts = kind === "posts";
  const [filters, setFilters] = useState(emptyFilters);
  const [page, setPage] = useState(0);
  const [result, setResult] = useState<{ rows: AdminRide[]; total: number } | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [reload, setReload] = useState(0);
  const [selected, setSelected] = useState<AdminRide | null>(null);
  const [busy, setBusy] = useState(false);
  const [actionError, setActionError] = useState("");
  const dialog = useRef<HTMLDialogElement>(null);
  const submitting = useRef(false);
  const session = useRef(0);

  useEffect(() => {
    const invalidate = () => { session.current++; };
    const unsubscribe = subscribeSessionInvalidation(() => {
      invalidate();
      setResult(null);
      setSelected(null);
      setNotice("");
      setFilters(emptyFilters);
      setPage(0);
      setBusy(false);
      submitting.current = false;
    });
    return () => { invalidate(); unsubscribe(); };
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    const current = session.current;
    setLoading(true);
    setError("");
    async function load() {
      try {
        const { data, error } = await supabaseBrowserClient.rpc("admin_list_rides", {
          p_kind: kind, p_search: filters.search.trim(), p_campus: filters.campus || null,
          p_day: filters.day || null, p_status: filters.status || null, p_offset: page * PAGE_SIZE, p_limit: PAGE_SIZE,
        }).abortSignal(controller.signal);
        if (controller.signal.aborted || session.current !== current) return;
        if (error || !Array.isArray(data?.rows) || !Number.isInteger(data.total)) {
          setError("Không tải được danh sách. Vui lòng thử lại.");
          return;
        }
        if (page > 0 && data.rows.length === 0) {
          setPage(Math.max(0, Math.ceil(data.total / PAGE_SIZE) - 1));
          return;
        }
        setResult(data);
      } catch {
        if (!controller.signal.aborted && session.current === current) setError("Mất kết nối. Vui lòng thử lại.");
      } finally {
        if (!controller.signal.aborted && session.current === current) setLoading(false);
      }
    }
    const timer = window.setTimeout(load, filters.search ? 300 : 0);
    return () => { window.clearTimeout(timer); controller.abort(); };
  }, [filters, kind, page, refresh, reload]);

  useEffect(() => {
    if (selected && !dialog.current?.open) dialog.current?.showModal();
  }, [selected]);

  function change(next: Partial<typeof filters>) {
    setFilters((previous) => ({ ...previous, ...next }));
    setPage(0);
    setNotice("");
  }

  async function confirmAction() {
    if (!selected || submitting.current) return;
    const current = session.current;
    submitting.current = true;
    setBusy(true);
    setActionError("");
    try {
      const { error } = await supabaseBrowserClient.rpc("admin_moderate_ride", {
        p_kind: kind, p_id: selected.id, p_updated_at: selected.updated_at,
      });
      if (current !== session.current) return;
      if (error && error.message !== "RIDE_CHANGED") throw error;
      setSelected(null);
      setNotice(error ? "Dữ liệu đã thay đổi. Hãy kiểm tra lại danh sách." : posts ? "Đã đóng chuyến xe." : "Đã hủy lượt ghép.");
      setReload((value) => value + 1);
      onChanged();
    } catch {
      if (current === session.current) setActionError("Không thể xác nhận thao tác. Hãy làm mới danh sách và thử lại.");
    } finally {
      if (current === session.current) {
        submitting.current = false;
        setBusy(false);
      }
    }
  }

  return (
    <>
      <AdminWorklistToolbar searchLabel="Tìm sinh viên" searchPlaceholder="Tên, email hoặc MSSV"
        searchValue={filters.search} onSearchChange={(search) => change({ search: search.slice(0, 254) })}
        filters={<>
          <label className="text-sm font-medium text-slate-700">
            <span className="mb-1 block">Cơ sở</span>
            <select className={fieldClass} value={filters.campus} onChange={(event) => change({ campus: event.target.value })}>
              <option value="">Tất cả cơ sở</option>
              {campuses.map((code) => <option key={code} value={code}>{campusLabel(code)}</option>)}
            </select>
          </label>
          <label className="text-sm font-medium text-slate-700">
            <span className="mb-1 block">Ngày khởi hành</span>
            <input type="date" className={fieldClass} value={filters.day} onChange={(event) => change({ day: event.target.value })} />
          </label>
          <label className="text-sm font-medium text-slate-700">
            <span className="mb-1 block">Trạng thái</span>
            <select className={fieldClass} value={filters.status} onChange={(event) => change({ status: event.target.value })}>
              <option value="">Mọi trạng thái</option>
              {Object.entries(rideStatusOptions(kind)).map(([code, label]) => <option key={code} value={code}>{label}</option>)}
            </select>
          </label>
          <button type="button" onClick={() => change(emptyFilters)} disabled={!Object.values(filters).some(Boolean)}
            className="min-h-11 rounded-lg px-3 text-sm font-medium text-teal-800 hover:bg-teal-50 disabled:opacity-50">
            Xóa bộ lọc
          </button>
        </>}
      />
      {notice && <p role="status" className="mb-4 rounded-lg border border-teal-200 bg-teal-50 px-4 py-3 text-sm text-teal-900">{notice}</p>}
      {loading || error || !result?.rows.length ? (
        <div role={error ? "alert" : "status"} className="rounded-xl border border-slate-200 bg-white px-4 py-10 text-center text-sm text-slate-600">
          {loading ? "Đang tải danh sách…" : error || (posts ? "Không có chuyến xe phù hợp." : "Không có lượt ghép phù hợp.")}
          {error && <button type="button" className="ml-3 font-medium text-teal-800" onClick={() => setReload((value) => value + 1)}>Thử lại</button>}
        </div>
      ) : (
        <>
          <AdminPagination ariaLabel={posts ? "Phân trang chuyến xe" : "Phân trang lượt ghép"}
            page={page} pageSize={PAGE_SIZE} totalCount={result.total} onPageChange={setPage} />
          <RideTable kind={kind} rows={result.rows} onSelect={(row) => { setActionError(""); setSelected(row); }} />
        </>
      )}
      {selected && (
        <dialog ref={dialog} aria-labelledby="ride-action-title" onCancel={(event) => {
          if (submitting.current) event.preventDefault();
          else setSelected(null);
        }} className="w-full max-w-md rounded-xl bg-white p-6 text-sm text-slate-700 backdrop:bg-slate-900/40">
          <h2 id="ride-action-title" className="mb-3 text-lg font-semibold text-slate-900">
            {posts ? "Đóng chuyến xe?" : "Hủy lượt ghép?"}
          </h2>
          <p className="font-medium">{formatRideTripSummary(selected).replace(" -> ", " → ")}</p>
          <p>{formatVietnamTimestamp(selected.departure_at)}</p>
          <p>{[selected.author, selected.requester].filter(Boolean).map((person) => person?.display_name || person?.email).join(" · ")}</p>
          <p className="mt-4">{posts ? "Các lượt ghép đang chờ và đã xác nhận của chuyến này cũng sẽ bị hủy."
            : selected.status === "PENDING" ? "Yêu cầu đang chờ sẽ bị hủy." : "Chỗ đã giữ sẽ được trả lại cho các chuyến còn hiệu lực."}</p>
          {actionError && <p role="alert" className="mt-3 text-red-700">{actionError}</p>}
          <div className="mt-5 flex justify-end gap-3">
            <button type="button" disabled={busy} onClick={() => setSelected(null)} className="min-h-11 rounded-lg border px-4">Quay lại</button>
            <button type="button" disabled={busy} onClick={confirmAction} className="min-h-11 rounded-lg bg-red-700 px-4 font-medium text-white disabled:opacity-50">
              {busy ? "Đang xử lý…" : posts ? "Đóng chuyến" : "Hủy ghép"}
            </button>
          </div>
        </dialog>
      )}
    </>
  );
}

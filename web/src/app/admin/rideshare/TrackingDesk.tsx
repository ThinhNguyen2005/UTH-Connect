"use client";

import { useEffect, useState } from "react";
import { phases, Position, Preview, route, type Fix, type Trip } from "@/components/rides/RideStatus";
import { formatVietnamTimestamp as time, incidentVisible } from "@/utils/rideShareAdmin";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { subscribeSessionInvalidation } from "@/utils/sessionCacheCoordinator";

type Event = { action: string; at: string; actor?: string; reason?: string; until?: string };
type Incident = {
  id: string; reporter: string; created: string; category: string; details: string; assigned?: string; mine: boolean;
  consent?: string; until?: string; once: boolean; location?: Fix; closed?: string; resolution?: string;
};
type Summary = {
  created: string; expires: string; revoked?: string; opened: number; driver: boolean; gps: boolean; content: Trip;
};
type Row = Trip & {
  id: string; journey: string; driverCode?: string; rider: string; riderCode?: string; verified: boolean;
  ended?: string; events: Event[]; incident?: Incident; shares?: Summary[];
};
type Kind = "live" | "history" | "cases";
const categories: Record<string, string> = {
  DANGER: "Mất an toàn", ACCIDENT: "Tai nạn", ROUTE: "Sai lộ trình", OTHER: "Khác",
};
const actions: Record<string, string> = {
  ...phases, REPORT: "Báo sự cố", ASSIGN: "Tiếp nhận", ACCESS: "Mở quyền xem vị trí",
  ONCE: "Gửi vị trí một lần", HELP: "Chia sẻ vị trí hỗ trợ", STOP_HELP: "Dừng chia sẻ",
  CLOSE: "Đã xử lý", REASON: "Lý do không gặp nhau",
};
const input = "rounded-lg border border-slate-300 px-3 py-2 text-sm";
const button = "rounded-lg bg-teal-800 px-4 py-2 text-sm font-semibold text-white disabled:opacity-50";

function CasePanel({ issue, reload }: { issue: Incident; reload: () => void }) {
  const [reason, setReason] = useState("");
  const [busy, setBusy] = useState(false);
  const [failed, setFailed] = useState(false);
  async function submit(op: string) {
    setBusy(true);
    const { error } = await supabaseBrowserClient.rpc("ride_case", {
      p_case: issue.id, p_op: op, p_reason: reason.trim(),
    });
    setBusy(false);
    setFailed(!!error);
    if (!error) { setReason(""); reload(); }
  }
  const consent = issue.consent && Date.parse(issue.consent) > Date.now();
  const canRead = incidentVisible(issue, Date.now());
  const [, tick] = useState(0);
  useEffect(() => {
    if (!canRead || !issue.until || !issue.consent) return;
    const expires = Math.min(Date.parse(issue.until), Date.parse(issue.consent));
    const timer = setTimeout(() => tick(n => n + 1), Math.max(0, expires - Date.now()));
    return () => clearTimeout(timer);
  }, [canRead, issue.until, issue.consent]);
  return (
    <section className="space-y-3">
      <h3 className="font-semibold">{categories[issue.category]} · {issue.reporter} · {time(issue.created)}</h3>
      <p className="whitespace-pre-wrap break-words">{issue.details}</p>
      {issue.assigned && <p>Phụ trách · {issue.assigned}</p>}
      {issue.closed ? <p>Đã xử lý lúc {time(issue.closed)} · {issue.resolution}</p> :
        !issue.assigned ? <button className={button} disabled={busy} onClick={() => submit("ASSIGN")}>Tiếp nhận</button> :
        issue.mine && (
          <>
            <p>{consent ? "Người báo cho phép xem vị trí đến " + time(issue.consent) : "Chưa được chia sẻ vị trí hoặc đã hết hạn."}</p>
            {canRead && (issue.location ? <Position once={issue.once} fix={issue.location} /> : <p>Không có vị trí mới.</p>)}
            <label className="block">Lý do xem vị trí hoặc kết quả xử lý
              <textarea className={input + " mt-1 block w-full"} value={reason} maxLength={300}
                onChange={event => setReason(event.target.value)} placeholder="Nhập ít nhất 5 ký tự" />
            </label>
            <div className="flex flex-wrap gap-2">
              {consent && <button className={button} disabled={busy || reason.trim().length < 5}
                onClick={() => submit("ACCESS")}>{canRead ? "Gia hạn" : "Xem vị trí"} · tối đa 15 phút</button>}
              <button className={input} disabled={busy || reason.trim().length < 5}
                onClick={() => submit("CLOSE")}>Đóng sự cố và thu hồi quyền</button>
            </div>
          </>
        )}
      {failed && <p role="alert">Không thể xử lý. Kiểm tra quyền, vị trí mới nhất và trạng thái sự cố.</p>}
    </section>
  );
}

function Details({ row, reload }: { row: Row; reload: () => void }) {
  return (
    <div className="space-y-4 bg-slate-50 p-4 text-sm">
      <p className="break-all">Mã lượt {row.id} · {row.verified ? "Cả hai đã xác minh" : "Cần kiểm tra xác minh"}</p>
      {row.incident && <CasePanel issue={row.incident} reload={reload} />}
      <h3 className="font-semibold">Nội dung chia sẻ</h3>
      {!row.shares?.length && <p>Không có liên kết.</p>}
      {row.shares?.map(link => (
        <section key={link.created} className="border-l-2 border-teal-700 pl-3">
          <p>{link.driver ? "Tài xế" : "Hành khách"} · {time(link.created)} · {link.opened} lượt mở</p>
          <Preview ride={link.content} />
          <p>{link.gps ? "Có tùy chọn GPS" : "Không kèm GPS"} · {link.revoked ? "Đã thu hồi " + time(link.revoked) :
            "Hết hạn " + time(link.expires)}</p>
        </section>
      ))}
      <h3 className="font-semibold">Nhật ký</h3>
      <ol className="space-y-2">{row.events?.map(event => (
        <li key={event.at}>{time(event.at)} · {actions[event.action] ?? event.action} · {event.actor ?? "Hệ thống"}
          {event.until && " đến " + time(event.until)} {event.reason && " · " + event.reason}</li>
      ))}</ol>
    </div>
  );
}

export function TrackingDesk({ kind, refresh }: { kind: Kind; refresh: number }) {
  const [rows, setRows] = useState<Row[] | null>(null);
  const [search, setSearch] = useState("");
  const [day, setDay] = useState("");
  const [status, setStatus] = useState("");
  const [page, setPage] = useState(0);
  const [failed, setFailed] = useState(false);
  const [revision, setRevision] = useState(0);
  const [expanded, setExpanded] = useState("");
  useEffect(() => {
    let version = 0;
    let timer: ReturnType<typeof setTimeout>;
    let disposed = false;
    async function load() {
      const request = ++version;
      clearTimeout(timer);
      if (disposed || document.hidden) { setRows(null); return; }
      const { data, error } = await supabaseBrowserClient.rpc("ride_desk", {
        p_kind: kind, p_search: search.trim(), p_day: day || null, p_status: status, p_page: page,
      }).abortSignal(AbortSignal.timeout(10000));
      if (disposed || request !== version) return;
      setFailed(!!error);
      setRows(error ? [] : (data as Row[]));
      timer = setTimeout(load, 12000);
    }
    timer = setTimeout(load, 250);
    const off = subscribeSessionInvalidation(() => {
      disposed = true;
      setRows(null);
      setExpanded("");
    });
    document.addEventListener("visibilitychange", load);
    return () => {
      disposed = true;
      off();
      clearTimeout(timer);
      document.removeEventListener("visibilitychange", load);
    };
  }, [kind, search, day, page, status, refresh, revision]);

  const reset = () => { setPage(0); setExpanded(""); setRows(null); };
  const reload = () => { setRows(null); setRevision(v => v + 1); };
  return (
    <section role="tabpanel" id={"panel-" + kind} aria-labelledby={"tab-" + kind} className="space-y-4">
      <div className="flex flex-wrap gap-3">
        <input type="search" className={input + " min-w-0 flex-1"} value={search} aria-label="Tìm chuyến"
          placeholder="Tên, MSSV, cơ sở hoặc mã chuyến" onChange={e => { reset(); setSearch(e.target.value); }} />
        <input type="date" className={input} aria-label="Ngày khởi hành" value={day} onChange={e => { reset(); setDay(e.target.value); }} />
        <select className={input} value={status} aria-label="Trạng thái chuyến" onChange={e => { reset(); setStatus(e.target.value); }}>
          <option value="">Mọi trạng thái</option>
          {Object.entries(phases).map(([key, label]) => <option key={key} value={key}>{label}</option>)}
        </select>
      </div>
      {failed ? <p role="alert">Không tải được danh sách. <button onClick={reload}>Thử lại</button></p>
        : !rows ? <p role="status">Đang tải…</p> : !rows.length && <p>Không có kết quả phù hợp.</p>}
      <div className="divide-y divide-slate-200 rounded-lg bg-white">
        {rows?.slice(0,50).map((row, index) => {
          const key = row.incident?.id ?? row.id;
          const issue = row.incident;
          return (
            <article key={key}>
              {rows[index-1]?.journey !== row.journey && <h3 className="px-4 pt-4 text-sm font-semibold">
                Chuyến {row.journey.slice(0,8)} · {route(row)}</h3>}
              <button type="button" className="grid w-full gap-2 p-4 text-left text-sm hover:bg-slate-50 md:grid-cols-4"
                aria-expanded={expanded === key} onClick={() => setExpanded(expanded === key ? "" : key)}>
                <span>Tài xế · {row.driver} ({row.driverCode})</span>
                <span>Hành khách · {row.rider} ({row.riderCode})</span>
                <span>{time(row.started)}{row.ended && " – " + time(row.ended)}</span>
                <span className="font-semibold text-teal-800">{issue ?
                  categories[issue.category] + " · " + (issue.closed ? "Đã xử lý" : issue.assigned ? "Đang xử lý" : "Mới") :
                  phases[row.phase] + (row.shares?.some(s => !s.revoked && Date.parse(s.expires) > Date.now()) ? " · Đang chia sẻ" : "")}</span>
              </button>
              {expanded === key && <Details row={row} reload={reload} />}
            </article>
          );
        })}
      </div>
      <div className="flex items-center gap-3">
        <button className={input} disabled={!page} onClick={() => { setRows(null); setPage(page-1); }}>Trước</button>
        <span>Trang {page+1}</span>
        <button className={input} disabled={!rows || rows.length <= 50} onClick={() => { setRows(null); setPage(page+1); }}>Sau</button>
      </div>
    </section>
  );
}

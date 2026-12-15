"use client";

import React, { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { AlertCircle, Download, RefreshCw, Search, X } from "lucide-react";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { fetchAllRows } from "@/utils/supabasePaged";
import { buildAttendanceCsv } from "@/utils/attendanceCsv";
import {
  filterEventRoster,
  mergeEventRoster,
  summarizeEventRoster,
  type EventAttendanceRow,
  type EventRegistrationRow,
  type EventRosterEntry,
  type EventRosterTab,
} from "@/utils/eventAttendance";
import {
  focusInitialModalElement,
  restoreFocus,
  trapModalFocusKeyDown,
} from "@/utils/modalFocus";

interface EventAttendanceModalProps {
  event: { id: string; title: string };
  onClose: () => void;
}

function formatVn(value: string | null): string {
  if (!value) return "—";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "—";
  return date.toLocaleString("vi-VN", { timeZone: "Asia/Ho_Chi_Minh" });
}

export const EventAttendanceModal: React.FC<EventAttendanceModalProps> = ({
  event,
  onClose,
}) => {
  const [registrations, setRegistrations] = useState<EventRegistrationRow[]>([]);
  const [attendance, setAttendance] = useState<EventAttendanceRow[]>([]);
  const [checkerNames, setCheckerNames] = useState<Record<string, string>>({});
  const [loading, setLoading] = useState(true);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [tab, setTab] = useState<EventRosterTab>("registered");
  const [search, setSearch] = useState("");

  const dialogRef = useRef<HTMLDivElement | null>(null);
  const triggerRef = useRef<HTMLElement | null>(null);
  const requestIdRef = useRef(0);
  const mountedRef = useRef(true);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const load = useCallback(async () => {
    const requestId = ++requestIdRef.current;
    setLoading(true);
    setErrorMsg(null);
    const [regResult, attResult] = await Promise.all([
      fetchAllRows<EventRegistrationRow>(async (from, to) => {
        const { data, error } = await supabaseBrowserClient
          .from("registrations")
          .select("user_id, student_id, display_name, email, registered_at")
          .eq("event_id", event.id)
          .eq("status", "REGISTERED")
          .order("user_id", { ascending: true })
          .range(from, to);
        return { data, error };
      }),
      fetchAllRows<EventAttendanceRow>(async (from, to) => {
        const { data, error } = await supabaseBrowserClient
          .from("attendance")
          .select("user_id, checked_in_at, checked_in_by")
          .eq("event_id", event.id)
          .order("user_id", { ascending: true })
          .range(from, to);
        return { data, error };
      }),
    ]);

    if (!mountedRef.current || requestIdRef.current !== requestId) return;

    if (regResult.error || attResult.error) {
      setErrorMsg("Không tải được danh sách. Vui lòng thử lại.");
      setLoading(false);
      return;
    }

    // Tên người điểm danh là best-effort: lỗi tra cứu chỉ làm mất tên, không chặn danh sách.
    const checkerIds = Array.from(
      new Set(
        attResult.data
          .filter((row) => row.checked_in_by && row.checked_in_by !== row.user_id)
          .map((row) => row.checked_in_by as string)
      )
    );
    const names: Record<string, string> = {};
    if (checkerIds.length > 0) {
      const { data: profiles } = await supabaseBrowserClient
        .from("profiles")
        .select("id, display_name")
        .in("id", checkerIds);
      if (!mountedRef.current || requestIdRef.current !== requestId) return;
      (profiles || []).forEach((profile: { id: string; display_name?: string | null }) => {
        if (profile.display_name) names[profile.id] = profile.display_name;
      });
    }

    if (!mountedRef.current || requestIdRef.current !== requestId) return;

    setRegistrations(regResult.data);
    setAttendance(attResult.data);
    setCheckerNames(names);
    setLoading(false);
  }, [event.id]);

  useEffect(() => {
    load();
  }, [load]);

  useEffect(() => {
    triggerRef.current = document.activeElement as HTMLElement | null;
    focusInitialModalElement(dialogRef.current);
    return () => restoreFocus(triggerRef.current);
  }, []);

  const roster = useMemo(
    () => mergeEventRoster(registrations, attendance, checkerNames),
    [registrations, attendance, checkerNames]
  );
  const summary = useMemo(() => summarizeEventRoster(roster), [roster]);
  const rows = useMemo(
    () => filterEventRoster(roster, tab, search),
    [roster, tab, search]
  );

  const handleExport = () => {
    const content = buildAttendanceCsv({
      eventTitle: event.title,
      exportedAt: new Date().toLocaleString("vi-VN", {
        timeZone: "Asia/Ho_Chi_Minh",
      }),
      registrations,
      attendance,
    });
    const blob = new Blob(["\uFEFF" + content], {
      type: "text/csv;charset=utf-8;",
    });
    const url = URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = url;
    link.download = `attendance-${event.id}.csv`;
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  };

  const tabs: { value: EventRosterTab; label: string }[] = [
    { value: "registered", label: `Đăng ký (${summary.totalRegistered})` },
    { value: "checked_in", label: `Đã quét QR (${summary.totalCheckedIn})` },
    {
      value: "not_checked_in",
      label: `Chưa điểm danh (${summary.totalNotCheckedIn})`,
    },
  ];

  const statusBadge = (entry: EventRosterEntry) =>
    entry.checkedIn ? (
      <span className="inline-block text-[10px] font-semibold px-2 py-0.5 rounded bg-emerald-50 text-emerald-800">
        Đã điểm danh
      </span>
    ) : (
      <span className="inline-block text-[10px] font-semibold px-2 py-0.5 rounded bg-slate-100 text-slate-500">
        Chưa điểm danh
      </span>
    );

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/45 backdrop-blur-sm p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="event-roster-title"
      onMouseDown={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
    >
      <div
        ref={dialogRef}
        tabIndex={-1}
        onKeyDown={(e) =>
          trapModalFocusKeyDown(e, dialogRef.current, document.activeElement, onClose)
        }
        className="w-full max-w-4xl max-h-[90vh] flex flex-col bg-white rounded-2xl shadow-ambient p-5 sm:p-6 outline-none"
      >
        <div className="flex items-start justify-between gap-3 mb-4">
          <div className="min-w-0">
            <span className="inline-block text-[10px] font-semibold uppercase tracking-wider text-uth-navy bg-uth-navy-subtle px-2 py-0.5 rounded mb-1.5">
              Đăng ký &amp; điểm danh
            </span>
            <h2
              id="event-roster-title"
              className="text-base font-bold text-slate-900 tracking-tight leading-tight line-clamp-2"
            >
              {event.title}
            </h2>
          </div>
          <div className="flex items-center gap-1.5 shrink-0">
            <button
              type="button"
              onClick={load}
              disabled={loading}
              className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg bg-[#F1F5F9] hover:bg-[#E2E8F0] text-slate-700 text-[11px] font-semibold transition active:scale-[0.98] disabled:opacity-50"
            >
              <RefreshCw className="w-3 h-3 stroke-[1.75]" />
              <span>Làm mới</span>
            </button>
            <button
              type="button"
              onClick={handleExport}
              disabled={loading || roster.length === 0}
              className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg bg-[#F1F5F9] hover:bg-[#E2E8F0] text-slate-700 text-[11px] font-semibold transition active:scale-[0.98] disabled:opacity-50"
            >
              <Download className="w-3 h-3 stroke-[1.75]" />
              <span>CSV</span>
            </button>
            <button
              type="button"
              onClick={onClose}
              aria-label="Đóng"
              className="h-8 w-8 rounded-lg flex items-center justify-center text-slate-500 hover:bg-slate-100 hover:text-slate-900 transition"
            >
              <X className="w-4 h-4 stroke-[1.75]" />
            </button>
          </div>
        </div>

        {errorMsg && (
          <div
            role="alert"
            className="mb-4 rounded-xl p-3 bg-red-50 text-red-800 text-xs flex items-start gap-2"
          >
            <AlertCircle className="w-4 h-4 text-red-600 stroke-[1.75] shrink-0 mt-0.5" />
            <span>{errorMsg}</span>
          </div>
        )}

        <div className="grid grid-cols-3 gap-2 mb-4">
          <div className="bg-[#F8FAFC] rounded-xl p-3">
            <div className="text-[10px] text-slate-500">Đã đăng ký</div>
            <div className="text-lg font-bold text-slate-900 tabular-nums">
              {summary.totalRegistered}
            </div>
          </div>
          <div className="bg-emerald-50 rounded-xl p-3">
            <div className="text-[10px] text-emerald-800">Đã quét QR</div>
            <div className="text-lg font-bold text-emerald-900 tabular-nums">
              {summary.totalCheckedIn}
            </div>
          </div>
          <div className="bg-[#F8FAFC] rounded-xl p-3">
            <div className="text-[10px] text-slate-500">Tỉ lệ điểm danh</div>
            <div className="text-lg font-bold text-slate-900 tabular-nums">
              {summary.checkInRate}%
            </div>
          </div>
        </div>

        <div className="flex flex-col sm:flex-row sm:items-center gap-2 mb-3">
          <div className="flex flex-wrap gap-1.5" role="group" aria-label="Lọc danh sách">
            {tabs.map((item) => (
              <button
                key={item.value}
                type="button"
                aria-pressed={tab === item.value}
                onClick={() => setTab(item.value)}
                className={`px-3 py-1.5 rounded-lg text-xs font-medium tabular-nums transition active:scale-[0.98] ${
                  tab === item.value
                    ? "bg-slate-900 text-white"
                    : "bg-[#F1F5F9] text-slate-600 hover:bg-slate-200"
                }`}
              >
                {item.label}
              </button>
            ))}
          </div>
          <div className="relative sm:ml-auto sm:w-64">
            <Search className="absolute left-2.5 top-2.5 h-3.5 w-3.5 text-slate-400" />
            <input
              type="text"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Tìm theo MSSV, họ tên, email..."
              className="w-full rounded-lg bg-[#F1F5F9] pl-8 pr-3 py-1.5 text-xs outline-none transition focus:ring-1 focus:ring-slate-900"
            />
          </div>
        </div>

        <div className="flex-1 min-h-0 overflow-y-auto rounded-xl bg-[#F8FAFC]">
          {loading ? (
            <div className="py-12 text-center text-xs text-slate-400">
              Đang tải danh sách…
            </div>
          ) : rows.length === 0 ? (
            <div className="py-12 text-center text-xs text-slate-400">
              Không có sinh viên nào trong mục này.
            </div>
          ) : (
            <>
              <div className="md:hidden space-y-2 p-2">
                {rows.map((entry) => (
                  <div key={entry.userId} className="bg-white rounded-lg p-3 space-y-1">
                    <div className="flex items-center justify-between gap-2">
                      <span className="text-sm font-semibold text-slate-900 break-words">
                        {entry.displayName || "(Chưa có tên)"}
                      </span>
                      {statusBadge(entry)}
                    </div>
                    <div className="text-[11px] text-slate-500 tabular-nums">
                      {entry.studentId || "—"} · {entry.email || "—"}
                    </div>
                    <div className="text-[11px] text-slate-500 tabular-nums">
                      Đăng ký: {formatVn(entry.registeredAt)}
                    </div>
                    {entry.checkedIn && (
                      <div className="text-[11px] text-emerald-800 tabular-nums">
                        Quét lúc {formatVn(entry.checkedInAt)} · {entry.checkedInByLabel}
                      </div>
                    )}
                  </div>
                ))}
              </div>

              <table className="hidden md:table w-full text-xs">
                <thead className="text-left text-[10px] uppercase tracking-wider text-slate-400 sticky top-0 bg-[#F8FAFC]">
                  <tr>
                    <th className="px-4 py-3 font-semibold">MSSV</th>
                    <th className="px-4 py-3 font-semibold">Họ và tên</th>
                    <th className="px-4 py-3 font-semibold">Email</th>
                    <th className="px-4 py-3 font-semibold">Đăng ký lúc</th>
                    <th className="px-4 py-3 font-semibold">Điểm danh</th>
                    <th className="px-4 py-3 font-semibold">Quét lúc</th>
                    <th className="px-4 py-3 font-semibold">Người quét</th>
                  </tr>
                </thead>
                <tbody>
                  {rows.map((entry) => (
                    <tr key={entry.userId} className="odd:bg-white even:bg-[#F8FAFC]">
                      <td className="px-4 py-2.5 tabular-nums">{entry.studentId || "—"}</td>
                      <td className="px-4 py-2.5 font-medium text-slate-900">
                        {entry.displayName || "(Chưa có tên)"}
                      </td>
                      <td className="px-4 py-2.5 text-slate-600">{entry.email || "—"}</td>
                      <td className="px-4 py-2.5 tabular-nums text-slate-600">
                        {formatVn(entry.registeredAt)}
                      </td>
                      <td className="px-4 py-2.5">{statusBadge(entry)}</td>
                      <td className="px-4 py-2.5 tabular-nums text-slate-600">
                        {entry.checkedIn ? formatVn(entry.checkedInAt) : "—"}
                      </td>
                      <td className="px-4 py-2.5 text-slate-600">
                        {entry.checkedInByLabel || "—"}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </>
          )}
        </div>
      </div>
    </div>
  );
};

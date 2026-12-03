"use client";

import React, { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { useGetIdentity } from "@refinedev/core";
import { PortalLayout } from "@/components/layout/PortalLayout";
import { EventCheckInQrModal } from "@/components/events/EventCheckInQrModal";
import { TwoWayQrScannerModal } from "@/components/events/TwoWayQrScannerModal";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { formatQrErrorMessage, parseQrErrorCode } from "@/utils/eventQr";
import {
  AlertCircle,
  Calendar,
  Check,
  CheckCircle2,
  Download,
  MapPin,
  Plus,
  QrCode,
  ScanLine,
  Users,
} from "lucide-react";
import type { AppUserIdentity } from "@/providers/auth-provider";

const STATUS_BADGE: Record<string, { label: string; className: string }> = {
  DRAFT: { label: "Bản nháp", className: "bg-slate-100 text-slate-600" },
  PUBLISHED: { label: "Đang mở", className: "bg-uth-navy-subtle text-uth-navy" },
  HAPPENING: { label: "Đang diễn ra", className: "bg-emerald-50 text-emerald-800" },
  COMPLETED: { label: "Đã kết thúc", className: "bg-slate-100 text-slate-500" },
  CANCELLED: { label: "Đã hủy", className: "bg-red-50 text-red-700" },
};

export default function EventsListPage() {
  const { data: user } = useGetIdentity<AppUserIdentity>();
  const [events, setEvents] = useState<any[]>([]);
  const [registeredEventIds, setRegisteredEventIds] = useState<Set<string>>(
    new Set()
  );
  const [loading, setLoading] = useState(true);
  const [processingId, setProcessingId] = useState<string | null>(null);
  const [selectedCampus, setSelectedCampus] = useState<string>("ALL");
  const [notice, setNotice] = useState<{
    kind: "success" | "error";
    text: string;
  } | null>(null);
  const [qrEvent, setQrEvent] = useState<{ id: string; title: string } | null>(
    null
  );
  const [scannerOpen, setScannerOpen] = useState(false);

  const role = user?.role || "student";
  const canManage =
    role === "admin" || role === "lecturer" || role === "organizer";
  const canCreate = canManage;

  const campuses = [
    { label: "Tất cả cơ sở", value: "ALL" },
    { label: "Cơ sở 1 (Bình Thạnh)", value: "CS1" },
    { label: "Cơ sở 2 (An Khánh)", value: "CS2" },
    { label: "Cơ sở 3 (Quận 12)", value: "CS3" },
  ];

  const loadEvents = useCallback(async () => {
    setLoading(true);
    let query = supabaseBrowserClient
      .from("events")
      .select("*")
      .order("start_at", { ascending: true });

    if (selectedCampus !== "ALL") {
      query = query.eq("campus", selectedCampus);
    }

    const { data, error } = await query;
    if (!error && data) {
      setEvents(data);
    }

    if (user?.id) {
      const { data: myRegs } = await supabaseBrowserClient
        .from("registrations")
        .select("event_id, status")
        .eq("user_id", user.id)
        .eq("status", "REGISTERED");

      if (myRegs) {
        setRegisteredEventIds(new Set(myRegs.map((r) => r.event_id)));
      }
    }
    setLoading(false);
  }, [selectedCampus, user?.id]);

  useEffect(() => {
    loadEvents();
  }, [loadEvents]);

  const handleRegisterEvent = async (eventId: string) => {
    if (!user) {
      setNotice({
        kind: "error",
        text: "Vui lòng đăng nhập để đăng ký vé tham gia sự kiện.",
      });
      return;
    }
    setNotice(null);
    setProcessingId(eventId);

    const { error } = await supabaseBrowserClient.rpc("register_for_event", {
      p_event_id: eventId,
    });

    if (error) {
      const code = parseQrErrorCode(error);
      setNotice({
        kind: "error",
        text: formatQrErrorMessage(code, error.message),
      });
    } else {
      setRegisteredEventIds((prev) => new Set([...prev, eventId]));
      setEvents((prev) =>
        prev.map((e) =>
          e.id === eventId
            ? { ...e, current_registered: (e.current_registered || 0) + 1 }
            : e
        )
      );
      setNotice({
        kind: "success",
        text: "Đăng ký tham gia sự kiện thành công! Bạn có thể xem vé trên App hoặc quét QR điểm danh.",
      });
    }
    setProcessingId(null);
  };

  const handleExportAttendance = async (event: any) => {
    setProcessingId(event.id);
    const [{ data: regs }, { data: atts }] = await Promise.all([
      supabaseBrowserClient
        .from("registrations")
        .select("user_id, student_id, display_name, email, status, registered_at")
        .eq("event_id", event.id),
      supabaseBrowserClient
        .from("attendance")
        .select("user_id, status, checked_in_at, checked_in_by")
        .eq("event_id", event.id),
    ]);

    const attMap = new Map((atts || []).map((a) => [a.user_id, a]));
    const nowStr = new Date().toLocaleString("vi-VN", {
      timeZone: "Asia/Ho_Chi_Minh",
    });

    const rows: (string | number | null | undefined)[][] = [
      ["Sự kiện", event.title],
      ["Thời gian xuất báo cáo", `${nowStr} Asia/Ho_Chi_Minh`],
      [],
      [
        "MSSV",
        "Họ và tên",
        "Email",
        "Trạng thái điểm danh",
        "Thời gian điểm danh",
        "Người điểm danh",
      ],
    ];

    (regs || []).forEach((reg) => {
      const att = attMap.get(reg.user_id);
      const isCheckedIn = Boolean(att);
      const checkedInTime = att?.checked_in_at
        ? new Date(att.checked_in_at).toLocaleString("vi-VN", {
            timeZone: "Asia/Ho_Chi_Minh",
          })
        : "";

      rows.push([
        reg.student_id || "",
        reg.display_name || "",
        reg.email || "",
        isCheckedIn ? "Đã điểm danh" : "Chưa điểm danh",
        checkedInTime,
        att?.checked_in_by || "",
      ]);
    });

    const escapeCsvCell = (
      value: string | number | null | undefined
    ): string => {
      if (value === null || value === undefined) return '""';
      const str = String(value);
      const safe = /^[=+\-@]/.test(str.trimStart()) ? `'${str}` : str;
      return `"${safe.replace(/"/g, '""')}"`;
    };

    const content = rows.map((r) => r.map(escapeCsvCell).join(",")).join("\r\n");
    const blob = new Blob(["\uFEFF" + content], {
      type: "text/csv;charset=utf-8;",
    });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = `attendance-${event.id}.csv`;
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    URL.revokeObjectURL(url);
    setProcessingId(null);
  };

  return (
    <PortalLayout>
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 mb-6">
        <div>
          <h1 className="text-xl font-bold text-slate-900 tracking-tight">
            Sự Kiện & Hoạt Động Đoàn - Hội UTH
          </h1>
          <p className="text-xs text-slate-500 mt-0.5">
            Tham gia các workshop, hội thảo khoa học và tích lũy Điểm rèn luyện
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {user && (
            <button
              type="button"
              onClick={() => setScannerOpen(true)}
              className="inline-flex items-center gap-1.5 px-3 py-2 bg-uth-navy hover:bg-uth-navy-dark text-white rounded-lg text-xs font-semibold transition active:scale-[0.98]"
            >
              <ScanLine className="w-3.5 h-3.5 stroke-[1.75]" />
              <span>Quét QR điểm danh</span>
            </button>
          )}
          {canCreate && (
            <Link
              href="/events/create"
              className="inline-flex items-center gap-1.5 px-3 py-2 bg-slate-900 text-white rounded-lg text-xs font-semibold hover:bg-slate-800 transition active:scale-[0.98]"
            >
              <Plus className="w-3.5 h-3.5 stroke-[1.75]" />
              <span>Tổ chức sự kiện mới</span>
            </Link>
          )}
        </div>
      </div>

      {/* Feedback Banner */}
      {notice && (
        <div
          className={`mb-5 rounded-xl p-3.5 flex items-start gap-2.5 ${
            notice.kind === "success"
              ? "bg-emerald-50 text-emerald-900"
              : "bg-red-50 text-red-800"
          }`}
        >
          {notice.kind === "success" ? (
            <CheckCircle2 className="w-4 h-4 text-emerald-700 stroke-[1.75] shrink-0 mt-0.5" />
          ) : (
            <AlertCircle className="w-4 h-4 text-red-600 stroke-[1.75] shrink-0 mt-0.5" />
          )}
          <span className="text-xs leading-relaxed flex-1">{notice.text}</span>
          <button
            type="button"
            onClick={() => setNotice(null)}
            className="text-[11px] font-semibold opacity-75 hover:opacity-100"
          >
            Đóng
          </button>
        </div>
      )}

      {/* Campus Filter */}
      <div className="flex flex-wrap gap-1.5 mb-6">
        {campuses.map((c) => (
          <button
            key={c.value}
            onClick={() => setSelectedCampus(c.value)}
            className={`px-3 py-1.5 rounded-lg text-xs font-medium transition active:scale-[0.98] ${
              selectedCampus === c.value
                ? "bg-slate-900 text-white"
                : "bg-white text-slate-600 hover:bg-slate-100 shadow-subtle"
            }`}
          >
            {c.label}
          </button>
        ))}
      </div>

      {/* Events List (No borders, 12px rounded cards, subtle shadow) */}
      {loading ? (
        <div className="py-12 text-center text-xs text-slate-400">
          Đang tải danh sách sự kiện...
        </div>
      ) : events.length === 0 ? (
        <div className="py-12 bg-white rounded-xl shadow-subtle text-center">
          <Calendar className="w-8 h-8 text-slate-300 stroke-[1.5] mx-auto mb-2" />
          <div className="text-sm font-semibold text-slate-800">
            Không có sự kiện nào sắp diễn ra
          </div>
          <p className="text-xs text-slate-400 mt-1">
            Hãy theo dõi thường xuyên để không bỏ lỡ các hoạt động hấp dẫn tại UTH.
          </p>
        </div>
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-5">
          {events.map((evt) => {
            const canManageEvent =
              role === "admin" ||
              (canManage &&
                (!evt.organizer_id || evt.organizer_id === user?.id));
            const statusInfo = STATUS_BADGE[evt.status] || {
              label: evt.status || "Đang mở",
              className: "bg-slate-100 text-slate-600",
            };

            return (
              <div
                key={evt.id}
                className="bg-white rounded-xl p-5 shadow-subtle flex flex-col justify-between hover:bg-[#F8FAFC]/50 transition"
              >
                <div>
                  <div className="flex items-center justify-between gap-2 mb-2.5">
                    <div className="flex items-center gap-1.5">
                      <span className="text-[10px] font-semibold px-2 py-0.5 rounded bg-emerald-50 text-emerald-800 tabular-nums">
                        +{evt.points || 0} ĐRL
                      </span>
                      <span
                        className={`text-[10px] font-semibold px-2 py-0.5 rounded ${statusInfo.className}`}
                      >
                        {statusInfo.label}
                      </span>
                    </div>
                    <span className="text-[10px] font-semibold px-2 py-0.5 rounded bg-slate-100 text-slate-600">
                      {evt.campus || "CS1"}
                    </span>
                  </div>

                  <h3 className="text-sm font-bold text-slate-900 mb-1.5 line-clamp-2">
                    {evt.title}
                  </h3>

                  <p className="text-xs text-slate-500 line-clamp-2 mb-3 leading-relaxed">
                    {evt.description || "Chưa có mô tả chi tiết."}
                  </p>

                  <div className="space-y-1 text-[11px] text-slate-400 mb-4">
                    <div className="flex items-center gap-1.5">
                      <Calendar className="w-3.5 h-3.5 shrink-0 stroke-[1.5]" />
                      <span className="tabular-nums">
                        {new Date(evt.start_at).toLocaleString("vi-VN")}
                      </span>
                    </div>
                    <div className="flex items-center gap-1.5">
                      <MapPin className="w-3.5 h-3.5 shrink-0 stroke-[1.5]" />
                      <span className="truncate">
                        {evt.location || "Hội trường"}
                      </span>
                    </div>
                  </div>
                </div>

                <div className="pt-3 bg-[#F8FAFC] -mx-5 -mb-5 px-5 py-3 rounded-b-xl flex flex-wrap items-center justify-between gap-2">
                  <div className="flex items-center gap-1 text-[11px] text-slate-500 tabular-nums">
                    <Users className="w-3.5 h-3.5 stroke-[1.5]" />
                    <span>
                      {evt.current_registered || 0}
                      {evt.max_participants > 0
                        ? ` / ${evt.max_participants}`
                        : " đăng ký"}
                    </span>
                  </div>

                  <div className="flex flex-wrap items-center gap-1.5">
                    {canManageEvent ? (
                      <>
                        <button
                          type="button"
                          onClick={() =>
                            setQrEvent({ id: evt.id, title: evt.title })
                          }
                          className="inline-flex items-center gap-1 px-2.5 py-1.5 bg-uth-navy hover:bg-uth-navy-dark text-white rounded-lg text-[11px] font-semibold transition active:scale-[0.98]"
                          title="Tạo mã QR để sinh viên quét điểm danh"
                        >
                          <QrCode className="w-3 h-3 stroke-[1.75]" />
                          <span>Tạo QR</span>
                        </button>
                        <button
                          type="button"
                          onClick={() => handleExportAttendance(evt)}
                          disabled={processingId === evt.id}
                          className="inline-flex items-center gap-1 px-2.5 py-1.5 bg-[#F1F5F9] hover:bg-[#E2E8F0] text-slate-700 rounded-lg text-[11px] font-semibold transition active:scale-[0.98]"
                          title="Xuất file CSV danh sách điểm danh cho sự kiện này"
                        >
                          <Download className="w-3 h-3 stroke-[1.75]" />
                          <span>
                            {processingId === evt.id
                              ? "Đang xuất..."
                              : "Xuất CSV"}
                          </span>
                        </button>
                      </>
                    ) : registeredEventIds.has(evt.id) ? (
                      <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded text-[10px] font-semibold bg-emerald-50 text-emerald-700">
                        <Check className="w-3 h-3 stroke-[2]" />
                        <span>Đã có vé</span>
                      </span>
                    ) : (
                      <button
                        type="button"
                        onClick={() => handleRegisterEvent(evt.id)}
                        disabled={
                          processingId === evt.id ||
                          (evt.max_participants > 0 &&
                            evt.current_registered >= evt.max_participants)
                        }
                        className="inline-flex items-center gap-1 px-2.5 py-1.5 bg-slate-900 hover:bg-slate-800 text-white rounded-lg text-[11px] font-semibold transition active:scale-[0.98] disabled:opacity-50"
                      >
                        <span>
                          {processingId === evt.id
                            ? "Đang xử lý..."
                            : "Đăng ký vé"}
                        </span>
                      </button>
                    )}
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      )}

      {qrEvent && (
        <EventCheckInQrModal
          event={qrEvent}
          onClose={() => setQrEvent(null)}
        />
      )}

      {scannerOpen && (
        <TwoWayQrScannerModal
          userRole={role}
          onClose={() => setScannerOpen(false)}
          onCheckInSuccess={loadEvents}
        />
      )}
    </PortalLayout>
  );
}

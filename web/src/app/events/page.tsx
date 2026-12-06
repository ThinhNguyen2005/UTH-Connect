"use client";

import React, { useState } from "react";
import Link from "next/link";
import Image from "next/image";
import { useGetIdentity } from "@refinedev/core";
import { useQuery } from "@tanstack/react-query";
import { PortalLayout } from "@/components/layout/PortalLayout";
import { TwoWayQrScannerModal } from "@/components/events/TwoWayQrScannerModal";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import {
  ArrowRight,
  Calendar,
  Check,
  MapPin,
  Plus,
  ScanLine,
  Users,
} from "lucide-react";
import type { AppUserIdentity } from "@/providers/auth-provider";
import { canManageEvents, normalizeRole } from "@/utils/roles";
import { getEffectiveEventStatus, getRegistrationEndsAt } from "@/utils/eventTime";

const CAMPUSES = [
  { label: "Tất cả cơ sở", value: "ALL" },
  { label: "Cơ sở 1 (Bình Thạnh)", value: "CS1" },
  { label: "Cơ sở 2 (An Khánh)", value: "CS2" },
  { label: "Cơ sở 3 (Quận 12)", value: "CS3" },
];

const EVENT_STATUS_LABELS = {
  PUBLISHED: "Sắp diễn ra",
  HAPPENING: "Đang diễn ra",
  COMPLETED: "Đã kết thúc",
};
const PUBLIC_EVENT_STATUSES = Object.keys(EVENT_STATUS_LABELS);
const EVENT_STATUS_ORDER = { HAPPENING: 0, PUBLISHED: 1, COMPLETED: 2 };
const EVENT_STATUS_FILTERS = [
  { value: "ALL", label: "Tất cả trạng thái" },
  ...Object.entries(EVENT_STATUS_LABELS).map(([value, label]) => ({ value, label })),
];

type EventListItem = {
  id: string;
  title: string;
  description: string | null;
  banner_url: string | null;
  status: keyof typeof EVENT_STATUS_LABELS;
  start_at: string;
  end_at: string;
  registration_deadline: string | null;
  campus: string | null;
  location: string | null;
  points: number;
  current_registered: number;
  max_participants: number;
};

export default function EventsListPage() {
  const { data: user, isLoading: identityLoading } = useGetIdentity<AppUserIdentity>();
  const [selectedCampus, setSelectedCampus] = useState<string>("ALL");
  const [selectedStatus, setSelectedStatus] = useState("ALL");
  const [scannerOpen, setScannerOpen] = useState(false);

  const role = normalizeRole(user?.role);
  const canCreate = canManageEvents(role);

  const eventList = useQuery({
    queryKey: ["portal-events", user?.id, selectedCampus],
    enabled: !identityLoading,
    queryFn: async () => {
      let query = supabaseBrowserClient
        .from("events")
        .select("id,title,description,banner_url,status,start_at,end_at,registration_deadline,campus,location,points,current_registered,max_participants")
        .in("status", PUBLIC_EVENT_STATUSES)
        .order("start_at", { ascending: false });
      if (selectedCampus !== "ALL") query = query.eq("campus", selectedCampus);
      const { data, error } = await query.returns<EventListItem[]>();
      if (error) throw error;
      return data;
    },
  });
  const registrations = useQuery({
    queryKey: ["portal-event-registrations", user?.id],
    enabled: Boolean(user?.id),
    queryFn: async () => {
      if (!user?.id) return [];
      const { data, error } = await supabaseBrowserClient
        .from("registrations")
        .select("event_id")
        .eq("user_id", user.id)
        .eq("status", "REGISTERED");
      if (error) throw error;
      return data.map((registration) => registration.event_id);
    },
  });
  const registeredEventIds = new Set(registrations.data);
  const showGuestLogin = !user && selectedStatus === "ALL" &&
    selectedCampus === "ALL" && (eventList.data?.length ?? 0) === 0;
  const now = Date.now();
  const events = (eventList.data ?? []).flatMap((event) => {
    const start = Date.parse(event.start_at);
    const end = Date.parse(event.end_at);
    const status = getEffectiveEventStatus(event.status, start, end, now);
    if (status === "DRAFT" || status === "CANCELLED") return [];
    if (selectedStatus !== "ALL" && selectedStatus !== status) return [];
    const deadline = getRegistrationEndsAt(Date.parse(event.registration_deadline ?? ""), start);
    const hasSpace = event.max_participants <= 0 || event.current_registered < event.max_participants;
    const registrationOpen = status === "PUBLISHED" && deadline > now && hasSpace;
    return [{ ...event, status, start, end, statusLabel: registrationOpen ? "Đang mở đăng ký" : EVENT_STATUS_LABELS[status] }];
  }).sort((first, second) => {
    const byStatus = EVENT_STATUS_ORDER[first.status] - EVENT_STATUS_ORDER[second.status];
    if (byStatus !== 0) return byStatus;
    return first.status === "COMPLETED" ? second.end - first.end : first.start - second.start;
  });

  return (
    <PortalLayout>
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 mb-6">
        <div>
          <h1 className="text-xl font-bold text-slate-900 tracking-tight">
            Sự Kiện & Hoạt Động Đoàn - Hội UTH
          </h1>
          <p className="text-xs text-slate-500 mt-0.5">
            Theo dõi sự kiện tại UTH và tìm hoạt động để tham gia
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
              <span>{canCreate ? "Quét QR soát vé (BTC)" : "Quét QR tự điểm danh"}</span>
            </button>
          )}
          {canCreate && (
            <>
              <Link
                href="/admin/events"
                className="inline-flex items-center gap-1.5 px-3 py-2 bg-white text-slate-700 hover:bg-slate-50 rounded-lg text-xs font-semibold shadow-subtle transition active:scale-[0.98]"
              >
                <span>Quản lý sự kiện</span>
              </Link>
              <Link
                href="/events/create"
                className="inline-flex items-center gap-1.5 px-3 py-2 bg-slate-900 text-white rounded-lg text-xs font-semibold hover:bg-slate-800 transition active:scale-[0.98]"
              >
                <Plus className="w-3.5 h-3.5 stroke-[1.75]" />
                <span>Tổ chức sự kiện mới</span>
              </Link>
            </>
          )}
        </div>
      </div>

      <div role="group" aria-label="Lọc theo trạng thái" className="mb-3 flex flex-wrap gap-1.5">
        {EVENT_STATUS_FILTERS.map((status) => (
          <button
            key={status.value}
            type="button"
            aria-pressed={selectedStatus === status.value}
            onClick={() => setSelectedStatus(status.value)}
            className={`rounded-lg px-3 py-1.5 text-xs font-medium transition active:scale-[0.98] ${
              selectedStatus === status.value
                ? "bg-slate-900 text-white"
                : "bg-white text-slate-600 hover:bg-slate-100"
            }`}
          >
            {status.label}
          </button>
        ))}
      </div>
      <div role="group" aria-label="Lọc theo cơ sở" className="flex flex-wrap gap-1.5 mb-6">
        {CAMPUSES.map((c) => (
          <button
            key={c.value}
            type="button"
            aria-pressed={selectedCampus === c.value}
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

      {identityLoading || eventList.isInitialLoading ? (
        <div role="status" className="py-12 text-center text-xs text-slate-500">
          Đang tải danh sách sự kiện...
        </div>
      ) : eventList.isError ? (
        <div className="rounded-xl bg-white p-6">
          <p role="alert" className="text-sm text-red-700">Không tải được danh sách sự kiện.</p>
          <button type="button" onClick={() => void eventList.refetch()} className="mt-2 text-xs font-semibold text-slate-800 underline">
            Thử lại
          </button>
        </div>
      ) : events.length === 0 ? (
        <div className="py-12 bg-white rounded-xl shadow-subtle text-center">
          <Calendar className="w-8 h-8 text-slate-300 stroke-[1.5] mx-auto mb-2" />
          <div className="text-sm font-semibold text-slate-800">
            {showGuestLogin ? "Đăng nhập để xem các sự kiện UTH" : "Không có sự kiện phù hợp với bộ lọc"}
          </div>
          {showGuestLogin ? (
            <Link href="/login?next=%2Fevents" className="mt-2 inline-block text-xs font-semibold text-slate-800 underline">
              Đăng nhập
            </Link>
          ) : (
            <p className="text-xs text-slate-500 mt-1">Hãy thử chọn trạng thái hoặc cơ sở khác.</p>
          )}
        </div>
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-5">
          {events.map((evt) => (
            <Link
              key={evt.id}
              href={`/events/${evt.id}`}
              className="bg-white rounded-xl shadow-subtle overflow-hidden flex flex-col transition hover:shadow-ambient focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-slate-900"
            >
              {evt.banner_url ? (
                <div className="relative h-40 w-full">
                  <Image
                    src={evt.banner_url}
                    alt={evt.title}
                    fill
                    sizes="(max-width: 768px) 100vw, (max-width: 1200px) 50vw, 33vw"
                    unoptimized
                    className="object-cover"
                  />
                </div>
              ) : (
                <div className="h-40 w-full bg-gradient-to-br from-slate-900 via-slate-800 to-uth-navy flex items-center justify-center">
                  <Calendar className="w-10 h-10 text-white/40 stroke-[1.25]" />
                </div>
              )}

              <div className="p-5 flex-1 flex flex-col">
                <div className="flex flex-wrap items-center gap-1.5 mb-2">
                  <span className="rounded bg-slate-100 px-2 py-0.5 text-[10px] font-semibold text-slate-700">
                    {evt.statusLabel}
                  </span>
                  <span className="text-[10px] font-semibold px-2 py-0.5 rounded bg-emerald-50 text-emerald-800 tabular-nums">
                    +{evt.points || 0} ĐRL
                  </span>
                  <span className="text-[10px] font-semibold px-2 py-0.5 rounded bg-slate-100 text-slate-600">
                    {evt.campus || "CS1"}
                  </span>
                  {registeredEventIds.has(evt.id) && (
                    <span className="inline-flex items-center gap-1 text-[10px] font-semibold px-2 py-0.5 rounded bg-emerald-50 text-emerald-700">
                      <Check className="w-3 h-3 stroke-[2]" />
                      <span>Đã có vé</span>
                    </span>
                  )}
                </div>

                <h3 className="text-sm font-bold text-slate-900 mb-1.5 line-clamp-2">
                  {evt.title}
                </h3>
                <p className="text-xs text-slate-500 line-clamp-2 mb-3 leading-relaxed">
                  {evt.description || "Chưa có mô tả chi tiết."}
                </p>

                <div className="mt-auto space-y-1 text-[11px] text-slate-400">
                  <div className="flex items-center gap-1.5">
                    <Calendar className="w-3.5 h-3.5 shrink-0 stroke-[1.5]" />
                    <span className="tabular-nums">
                      {new Date(evt.start_at).toLocaleString("vi-VN", {
                        timeZone: "Asia/Ho_Chi_Minh",
                      })}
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

              <div className="px-5 py-3 bg-[#F8FAFC] flex items-center justify-between gap-2 text-[11px]">
                <span className="flex items-center gap-1 text-slate-500 tabular-nums">
                  <Users className="w-3.5 h-3.5 stroke-[1.5]" />
                  {evt.current_registered || 0}
                  {evt.max_participants > 0
                    ? ` / ${evt.max_participants}`
                    : " đăng ký"}
                </span>
                <span className="inline-flex items-center gap-1 font-semibold text-slate-700">
                  <span>Xem chi tiết</span>
                  <ArrowRight className="w-3.5 h-3.5" />
                </span>
              </div>
            </Link>
          ))}
        </div>
      )}

      {scannerOpen && (
        <TwoWayQrScannerModal
          userRole={role}
          onClose={() => setScannerOpen(false)}
          onCheckInSuccess={() => {
            void eventList.refetch();
            void registrations.refetch();
          }}
        />
      )}
    </PortalLayout>
  );
}

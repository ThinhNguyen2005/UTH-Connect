"use client";

import React, { useEffect, useRef, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import type { EventCampus, EventListData } from "@/types/events";
import Image from "next/image";
import { useGetIdentity } from "@refinedev/core";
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

const CAMPUSES: { label: string; value: EventCampus }[] = [
  { label: "Tất cả cơ sở", value: "ALL" },
  { label: "Cơ sở 1 (Bình Thạnh)", value: "CS1" },
  { label: "Cơ sở 2 (An Khánh)", value: "CS2" },
  { label: "Cơ sở 3 (Quận 12)", value: "CS3" },
];

interface Props {
  initialData: EventListData;
  initialError: string | null;
  initialUserId: string | null;
  selectedCampus: EventCampus;
}

export default function EventsList({ initialData, initialError, initialUserId, selectedCampus }: Props) {
  const router = useRouter();
  const { data: user, refetch: refetchIdentity } = useGetIdentity<AppUserIdentity>();
  const [sessionUserId, setSessionUserId] = useState<string | null>(null);
  const [sessionReady, setSessionReady] = useState(false);
  const [identityReadyFor, setIdentityReadyFor] = useState<string | null>(null);
  const authGeneration = useRef(0);
  const [scannerOpen, setScannerOpen] = useState(false);
  const sessionMatchesInitial = sessionReady && sessionUserId === initialUserId;
  const events = initialData.events;
  const currentUser = sessionReady && sessionUserId !== null && user?.id === sessionUserId && identityReadyFor === sessionUserId ? user : null;
  const registeredEventIds = new Set(sessionMatchesInitial && currentUser ? initialData.registeredEventIds : []);
  const role = normalizeRole(currentUser?.role);
  const canCreate = canManageEvents(role);

  useEffect(() => {
    let refreshTimer: ReturnType<typeof setTimeout> | undefined;
    let active = true;
    const { data: { subscription } } = supabaseBrowserClient.auth.onAuthStateChange((_event, session) => {
      const nextUserId = session?.user.id ?? null;
      const generation = ++authGeneration.current;
      setSessionUserId(nextUserId);
      setIdentityReadyFor(null);
      setSessionReady(true);
      if (nextUserId !== initialUserId) {
        setScannerOpen(false);
        router.refresh();
      }
      clearTimeout(refreshTimer);
      // Refine caches identity separately from Supabase; refresh it after the auth lock is released.
      refreshTimer = setTimeout(() => {
        void refetchIdentity().then(({ data }) => {
          if (active && generation === authGeneration.current && data?.id === nextUserId) setIdentityReadyFor(nextUserId);
        }).catch(() => { /* Keep role actions hidden until identity can be verified. */ });
      }, 0);
    });
    return () => {
      subscription.unsubscribe();
      clearTimeout(refreshTimer);
      active = false;
    };
  }, [initialUserId, refetchIdentity, router]);

  return (
    <PortalLayout verifiedUser={currentUser}>
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 mb-6">
        <div>
          <h1 className="text-xl font-bold text-slate-900 tracking-tight">
            Sự Kiện & Hoạt Động Đoàn - Hội UTH
          </h1>
          <p className="text-xs text-slate-500 mt-0.5">
            Các sự kiện đang mở đăng ký, tích lũy Điểm rèn luyện
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {currentUser && (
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

      <div className="flex flex-wrap gap-1.5 mb-6">
        {CAMPUSES.map((c) => (
          <Link
            key={c.value}
            href={c.value === "ALL" ? "/events" : `/events?campus=${c.value}`}
            aria-current={selectedCampus === c.value ? "page" : undefined}
            className={`px-3 py-1.5 rounded-lg text-xs font-medium transition active:scale-[0.98] ${
              selectedCampus === c.value
                ? "bg-slate-900 text-white"
                : "bg-white text-slate-600 hover:bg-slate-100 shadow-subtle"
            }`}
          >
            {c.label}
          </Link>
        ))}
      </div>

      {initialError ? (
        <div role="alert" className="rounded-xl bg-red-50 p-4 text-sm text-red-700">
          <p>{initialError}</p>
          <button type="button" onClick={() => router.refresh()} className="mt-2 underline">Thử lại</button>
        </div>
      ) : events.length === 0 ? (
        <div className="py-12 bg-white rounded-xl shadow-subtle text-center">
          <Calendar className="w-8 h-8 text-slate-300 stroke-[1.5] mx-auto mb-2" />
          <div className="text-sm font-semibold text-slate-800">
            Không có sự kiện nào đang mở đăng ký
          </div>
          <p className="text-xs text-slate-400 mt-1">
            Hãy theo dõi thường xuyên để không bỏ lỡ các hoạt động hấp dẫn tại UTH.
          </p>
        </div>
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-5">
          {events.map((evt) => (
            <Link
              key={evt.id}
              href={`/events/${evt.id}`}
              className="bg-white rounded-xl shadow-subtle overflow-hidden flex flex-col transition hover:shadow-ambient"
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

      {scannerOpen && currentUser && (
        <TwoWayQrScannerModal
          userRole={role}
          onClose={() => setScannerOpen(false)}
          onCheckInSuccess={() => router.refresh()}
        />
      )}
    </PortalLayout>
  );
}

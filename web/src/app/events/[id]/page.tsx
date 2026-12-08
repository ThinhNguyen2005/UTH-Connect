"use client";

import React, { useCallback, useEffect, useRef, useState } from "react";
import Link from "next/link";
import Image from "next/image";
import { useParams, useRouter } from "next/navigation";
import { useGetIdentity } from "@refinedev/core";
import { PortalLayout } from "@/components/layout/PortalLayout";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { formatQrErrorMessage, parseQrErrorCode } from "@/utils/eventQr";
import { getErrorMessage } from "@/utils/errorMessage";
import {
  getEffectiveEventStatus,
  getCheckInWindow,
  getRegistrationEndsAt,
} from "@/utils/eventTime";
import {
  AlertCircle,
  ArrowLeft,
  Calendar,
  Check,
  CheckCircle2,
  MapPin,
  Users,
} from "lucide-react";
import type { EventDetail } from "@/types/events";
import type { AppUserIdentity } from "@/providers/auth-provider";

function formatDateTime(iso: string | null | undefined): string {
  if (!iso) return "Đang cập nhật";
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return "Đang cập nhật";
  return date.toLocaleString("vi-VN", {
    timeZone: "Asia/Ho_Chi_Minh",
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}

const CLOSED_REASON: Record<string, string> = {
  DRAFT: "Sự kiện chưa mở đăng ký.",
  HAPPENING: "Sự kiện đang diễn ra nên đã đóng đăng ký.",
  COMPLETED: "Sự kiện đã kết thúc.",
  CANCELLED: "Sự kiện đã bị hủy.",
};

const STATUS_LABEL: Record<string, string> = {
  DRAFT: "Bản nháp",
  PUBLISHED: "Sắp diễn ra",
  HAPPENING: "Đang diễn ra",
  COMPLETED: "Đã kết thúc",
  CANCELLED: "Đã hủy",
};

export default function EventDetailPage() {
  const params = useParams<{ id: string }>();
  const eventId = params?.id;
  const router = useRouter();
  const { data: user } = useGetIdentity<AppUserIdentity>();

  const [event, setEvent] = useState<EventDetail | null>(null);
  const [registered, setRegistered] = useState(false);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState<{
    kind: "success" | "error";
    text: string;
  } | null>(null);
  const scope = `${eventId ?? ""}:${user?.id ?? ""}`;
  const [loadedFor, setLoadedFor] = useState<string | null>(null);
  const requestGeneration = useRef(0);
  const joiningGeneration = useRef<number | null>(null);
  const activeLoad = useRef<(() => Promise<void>) | null>(null);

  const load = useCallback(async () => {
    const generation = ++requestGeneration.current;
    joiningGeneration.current = null;
    setLoading(true);
    setEvent(null);
    setRegistered(false);
    setBusy(false);
    setNotice(null);
    setLoadedFor(null);
    try {
      if (!eventId) return;
      const { data, error } = await supabaseBrowserClient
        .from("events")
        .select("*")
        .eq("id", eventId)
        .maybeSingle<EventDetail>();
      if (generation !== requestGeneration.current) return;
      if (error) throw error;
      let hasRegistration = false;
      if (data && user?.id) {
        const { data: reg, error: registrationError } = await supabaseBrowserClient
          .from("registrations")
          .select("event_id, status")
          .eq("event_id", eventId)
          .eq("user_id", user.id)
          .eq("status", "REGISTERED")
          .maybeSingle();
        if (generation !== requestGeneration.current) return;
        if (registrationError) throw registrationError;
        hasRegistration = Boolean(reg);
      }
      setEvent(data ?? null);
      setRegistered(hasRegistration);
    } catch {
      if (generation === requestGeneration.current) {
        setNotice({ kind: "error", text: "Không tải được thông tin sự kiện. Vui lòng thử lại." });
      }
    } finally {
      if (generation === requestGeneration.current) {
        setLoadedFor(scope);
        setLoading(false);
      }
    }
  }, [eventId, user?.id, scope]);

  useEffect(() => {
    const pendingRequest = requestGeneration;
    activeLoad.current = load;
    void load();
    return () => { activeLoad.current = null; ++pendingRequest.current; };
  }, [load]);

  const join = async () => {
    if (!event || loadedFor !== scope || event.id !== eventId) return;
    if (!user) {
      router.push("/login");
      return;
    }
    const generation = requestGeneration.current;
    if (joiningGeneration.current === generation || registered) return;
    joiningGeneration.current = generation;
    setBusy(true);
    setNotice(null);
    try {
      const { error } = await supabaseBrowserClient.rpc("register_for_event", {
        p_event_id: event.id,
      });
      if (generation !== requestGeneration.current) {
        // Reconcile the current scope after the old write commits, never copy its ticket or count.
        if (!error) void activeLoad.current?.();
        return;
      }
      if (error) throw error;
      setRegistered(true);
      setEvent((prev) =>
        prev?.id === event.id
          ? { ...prev, current_registered: prev.current_registered + 1 }
          : prev
      );
      setNotice({
        kind: "success",
        text: "Đăng ký tham gia thành công! Bạn có thể xem vé trên App hoặc quét QR điểm danh.",
      });
    } catch (error: unknown) {
      if (generation === requestGeneration.current) {
        setNotice({
          kind: "error",
          text: formatQrErrorMessage(parseQrErrorCode(error), getErrorMessage(error, "Không đăng ký được sự kiện. Vui lòng thử lại.")),
        });
      }
    } finally {
      if (joiningGeneration.current === generation) joiningGeneration.current = null;
      if (generation === requestGeneration.current) setBusy(false);
    }
  };

  if (loading || loadedFor !== scope) {
    return (
      <PortalLayout>
        <div className="py-16 text-center text-xs text-slate-400">
          Đang tải sự kiện...
        </div>
      </PortalLayout>
    );
  }

  if (!event) {
    return (
      <PortalLayout>
        <div className="max-w-3xl mx-auto bg-white rounded-xl p-10 shadow-subtle text-center">
          <Calendar className="w-8 h-8 text-slate-300 stroke-[1.5] mx-auto mb-2" />
          <div className="text-sm font-semibold text-slate-800">
            {notice?.kind === "error" ? notice.text : "Không tìm thấy sự kiện"}
          </div>
          {notice?.kind === "error" && (
            <button type="button" onClick={load} className="mt-4 mr-4 text-xs font-semibold underline">Thử lại</button>
          )}
          <Link
            href="/events"
            className="inline-flex items-center gap-1.5 mt-4 text-xs font-semibold text-slate-600 hover:text-slate-900"
          >
            <ArrowLeft className="w-3.5 h-3.5" />
            <span>Về danh sách sự kiện</span>
          </Link>
        </div>
      </PortalLayout>
    );
  }

  const now = Date.now();
  const startMs = Date.parse(event.start_at);
  const endMs = Date.parse(event.end_at);
  const deadlineMs = event.registration_deadline
    ? Date.parse(event.registration_deadline)
    : Number.NaN;
  const registrationEndsAt = getRegistrationEndsAt(deadlineMs, startMs);
  const effectiveStatus = getEffectiveEventStatus(
    event.status,
    startMs,
    endMs,
    now
  );
  const registrationOpen =
    effectiveStatus === "PUBLISHED" &&
    Number.isFinite(registrationEndsAt) &&
    registrationEndsAt > now;
  const isFull =
    event.max_participants > 0 &&
    (event.current_registered || 0) >= event.max_participants;
  const isClosedByState = effectiveStatus !== "PUBLISHED";
  const isClosedByTime =
    Number.isFinite(registrationEndsAt) && registrationEndsAt <= now;
  const checkInWindow = getCheckInWindow(startMs);
  const canJoin = !registered && !isClosedByState && !isClosedByTime && !isFull;

  let joinLabel = "Tham gia sự kiện";
  if (registered) joinLabel = "Đã có vé";
  else if (!user) joinLabel = "Đăng nhập để tham gia";
  else if (isClosedByState)
    joinLabel = CLOSED_REASON[effectiveStatus] || "Đã đóng đăng ký";
  else if (isClosedByTime) joinLabel = "Đã hết hạn đăng ký";
  else if (isFull) joinLabel = "Hết chỗ";

  return (
    <PortalLayout>
      <div className="max-w-3xl mx-auto">
        <Link
          href="/events"
          className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-500 hover:text-slate-900 mb-4 transition"
        >
          <ArrowLeft className="w-3.5 h-3.5" />
          <span>Quay lại sự kiện</span>
        </Link>

        <article className="bg-white rounded-xl shadow-subtle overflow-hidden">
          {event.banner_url ? (
            <div className="relative w-full aspect-[16/7]">
              <Image
                src={event.banner_url}
                alt={event.title}
                fill
                sizes="(max-width: 768px) 100vw, 768px"
                unoptimized
                className="object-cover"
              />
            </div>
          ) : (
            <div className="w-full aspect-[16/7] bg-gradient-to-br from-slate-900 via-slate-800 to-uth-navy flex items-center justify-center">
              <Calendar className="w-12 h-12 text-white/40 stroke-[1.25]" />
            </div>
          )}

          <div className="p-6 sm:p-8">
            <div className="flex flex-wrap items-center gap-1.5 mb-3">
              <span
                className={`text-[10px] font-semibold px-2 py-0.5 rounded ${
                  effectiveStatus === "HAPPENING"
                    ? "bg-amber-50 text-amber-800"
                    : effectiveStatus === "COMPLETED" ||
                        effectiveStatus === "CANCELLED"
                      ? "bg-slate-100 text-slate-500"
                      : "bg-sky-50 text-sky-800"
                }`}
              >
                {STATUS_LABEL[effectiveStatus] || event.status}
              </span>
              <span className="text-[10px] font-semibold px-2 py-0.5 rounded bg-emerald-50 text-emerald-800 tabular-nums">
                +{event.points || 0} ĐRL
              </span>
              <span className="text-[10px] font-semibold px-2 py-0.5 rounded bg-slate-100 text-slate-600">
                {event.campus || "CS1"}
              </span>
              {registered && (
                <span className="inline-flex items-center gap-1 text-[10px] font-semibold px-2 py-0.5 rounded bg-emerald-50 text-emerald-700">
                  <Check className="w-3 h-3 stroke-[2]" />
                  <span>Đã có vé</span>
                </span>
              )}
            </div>

            <h1 className="text-xl sm:text-2xl font-bold text-slate-900 tracking-tight leading-snug">
              {event.title}
            </h1>
            {event.organizer_name && (
              <p className="text-xs text-slate-500 mt-1.5">
                Ban tổ chức:{" "}
                <span className="font-semibold text-slate-700">
                  {event.organizer_name}
                </span>
              </p>
            )}

            <div className="mt-5 space-y-2 text-xs text-slate-600">
              <div className="flex items-start gap-2">
                <Calendar className="w-4 h-4 text-slate-400 stroke-[1.5] shrink-0 mt-0.5" />
                <span className="tabular-nums">
                  Đăng ký đến:{" "}
                  {formatDateTime(
                    event.registration_deadline || event.start_at
                  )}{" "}
                  <span
                    className={
                      registrationOpen
                        ? "font-semibold text-emerald-700"
                        : "font-semibold text-slate-500"
                    }
                  >
                    · {registrationOpen ? "Đang mở" : "Đã đóng"}
                  </span>
                </span>
              </div>
              <div className="flex items-start gap-2">
                <Calendar className="w-4 h-4 text-slate-400 stroke-[1.5] shrink-0 mt-0.5" />
                <span className="tabular-nums">
                  Bắt đầu: {formatDateTime(event.start_at)}
                </span>
              </div>
              <div className="flex items-start gap-2">
                <Calendar className="w-4 h-4 text-slate-400 stroke-[1.5] shrink-0 mt-0.5" />
                <span className="tabular-nums">
                  Điểm danh:{" "}
                  {formatDateTime(
                    checkInWindow ? new Date(checkInWindow.from).toISOString() : null
                  )}{" "}
                  →{" "}
                  {formatDateTime(
                    checkInWindow ? new Date(checkInWindow.to).toISOString() : null
                  )}
                </span>
              </div>
              <div className="flex items-start gap-2">
                <MapPin className="w-4 h-4 text-slate-400 stroke-[1.5] shrink-0 mt-0.5" />
                <span>
                  {event.location || "Đang cập nhật địa điểm"} ·{" "}
                  {event.campus || "CS1"}
                </span>
              </div>
              <div className="flex items-start gap-2">
                <Users className="w-4 h-4 text-slate-400 stroke-[1.5] shrink-0 mt-0.5" />
                <span className="tabular-nums">
                  {event.current_registered || 0}
                  {event.max_participants > 0
                    ? ` / ${event.max_participants} người đăng ký`
                    : " người đã đăng ký"}
                </span>
              </div>
            </div>

            {event.description && (
              <div className="mt-6 rounded-xl bg-[#F8FAFC] p-5">
                <div className="text-[11px] font-semibold uppercase tracking-wider text-slate-500 mb-2">
                  Thông tin chi tiết
                </div>
                <p className="text-sm text-slate-700 leading-relaxed whitespace-pre-line">
                  {event.description}
                </p>
              </div>
            )}

            {notice && (
              <div
                className={`mt-6 rounded-xl p-3.5 flex items-start gap-2.5 ${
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
                <span className="text-xs leading-relaxed flex-1">
                  {notice.text}
                </span>
              </div>
            )}

            <button
              type="button"
              onClick={join}
              disabled={busy || (Boolean(user) && !canJoin)}
              className={`mt-6 inline-flex w-full items-center justify-center gap-1.5 px-4 py-3 rounded-lg text-sm font-semibold transition active:scale-[0.98] disabled:opacity-60 disabled:pointer-events-none ${
                canJoin || !user
                  ? "bg-slate-900 text-white hover:bg-slate-800"
                  : "bg-[#F1F5F9] text-slate-600"
              }`}
            >
              {registered && <Check className="w-4 h-4 stroke-[2]" />}
              <span>
                {busy ? "Đang xử lý..." : joinLabel}
              </span>
            </button>
          </div>
        </article>
      </div>
    </PortalLayout>
  );
}

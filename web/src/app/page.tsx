"use client";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import Image from "next/image";
import { useQuery } from "@tanstack/react-query";
import { latestAnnouncementsKey } from "@/utils/portal-notifications";
import { useGetIdentity } from "@refinedev/core";
import { PortalLayout } from "@/components/layout/PortalLayout";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import {
  Bell,
  Calendar,
  Home,
  Plus,
  ArrowRight,
  Pin,
  MapPin,
  Building2,
} from "lucide-react";
import { AnnouncementThumbnail } from "@/components/announcements/AnnouncementMedia";
import { announcementCategoryLabel, campusNoticeHref } from "@/utils/announcement-display";
import type { HomeData } from "@/types/home";
import type { AppUserIdentity } from "@/providers/auth-provider";
import { resolveActiveHomeIdentity } from "@/utils/homeGreeting";
import { announcementsPath, canComposeAnnouncements } from "@/utils/announcement-access";
import { useNotificationAccount } from "@/utils/portal-notifications";
import { canManageEvents, normalizeRole, ROLE_META } from "@/utils/roles";

export default function PortalHomePage() {
  const [mounted, setMounted] = useState(false);
  const { data: identity } = useGetIdentity<AppUserIdentity>();
  const sessionId = useNotificationAccount();
  const user = resolveActiveHomeIdentity(mounted, identity, sessionId);
  const [stats, setStats] = useState({
    eventsCount: 0,
    notificationsCount: 0,
    housingCount: 0,
  });
  const latestNotices = useQuery({
    queryKey: latestAnnouncementsKey,
    queryFn: async ({ signal }) => {
      const query = supabaseBrowserClient.from("notifications")
        .select("id, title, summary, category, published_at, is_pinned, image_url")
        .is("user_id", null).is("recipient_id", null).lte("published_at", "now")
        .order("is_pinned", { ascending: false }).order("published_at", { ascending: false })
        .order("id", { ascending: false }).limit(4);
      const { data, error } = await (signal ? query.abortSignal(signal) : query);
      if (error) throw error;
      return data ?? [];
    },
  });
  const notifications = latestNotices.data ?? [];
  const [events, setEvents] = useState<HomeData["events"]>([]);
  const [housing, setHousing] = useState<HomeData["housing"]>([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    setMounted(true);
    if (typeof window !== "undefined") {
      const searchParams = new URLSearchParams(window.location.search);
      const code = searchParams.get("code");
      if (code) {
        window.location.href = `/auth/callback${window.location.search}`;
        return;
      }

      if (window.location.hash) {
        const hash = window.location.hash.substring(1);
        const params = new URLSearchParams(hash);
        const type = params.get("type");
        const error = params.get("error");
        const errorCode = params.get("error_code");

        if (type === "recovery" || errorCode || error) {
          window.location.href = `/reset-password${window.location.hash}`;
        }
      }
    }
  }, []);

  const role = normalizeRole(user?.role);
  const roleMeta = ROLE_META[role];
  const canPublish = canComposeAnnouncements(user?.role);
  const canCreateEvent = canManageEvents(role);

  useEffect(() => {
    let isMounted = true;

    async function loadData() {
      setLoading(true);
      const nowIso = new Date().toISOString();

      try {
        const [
          evtCountRes,
          notifCountRes,
          houseCountRes,
          evtListRes,
          houseListRes,
        ] = await Promise.all([
          supabaseBrowserClient
            .from("events")
            .select("*", { count: "exact", head: true })
            .eq("status", "PUBLISHED")
            .gt("start_at", nowIso),
          supabaseBrowserClient
            .from("notifications")
            .select("*", { count: "exact", head: true })
            .is("user_id", null)
            .is("recipient_id", null)
            .lte("published_at", "now"),
          supabaseBrowserClient
            .from("housing_posts")
            .select("*", { count: "exact", head: true })
            .eq("status", "OPEN"),
          supabaseBrowserClient
            .from("events")
            .select("id, title, campus, location, start_at, points, banner_url")
            .eq("status", "PUBLISHED")
            .gt("start_at", nowIso)
            .order("start_at", { ascending: true })
            .limit(3),
          supabaseBrowserClient
            .from("housing_posts")
            .select("id, title, monthly_rent_vnd, campus, type")
            .eq("status", "OPEN")
            .order("created_at", { ascending: false })
            .limit(3),
        ]);

        if (!isMounted) return;

        setStats({
          eventsCount: evtCountRes.error ? 0 : evtCountRes.count || 0,
          notificationsCount: notifCountRes.error ? 0 : notifCountRes.count || 0,
          housingCount: houseCountRes.error ? 0 : houseCountRes.count || 0,
        });
        setEvents(evtListRes.error ? [] : evtListRes.data || []);
        setHousing(houseListRes.error ? [] : houseListRes.data || []);
      } catch {
        if (!isMounted) return;
        setStats({ eventsCount: 0, notificationsCount: 0, housingCount: 0 });
        setEvents([]);
        setHousing([]);
      } finally {
        if (isMounted) setLoading(false);
      }
    }

    loadData();

    return () => {
      isMounted = false;
    };
  }, []);

  return (
    <PortalLayout>
      {/* Welcome & Quick Action Bar */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 mb-6">
        <div>
          <h1 className="text-xl font-bold text-slate-900 tracking-tight">
            {user?.name?.trim() ? `Xin chào, ${user.name.trim()}` : "Xin chào!"}
          </h1>
          <p className="text-xs text-slate-500 mt-0.5">
            Cổng thông tin và tiện ích sinh viên Trường ĐH Giao thông vận tải TP.HCM
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {mounted && canPublish && (
            <Link
              href={announcementsPath}
              className="inline-flex items-center gap-1.5 px-3 py-2 bg-slate-900 text-white rounded-lg text-xs font-medium hover:bg-slate-800 transition active:scale-[0.98]"
            >
              <Plus className="w-3.5 h-3.5" />
              <span>Đăng thông báo</span>
            </Link>
          )}
          {mounted && canCreateEvent && (
            <Link
              href="/admin/events"
              className="inline-flex items-center gap-1.5 px-3 py-2 bg-slate-900 text-white rounded-lg text-xs font-medium hover:bg-slate-800 transition active:scale-[0.98]"
            >
              <Calendar className="w-3.5 h-3.5" />
              <span>Quản lý Sự kiện BTC</span>
            </Link>
          )}
          <Link
            href="/housing/create"
            className="inline-flex items-center gap-1.5 px-3 py-2 bg-white text-slate-700 hover:bg-slate-50 rounded-lg text-xs font-medium shadow-subtle transition active:scale-[0.98]"
          >
            <Plus className="w-3.5 h-3.5" />
            <span>Đăng tin tìm trọ</span>
          </Link>
        </div>
      </div>

      {mounted && user && (
        <div className="bg-white rounded-xl p-4 shadow-subtle mb-6 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div className="space-y-1">
            <div className="flex flex-wrap items-center gap-2">
              <span className={`px-2 py-0.5 rounded text-[11px] font-semibold ${roleMeta.badgeClass}`}>
                {roleMeta.label}
              </span>
              <span className="text-[11px] text-slate-400">Phạm vi quyền hạn hiện tại</span>
            </div>
            <p className="text-xs text-slate-600 leading-relaxed">{roleMeta.summary}</p>
          </div>
          {roleMeta.workspaceHref && roleMeta.workspaceLabel && (
            <Link
              href={roleMeta.workspaceHref}
              className="inline-flex items-center gap-1.5 px-3 py-2 bg-slate-100 hover:bg-slate-200 text-slate-800 rounded-lg text-xs font-semibold shrink-0 transition active:scale-[0.98]"
            >
              <span>{roleMeta.workspaceLabel}</span>
              <ArrowRight className="w-3.5 h-3.5" />
            </Link>
          )}
        </div>
      )}

      {/* KPI Tonal Row (No borders, pure white cards on slate 50) */}
      <div className="grid grid-cols-1 sm:grid-cols-3 gap-4 mb-6">
        <div className="bg-white rounded-xl p-5 shadow-subtle flex items-center justify-between">
          <div>
            <div className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">
              Thông báo trường
            </div>
            <div className="text-2xl font-bold text-slate-900 mt-0.5 tabular-nums">
              {loading ? (
                <span className="inline-block h-7 w-10 rounded-md bg-[#F1F5F9] animate-pulse align-middle" />
              ) : (
                stats.notificationsCount
              )}
            </div>
            <div className="text-[11px] text-slate-500 mt-0.5">Mới cập nhật trong kỳ</div>
          </div>
          <Bell className="w-5 h-5 stroke-[1.5] text-slate-400" />
        </div>

        <div className="bg-white rounded-xl p-5 shadow-subtle flex items-center justify-between">
          <div>
            <div className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">
              Sự kiện & Hoạt động
            </div>
            <div className="text-2xl font-bold text-slate-900 mt-0.5 tabular-nums">
              {loading ? (
                <span className="inline-block h-7 w-10 rounded-md bg-[#F1F5F9] animate-pulse align-middle" />
              ) : (
                stats.eventsCount
              )}
            </div>
            <div className="text-[11px] text-slate-500 mt-0.5">Tích lũy Điểm rèn luyện</div>
          </div>
          <Calendar className="w-5 h-5 stroke-[1.5] text-slate-400" />
        </div>

        <div className="bg-white rounded-xl p-5 shadow-subtle flex items-center justify-between">
          <div>
            <div className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">
              Phòng trọ & Ở ghép
            </div>
            <div className="text-2xl font-bold text-slate-900 mt-0.5 tabular-nums">
              {loading ? (
                <span className="inline-block h-7 w-10 rounded-md bg-[#F1F5F9] animate-pulse align-middle" />
              ) : (
                stats.housingCount
              )}
            </div>
            <div className="text-[11px] text-slate-500 mt-0.5">Sinh viên đang tìm bạn</div>
          </div>
          <Home className="w-5 h-5 stroke-[1.5] text-slate-400" />
        </div>
      </div>

      {/* Asymmetric Bento Layout: 2/3 Content Feed, 1/3 Quick Hub */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        {/* Left Column (2/3): Latest Announcements & Upcoming Events */}
        <div className="lg:col-span-2 min-w-0 space-y-6">
          {/* Notifications Card */}
          <div className="bg-white rounded-xl p-6 shadow-subtle">
            <div className="flex items-center justify-between mb-4">
              <div className="text-sm font-bold text-slate-900 tracking-tight">
                Thông báo mới nhất
              </div>
              <Link
                href="/notifications"
                className="text-xs font-semibold text-slate-600 hover:text-slate-900 flex items-center gap-1 transition"
              >
                <span>Xem tất cả</span>
                <ArrowRight className="w-3.5 h-3.5" />
              </Link>
            </div>

            <div className="space-y-3">
              {latestNotices.isLoading ? (
                [1, 2, 3].map((k) => (
                  <div
                    key={k}
                    className="p-3 rounded-lg bg-[#F8FAFC] space-y-2 animate-pulse"
                  >
                    <div className="h-3 w-28 rounded bg-slate-200/70" />
                    <div className="h-3.5 w-3/4 rounded bg-slate-200/70" />
                  </div>
                ))
              ) : latestNotices.isError ? (
                <button type="button" className="text-sm font-medium text-[#086F73] underline"
                  onClick={() => void latestNotices.refetch()}>Không tải được thông báo. Thử lại</button>
              ) : notifications.length === 0 ? (
                <div className="py-6 text-center text-xs text-slate-400">
                  Chưa có thông báo nào.
                </div>
              ) : (
                notifications.map((n) => (
                  <Link
                    key={n.id}
                    href={campusNoticeHref(n.id)}
                    className="group relative flex items-center gap-3 rounded-lg p-3 transition hover:bg-[#EDF4F5]"
                  >
                    <AnnouncementThumbnail url={n.image_url} />
                    <div className="min-w-0 flex-1">
                      <div className="flex flex-wrap items-center gap-x-2 gap-y-1 pr-5 text-xs text-slate-600">
                        <span className="font-medium text-[#086F73]">{announcementCategoryLabel(n.category)}</span>
                        <time dateTime={n.published_at} className="tabular-nums">
                          {new Date(n.published_at).toLocaleDateString("vi-VN", { timeZone: "Asia/Ho_Chi_Minh" })}
                        </time>
                      </div>
                      <h3 className="mt-1 break-words text-sm font-semibold text-slate-900">{n.title}</h3>
                      {n.summary && <p className="mt-1 line-clamp-2 break-words text-xs text-slate-600">{n.summary}</p>}
                    </div>
                    {n.is_pinned && (
                      <Pin aria-label="Đã ghim" role="img"
                        className="absolute right-3 top-3 h-4 w-4 rotate-45 text-[#086F73] drop-shadow-sm" />
                    )}
                  </Link>
                ))
              )}
            </div>
          </div>

          {/* Upcoming Events Card */}
          <div className="bg-white rounded-xl p-6 shadow-subtle">
            <div className="flex items-center justify-between mb-4">
              <div className="text-sm font-bold text-slate-900 tracking-tight">
                Sự kiện sắp diễn ra
              </div>
              <Link
                href="/events"
                className="text-xs font-semibold text-slate-600 hover:text-slate-900 flex items-center gap-1 transition"
              >
                <span>Xem lịch</span>
                <ArrowRight className="w-3.5 h-3.5" />
              </Link>
            </div>

            <div className="space-y-3">
              {loading ? (
                [1, 2].map((k) => (
                  <div
                    key={k}
                    className="flex items-center gap-3 p-3 rounded-lg bg-[#F8FAFC] animate-pulse"
                  >
                    <div className="h-10 w-10 rounded-lg bg-slate-200/70 shrink-0" />
                    <div className="flex-1 space-y-2">
                      <div className="h-3.5 w-2/3 rounded bg-slate-200/70" />
                      <div className="h-3 w-1/2 rounded bg-slate-200/70" />
                    </div>
                  </div>
                ))
              ) : events.length === 0 ? (
                <div className="py-6 text-center text-xs text-slate-400">
                  Chưa có sự kiện nào.
                </div>
              ) : (
                events.map((e) => (
                  <Link
                    key={e.id}
                    href={`/events/${e.id}`}
                    className="flex items-center gap-3 p-3 rounded-lg hover:bg-[#F8FAFC] transition group"
                  >
                    {e.banner_url ? (
                      <Image
                        src={e.banner_url}
                        alt={e.title}
                        width={40}
                        height={40}
                        unoptimized
                        className="h-10 w-10 rounded-lg object-cover shrink-0"
                      />
                    ) : (
                      <div className="h-10 w-10 rounded-lg bg-slate-900 flex items-center justify-center shrink-0">
                        <Calendar className="w-4 h-4 text-white/70 stroke-[1.5]" />
                      </div>
                    )}
                    <div className="min-w-0 flex-1">
                      <div className="flex items-center justify-between gap-2 mb-1">
                        <div className="text-xs font-semibold text-slate-800 group-hover:text-slate-900 line-clamp-1">
                          {e.title}
                        </div>
                        <span className="text-[10px] font-semibold text-emerald-700 bg-emerald-50 px-1.5 py-0.5 rounded shrink-0 tabular-nums">
                          +{e.points || 0} ĐRL
                        </span>
                      </div>
                      <div className="flex items-center gap-2 text-[11px] text-slate-400 min-w-0">
                        <span suppressHydrationWarning className="shrink-0 tabular-nums">
                          {new Date(e.start_at).toLocaleDateString("vi-VN")}
                        </span>
                        <span className="shrink-0">·</span>
                        <span className="flex items-center gap-1 truncate min-w-0">
                          <MapPin className="w-3 h-3 shrink-0" />
                          <span className="truncate">
                            {e.campus} - {e.location}
                          </span>
                        </span>
                      </div>
                    </div>
                  </Link>
                ))
              )}
            </div>
          </div>
        </div>

        {/* Right Column (1/3): Housing Feed & Campus Shortcuts */}
        <div className="min-w-0 space-y-6">
          {/* Housing Posts Widget */}
          <div className="bg-white rounded-xl p-6 shadow-subtle">
            <div className="flex items-center justify-between mb-4">
              <div className="text-sm font-bold text-slate-900 tracking-tight">
                Tìm trọ & Ở ghép
              </div>
              <Link
                href="/housing"
                className="text-xs font-semibold text-slate-600 hover:text-slate-900 flex items-center gap-1 transition"
              >
                <span>Tất cả</span>
                <ArrowRight className="w-3.5 h-3.5" />
              </Link>
            </div>

            <div className="space-y-3">
              {loading ? (
                [1, 2, 3].map((k) => (
                  <div
                    key={k}
                    className="p-3 rounded-lg bg-[#F8FAFC] space-y-2 animate-pulse"
                  >
                    <div className="flex items-center justify-between">
                      <div className="h-3 w-16 rounded bg-slate-200/70" />
                      <div className="h-3 w-20 rounded bg-slate-200/70" />
                    </div>
                    <div className="h-3.5 w-4/5 rounded bg-slate-200/70" />
                  </div>
                ))
              ) : housing.length === 0 ? (
                <div className="py-6 text-center text-xs text-slate-400">
                  Chưa có tin trọ nào.
                </div>
              ) : (
                housing.map((h) => (
                  <Link href={`/housing/${h.id}`} key={h.id} className="block p-3 rounded-lg bg-[#F8FAFC] hover:bg-slate-100">
                    <div className="flex items-center justify-between text-[10px] text-slate-500 mb-1">
                      <span className="font-semibold text-slate-700 uppercase">
                        {h.campus ? h.campus.replace(/_/g, " ") : "UTH"}
                      </span>
                      <span className="font-bold text-emerald-700 tabular-nums">
                        {new Intl.NumberFormat("vi-VN").format(h.monthly_rent_vnd || h.price || 0)} đ
                      </span>
                    </div>
                    <div className="text-xs font-medium text-slate-800 line-clamp-1">
                      {h.title}
                    </div>
                  </Link>
                ))
              )}
            </div>
          </div>

          {/* Campus Directory Card */}
          <div className="bg-white rounded-xl p-6 shadow-subtle">
            <div className="flex items-center gap-2 text-sm font-bold text-slate-900 mb-3">
              <Building2 className="w-4 h-4 stroke-[1.5] text-slate-500" />
              <span>Cơ sở Đào tạo UTH</span>
            </div>
            <div className="space-y-2 text-xs text-slate-600">
              <div className="p-2.5 rounded-lg bg-[#F8FAFC]">
                <div className="font-semibold text-slate-800">Cơ sở 1 (Trụ sở chính)</div>
                <div className="text-[11px] text-slate-500 mt-0.5">Số 2 Võ Oanh, P. Thạnh Mỹ Tây</div>
              </div>
              <div className="p-2.5 rounded-lg bg-[#F8FAFC]">
                <div className="font-semibold text-slate-800">Cơ sở 2 (Thực hành & KTX)</div>
                <div className="text-[11px] text-slate-500 mt-0.5">Số 10 đường số 12, P. An Khánh</div>
              </div>
              <div className="p-2.5 rounded-lg bg-[#F8FAFC]">
                <div className="font-semibold text-slate-800">Cơ sở 3 (Khuôn viên mới)</div>
                <div className="text-[11px] text-slate-500 mt-0.5">Số 70 Tô Ký, P. Trung Mỹ Tây (Q.12 cũ)</div>
              </div>
            </div>
          </div>
        </div>
      </div>
    </PortalLayout>
  );
}

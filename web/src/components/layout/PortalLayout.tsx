"use client";

import React, { useState, useEffect } from "react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { useGetIdentity } from "@refinedev/core";
import { useQuery } from "@tanstack/react-query";
import Image from "next/image";
import {
  Bell,
  Shield,
  Menu,
  X,
  ChevronRight,
} from "lucide-react";
import type { AppUserIdentity } from "@/providers/auth-provider";
import { AppSidebar } from "@/components/layout/AppSidebar";
import { StudentAssistantChat } from "@/components/assistant/StudentAssistantChat";
import { normalizeRole, ROLE_META } from "@/utils/roles";
import { loadUnreadNotificationCount, notificationBadgeKey, useNotificationAccount } from "@/utils/portal-notifications";

export const PortalLayout: React.FC<{ children: React.ReactNode }> = ({
  children,
}) => {
  const pathname = usePathname();
  const [mounted, setMounted] = useState(false);
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const { data: user, isLoading } = useGetIdentity<AppUserIdentity>();
  const notificationAccount = useNotificationAccount() ?? null;
  const unread = useQuery({
    queryKey: notificationBadgeKey(notificationAccount),
    enabled: notificationAccount !== null,
    queryFn: ({ signal }) => notificationAccount
      ? loadUnreadNotificationCount(notificationAccount, signal)
      : Promise.resolve(0),
    refetchOnMount: "always",
    refetchOnWindowFocus: "always",
    refetchInterval: 30_000,
  });
  const unreadCount = notificationAccount && unread.isSuccess ? unread.data : 0;
  const notificationLabel = unreadCount > 0 ? `Thông báo, ${unreadCount} chưa đọc` : "Thông báo";

  useEffect(() => {
    setMounted(true);
  }, []);

  // Close mobile drawer on route change
  useEffect(() => {
    setMobileMenuOpen(false);
  }, [pathname]);

  const role = user ? normalizeRole(user.role) : null;
  const roleMeta = role ? ROLE_META[role] : null;

  const getPageTitle = () => {
    if (pathname === "/") return "Tổng quan học tập & đời sống";
    if (pathname.startsWith("/notifications")) return "Thông báo";
    if (pathname.startsWith("/events")) return "Sự kiện & Điểm rèn luyện";
    if (pathname.startsWith("/housing")) return "Ghép trọ & Ký túc xá";
    if (pathname.startsWith("/books")) return "Chợ sách giáo trình sinh viên";
    if (pathname.startsWith("/campuses")) return "Cơ sở đào tạo & Danh bạ";
    if (pathname.startsWith("/settings/security")) return "Bảo mật & Quản lý phiên";
    return "Cổng Thông Tin Sinh Viên";
  };

  return (
    <div className="min-h-screen w-full max-w-full overflow-x-clip bg-[#F8FAFC] flex font-sans text-slate-900">
      {/* Desktop Sidebar Rail */}
      <div className="hidden lg:block shrink-0">
        <AppSidebar />
      </div>

      {/* Mobile Backdrop & Drawer */}
      {mobileMenuOpen && (
        <div className="fixed inset-0 z-50 flex lg:hidden">
          <div
            className="fixed inset-0 bg-slate-900/40 backdrop-blur-sm transition-opacity"
            onClick={() => setMobileMenuOpen(false)}
          />
          <div className="relative z-50 flex flex-col w-[280px] max-w-full bg-white shadow-ambient">
            <div className="flex items-center justify-between px-4 py-3.5 bg-[#F8FAFC]">
              <div className="flex items-center gap-2">
                <Image src="/icon-uth.png" alt="" width={32} height={32} className="h-8 w-8 rounded-lg object-contain" />
                <span className="text-sm font-bold text-slate-900 tracking-tight">
                  UTH Connect
                </span>
              </div>
              <button
                type="button"
                onClick={() => setMobileMenuOpen(false)}
                aria-label="Đóng menu điều hướng"
                className="h-8 w-8 rounded-lg flex items-center justify-center text-slate-500 hover:bg-slate-200/70 transition"
              >
                <X className="h-4 w-4 stroke-[1.75]" />
              </button>
            </div>
            <div className="flex-1 overflow-y-auto">
              <AppSidebar />
            </div>
          </div>
        </div>
      )}

      {/* Main Content Area */}
      <div className="flex-1 flex flex-col min-w-0 max-w-full min-h-screen">
        {/* Top Header Bar (Tonal Layering + Ambient Shadow, zero border/overflow) */}
        <header className="sticky top-0 z-30 h-14 w-full bg-white/95 backdrop-blur px-4 sm:px-6 lg:px-6 xl:px-8 flex items-center justify-between gap-3 shadow-ambient">
          <div className="flex items-center gap-2.5 min-w-0 flex-1">
            {/* Mobile Hamburger Button */}
            <button
              type="button"
              onClick={() => setMobileMenuOpen(true)}
              className="lg:hidden flex h-8 w-8 shrink-0 items-center justify-center rounded-lg text-slate-600 hover:bg-slate-100 transition"
              aria-label="Mở menu điều hướng"
            >
              <Menu className="h-5 w-5 stroke-[1.75]" />
            </button>

            <Link href="/" aria-label="UTH Connect, về trang chủ" className="flex shrink-0 items-center gap-2 rounded-md focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#086F73]">
              <Image src="/icon-uth.png" alt="" width={32} height={32} className="h-8 w-8 rounded-lg object-contain" priority />
              <span className="hidden text-sm font-bold tracking-tight text-slate-800 sm:inline">UTH Connect</span>
            </Link>
            {/* Page title */}
            <div className="flex items-center gap-2 text-xs min-w-0">
              <ChevronRight className="h-3 w-3 text-slate-300 shrink-0" />
              <h1 className="font-semibold text-slate-900 text-xs sm:text-sm tracking-tight truncate min-w-0">
                {getPageTitle()}
              </h1>
            </div>
          </div>

          {/* Right Action Icons & User Badge */}
          <div className="flex items-center gap-2 sm:gap-2.5 shrink-0">
            {mounted &&
              !isLoading &&
              user &&
              roleMeta?.workspaceHref &&
              roleMeta.workspaceLabel && (
                <Link
                  href={roleMeta.workspaceHref}
                  className={`inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg text-xs font-semibold whitespace-nowrap shrink-0 transition active:scale-[0.98] ${roleMeta?.badgeClass ?? ""}`}
                >
                  <Shield className="w-3.5 h-3.5 stroke-[1.75] shrink-0" />
                  <span className="hidden xl:inline">
                    {roleMeta.workspaceLabel}
                  </span>
                </Link>
              )}

            <Link
              href="/notifications"
              className="relative flex h-8 w-8 shrink-0 items-center justify-center rounded-lg text-slate-500 hover:bg-[#F1F5F9] hover:text-slate-900 transition"
              aria-label={notificationLabel}
              title={notificationLabel}
            >
              <Bell aria-hidden="true" className="h-4 w-4 stroke-[1.75]" />
              {unreadCount > 0 && (
                <span aria-hidden="true" className="absolute -right-1 -top-1 min-w-4 rounded-full bg-[#0F5FC2] px-0.5 text-center text-[10px] font-semibold leading-4 text-white tabular-nums">
                  {unreadCount > 99 ? "99+" : unreadCount}
                </span>
              )}
            </Link>

            {!mounted || isLoading ? (
              <div className="w-16 h-7 rounded-lg bg-slate-100 animate-pulse shrink-0" />
            ) : user ? (
              <div className="flex items-center gap-2 shrink-0">
                <div className="text-right hidden sm:block max-w-[140px]">
                  <div className="text-xs font-semibold text-slate-900 leading-tight truncate">
                    {user.name}
                  </div>
                  <div className="text-[10px] text-slate-500 leading-tight truncate">
                    {roleMeta?.shortLabel ?? "Tài khoản"}
                  </div>
                </div>
                <Link href="/settings/security" aria-label={`Tài khoản ${user.name || "người dùng"}`} title="Tài khoản" className="relative flex h-11 w-11 shrink-0 items-center justify-center overflow-hidden rounded-full bg-[#E0F7F8] text-sm font-bold text-[#064E51] ring-1 ring-[#086F73]/20 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#086F73]">
                  <span aria-hidden="true">{user.name ? user.name.charAt(0).toUpperCase() : "U"}</span>
                  {user.avatar && <Image key={user.avatar} src={user.avatar} alt="" width={44} height={44} unoptimized onError={(event) => { event.currentTarget.style.display = "none"; }} className="absolute inset-0 h-full w-full object-cover" />}
                </Link>
              </div>
            ) : (
              <Link
                href="/login"
                className="inline-flex items-center px-3 py-1.5 bg-slate-900 text-white rounded-lg text-xs font-semibold whitespace-nowrap shrink-0 hover:bg-slate-800 transition active:scale-[0.98]"
              >
                Đăng nhập
              </Link>
            )}
          </div>
        </header>

        {/* Dynamic Page Children Content */}
        <main className="flex-1 min-w-0 w-full p-4 sm:p-6 lg:p-6 xl:p-8">
          {children}
        </main>
      </div>
      <StudentAssistantChat />
    </div>
  );
};

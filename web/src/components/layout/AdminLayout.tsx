"use client";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { useGetIdentity, useLogout } from "@refinedev/core";
import {
  LayoutDashboard,
  Users,
  Home,
  BookOpen,
  Bell,
  Calendar,
  FileSpreadsheet,
  Wrench,
  LogOut,
  ExternalLink,
  Lock,
  Menu,
  X,
} from "lucide-react";
import type { AppUserIdentity } from "@/providers/auth-provider";
import { AdminGuard } from "@/components/auth/AdminGuard";
import { announcementsPath } from "@/utils/announcement-access";
import { normalizeRole, ROLE_META } from "@/utils/roles";

export const AdminLayout: React.FC<{
  children: React.ReactNode;
  allowAnnouncementStaff?: boolean;
  allowEventOrganizer?: boolean;
}> = ({
  children,
  allowAnnouncementStaff = false,
  allowEventOrganizer = false,
}) => {
  const pathname = usePathname();
  const cleanPath = (pathname ?? "").replace(/\/+$/, "") || "/";
  const { data: user } = useGetIdentity<AppUserIdentity>();
  const { mutate: logout } = useLogout();
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);

  const role = normalizeRole(user?.role);
  const isAdmin = role === "admin";
  const isOrganizer = role === "organizer";
  const roleMeta = ROLE_META[role];

  const deskTitle = isAdmin
    ? "UTH Admin Console"
    : isOrganizer
    ? "UTH Organizer Desk"
    : "UTH Lecturer Desk";
  const deskSubtitle = isAdmin
    ? "Quản trị Toàn quyền"
    : isOrganizer
    ? "Sự kiện & Điểm danh QR"
    : "Phát hành Thông báo";
  const sidebarSectionLabel = isAdmin
    ? "Quản trị hệ thống"
    : isOrganizer
    ? "Ban tổ chức"
    : "Giảng viên";

  useEffect(() => {
    setMobileMenuOpen(false);
  }, [cleanPath]);

  useEffect(() => {
    if (!mobileMenuOpen) return;
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") {
        setMobileMenuOpen(false);
      }
    };
    window.addEventListener("keydown", handleKeyDown);
    return () => window.removeEventListener("keydown", handleKeyDown);
  }, [mobileMenuOpen]);

  const navItems = [
    {
      name: "Tổng quan Quản trị",
      href: "/admin",
      icon: LayoutDashboard,
    },
    {
      name: "Thành viên & RBAC",
      href: "/admin/users",
      icon: Users,
    },
    {
      name: "Kiểm duyệt Tin trọ",
      href: "/admin/moderation",
      icon: Home,
    },
    {
      name: "Quản lý Sự kiện",
      href: "/admin/events",
      icon: Calendar,
    },
    {
      name: "Quản lý Chợ sách",
      href: "/admin/books",
      icon: BookOpen,
    },
    {
      name: "Soạn thảo Thông báo",
      href: announcementsPath,
      icon: Bell,
    },
    {
      name: "Báo cáo sự cố",
      href: "/admin/incidents",
      icon: Wrench,
    },
    {
      name: "Xuất Báo cáo & Thống kê",
      href: "/admin/reports",
      icon: FileSpreadsheet,
    },
  ];

  const visibleNavItems = navItems.filter((item) => {
    if (isAdmin) return true;
    if (isOrganizer) return item.href === "/admin/events";
    if (role === "lecturer") return item.href === announcementsPath;
    return false;
  });

  const renderNav = (onItemClick?: () => void) => (
    <div>
      <div className="text-[11px] font-semibold uppercase tracking-wider text-slate-400 px-3 py-2 mb-1">
        {sidebarSectionLabel}
      </div>
      <nav className="space-y-1">
        {visibleNavItems.map((item) => {
          const isActive = cleanPath === item.href;
          const Icon = item.icon;
          return (
            <Link
              key={item.href}
              href={item.href}
              onClick={onItemClick}
              className={`flex items-center gap-2.5 px-3 py-2 rounded-lg text-xs font-medium transition active:scale-[0.98] ${
                isActive
                  ? "bg-slate-900 text-white"
                  : "text-slate-600 hover:bg-slate-100 hover:text-slate-900"
              }`}
            >
              <Icon
                className={`w-4 h-4 stroke-[1.5] shrink-0 ${
                  isActive ? "text-white" : "text-slate-400"
                }`}
              />
              <span>{item.name}</span>
            </Link>
          );
        })}
      </nav>
    </div>
  );

  const securityNoticeCard = (
    <div className="p-3 bg-[#F8FAFC] rounded-lg">
      <div className="flex items-center gap-1.5 text-[11px] font-semibold text-slate-800 mb-0.5">
        <Lock className="w-3.5 h-3.5 stroke-[1.5] text-slate-500 shrink-0" />
        <span>Bảo mật RLS Cấp cao</span>
      </div>
      <div className="text-[11px] text-slate-500 leading-normal">
        Tất cả các thao tác tại trang này được ghi log và kiểm soát bằng Supabase RLS.
      </div>
    </div>
  );

  return (
    <AdminGuard
      allowAnnouncementStaff={allowAnnouncementStaff}
      allowEventOrganizer={allowEventOrganizer}
    >
      <div className="min-h-screen w-full max-w-full overflow-x-clip bg-[#F8FAFC] flex flex-col font-sans">
        {/* Top Header */}
        <header className="sticky top-0 z-30 h-14 bg-white px-3 sm:px-6 flex items-center justify-between gap-2 shadow-subtle">
          <div className="flex items-center gap-2 sm:gap-3 min-w-0">
            <button
              type="button"
              onClick={() => setMobileMenuOpen(true)}
              aria-label="Mở menu điều hướng"
              aria-expanded={mobileMenuOpen}
              className="lg:hidden flex h-8 w-8 shrink-0 items-center justify-center rounded-lg text-slate-600 hover:bg-slate-100 transition"
            >
              <Menu className="w-5 h-5 stroke-[1.75]" />
            </button>
            <span className="text-[11px] sm:text-xs font-bold tracking-wider uppercase text-slate-900 truncate">
              {deskTitle}
            </span>
            <span className="hidden sm:inline text-slate-300">/</span>
            <span className="hidden sm:inline text-xs text-slate-500 font-medium truncate">
              {deskSubtitle}
            </span>
          </div>

          <div className="flex items-center gap-2 sm:gap-3 shrink-0">
            <Link
              href="/"
              title="Xem Cổng Sinh viên"
              aria-label="Xem Cổng Sinh viên"
              className="inline-flex items-center gap-1.5 px-2 py-1.5 rounded-lg text-xs text-slate-600 hover:text-slate-900 hover:bg-slate-100 font-medium transition"
            >
              <span className="hidden md:inline">Xem Cổng Sinh viên</span>
              <ExternalLink className="w-3.5 h-3.5 stroke-[1.5]" />
            </Link>

            <div className="hidden sm:block h-4 w-[1px] bg-slate-200" />

            <div className="flex items-center gap-1.5 sm:gap-2">
              <span className="hidden md:inline text-xs font-semibold text-slate-800 max-w-[180px] truncate">
                {user?.email}
              </span>
              <span className={`px-2 py-0.5 rounded text-[10px] font-semibold whitespace-nowrap ${roleMeta.badgeClass}`}>
                {roleMeta.shortLabel}
              </span>
              <button
                type="button"
                onClick={() => logout()}
                title="Đăng xuất"
                aria-label="Đăng xuất"
                className="p-1.5 text-slate-500 hover:text-slate-900 hover:bg-slate-100 rounded-lg transition shrink-0"
              >
                <LogOut className="w-4 h-4 stroke-[1.5]" />
              </button>
            </div>
          </div>
        </header>

        {/* Mobile Drawer */}
        {mobileMenuOpen && (
          <div className="fixed inset-0 z-50 flex lg:hidden">
            <div
              className="fixed inset-0 bg-slate-900/40 backdrop-blur-sm"
              onClick={() => setMobileMenuOpen(false)}
            />
            <div
              role="dialog"
              aria-modal="true"
              aria-label="Menu quản trị"
              className="relative z-50 flex flex-col w-[272px] max-w-[85vw] bg-white shadow-ambient"
            >
              <div className="flex items-center justify-between gap-2 px-4 py-3.5 bg-[#F8FAFC]">
                <div className="min-w-0">
                  <div className="text-xs font-bold tracking-wider uppercase text-slate-900 truncate">
                    {deskTitle}
                  </div>
                  <div className="text-[11px] text-slate-500 font-medium truncate">
                    {deskSubtitle}
                  </div>
                </div>
                <button
                  type="button"
                  onClick={() => setMobileMenuOpen(false)}
                  aria-label="Đóng menu điều hướng"
                  className="h-8 w-8 rounded-lg flex items-center justify-center text-slate-500 hover:bg-slate-200/70 hover:text-slate-900 transition shrink-0"
                >
                  <X className="w-4 h-4 stroke-[1.75]" />
                </button>
              </div>

              <div className="flex-1 overflow-y-auto p-4 flex flex-col justify-between gap-4">
                {renderNav(() => setMobileMenuOpen(false))}

                <div className="space-y-3">
                  <div className="p-3 bg-[#F8FAFC] rounded-lg space-y-1.5">
                    <div className="text-[11px] font-semibold text-slate-800 truncate">
                      {user?.email || "Tài khoản đang đăng nhập"}
                    </div>
                    <div>
                      <span className={`inline-block px-2 py-0.5 rounded text-[10px] font-semibold ${roleMeta.badgeClass}`}>
                        {roleMeta.shortLabel}
                      </span>
                    </div>
                    <Link
                      href="/"
                      onClick={() => setMobileMenuOpen(false)}
                      className="inline-flex items-center gap-1.5 text-xs text-slate-600 hover:text-slate-900 font-medium pt-1 transition"
                    >
                      <span>Xem Cổng Sinh viên</span>
                      <ExternalLink className="w-3.5 h-3.5 stroke-[1.5]" />
                    </Link>
                  </div>

                  {securityNoticeCard}
                </div>
              </div>
            </div>
          </div>
        )}

        {/* Body Layout */}
        <div className="flex flex-1 min-w-0 max-w-full">
          {/* Admin Sidebar */}
          <aside className="hidden lg:flex w-60 bg-white p-4 shrink-0 flex-col justify-between shadow-subtle">
            {renderNav()}
            {securityNoticeCard}
          </aside>

          {/* Main Admin Content */}
          <main className="flex-1 min-w-0 p-4 sm:p-6 lg:p-8 max-w-7xl mx-auto w-full">
            {children}
          </main>
        </div>
      </div>
    </AdminGuard>
  );
};

"use client";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { AdminLayout } from "@/components/layout/AdminLayout";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import {
  Users,
  ShieldCheck,
  Calendar,
  Home,
  BookOpen,
  Bell,
  ArrowRight,
  UserCheck,
  AlertCircle,
  FileSpreadsheet,
} from "lucide-react";

export default function AdminDashboardPage() {
  const [stats, setStats] = useState({
    totalUsers: 0,
    students: 0,
    organizers: 0,
    lecturers: 0,
    admins: 0,
    verifiedStudents: 0,
    events: 0,
    housing: 0,
    books: 0,
    notifications: 0,
  });

  useEffect(() => {
    let isMounted = true;

    async function loadStats() {
      const [
        { count: totalU },
        { count: verifiedS },
        { count: evtCount },
        { count: notifCount },
        { count: houseCount },
        { count: bookCount },
        { count: studentCount },
        { count: organizerCount },
        { count: lecCount },
        { count: adminCount },
      ] = await Promise.all([
        supabaseBrowserClient.from("profiles").select("*", { count: "exact", head: true }),
        supabaseBrowserClient.from("profiles").select("*", { count: "exact", head: true }).eq("student_id_verified", true),
        supabaseBrowserClient.from("events").select("*", { count: "exact", head: true }),
        supabaseBrowserClient.from("notifications").select("*", { count: "exact", head: true }),
        supabaseBrowserClient.from("housing_posts").select("*", { count: "exact", head: true }),
        supabaseBrowserClient.from("book_listings").select("*", { count: "exact", head: true }),
        supabaseBrowserClient.from("profiles").select("*", { count: "exact", head: true }).eq("role", "student"),
        supabaseBrowserClient.from("profiles").select("*", { count: "exact", head: true }).eq("role", "organizer"),
        supabaseBrowserClient.from("profiles").select("*", { count: "exact", head: true }).eq("role", "lecturer"),
        supabaseBrowserClient.from("profiles").select("*", { count: "exact", head: true }).eq("role", "admin"),
      ]);

      if (!isMounted) return;

      setStats({
        totalUsers: totalU || 0,
        students: studentCount || 0,
        organizers: organizerCount || 0,
        lecturers: lecCount || 0,
        admins: adminCount || 0,
        verifiedStudents: verifiedS || 0,
        events: evtCount || 0,
        housing: houseCount || 0,
        books: bookCount || 0,
        notifications: notifCount || 0,
      });
    }

    loadStats();

    return () => {
      isMounted = false;
    };
  }, []);

  return (
    <AdminLayout>
      <div className="flex items-center justify-between mb-6">
        <div>
          <h1 className="text-xl font-bold text-slate-900 tracking-tight">
            Bảng Điều Khiển Quản Trị Hệ Thống
          </h1>
          <p className="text-xs text-slate-500 mt-0.5">
            Giám sát tài khoản, phân quyền RBAC và kiểm duyệt dữ liệu toàn trường UTH
          </p>
        </div>

        <div className="flex items-center gap-2">
          <Link
            href="/admin/reports"
            className="inline-flex items-center gap-1.5 px-3 py-2 bg-white text-slate-700 rounded-lg text-xs font-semibold shadow-subtle hover:bg-slate-50 transition active:scale-[0.98]"
          >
            <FileSpreadsheet className="w-3.5 h-3.5 stroke-[1.5]" />
            <span>Xuất Báo Cáo</span>
          </Link>
          <Link
            href="/admin/users"
            className="inline-flex items-center gap-1.5 px-3 py-2 bg-slate-900 text-white rounded-lg text-xs font-semibold hover:bg-slate-800 transition active:scale-[0.98]"
          >
            <Users className="w-3.5 h-3.5 stroke-[1.5]" />
            <span>Quản lý Phân quyền</span>
          </Link>
        </div>
      </div>

      {/* KPI Tonal Grid (No borders, high density tabular nums) */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4 mb-6">
        <div className="bg-white rounded-xl p-5 shadow-subtle">
          <div className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">
            Tổng tài khoản
          </div>
          <div className="text-2xl font-bold text-slate-900 mt-1 tabular-nums">
            {stats.totalUsers}
          </div>
          <div className="text-[11px] text-slate-500 mt-1">Đồng bộ qua Supabase Auth</div>
        </div>

        <div className="bg-white rounded-xl p-5 shadow-subtle">
          <div className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">
            MSSV đã duyệt
          </div>
          <div className="text-2xl font-bold text-emerald-700 mt-1 tabular-nums">
            {stats.verifiedStudents}
          </div>
          <div className="text-[11px] text-slate-500 mt-1">Đủ điều kiện cấp Vé QR</div>
        </div>

        <div className="bg-white rounded-xl p-5 shadow-subtle">
          <div className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">
            Ban tổ chức (BTC)
          </div>
          <div className="text-2xl font-bold text-amber-700 mt-1 tabular-nums">
            {stats.organizers}
          </div>
          <div className="text-[11px] text-slate-500 mt-1">Tạo sự kiện &amp; quét QR</div>
        </div>

        <div className="bg-white rounded-xl p-5 shadow-subtle">
          <div className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">
            Giảng viên
          </div>
          <div className="text-2xl font-bold text-sky-700 mt-1 tabular-nums">
            {stats.lecturers}
          </div>
          <div className="text-[11px] text-slate-500 mt-1">Phát hành thông báo</div>
        </div>
      </div>

      <div className="grid grid-cols-1 sm:grid-cols-3 gap-4 mb-6">
        <div className="bg-white rounded-xl p-5 shadow-subtle">
          <div className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">
            Sinh viên / Admin
          </div>
          <div className="text-xl font-bold text-slate-900 mt-1 tabular-nums">
            {stats.students} SV · {stats.admins} Admin
          </div>
          <div className="text-[11px] text-slate-500 mt-1">Phân tách 4 vai trò RBAC</div>
        </div>

        <div className="bg-white rounded-xl p-5 shadow-subtle">
          <div className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">
            Sự kiện / Thông báo
          </div>
          <div className="text-xl font-bold text-slate-900 mt-1 tabular-nums">
            {stats.events} SK · {stats.notifications} TB
          </div>
          <div className="text-[11px] text-slate-500 mt-1">Hoạt động toàn trường</div>
        </div>

        <div className="bg-white rounded-xl p-5 shadow-subtle">
          <div className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">
            Tin trọ sinh viên
          </div>
          <div className="text-xl font-bold text-slate-900 mt-1 tabular-nums">
            {stats.housing}
          </div>
          <div className="text-[11px] text-slate-500 mt-1">Cần theo dõi & kiểm duyệt</div>
        </div>
      </div>

      {/* Bento Modules Grid */}
      <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-4 gap-5">
        {/* Module 1: Phân quyền */}
        <div className="bg-white rounded-xl p-5 shadow-subtle flex flex-col justify-between">
          <div>
            <div className="flex items-center gap-2 mb-2">
              <Users className="w-4 h-4 stroke-[1.5] text-slate-600" />
              <h3 className="text-sm font-bold text-slate-900">
                Phân Quyền RBAC
              </h3>
            </div>
            <p className="text-xs text-slate-500 leading-relaxed mb-4">
              Thay đổi vai trò người dùng giữa Sinh viên, Ban tổ chức, Giảng viên và Admin. Phê duyệt mã số sinh viên cấp thẻ.
            </p>
          </div>
          <Link
            href="/admin/users"
            className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-900 hover:text-blue-600 transition"
          >
            <span>Mở danh sách người dùng</span>
            <ArrowRight className="w-3.5 h-3.5" />
          </Link>
        </div>

        {/* Module 2: Kiểm duyệt tin trọ */}
        <div className="bg-white rounded-xl p-5 shadow-subtle flex flex-col justify-between">
          <div>
            <div className="flex items-center gap-2 mb-2">
              <Home className="w-4 h-4 stroke-[1.5] text-slate-600" />
              <h3 className="text-sm font-bold text-slate-900">
                Kiểm Duyệt Ghép Trọ
              </h3>
            </div>
            <p className="text-xs text-slate-500 leading-relaxed mb-4">
              Rà soát nội dung bài đăng tìm bạn ở ghép và phòng trọ của sinh viên gần các cơ sở UTH.
            </p>
          </div>
          <Link
            href="/admin/moderation"
            className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-900 hover:text-blue-600 transition"
          >
            <span>Quản lý bài đăng trọ ({stats.housing})</span>
            <ArrowRight className="w-3.5 h-3.5" />
          </Link>
        </div>

        {/* Module 3: Chợ sách giáo trình */}
        <div className="bg-white rounded-xl p-5 shadow-subtle flex flex-col justify-between">
          <div>
            <div className="flex items-center gap-2 mb-2">
              <BookOpen className="w-4 h-4 stroke-[1.5] text-slate-600" />
              <h3 className="text-sm font-bold text-slate-900">
                Chợ Sách Giáo Trình
              </h3>
            </div>
            <p className="text-xs text-slate-500 leading-relaxed mb-4">
              Giám sát toàn bộ tin mua bán, trao đổi sách giáo trình và tài liệu học tập của sinh viên.
            </p>
          </div>
          <Link
            href="/admin/books"
            className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-900 hover:text-blue-600 transition"
          >
            <span>Quản lý chợ sách ({stats.books})</span>
            <ArrowRight className="w-3.5 h-3.5" />
          </Link>
        </div>

        {/* Module 4: Soạn thảo thông báo trường */}
        <div className="bg-white rounded-xl p-5 shadow-subtle flex flex-col justify-between">
          <div>
            <div className="flex items-center gap-2 mb-2">
              <Bell className="w-4 h-4 stroke-[1.5] text-slate-600" />
              <h3 className="text-sm font-bold text-slate-900">
                Thông Báo Trường
              </h3>
            </div>
            <p className="text-xs text-slate-500 leading-relaxed mb-4">
              Phát hành các thông báo khẩn cấp, khảo thí, đào tạo và học phí tới sinh viên và giảng viên.
            </p>
          </div>
          <Link
            href="/admin/announcements"
            className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-900 hover:text-blue-600 transition"
          >
            <span>Soạn thảo thông báo</span>
            <ArrowRight className="w-3.5 h-3.5" />
          </Link>
        </div>
      </div>
    </AdminLayout>
  );
}

"use client";

import Link from "next/link";
import { useGetIdentity } from "@refinedev/core";
import { PortalLayout } from "@/components/layout/PortalLayout";
import { LostFoundForm } from "@/components/lost-found/LostFoundForm";
import type { AppUserIdentity } from "@/providers/auth-provider";

export default function CreateLostFoundPage() {
  const { data: user, isLoading } = useGetIdentity<AppUserIdentity>();
  if (isLoading) return <PortalLayout><p role="status" className="py-12 text-center">Đang xác thực tài khoản…</p></PortalLayout>;
  if (!(user?.role === "admin" || user?.role === "organizer" || (user?.role === "student" && user.studentIdVerified))) return <PortalLayout><div className="mx-auto max-w-xl p-6 text-center"><h1 className="text-xl font-semibold">Cần tài khoản UTH đã xác minh</h1><p className="mt-2 text-sm text-slate-600">Đăng nhập bằng tài khoản sinh viên UTH đã xác minh MSSV để đăng tin.</p><Link href="/login?redirect=%2Flost-found%2Fcreate" className="mt-3 inline-flex min-h-11 items-center font-semibold text-[#086F73] underline">Đăng nhập</Link></div></PortalLayout>;
  return <LostFoundForm userId={user.id}/>;
}

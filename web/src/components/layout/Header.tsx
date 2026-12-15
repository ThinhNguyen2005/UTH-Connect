"use client";

import React from "react";
import Image from "next/image";
import { useGetIdentity, useLogout } from "@refinedev/core";
import { LogOut, ShieldCheck, GraduationCap, School, Calendar } from "lucide-react";
import type { AppUserIdentity } from "@/providers/auth-provider";

export const Header: React.FC = () => {
  const { data: user } = useGetIdentity<AppUserIdentity>();
  const { mutate: logout } = useLogout();

  const getRoleBadge = (role?: string) => {
    switch (role) {
      case "admin":
        return (
          <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-md text-xs font-semibold bg-red-50 text-red-700">
            <ShieldCheck className="w-3.5 h-3.5 stroke-[1.75]" />
            Quản trị viên (Admin)
          </span>
        );
      case "lecturer":
        return (
          <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-md text-xs font-semibold bg-sky-50 text-sky-800">
            <School className="w-3.5 h-3.5 stroke-[1.75]" />
            Giảng viên
          </span>
        );
      case "organizer":
        return (
          <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-md text-xs font-semibold bg-amber-50 text-amber-800">
            <Calendar className="w-3.5 h-3.5 stroke-[1.75]" />
            Ban tổ chức
          </span>
        );
      default:
        return (
          <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-md text-xs font-semibold bg-emerald-50 text-emerald-700">
            <GraduationCap className="w-3.5 h-3.5 stroke-[1.75]" />
            Sinh viên UTH
          </span>
        );
    }
  };

  return (
    <header className="sticky top-0 z-30 flex items-center justify-between h-16 px-6 bg-white shadow-ambient">
      <div className="flex items-center gap-3">
        <div className="w-9 h-9 rounded-lg bg-uth-navy flex items-center justify-center text-white font-bold text-lg">
          U
        </div>
        <div>
          <h1 className="text-base font-bold text-uth-slate-900 leading-tight tracking-tight">
            UTH Connect Portal
          </h1>
          <p className="text-xs text-uth-slate-600">
            Trường Đại học Giao thông vận tải TP.HCM
          </p>
        </div>
      </div>

      <div className="flex items-center gap-4">
        {user && (
          <div className="flex items-center gap-3">
            <div className="text-right hidden sm:block">
              <div className="text-sm font-semibold text-uth-slate-900">
                {user.name}
              </div>
              <div className="flex justify-end">{getRoleBadge(user.role)}</div>
            </div>
            {user.avatar ? (
              <Image
                src={user.avatar}
                alt={user.name}
                width={40}
                height={40}
                unoptimized
                className="w-10 h-10 rounded-lg object-cover"
              />
            ) : (
              <div className="w-10 h-10 rounded-lg bg-uth-navy-subtle text-uth-navy flex items-center justify-center font-bold text-sm">
                {user.name.charAt(0).toUpperCase()}
              </div>
            )}
            <button
              type="button"
              onClick={() => logout()}
              title="Đăng xuất"
              className="p-2 ml-1 text-uth-slate-600 hover:text-red-600 hover:bg-red-50 rounded-lg transition active:scale-[0.98]"
            >
              <LogOut className="w-5 h-5 stroke-[1.75]" />
            </button>
          </div>
        )}
      </div>
    </header>
  );
};

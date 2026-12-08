"use client";

import React, { useEffect, useMemo, useState } from "react";
import { AdminLayout } from "@/components/layout/AdminLayout";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { CheckCircle, RefreshCw, Search } from "lucide-react";
import type { AppUserRole } from "@/providers/auth-provider";
import { normalizeRole, ROLE_META } from "@/utils/roles";

interface UserRow {
  id: string;
  email: string;
  display_name: string;
  student_id: string | null;
  student_id_verified: boolean;
  role: string;
  created_at: string;
}

const ROLE_FILTERS: { label: string; value: "ALL" | AppUserRole }[] = [
  { label: "Tất cả", value: "ALL" },
  { label: "Quản trị viên", value: "admin" },
  { label: "Ban tổ chức", value: "organizer" },
  { label: "Giảng viên", value: "lecturer" },
  { label: "Sinh viên", value: "student" },
];

export default function AdminUsersPage() {
  const [users, setUsers] = useState<UserRow[]>([]);
  const [loading, setLoading] = useState(true);
  const [actionLoading, setActionLoading] = useState<string | null>(null);
  const [toast, setToast] = useState<string | null>(null);
  const [searchQuery, setSearchQuery] = useState("");
  const [roleFilter, setRoleFilter] = useState<"ALL" | AppUserRole>("ALL");

  const fetchUsers = async () => {
    setLoading(true);
    const { data, error } = await supabaseBrowserClient
      .from("profiles")
      .select("id, email, display_name, student_id, student_id_verified, role, created_at")
      .order("created_at", { ascending: false }).returns<UserRow[]>();

    if (!error && data) {
      setUsers(data);
    }
    setLoading(false);
  };

  useEffect(() => {
    let isMounted = true;
    const fetchInitial = async () => {
      setLoading(true);
      const { data, error } = await supabaseBrowserClient
        .from("profiles")
        .select("id, email, display_name, student_id, student_id_verified, role, created_at")
        .order("created_at", { ascending: false }).returns<UserRow[]>();

      if (isMounted) {
        if (!error && data) {
          setUsers(data);
        }
        setLoading(false);
      }
    };
    fetchInitial();
    return () => {
      isMounted = false;
    };
  }, []);

  const handleRoleChange = async (userId: string, newRole: AppUserRole) => {
    setActionLoading(userId);
    setToast(null);

    const { error } = await supabaseBrowserClient.rpc("admin_set_user_role", {
      p_user_id: userId,
      p_role: newRole,
    });

    setActionLoading(null);

    if (error) {
      setToast(`Lỗi: ${error.message}`);
    } else {
      setToast(`Đã cập nhật vai trò người dùng thành "${newRole}" thành công.`);
      fetchUsers();
    }
  };

  const handleVerifyStudentId = async (userId: string, studentId: string | null) => {
    if (!studentId) {
      alert("Người dùng chưa cập nhật MSSV.");
      return;
    }

    setActionLoading(userId);
    const { error } = await supabaseBrowserClient.rpc("admin_verify_student", {
      p_user_id: userId,
      p_student_id: studentId,
    });
    setActionLoading(null);

    if (error) {
      setToast(`Lỗi xác thực: ${error.message}`);
    } else {
      setToast(`Đã duyệt MSSV ${studentId} thành công.`);
      fetchUsers();
    }
  };

  const filteredUsers = useMemo(() => {
    const query = searchQuery.trim().toLocaleLowerCase("vi");
    return users.filter((u) => {
      if (roleFilter !== "ALL" && normalizeRole(u.role) !== roleFilter) {
        return false;
      }
      if (!query) return true;
      const haystack = [u.display_name, u.email, u.student_id]
        .filter((value): value is string => typeof value === "string" && value.length > 0)
        .join(" ")
        .toLocaleLowerCase("vi");
      return haystack.includes(query);
    });
  }, [users, roleFilter, searchQuery]);

  return (
    <AdminLayout>
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 mb-6">
        <div>
          <h1 className="text-xl font-bold text-slate-900 tracking-tight">
            Quản Lý Thành Viên & Phân Quyền (RBAC)
          </h1>
          <p className="text-xs text-slate-500 mt-0.5">
            Cấp quyền Sinh viên, Ban tổ chức, Giảng viên, Quản trị viên và xác minh MSSV chính thức
          </p>
        </div>

        <button
          type="button"
          onClick={fetchUsers}
          className="inline-flex items-center gap-1.5 px-3 py-2 bg-white text-slate-700 text-xs font-medium rounded-lg shadow-subtle hover:bg-slate-50 transition active:scale-[0.98] self-start sm:self-auto"
        >
          <RefreshCw className="w-3.5 h-3.5 stroke-[1.5]" />
          <span>Làm mới</span>
        </button>
      </div>

      {toast && (
        <div className="mb-4 p-3 bg-blue-50 text-slate-800 text-xs rounded-lg font-medium">
          {toast}
        </div>
      )}

      <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-4 gap-3 mb-5">
        {(["student", "organizer", "lecturer", "admin"] as AppUserRole[]).map((roleKey) => {
          const meta = ROLE_META[roleKey];
          return (
            <div key={roleKey} className="bg-white rounded-xl p-4 shadow-subtle">
              <span className={`inline-block px-2 py-0.5 rounded text-[11px] font-semibold ${meta.badgeClass}`}>
                {meta.shortLabel}
              </span>
              <p className="mt-2 text-[11px] text-slate-600 leading-relaxed">{meta.summary}</p>
            </div>
          );
        })}
      </div>

      {/* Filter Bar */}
      <div className="bg-white rounded-xl p-4 shadow-subtle mb-4 flex flex-col gap-3">
        <div className="flex flex-col sm:flex-row sm:items-center gap-3">
          <div className="flex flex-wrap gap-1.5">
            {ROLE_FILTERS.map((filter) => (
              <button
                key={filter.value}
                type="button"
                aria-pressed={roleFilter === filter.value}
                onClick={() => setRoleFilter(filter.value)}
                className={`px-3 py-1.5 rounded-lg text-xs font-medium transition active:scale-[0.98] ${
                  roleFilter === filter.value
                    ? "bg-slate-900 text-white"
                    : "bg-[#F1F5F9] text-slate-600 hover:bg-[#E2E8F0]"
                }`}
              >
                {filter.label}
              </button>
            ))}
          </div>

          <div className="relative w-full sm:w-72 sm:ml-auto">
            <Search className="w-3.5 h-3.5 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" />
            <input
              type="text"
              aria-label="Tìm thành viên theo tên, email hoặc MSSV"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="Tìm tên, email hoặc MSSV..."
              className="w-full pl-8 pr-3 py-2 bg-[#F1F5F9] rounded-lg text-xs text-slate-900 placeholder:text-slate-400 focus:bg-white focus:outline-none focus:ring-1 focus:ring-slate-900 transition"
            />
          </div>
        </div>

        <div className="text-[11px] text-slate-500 tabular-nums">
          Hiển thị {filteredUsers.length} / {users.length} thành viên
        </div>
      </div>

      {/* Mobile Card List */}
      <div className="md:hidden space-y-3">
        {loading ? (
          <div className="bg-white rounded-xl p-6 text-center text-xs text-slate-400 shadow-subtle">
            Đang tải danh sách...
          </div>
        ) : users.length === 0 ? (
          <div className="bg-white rounded-xl p-6 text-center text-xs text-slate-400 shadow-subtle">
            Chưa có tài khoản nào.
          </div>
        ) : filteredUsers.length === 0 ? (
          <div className="bg-white rounded-xl p-6 text-center text-xs text-slate-400 shadow-subtle">
            Không tìm thấy thành viên phù hợp với bộ lọc.
          </div>
        ) : (
          filteredUsers.map((u) => {
            const roleMeta = ROLE_META[normalizeRole(u.role)];
            return (
              <div key={u.id} className="bg-white rounded-xl p-4 shadow-subtle space-y-3">
                <div className="flex items-start justify-between gap-2">
                  <div className="min-w-0">
                    <div className="text-sm font-semibold text-slate-900 break-words">
                      {u.display_name || "Chưa đặt tên"}
                    </div>
                    <div className="text-[11px] text-slate-500 break-all mt-0.5">
                      {u.email}
                    </div>
                  </div>
                  <span
                    className={`inline-flex items-center px-2 py-0.5 rounded text-[11px] font-semibold whitespace-nowrap shrink-0 ${roleMeta.badgeClass}`}
                  >
                    {roleMeta.shortLabel}
                  </span>
                </div>

                <div className="flex flex-wrap items-center justify-between gap-2 bg-[#F8FAFC] rounded-lg px-3 py-2">
                  <span className="text-[11px] font-medium text-slate-500">MSSV</span>
                  {u.student_id ? (
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-mono tabular-nums text-xs font-semibold text-slate-800 bg-white px-2 py-0.5 rounded shadow-subtle whitespace-nowrap">
                        {u.student_id}
                      </span>
                      {u.student_id_verified ? (
                        <span className="inline-flex items-center gap-1 text-[10px] font-semibold text-emerald-700 bg-emerald-50 px-2 py-0.5 rounded whitespace-nowrap">
                          <CheckCircle className="w-3 h-3" /> Đã duyệt
                        </span>
                      ) : (
                        <button
                          type="button"
                          onClick={() => handleVerifyStudentId(u.id, u.student_id)}
                          disabled={actionLoading === u.id}
                          className="text-[10px] font-semibold text-amber-800 bg-amber-100 hover:bg-amber-200 px-2 py-0.5 rounded transition whitespace-nowrap"
                        >
                          Duyệt MSSV
                        </button>
                      )}
                    </div>
                  ) : (
                    <span className="text-xs text-slate-400">Chưa có</span>
                  )}
                </div>

                <div className="flex items-center justify-between gap-2">
                  <span className="text-[11px] font-medium text-slate-500">Phân quyền</span>
                  <select
                    aria-label={`Phân quyền cho ${u.display_name || u.email}`}
                    value={normalizeRole(u.role)}
                    disabled={actionLoading === u.id}
                    onChange={(e) => handleRoleChange(u.id, e.target.value as AppUserRole)}
                    className="flex-1 max-w-[200px] text-xs bg-[#F1F5F9] rounded-lg px-2.5 py-2 focus:bg-white focus:outline-none focus:ring-1 focus:ring-slate-900 transition"
                  >
                    <option value="student">Gán: Sinh viên</option>
                    <option value="organizer">Gán: Ban tổ chức</option>
                    <option value="lecturer">Gán: Giảng viên</option>
                    <option value="admin">Gán: Admin</option>
                  </select>
                </div>
              </div>
            );
          })
        )}
      </div>

      {/* Clean Tonal Table (No outer borders, subtle shadow, 12px rounded) */}
      <div className="hidden md:block bg-white rounded-xl shadow-subtle overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead className="bg-[#F8FAFC] text-slate-400 font-semibold uppercase tracking-wider">
              <tr>
                <th className="py-3 px-5">Người dùng</th>
                <th className="py-3 px-5">Mã số SV (MSSV)</th>
                <th className="py-3 px-5">Vai trò hiện tại</th>
                <th className="py-3 px-5 text-right">Hành động Phân quyền</th>
              </tr>
            </thead>
            <tbody>
              {loading ? (
                <tr>
                  <td colSpan={4} className="py-8 text-center text-slate-400">
                    Đang tải danh sách...
                  </td>
                </tr>
              ) : users.length === 0 ? (
                <tr>
                  <td colSpan={4} className="py-8 text-center text-slate-400">
                    Chưa có tài khoản nào.
                  </td>
                </tr>
              ) : filteredUsers.length === 0 ? (
                <tr>
                  <td colSpan={4} className="py-8 text-center text-slate-400">
                    Không tìm thấy thành viên phù hợp với bộ lọc.
                  </td>
                </tr>
              ) : (
                filteredUsers.map((u) => (
                  <tr
                    key={u.id}
                    className="odd:bg-white even:bg-[#F8FAFC]/60 hover:bg-[#F1F5F9]/70 transition"
                  >
                    <td className="py-3.5 px-5">
                      <div className="font-semibold text-slate-900">
                        {u.display_name || "Chưa đặt tên"}
                      </div>
                      <div className="text-[11px] text-slate-400 mt-0.5">{u.email}</div>
                    </td>

                    <td className="py-3.5 px-5">
                      {u.student_id ? (
                        <div className="flex items-center gap-2">
                          <span className="font-mono tabular-nums text-xs font-semibold text-slate-800 bg-slate-100 px-2 py-0.5 rounded whitespace-nowrap">
                            {u.student_id}
                          </span>
                          {u.student_id_verified ? (
                            <span className="inline-flex items-center gap-1 text-[10px] font-semibold text-emerald-700 bg-emerald-50 px-2 py-0.5 rounded whitespace-nowrap">
                              <CheckCircle className="w-3 h-3" /> Đã duyệt
                            </span>
                          ) : (
                            <button
                              type="button"
                              onClick={() => handleVerifyStudentId(u.id, u.student_id)}
                              disabled={actionLoading === u.id}
                              className="text-[10px] font-semibold text-amber-800 bg-amber-100 hover:bg-amber-200 px-2 py-0.5 rounded transition whitespace-nowrap"
                            >
                              Duyệt MSSV
                            </button>
                          )}
                        </div>
                      ) : (
                        <span className="text-slate-400">Chưa có</span>
                      )}
                    </td>

                    <td className="py-3.5 px-5">
                      {(() => {
                        const meta = ROLE_META[normalizeRole(u.role)];
                        return (
                          <span
                            className={`inline-flex items-center gap-1 px-2 py-0.5 rounded text-[11px] font-semibold whitespace-nowrap ${meta.badgeClass}`}
                          >
                            {meta.shortLabel}
                          </span>
                        );
                      })()}
                    </td>

                    <td className="py-3.5 px-5 text-right">
                      <select
                        aria-label={`Phân quyền cho ${u.display_name || u.email}`}
                        value={normalizeRole(u.role)}
                        disabled={actionLoading === u.id}
                        onChange={(e) => handleRoleChange(u.id, e.target.value as AppUserRole)}
                        className="text-xs bg-[#F8FAFC] rounded-lg px-2.5 py-1.5 focus:outline-none focus:ring-1 focus:ring-slate-900 transition"
                      >
                        <option value="student">Gán: Sinh viên</option>
                        <option value="organizer">Gán: Ban tổ chức</option>
                        <option value="lecturer">Gán: Giảng viên</option>
                        <option value="admin">Gán: Admin</option>
                      </select>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>
    </AdminLayout>
  );
}

"use client";

import React, { useCallback, useEffect, useRef, useState } from "react";
import { AdminLayout } from "@/components/layout/AdminLayout";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { CheckCircle, ChevronDown, ChevronUp, RefreshCw, Search } from "lucide-react";
import { useGetIdentity } from "@refinedev/core";
import type { AppUserIdentity, AppUserRole } from "@/providers/auth-provider";
import { normalizeRole, ROLE_META } from "@/utils/roles";
import { parseAdminUsersVerificationFilter } from "@/utils/adminWorklistFilters";
import {
  ADMIN_USERS_PAGE_SIZE,
  fetchAdminUsersPage,
  getStudentIdStatus,
  requiresRoleChangeConfirmation,
  type AdminUserRow,
  type AdminUsersRoleFilter,
  type AdminUsersSupabaseClient,
  type StudentIdFilter,
} from "@/utils/adminUsers";

type UserRow = AdminUserRow;

function studentIdBadge(user: UserRow, requestsUnavailable: boolean) {
  const status = getStudentIdStatus(user, requestsUnavailable);
  if (status === "approved") {
    return (
      <span className="inline-flex items-center gap-1 text-xs font-semibold text-emerald-800 bg-emerald-50 px-2 py-0.5 rounded whitespace-nowrap">
        <CheckCircle className="w-3 h-3" /> Đã duyệt
      </span>
    );
  }
  if (status === "unavailable") {
    return <span className="text-xs text-slate-600">Không tải được trạng thái</span>;
  }
  if (status === "pending") {
    return (
      <span className="text-xs font-semibold text-amber-800 bg-amber-50 px-2 py-0.5 rounded whitespace-nowrap">
        Chờ duyệt
      </span>
    );
  }
  if (status === "none") {
    return (
      <span className="text-xs font-semibold text-slate-700 bg-slate-100 px-2 py-0.5 rounded whitespace-nowrap">
        Chưa có MSSV
      </span>
    );
  }
  return (
    <span className="text-xs font-semibold text-slate-700 bg-slate-100 px-2 py-0.5 rounded whitespace-nowrap">
      Chưa gửi yêu cầu
    </span>
  );
}

const ROLE_FILTERS: { label: string; value: "ALL" | AppUserRole }[] = [
  { label: "Tất cả", value: "ALL" },
  { label: "Quản trị viên", value: "admin" },
  { label: "Ban tổ chức", value: "organizer" },
  { label: "Giảng viên", value: "lecturer" },
  { label: "Sinh viên", value: "student" },
];

export default function AdminUsersPage() {
  const { data: actor } = useGetIdentity<AppUserIdentity>();
  const [users, setUsers] = useState<UserRow[]>([]);
  const [totalCount, setTotalCount] = useState(0);
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [actionLoading, setActionLoading] = useState<string | null>(null);
  const [toast, setToast] = useState<string | null>(null);
  const [searchQuery, setSearchQuery] = useState("");
  const [debouncedSearch, setDebouncedSearch] = useState("");
  const [roleFilter, setRoleFilter] = useState<AdminUsersRoleFilter>("ALL");
  const [studentIdFilter, setStudentIdFilter] = useState<StudentIdFilter>("ALL");
  const [filterReady, setFilterReady] = useState(false);
  const [showRoleDescriptions, setShowRoleDescriptions] = useState(false);
  const [requestsUnavailable, setRequestsUnavailable] = useState(false);
  const [profilesUnavailable, setProfilesUnavailable] = useState(false);
  const [loadError, setLoadError] = useState<string | null>(null);
  const requestSeqRef = useRef(0);
  const abortControllerRef = useRef<AbortController | null>(null);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedSearch(searchQuery);
      setPage(0);
    }, 250);
    return () => window.clearTimeout(timer);
  }, [searchQuery]);

  useEffect(() => {
    const syncVerificationFilter = () => {
      setStudentIdFilter(parseAdminUsersVerificationFilter(window.location.search));
      setPage(0);
      setFilterReady(true);
    };
    syncVerificationFilter();
    window.addEventListener("popstate", syncVerificationFilter);
    return () => window.removeEventListener("popstate", syncVerificationFilter);
  }, []);

  const fetchUsers = useCallback(async () => {
    const seq = ++requestSeqRef.current;
    abortControllerRef.current?.abort();
    const controller = new AbortController();
    abortControllerRef.current = controller;

    setLoading(true);
    setLoadError(null);
    try {
      const result = await fetchAdminUsersPage(
        supabaseBrowserClient as unknown as AdminUsersSupabaseClient,
        {
          page,
          pageSize: ADMIN_USERS_PAGE_SIZE,
          roleFilter,
          studentIdFilter,
          searchQuery: debouncedSearch,
          signal: controller.signal,
        }
      );

      if (controller.signal.aborted || seq !== requestSeqRef.current) return;

      setProfilesUnavailable(Boolean(result.profileError));
      setRequestsUnavailable(Boolean(result.requestsError));
      setLoadError(
        [
          result.profileError && `Không thể tải danh sách thành viên: ${result.profileError}`,
          result.requestsError && `Không thể tải trạng thái yêu cầu MSSV: ${result.requestsError}`,
        ]
          .filter(Boolean)
          .join(" ") || null
      );

      if (result.page !== page) {
        setPage(result.page);
      }
      setUsers(result.users);
      setTotalCount(result.totalCount);
    } catch (error) {
      if (controller.signal.aborted || seq !== requestSeqRef.current) return;
      setProfilesUnavailable(true);
      setRequestsUnavailable(true);
      setUsers([]);
      setTotalCount(0);
      setLoadError(
        `Không thể tải danh sách thành viên và trạng thái MSSV: ${error instanceof Error ? error.message : "Lỗi không xác định."}`
      );
    } finally {
      if (seq === requestSeqRef.current) {
        setLoading(false);
      }
    }
  }, [page, roleFilter, studentIdFilter, debouncedSearch]);

  useEffect(() => {
    if (!filterReady) return;
    void fetchUsers();
    return () => {
      abortControllerRef.current?.abort();
    };
  }, [fetchUsers, filterReady]);

  const handleRoleChange = async (userId: string, newRole: AppUserRole) => {
    const target = users.find((user) => user.id === userId);
    if (!target) return;
    const currentRole = normalizeRole(target.role);
    const sensitive = requiresRoleChangeConfirmation(actor?.id, userId, currentRole, newRole);
    if (sensitive && !window.confirm(
      `Xác nhận đổi vai trò ${target.display_name || target.email} từ ` +
      `${ROLE_META[currentRole].shortLabel} sang ${ROLE_META[newRole].shortLabel}?` +
      (userId === actor?.id ? " Đây là tài khoản của bạn." : "")
    )) return;

    setActionLoading(userId);
    setToast(null);

    try {
      const { error } = await supabaseBrowserClient.rpc("admin_set_user_role", {
        p_user_id: userId,
        p_role: newRole,
      });

      if (error) {
        setToast(`Lỗi: ${error.message}`);
      } else {
        setToast(`Đã cập nhật vai trò người dùng thành "${newRole}" thành công.`);
        void fetchUsers();
      }
    } catch (error) {
      setToast(`Lỗi: ${error instanceof Error ? error.message : "Không thể cập nhật vai trò."}`);
    } finally {
      setActionLoading(null);
    }
  };

  const handleVerifyStudentId = async (userId: string, requestId: string) => {
    const target = users.find((user) => user.id === userId);
    if (!target || !window.confirm(`Duyệt MSSV ${target.student_id ?? ""} cho ${target.display_name || target.email}?`)) {
      return;
    }

    setActionLoading(userId);
    try {
      const { error } = await supabaseBrowserClient.rpc("admin_review_student_verification", {
        p_request_id: requestId,
        p_decision: "APPROVED",
        p_reason: null,
      });

      if (error) {
        setToast(`Lỗi xác thực: ${error.message}`);
      } else {
        setToast("Đã duyệt MSSV thành công.");
        void fetchUsers();
      }
    } catch (error) {
      setToast(`Lỗi xác thực: ${error instanceof Error ? error.message : "Không thể duyệt MSSV."}`);
    } finally {
      setActionLoading(null);
    }
  };

  const totalPages = Math.max(1, Math.ceil(totalCount / ADMIN_USERS_PAGE_SIZE));
  const hasActiveFilter =
    roleFilter !== "ALL" || studentIdFilter !== "ALL" || debouncedSearch.trim().length > 0;
  const rangeStart = totalCount === 0 ? 0 : page * ADMIN_USERS_PAGE_SIZE + 1;
  const rangeEnd = totalCount === 0 ? 0 : Math.min(totalCount, page * ADMIN_USERS_PAGE_SIZE + users.length);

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
      {loadError && (
        <div role="alert" className="mb-4 flex flex-wrap items-center justify-between gap-3 rounded-xl bg-red-50 p-3 text-xs text-red-800">
          <span>{loadError}</span>
          <button
            type="button"
            onClick={() => void fetchUsers()}
            className="rounded-lg bg-white px-3 py-1.5 font-semibold text-slate-700 hover:bg-slate-100"
          >
            Thử lại
          </button>
        </div>
      )}

      <section className="bg-white rounded-xl p-3 shadow-subtle mb-4">
        <button
          type="button"
          aria-expanded={showRoleDescriptions}
          onClick={() => setShowRoleDescriptions((shown) => !shown)}
          className="inline-flex items-center gap-2 text-xs font-semibold text-slate-700"
        >
          {showRoleDescriptions ? <ChevronUp className="w-4 h-4" /> : <ChevronDown className="w-4 h-4" />}
          Mô tả quyền
        </button>
        {showRoleDescriptions && (
          <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-4 gap-3 mt-4">
            {(["student", "organizer", "lecturer", "admin"] as AppUserRole[]).map((roleKey) => {
              const meta = ROLE_META[roleKey];
              return (
                <div key={roleKey} className="bg-[#F7FAFA] rounded-lg p-3">
                  <span className={`inline-block px-2 py-0.5 rounded text-[11px] font-semibold ${meta.badgeClass}`}>
                    {meta.shortLabel}
                  </span>
                  <p className="mt-2 text-[11px] text-slate-600 leading-relaxed">{meta.summary}</p>
                </div>
              );
            })}
          </div>
        )}
      </section>

      {/* Filter Bar */}
      <div className="bg-white rounded-xl p-3 shadow-subtle mb-4 flex flex-col gap-3 2xl:flex-row 2xl:flex-wrap 2xl:items-center 2xl:justify-between">
        <div className="flex min-w-0 flex-col gap-3 sm:flex-row sm:items-center 2xl:flex-nowrap">
          <div className="flex flex-wrap gap-1.5 2xl:flex-nowrap">
            {ROLE_FILTERS.map((filter) => (
              <button
                key={filter.value}
                type="button"
                aria-pressed={roleFilter === filter.value}
                onClick={() => {
                  setRoleFilter(filter.value);
                  setPage(0);
                }}
                className={`whitespace-nowrap px-3 py-1.5 rounded-lg text-xs font-medium transition active:scale-[0.98] ${
                  roleFilter === filter.value
                    ? "bg-slate-900 text-white"
                    : "bg-[#F1F5F9] text-slate-600 hover:bg-[#E2E8F0]"
                }`}
              >
                {filter.label}
              </button>
            ))}
          </div>

          <div className="relative w-full shrink-0 sm:w-64 sm:ml-auto">
            <Search aria-hidden="true" className="w-3.5 h-3.5 text-slate-600 absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" />
            <input
              type="text"
              aria-label="Tìm thành viên theo tên, email hoặc MSSV"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="Tìm tên, email hoặc MSSV..."
              className="w-full pl-8 pr-3 py-2 bg-[#F1F5F9] rounded-lg text-xs text-slate-900 placeholder:text-slate-600 focus:bg-white focus:outline-none focus:ring-1 focus:ring-slate-900 transition"
            />
          </div>
        </div>
        <div className="flex flex-wrap gap-1.5 2xl:flex-nowrap" aria-label="Lọc trạng thái MSSV">
          {([
            ["ALL", "Mọi trạng thái MSSV"],
            ["APPROVED", "Đã duyệt"],
            ["PENDING", "Chờ duyệt"],
            ["UNREQUESTED", "Chưa gửi yêu cầu"],
            ["NONE", "Chưa có MSSV"],
          ] as [StudentIdFilter, string][]).map(([value, label]) => (
            <button
              key={value}
              type="button"
              aria-pressed={studentIdFilter === value}
              disabled={requestsUnavailable && (value === "PENDING" || value === "UNREQUESTED")}
              onClick={() => {
                setStudentIdFilter(value);
                setPage(0);
                const url = new URL(window.location.href);
                if (value === "PENDING") url.searchParams.set("verification", value);
                else url.searchParams.delete("verification");
                window.history.replaceState(window.history.state, "", `${url.pathname}${url.search}${url.hash}`);
              }}
              className={`px-3 py-1.5 rounded-lg text-xs font-medium transition active:scale-[0.98] disabled:cursor-not-allowed disabled:opacity-50 ${
                studentIdFilter === value
                  ? "bg-slate-900 text-white"
                  : "bg-[#F1F5F9] text-slate-600 hover:bg-[#E2E8F0]"
              }`}
            >
              {label}
            </button>
          ))}
        </div>
      </div>

      <div className="mb-4 flex flex-wrap items-center justify-between gap-2 text-[11px] text-slate-600 tabular-nums">
        <span>
          {totalCount === 0
            ? "Hiển thị 0 thành viên"
            : `Hiển thị ${rangeStart}–${rangeEnd} / ${totalCount} thành viên`}
        </span>
        {totalCount > ADMIN_USERS_PAGE_SIZE && (
          <span>
            Trang {page + 1} / {totalPages}
          </span>
        )}
      </div>

      {/* Mobile Card List */}
      <div className="md:hidden space-y-3">
        {loading ? (
          <div className="bg-white rounded-xl p-6 text-center text-xs text-slate-500 shadow-subtle">
            Đang tải danh sách...
          </div>
        ) : profilesUnavailable ? (
          <div className="bg-white rounded-xl p-6 text-center text-xs text-slate-600 shadow-subtle">
            Danh sách thành viên tạm thời không khả dụng. Hãy thử tải lại.
          </div>
        ) : users.length === 0 ? (
          <div className="bg-white rounded-xl p-6 text-center text-xs text-slate-500 shadow-subtle">
            {hasActiveFilter
              ? "Không tìm thấy thành viên phù hợp với bộ lọc."
              : "Chưa có tài khoản nào."}
          </div>
        ) : (
          users.map((u) => {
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
                  <div className="flex flex-wrap items-center gap-2">
                    {u.student_id && (
                      <span className="font-mono tabular-nums text-xs font-semibold text-slate-800 bg-white px-2 py-0.5 rounded whitespace-nowrap">
                        {u.student_id}
                      </span>
                    )}
                    {studentIdBadge(u, requestsUnavailable)}
                  </div>
                </div>

                {u.pendingStudentRequestId && (
                  <button
                    type="button"
                    onClick={() => handleVerifyStudentId(u.id, u.pendingStudentRequestId!)}
                    disabled={actionLoading === u.id}
                    className="min-h-11 w-full rounded-lg bg-slate-900 px-3 py-2 text-xs font-semibold text-white transition hover:bg-slate-800 disabled:opacity-50"
                  >
                    Duyệt yêu cầu MSSV
                  </button>
                )}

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
            <caption className="sr-only">Danh sách tài khoản và phân quyền thành viên UTH Connect</caption>
            <thead className="bg-[#F8FAFC] text-slate-600 font-semibold uppercase tracking-wider">
              <tr>
                <th scope="col" className="py-3 px-5">Người dùng</th>
                <th scope="col" className="py-3 px-5">Mã số SV (MSSV)</th>
                <th scope="col" className="py-3 px-5">Xác minh MSSV</th>
                <th scope="col" className="py-3 px-5">Vai trò hiện tại</th>
                <th scope="col" className="py-3 px-5 text-right">Hành động Phân quyền</th>
              </tr>
            </thead>
            <tbody>
              {loading ? (
                <tr>
                  <td colSpan={5} className="py-8 text-center text-slate-500">
                    Đang tải danh sách...
                  </td>
                </tr>
              ) : profilesUnavailable ? (
                <tr>
                  <td colSpan={5} className="py-8 text-center text-slate-600">
                    Danh sách thành viên tạm thời không khả dụng. Hãy thử tải lại.
                  </td>
                </tr>
              ) : users.length === 0 ? (
                <tr>
                  <td colSpan={5} className="py-8 text-center text-slate-500">
                    {hasActiveFilter
                      ? "Không tìm thấy thành viên phù hợp với bộ lọc."
                      : "Chưa có tài khoản nào."}
                  </td>
                </tr>
              ) : (
                users.map((u) => (
                  <tr
                    key={u.id}
                    className="odd:bg-white even:bg-[#F8FAFC]/60 hover:bg-[#F1F5F9]/70 transition"
                  >
                    <td className="py-3.5 px-5">
                      <div className="font-semibold text-slate-900">
                        {u.display_name || "Chưa đặt tên"}
                      </div>
                      <div className="text-[11px] text-slate-500 mt-0.5">{u.email}</div>
                    </td>

                    <td className="py-3.5 px-5">
                      <div className="flex flex-wrap items-center gap-2">
                        {u.student_id && (
                          <span className="font-mono tabular-nums text-xs font-semibold text-slate-800 bg-slate-100 px-2 py-0.5 rounded whitespace-nowrap">
                            {u.student_id}
                          </span>
                        )}
                        {studentIdBadge(u, requestsUnavailable)}
                      </div>
                    </td>

                    <td className="py-3.5 px-5">
                      {u.pendingStudentRequestId ? (
                        <button
                          type="button"
                          onClick={() => handleVerifyStudentId(u.id, u.pendingStudentRequestId!)}
                          disabled={actionLoading === u.id}
                          className="min-h-10 rounded-lg bg-slate-900 px-3 py-2 text-xs font-semibold text-white transition hover:bg-slate-800 disabled:opacity-50"
                        >
                          Duyệt yêu cầu
                        </button>
                      ) : (
                        <span className="text-xs text-slate-500">
                          {requestsUnavailable ? "Không tải được trạng thái" : "Không có yêu cầu chờ"}
                        </span>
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

      {totalCount > ADMIN_USERS_PAGE_SIZE && (
        <nav
          aria-label="Phân trang danh sách thành viên"
          className="mt-4 flex flex-wrap items-center justify-between gap-3 text-xs"
        >
          <span className="tabular-nums text-slate-600">
            Trang {page + 1} / {totalPages}
          </span>
          <div className="flex items-center gap-2">
            <button
              type="button"
              disabled={page === 0 || loading}
              onClick={() => setPage((current) => Math.max(0, current - 1))}
              className="min-h-[44px] md:min-h-0 rounded-lg bg-white px-3.5 py-2 font-medium text-slate-700 shadow-subtle hover:bg-[#F1F5F9] transition active:scale-[0.98] disabled:cursor-not-allowed disabled:opacity-50"
            >
              Trước
            </button>
            <button
              type="button"
              disabled={page + 1 >= totalPages || loading}
              onClick={() => setPage((current) => Math.min(totalPages - 1, current + 1))}
              className="min-h-[44px] md:min-h-0 rounded-lg bg-white px-3.5 py-2 font-medium text-slate-700 shadow-subtle hover:bg-[#F1F5F9] transition active:scale-[0.98] disabled:cursor-not-allowed disabled:opacity-50"
            >
              Tiếp
            </button>
          </div>
        </nav>
      )}
    </AdminLayout>
  );
}

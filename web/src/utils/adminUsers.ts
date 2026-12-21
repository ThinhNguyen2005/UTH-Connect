import { fetchAllRows } from "./supabasePaged";
import type { AppUserRole } from "./roles";

export type StudentIdStatus = "approved" | "pending" | "none" | "unrequested" | "unavailable";
export type StudentIdFilter = "ALL" | "APPROVED" | "PENDING" | "UNREQUESTED" | "NONE";
export type AdminUsersRoleFilter = "ALL" | AppUserRole;

export const ADMIN_USERS_PAGE_SIZE = 25;
const PROFILE_IN_CHUNK_SIZE = 100;

export interface ProfileListRow {
  id: string;
  email: string;
  display_name: string;
  student_id: string | null;
  student_id_verified: boolean;
  role: string;
  created_at: string;
}

export interface AdminUserRow extends ProfileListRow {
  pendingStudentRequestId: string | null;
}

export interface StudentVerificationRequestRow {
  id: string;
  user_id: string;
  student_id: string;
  status: "PENDING" | "APPROVED" | "REJECTED";
  created_at?: string;
}

export interface AdminUsersQueryParams {
  page: number;
  pageSize?: number;
  roleFilter: AdminUsersRoleFilter;
  studentIdFilter: StudentIdFilter;
  searchQuery: string;
  signal?: AbortSignal;
}

export interface AdminUsersPageResult {
  users: AdminUserRow[];
  totalCount: number;
  page: number;
  profileError: string | null;
  requestsError: string | null;
}

interface QueryOutcome<T> {
  data: T[] | null;
  count?: number | null;
  error: { message?: string } | null;
}

interface ProfilesFilterBuilder {
  select(
    columns: string,
    options?: { count?: "exact" | "planned" | "estimated"; head?: boolean }
  ): ProfilesFilterBuilder;
  eq(column: string, value: unknown): ProfilesFilterBuilder;
  is(column: string, value: null): ProfilesFilterBuilder;
  not(column: string, operator: string, value: unknown): ProfilesFilterBuilder;
  in(column: string, values: string[]): ProfilesFilterBuilder;
  or(filters: string): ProfilesFilterBuilder;
  order(column: string, options?: { ascending?: boolean }): ProfilesFilterBuilder;
  range(from: number, to: number): ProfilesFilterBuilder;
  abortSignal?(signal: AbortSignal): ProfilesFilterBuilder;
  returns<T>(): PromiseLike<QueryOutcome<T>>;
}

export interface AdminUsersSupabaseClient {
  from(table: string): ProfilesFilterBuilder;
}

export function getStudentIdStatus(
  user: { student_id_verified: boolean; student_id: string | null; pendingStudentRequestId: string | null },
  requestsUnavailable: boolean
): StudentIdStatus {
  if (user.student_id_verified) return "approved";
  if (!user.student_id) return "none";
  if (requestsUnavailable) return "unavailable";
  if (user.pendingStudentRequestId) return "pending";
  return "unrequested";
}

export function requiresRoleChangeConfirmation(
  actorId: string | undefined,
  targetId: string,
  currentRole: string,
  newRole: string
): boolean {
  return !actorId || actorId === targetId || currentRole === "admin" || newRole === "admin";
}

export function sanitizePostgrestSearchTerm(raw: string): string {
  return raw
    .trim()
    .replace(/[\\%_(),*]/g, " ")
    .replace(/\s+/g, " ")
    .trim();
}

export function clampPage(page: number, totalCount: number, pageSize: number): number {
  if (totalCount <= 0 || pageSize <= 0) return 0;
  const maxPage = Math.max(0, Math.ceil(totalCount / pageSize) - 1);
  return Math.min(Math.max(0, page), maxPage);
}

export function matchPendingRequestId(
  profileStudentId: string | null,
  request: Pick<StudentVerificationRequestRow, "id" | "student_id"> | undefined
): string | null {
  if (!request || !profileStudentId) return null;
  return request.student_id.trim().toLocaleUpperCase("vi") ===
    profileStudentId.trim().toLocaleUpperCase("vi")
    ? request.id
    : null;
}

function attachAbortSignal<T extends ProfilesFilterBuilder>(query: T, signal?: AbortSignal): T {
  if (signal && typeof query.abortSignal === "function") {
    return query.abortSignal(signal) as T;
  }
  return query;
}

function applyProfileFilters(
  query: ProfilesFilterBuilder,
  roleFilter: AdminUsersRoleFilter,
  studentIdFilter: StudentIdFilter,
  sanitizedSearch: string
): ProfilesFilterBuilder {
  let next = query.not("role", "eq", "admin");
  if (roleFilter !== "ALL") {
    next = next.eq("role", roleFilter);
  }
  if (studentIdFilter === "APPROVED") {
    next = next.eq("student_id_verified", true);
  } else if (studentIdFilter === "NONE") {
    next = next.is("student_id", null);
  }
  if (sanitizedSearch) {
    const pattern = `%${sanitizedSearch}%`;
    next = next.or(
      `display_name.ilike.${pattern},email.ilike.${pattern},student_id.ilike.${pattern}`
    );
  }
  return next;
}

function formatErrorMessage(error: unknown, fallback: string): string {
  if (error && typeof error === "object" && "message" in error && typeof error.message === "string" && error.message) {
    return error.message;
  }
  if (error instanceof Error && error.message) {
    return error.message;
  }
  return fallback;
}

async function fetchPendingFilteredUsersPage(
  client: AdminUsersSupabaseClient,
  page: number,
  pageSize: number,
  roleFilter: AdminUsersRoleFilter,
  sanitizedSearch: string,
  signal?: AbortSignal
): Promise<AdminUsersPageResult> {
  const pendingResult = await fetchAllRows<StudentVerificationRequestRow>(async (from, to) => {
    const query = attachAbortSignal(
      client
        .from("student_verification_requests")
        .select("id, user_id, student_id, status, created_at")
        .eq("status", "PENDING")
        .order("created_at", { ascending: false })
        .order("id", { ascending: true })
        .range(from, to),
      signal
    );
    const { data, error } = await query.returns<StudentVerificationRequestRow>();
    return { data, error };
  });

  if (pendingResult.error) {
    return {
      users: [],
      totalCount: 0,
      page: 0,
      profileError: null,
      requestsError: formatErrorMessage(pendingResult.error, "Lỗi kết nối."),
    };
  }

  const pendingByUser = new Map<string, StudentVerificationRequestRow>();
  for (const request of pendingResult.data) {
    if (!pendingByUser.has(request.user_id)) {
      pendingByUser.set(request.user_id, request);
    }
  }

  const candidateIds = [...pendingByUser.keys()];
  if (candidateIds.length === 0) {
    return {
      users: [],
      totalCount: 0,
      page: 0,
      profileError: null,
      requestsError: null,
    };
  }

  const matchedUsers: AdminUserRow[] = [];
  for (let offset = 0; offset < candidateIds.length; offset += PROFILE_IN_CHUNK_SIZE) {
    const chunk = candidateIds.slice(offset, offset + PROFILE_IN_CHUNK_SIZE);
    let query = client
      .from("profiles")
      .select("id, email, display_name, student_id, student_id_verified, role, created_at")
      .in("id", chunk)
      .eq("student_id_verified", false);
    query = applyProfileFilters(query, roleFilter, "ALL", sanitizedSearch);
    query = attachAbortSignal(
      query.order("created_at", { ascending: false }).order("id", { ascending: true }),
      signal
    );

    const { data, error } = await query.returns<ProfileListRow>();
    if (error) {
      return {
        users: [],
        totalCount: 0,
        page: 0,
        profileError: formatErrorMessage(error, "Lỗi kết nối."),
        requestsError: null,
      };
    }

    for (const profile of data ?? []) {
      const pendingRequestId = matchPendingRequestId(profile.student_id, pendingByUser.get(profile.id));
      if (pendingRequestId) {
        matchedUsers.push({
          ...profile,
          pendingStudentRequestId: pendingRequestId,
        });
      }
    }
  }

  matchedUsers.sort((a, b) => {
    const createdCmp = b.created_at.localeCompare(a.created_at);
    return createdCmp !== 0 ? createdCmp : a.id.localeCompare(b.id);
  });

  const safePage = clampPage(page, matchedUsers.length, pageSize);
  const start = safePage * pageSize;
  return {
    users: matchedUsers.slice(start, start + pageSize),
    totalCount: matchedUsers.length,
    page: safePage,
    profileError: null,
    requestsError: null,
  };
}

async function fetchUnrequestedFilteredUsersPage(
  client: AdminUsersSupabaseClient,
  page: number,
  pageSize: number,
  roleFilter: AdminUsersRoleFilter,
  sanitizedSearch: string,
  signal?: AbortSignal
): Promise<AdminUsersPageResult> {
  const profileResult = await fetchAllRows<ProfileListRow>(async (from, to) => {
    let query = client
      .from("profiles")
      .select("id, email, display_name, student_id, student_id_verified, role, created_at")
      .eq("student_id_verified", false)
      .not("student_id", "is", null);
    query = applyProfileFilters(query, roleFilter, "ALL", sanitizedSearch);
    query = attachAbortSignal(
      query.order("created_at", { ascending: false }).order("id", { ascending: true }).range(from, to),
      signal
    );
    const { data, error } = await query.returns<ProfileListRow>();
    return { data, error };
  });

  if (profileResult.error) {
    return {
      users: [],
      totalCount: 0,
      page: 0,
      profileError: formatErrorMessage(profileResult.error, "Lỗi kết nối."),
      requestsError: null,
    };
  }

  const candidates = profileResult.data.filter((profile) => Boolean(profile.student_id));
  const candidateIds = candidates.map((profile) => profile.id);
  const pendingByUser = new Map<string, StudentVerificationRequestRow>();

  for (let offset = 0; offset < candidateIds.length; offset += PROFILE_IN_CHUNK_SIZE) {
    const chunk = candidateIds.slice(offset, offset + PROFILE_IN_CHUNK_SIZE);
    const requestsResult = await fetchAllRows<StudentVerificationRequestRow>(async (from, to) => {
      const query = attachAbortSignal(
        client
          .from("student_verification_requests")
          .select("id, user_id, student_id, status, created_at")
          .eq("status", "PENDING")
          .in("user_id", chunk)
          .order("created_at", { ascending: false })
          .order("id", { ascending: true })
          .range(from, to),
        signal
      );
      const { data, error } = await query.returns<StudentVerificationRequestRow>();
      return { data, error };
    });

    if (requestsResult.error) {
      return {
        users: [],
        totalCount: 0,
        page: 0,
        profileError: null,
        requestsError: formatErrorMessage(requestsResult.error, "Lỗi kết nối."),
      };
    }

    for (const request of requestsResult.data) {
      if (!pendingByUser.has(request.user_id)) pendingByUser.set(request.user_id, request);
    }
  }

  const matchedUsers = candidates
    .filter((profile) => !matchPendingRequestId(profile.student_id, pendingByUser.get(profile.id)))
    .map((profile) => ({ ...profile, pendingStudentRequestId: null }));
  const safePage = clampPage(page, matchedUsers.length, pageSize);
  const start = safePage * pageSize;

  return {
    users: matchedUsers.slice(start, start + pageSize),
    totalCount: matchedUsers.length,
    page: safePage,
    profileError: null,
    requestsError: null,
  };
}

export async function fetchAdminUsersPage(
  client: AdminUsersSupabaseClient,
  params: AdminUsersQueryParams
): Promise<AdminUsersPageResult> {
  const pageSize = params.pageSize ?? ADMIN_USERS_PAGE_SIZE;
  const sanitizedSearch = sanitizePostgrestSearchTerm(params.searchQuery);

  if (params.roleFilter === "admin") {
    return { users: [], totalCount: 0, page: 0, profileError: null, requestsError: null };
  }

  if (params.studentIdFilter === "PENDING") {
    return fetchPendingFilteredUsersPage(
      client,
      params.page,
      pageSize,
      params.roleFilter,
      sanitizedSearch,
      params.signal
    );
  }

  if (params.studentIdFilter === "UNREQUESTED") {
    return fetchUnrequestedFilteredUsersPage(
      client,
      params.page,
      pageSize,
      params.roleFilter,
      sanitizedSearch,
      params.signal
    );
  }

  const runProfilePageQuery = async (targetPage: number) => {
    const from = Math.max(0, targetPage) * pageSize;
    let query = client
      .from("profiles")
      .select("id, email, display_name, student_id, student_id_verified, role, created_at", { count: "exact" });
    query = applyProfileFilters(query, params.roleFilter, params.studentIdFilter, sanitizedSearch);
    query = attachAbortSignal(
      query.order("student_id_verified", { ascending: true }).order("created_at", { ascending: false }).order("id", { ascending: true }).range(from, from + pageSize - 1),
      params.signal
    );
    return query.returns<ProfileListRow>();
  };

  let currentPage = Math.max(0, params.page);
  let profileResult = await runProfilePageQuery(currentPage);

  if (profileResult.error) {
    return {
      users: [],
      totalCount: 0,
      page: 0,
      profileError: formatErrorMessage(profileResult.error, "Lỗi kết nối."),
      requestsError: null,
    };
  }

  const totalCount = profileResult.count ?? (profileResult.data?.length ?? 0);
  const clamped = clampPage(currentPage, totalCount, pageSize);
  if (clamped !== currentPage) {
    currentPage = clamped;
    profileResult = await runProfilePageQuery(currentPage);
    if (profileResult.error) {
      return {
        users: [],
        totalCount: 0,
        page: 0,
        profileError: formatErrorMessage(profileResult.error, "Lỗi kết nối."),
        requestsError: null,
      };
    }
  }

  const profiles = profileResult.data ?? [];
  const candidateIds = profiles
    .filter((profile) => !profile.student_id_verified && Boolean(profile.student_id))
    .map((profile) => profile.id);

  const pendingByUser = new Map<string, StudentVerificationRequestRow>();
  let requestsError: string | null = null;

  if (candidateIds.length > 0) {
    const requestsQuery = attachAbortSignal(
      client
        .from("student_verification_requests")
        .select("id, user_id, student_id, status")
        .eq("status", "PENDING")
        .in("user_id", candidateIds),
      params.signal
    );
    const reqResult = await requestsQuery.returns<StudentVerificationRequestRow>();
    if (reqResult.error) {
      requestsError = formatErrorMessage(reqResult.error, "Lỗi kết nối.");
    } else {
      for (const request of reqResult.data ?? []) {
        pendingByUser.set(request.user_id, request);
      }
    }
  }

  return {
    users: profiles.map((profile) => ({
      ...profile,
      pendingStudentRequestId: matchPendingRequestId(profile.student_id, pendingByUser.get(profile.id)),
    })).sort((a, b) => Number(Boolean(b.pendingStudentRequestId)) - Number(Boolean(a.pendingStudentRequestId))),
    totalCount,
    page: currentPage,
    profileError: null,
    requestsError,
  };
}

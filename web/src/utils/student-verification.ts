import type { SupabaseClient } from "@supabase/supabase-js";
import {
  hasVerifiedStudentId,
  resolvePostAuthDestination,
  verificationPath,
} from "./uth-auth";

export const verificationLoadErrorMessage =
  "Không thể kiểm tra trạng thái xác minh. Vui lòng thử lại.";

export type VerificationRequestStatus = "PENDING" | "REJECTED" | "NONE";

export interface StudentVerificationViewState {
  knownStatus: VerificationRequestStatus | null;
  submittedStudentId: string | null;
  rejectionReason: string | null;
  loadError: string | null;
}

export type StudentVerificationLoadResult =
  | { kind: "unauthenticated" }
  | { kind: "verified"; redirectTo: string }
  | {
      kind: "resolved";
      requestStatus: VerificationRequestStatus;
      studentId: string | null;
      rejectionReason: string | null;
    }
  | { kind: "error"; message: string };

export const initialStudentVerificationViewState: StudentVerificationViewState = {
  knownStatus: null,
  submittedStudentId: null,
  rejectionReason: null,
  loadError: null,
};

const UNAUTHENTICATED_AUTH_CODES = new Set([
  "session_not_found",
  "session_expired",
  "bad_jwt",
  "invalid_jwt",
  "user_not_found",
]);

export function isUnauthenticatedAuthError(error: unknown): boolean {
  if (error === null || typeof error !== "object") return false;
  const candidate = error as {
    name?: unknown;
    status?: unknown;
    code?: unknown;
  };
  if (candidate.name === "AuthSessionMissingError") return true;
  if (candidate.status === 401) return true;
  if (
    typeof candidate.code === "string" &&
    UNAUTHENTICATED_AUTH_CODES.has(candidate.code)
  ) {
    return true;
  }
  return false;
}

export async function loadStudentVerificationState(
  client: SupabaseClient,
): Promise<StudentVerificationLoadResult> {
  try {
    const { data: authData, error: authError } = await client.auth.getUser();
    if (authError) {
      return isUnauthenticatedAuthError(authError)
        ? { kind: "unauthenticated" }
        : { kind: "error", message: verificationLoadErrorMessage };
    }
    const user = authData?.user;
    if (!user) {
      return { kind: "unauthenticated" };
    }

    const [profileRes, requestRes] = await Promise.all([
      client
        .from("profiles")
        .select("student_id, student_id_verified, role")
        .eq("id", user.id)
        .maybeSingle(),
      client
        .from("student_verification_requests")
        .select("student_id, status, rejection_reason")
        .eq("user_id", user.id)
        .order("created_at", { ascending: false })
        .limit(1)
        .maybeSingle(),
    ]);

    if (profileRes.error || requestRes.error) {
      return { kind: "error", message: verificationLoadErrorMessage };
    }

    const profile = profileRes.data as {
      student_id?: string | null;
      student_id_verified?: boolean | null;
      role?: string | null;
    } | null;
    const latestRequest = requestRes.data as {
      student_id?: string | null;
      status?: string | null;
      rejection_reason?: string | null;
    } | null;

    if (profile?.role === "admin" || hasVerifiedStudentId(profile)) {
      return {
        kind: "verified",
        redirectTo: resolvePostAuthDestination(
          profile?.role,
          true,
          null,
          verificationPath,
        ),
      };
    }

    if (latestRequest?.status === "PENDING") {
      return {
        kind: "resolved",
        requestStatus: "PENDING",
        studentId: latestRequest.student_id ?? profile?.student_id ?? null,
        rejectionReason: null,
      };
    }

    if (latestRequest?.status === "REJECTED") {
      return {
        kind: "resolved",
        requestStatus: "REJECTED",
        studentId: latestRequest.student_id ?? null,
        rejectionReason: latestRequest.rejection_reason ?? null,
      };
    }

    return {
      kind: "resolved",
      requestStatus: "NONE",
      studentId: profile?.student_id ?? null,
      rejectionReason: null,
    };
  } catch (error) {
    if (isUnauthenticatedAuthError(error)) {
      return { kind: "unauthenticated" };
    }
    return { kind: "error", message: verificationLoadErrorMessage };
  }
}

export function applyVerificationLoadResult(
  prev: StudentVerificationViewState,
  result: StudentVerificationLoadResult,
): StudentVerificationViewState {
  if (result.kind === "resolved") {
    return {
      knownStatus: result.requestStatus,
      submittedStudentId: result.studentId,
      rejectionReason: result.rejectionReason,
      loadError: null,
    };
  }
  if (result.kind === "error") {
    return {
      ...prev,
      loadError: result.message,
    };
  }
  return prev;
}

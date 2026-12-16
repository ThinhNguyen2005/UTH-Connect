"use client";

import { useCallback, useEffect, useRef, useState, type FormEvent } from "react";
import { useRouter } from "next/navigation";
import { CheckCircle2, Clock } from "lucide-react";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import {
  applyVerificationLoadResult,
  initialStudentVerificationViewState,
  loadStudentVerificationState,
  type StudentVerificationViewState,
} from "@/utils/student-verification";
import { profileUnavailableMessage, verificationPath } from "@/utils/uth-auth";

export default function StudentVerificationPage({ searchParams }: {
  searchParams: { retry?: string | string[] };
}) {
  const router = useRouter();
  const busy = useRef(false);
  const [studentId, setStudentId] = useState("");
  const [viewState, setViewState] = useState<StudentVerificationViewState>(
    initialStudentVerificationViewState,
  );
  const [isCheckingStatus, setIsCheckingStatus] = useState(searchParams.retry !== "profile");
  const [isBusy, setIsBusy] = useState(false);
  const [submitError, setSubmitError] = useState("");

  const refreshVerificationStatus = useCallback(async () => {
    setIsCheckingStatus(true);
    setSubmitError("");
    try {
      const result = await loadStudentVerificationState(supabaseBrowserClient);
      if (result.kind === "unauthenticated") {
        router.replace("/login");
        return;
      }
      if (result.kind === "verified") {
        router.replace(result.redirectTo);
        return;
      }
      setViewState((prev) => applyVerificationLoadResult(prev, result));
    } finally {
      setIsCheckingStatus(false);
    }
  }, [router]);

  useEffect(() => {
    if (searchParams.retry === "profile") return;
    void refreshVerificationStatus();
  }, [searchParams.retry, refreshVerificationStatus]);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (
      busy.current ||
      isCheckingStatus ||
      viewState.knownStatus === null ||
      viewState.knownStatus === "PENDING"
    ) {
      return;
    }
    const id = studentId.trim();
    if (!/^[0-9]{8,12}$/.test(id)) {
      setSubmitError("MSSV phải gồm 8–12 chữ số.");
      return;
    }

    busy.current = true;
    setIsBusy(true);
    setSubmitError("");
    try {
      const { data, error } = await supabaseBrowserClient.rpc("submit_student_verification_request", { p_student_id: id });
      if (error?.message.includes("idx_student_verif_pending_unique")) {
        setViewState({
          knownStatus: "PENDING",
          submittedStudentId: id,
          rejectionReason: null,
          loadError: null,
        });
      } else if (error?.message === "STUDENT_ID_ALREADY_TAKEN" || error?.message.includes("STUDENT_ID_ALREADY_TAKEN")) {
        setSubmitError("MSSV này đã được liên kết với tài khoản khác.");
      } else if (error?.message === "EMAIL_NOT_CONFIRMED" || error?.message.includes("EMAIL_NOT_CONFIRMED")) {
        setSubmitError("Email của bạn chưa được xác thực.");
      } else if (error?.message === "STUDENT_ALREADY_VERIFIED" || error?.message.includes("STUDENT_ALREADY_VERIFIED")) {
        router.replace("/");
      } else if (error) {
        setSubmitError("Không thể gửi yêu cầu xác minh MSSV. Vui lòng thử lại.");
      } else if ((data as { status?: string } | null)?.status === "APPROVED") {
        router.replace("/");
      } else {
        setViewState({
          knownStatus: "PENDING",
          submittedStudentId: id,
          rejectionReason: null,
          loadError: null,
        });
      }
    } catch {
      setSubmitError("Không thể kết nối để gửi yêu cầu. Vui lòng thử lại.");
    } finally {
      busy.current = false;
      setIsBusy(false);
    }
  }

  async function switchAccount() {
    if (busy.current) return;
    busy.current = true;
    setIsBusy(true);
    try {
      const { error } = await supabaseBrowserClient.auth.signOut({ scope: "local" });
      if (error) throw error;
      router.replace("/login");
    } catch {
      setSubmitError("Không thể đăng xuất. Vui lòng thử lại.");
      busy.current = false;
      setIsBusy(false);
    }
  }

  const { knownStatus, submittedStudentId, rejectionReason, loadError } = viewState;
  const isPending = knownStatus === "PENDING";
  const statusLabel = isPending
    ? "Chờ quản trị viên duyệt"
    : knownStatus === "REJECTED"
      ? "Bị từ chối"
      : knownStatus === "NONE"
        ? "Chờ gửi & duyệt"
        : loadError
          ? "Chưa xác định"
          : "Đang kiểm tra...";
  const alertMessage = submitError || loadError || "";

  return (
    <main className="grid min-h-screen place-items-center bg-[#F7FAFA] p-6">
      <section className="w-full max-w-sm space-y-5 rounded-xl bg-white p-6 shadow-sm">
        <div className="space-y-2">
          <h1 className="text-xl font-semibold text-slate-900">Xác minh mã số sinh viên</h1>
          <p className="text-sm text-slate-600">
            Email sinh viên (.edu.vn) đã được xác thực, nhưng MSSV chưa thể đối chiếu tự động và cần quản trị viên duyệt.
          </p>
        </div>

        <div className="space-y-2 rounded-lg bg-[#F7FAFA] p-3 text-xs">
          <div className="flex items-center justify-between gap-2">
            <span className="text-slate-600">Email .edu.vn</span>
            <span className="inline-flex items-center gap-1 font-semibold text-[#086F73]">
              <CheckCircle2 className="h-4 w-4 text-[#64748B]" strokeWidth={1.5} />
              Đã xác thực
            </span>
          </div>
          <div className="flex items-center justify-between gap-2">
            <span className="text-slate-600">MSSV</span>
            <span className="inline-flex items-center gap-1 font-semibold text-amber-700">
              <Clock className="h-4 w-4 text-[#64748B]" strokeWidth={1.5} />
              {statusLabel}
            </span>
          </div>
        </div>

        {searchParams.retry === "profile" ? (
          <div className="space-y-3">
            <p role="alert" className="text-sm text-red-700">{profileUnavailableMessage}</p>
            <button
              type="button"
              onClick={() => window.location.replace(verificationPath)}
              className="w-full rounded-lg bg-slate-900 px-4 py-2.5 text-sm font-medium text-white"
            >
              Thử lại
            </button>
          </div>
        ) : isCheckingStatus && knownStatus === null ? (
          <p className="text-sm text-slate-500">Đang kiểm tra trạng thái MSSV...</p>
        ) : knownStatus === null ? (
          <div className="space-y-3">
            <p role="alert" className="text-sm text-red-700">
              {loadError || "Không thể kiểm tra trạng thái xác minh. Vui lòng thử lại."}
            </p>
            <button
              type="button"
              onClick={() => void refreshVerificationStatus()}
              disabled={isBusy || isCheckingStatus}
              className="w-full rounded-lg bg-slate-900 px-4 py-2.5 text-sm font-medium text-white disabled:opacity-50"
            >
              Thử lại
            </button>
          </div>
        ) : isPending ? (
          <div className="space-y-3">
            <p role="status" className="text-sm text-slate-700">
              Đã gửi yêu cầu xác minh MSSV{submittedStudentId ? ` (${submittedStudentId})` : ""}. Email đã xác thực; MSSV đang chờ quản trị viên duyệt.
            </p>
            <button
              type="button"
              onClick={() => void refreshVerificationStatus()}
              disabled={isBusy || isCheckingStatus}
              className="min-h-11 w-full rounded-lg bg-[#15BEC3] px-4 py-2.5 text-sm font-semibold text-[#062426] focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#086F73] disabled:opacity-50"
            >
              Kiểm tra lại trạng thái
            </button>
          </div>
        ) : (
          <form onSubmit={submit} className="space-y-3">
            {knownStatus === "REJECTED" && (
              <p role="status" className="rounded-lg bg-red-50 px-3 py-2 text-xs text-red-700">
                Yêu cầu trước đó{submittedStudentId ? ` (${submittedStudentId})` : ""} bị từ chối
                {rejectionReason ? `: ${rejectionReason}` : "."} Bạn có thể nhập lại MSSV đúng để gửi duyệt.
              </p>
            )}
            <label htmlFor="student-id" className="block text-sm font-medium text-slate-800">Mã số sinh viên</label>
            <input
              id="student-id"
              inputMode="numeric"
              value={studentId}
              onChange={(event) => setStudentId(event.target.value)}
              maxLength={12}
              required
              placeholder="vd: 2351050001"
              className="min-h-11 w-full rounded-lg border border-slate-300 bg-white px-3 py-2.5 text-sm text-slate-900 placeholder:text-slate-500 focus:outline-none focus:ring-2 focus:ring-[#086F73]"
            />
            <button disabled={isBusy || isCheckingStatus} className="min-h-11 w-full rounded-lg bg-[#15BEC3] px-4 py-2.5 text-sm font-semibold text-[#062426] focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#086F73] disabled:opacity-50">
              Gửi yêu cầu duyệt MSSV
            </button>
          </form>
        )}
        {alertMessage && (knownStatus !== null || submitError) && (
          <p role="alert" className="text-sm text-red-700">{alertMessage}</p>
        )}
        <button type="button" onClick={switchAccount} disabled={isBusy} className="text-sm font-medium text-slate-700 hover:text-slate-900">
          Đổi tài khoản
        </button>
      </section>
    </main>
  );
}

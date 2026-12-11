"use client";

import { useCallback, useEffect, useRef, useState, type FormEvent } from "react";
import { useRouter } from "next/navigation";
import { CheckCircle2, Clock } from "lucide-react";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { getPostLoginRedirect } from "@/utils/roles";
import { hasVerifiedStudentId, profileUnavailableMessage, verificationPath } from "@/utils/uth-auth";

type RequestStatus = "PENDING" | "APPROVED" | "REJECTED";

export default function StudentVerificationPage({ searchParams }: {
  searchParams: { retry?: string | string[] };
}) {
  const router = useRouter();
  const busy = useRef(false);
  const [studentId, setStudentId] = useState("");
  const [submittedStudentId, setSubmittedStudentId] = useState<string | null>(null);
  const [isCheckingStatus, setIsCheckingStatus] = useState(searchParams.retry !== "profile");
  const [isBusy, setIsBusy] = useState(false);
  const [requestStatus, setRequestStatus] = useState<RequestStatus | null>(null);
  const [rejectionReason, setRejectionReason] = useState<string | null>(null);
  const [errorMessage, setErrorMessage] = useState("");

  const refreshVerificationStatus = useCallback(async () => {
    setIsCheckingStatus(true);
    setErrorMessage("");
    try {
      const { data: { user } } = await supabaseBrowserClient.auth.getUser();
      if (!user) {
        router.replace("/login");
        return;
      }

      const [{ data: profile }, { data: latestRequest }] = await Promise.all([
        supabaseBrowserClient
          .from("profiles")
          .select("student_id, student_id_verified, role")
          .eq("id", user.id)
          .maybeSingle(),
        supabaseBrowserClient
          .from("student_verification_requests")
          .select("student_id, status, rejection_reason")
          .eq("user_id", user.id)
          .order("created_at", { ascending: false })
          .limit(1)
          .maybeSingle(),
      ]);

      if (profile?.role === "admin" || hasVerifiedStudentId(profile)) {
        router.replace(getPostLoginRedirect(profile?.role, true, verificationPath));
        return;
      }

      if (latestRequest?.status === "PENDING") {
        setRequestStatus("PENDING");
        setSubmittedStudentId(latestRequest.student_id ?? profile?.student_id ?? null);
        setRejectionReason(null);
      } else if (latestRequest?.status === "REJECTED") {
        setRequestStatus("REJECTED");
        setSubmittedStudentId(latestRequest.student_id ?? null);
        setRejectionReason(latestRequest.rejection_reason ?? null);
      } else {
        setRequestStatus(null);
        setSubmittedStudentId(profile?.student_id ?? null);
        setRejectionReason(null);
      }
    } catch {
      setErrorMessage("Không thể kiểm tra trạng thái xác minh. Vui lòng thử lại.");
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
    if (busy.current || requestStatus === "PENDING") return;
    const id = studentId.trim();
    if (!/^[0-9]{8,12}$/.test(id)) {
      setErrorMessage("MSSV phải gồm 8–12 chữ số.");
      return;
    }

    busy.current = true;
    setIsBusy(true);
    setErrorMessage("");
    try {
      const { data, error } = await supabaseBrowserClient.rpc("submit_student_verification_request", { p_student_id: id });
      if (error?.message.includes("idx_student_verif_pending_unique")) {
        setRequestStatus("PENDING");
        setSubmittedStudentId(id);
        setRejectionReason(null);
      } else if (error?.message === "STUDENT_ID_ALREADY_TAKEN" || error?.message.includes("STUDENT_ID_ALREADY_TAKEN")) {
        setErrorMessage("MSSV này đã được liên kết với tài khoản khác.");
      } else if (error?.message === "EMAIL_NOT_CONFIRMED" || error?.message.includes("EMAIL_NOT_CONFIRMED")) {
        setErrorMessage("Email của bạn chưa được xác thực.");
      } else if (error?.message === "STUDENT_ALREADY_VERIFIED" || error?.message.includes("STUDENT_ALREADY_VERIFIED")) {
        router.replace("/");
      } else if (error) {
        setErrorMessage("Không thể gửi yêu cầu xác minh MSSV. Vui lòng thử lại.");
      } else if ((data as { status?: string } | null)?.status === "APPROVED") {
        router.replace("/");
      } else {
        setRequestStatus("PENDING");
        setSubmittedStudentId(id);
        setRejectionReason(null);
      }
    } catch {
      setErrorMessage("Không thể kết nối để gửi yêu cầu. Vui lòng thử lại.");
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
      setErrorMessage("Không thể đăng xuất. Vui lòng thử lại.");
      busy.current = false;
      setIsBusy(false);
    }
  }

  const isPending = requestStatus === "PENDING";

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
              <CheckCircle2 className="h-4 w-4" strokeWidth={1.5} />
              Đã xác thực
            </span>
          </div>
          <div className="flex items-center justify-between gap-2">
            <span className="text-slate-600">MSSV</span>
            <span className="inline-flex items-center gap-1 font-semibold text-amber-700">
              <Clock className="h-4 w-4" strokeWidth={1.5} />
              {isPending ? "Chờ quản trị viên duyệt" : requestStatus === "REJECTED" ? "Bị từ chối" : "Chờ gửi & duyệt"}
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
        ) : isCheckingStatus ? (
          <p className="text-sm text-slate-500">Đang kiểm tra trạng thái MSSV...</p>
        ) : isPending ? (
          <div className="space-y-3">
            <p role="status" className="text-sm text-slate-700">
              Đã gửi yêu cầu xác minh MSSV{submittedStudentId ? ` (${submittedStudentId})` : ""}. Email đã xác thực; MSSV đang chờ quản trị viên duyệt.
            </p>
            <button
              type="button"
              onClick={() => void refreshVerificationStatus()}
              disabled={isBusy}
              className="w-full rounded-lg bg-[#15BEC3] px-4 py-2.5 text-sm font-semibold text-slate-950 disabled:opacity-50"
            >
              Kiểm tra lại trạng thái
            </button>
          </div>
        ) : (
          <form onSubmit={submit} className="space-y-3">
            {requestStatus === "REJECTED" && (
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
              className="w-full rounded-lg bg-[#F1F5F9] px-3 py-2.5 text-sm text-slate-900 placeholder:text-slate-400 focus:bg-white focus:outline-none focus:ring-2 focus:ring-[#15BEC3]"
            />
            <button disabled={isBusy} className="w-full rounded-lg bg-[#15BEC3] px-4 py-2.5 text-sm font-semibold text-slate-950 disabled:opacity-50">
              Gửi yêu cầu duyệt MSSV
            </button>
          </form>
        )}
        {errorMessage && <p role="alert" className="text-sm text-red-700">{errorMessage}</p>}
        <button type="button" onClick={switchAccount} disabled={isBusy} className="text-sm font-medium text-slate-700 hover:text-slate-900">
          Đổi tài khoản
        </button>
      </section>
    </main>
  );
}

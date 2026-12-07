"use client";

import { useRef, useState, type FormEvent } from "react";
import { useRouter } from "next/navigation";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { profileUnavailableMessage, verificationPath } from "@/utils/uth-auth";

export default function StudentVerificationPage({ searchParams }: {
  searchParams: { retry?: string | string[] };
}) {
  const router = useRouter();
  const busy = useRef(false);
  const [studentId, setStudentId] = useState("");
  const [isBusy, setIsBusy] = useState(false);
  const [submitted, setSubmitted] = useState(false);
  const [errorMessage, setErrorMessage] = useState("");

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (busy.current || submitted) return;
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
        setSubmitted(true);
      } else if (error?.message === "STUDENT_ID_ALREADY_TAKEN" || error?.message.includes("STUDENT_ID_ALREADY_TAKEN")) {
        setErrorMessage("MSSV này đã được liên kết với tài khoản khác.");
      } else if (error?.message === "EMAIL_NOT_CONFIRMED" || error?.message.includes("EMAIL_NOT_CONFIRMED")) {
        setErrorMessage("Email của bạn chưa được xác thực.");
      } else if (error?.message === "STUDENT_ALREADY_VERIFIED" || error?.message.includes("STUDENT_ALREADY_VERIFIED")) {
        router.replace("/");
      } else if (error) {
        setErrorMessage("Không thể lưu MSSV. Vui lòng thử lại.");
      } else if ((data as { status?: string } | null)?.status === "APPROVED") {
        router.replace("/");
      } else {
        setSubmitted(true);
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

  return (
    <main className="grid min-h-screen place-items-center bg-slate-50 p-6">
      <section className="w-full max-w-sm space-y-5 rounded-xl bg-white p-6 shadow-sm">
        <h1 className="text-xl font-semibold text-slate-900">Bổ sung mã số sinh viên</h1>
        <p className="text-sm text-slate-600">
          Email sinh viên đã được xác thực. Nhập MSSV của bạn để hoàn tất hồ sơ và vào cổng thông tin.
        </p>
        {searchParams.retry === "profile" ? (
          <div className="space-y-3">
            <p role="alert" className="text-sm text-red-700">{profileUnavailableMessage}</p>
            <button
              type="button"
              onClick={() => window.location.replace(verificationPath)}
              className="w-full rounded-lg bg-slate-900 px-4 py-2.5 text-white"
            >
              Thử lại
            </button>
          </div>
        ) : submitted ? (
          <p role="status" className="text-sm text-slate-700">Đã lưu MSSV và kích hoạt tài khoản.</p>
        ) : (
          <form onSubmit={submit} className="space-y-3">
            <label htmlFor="student-id" className="block text-sm font-medium">Mã số sinh viên</label>
            <input
              id="student-id"
              inputMode="numeric"
              value={studentId}
              onChange={(event) => setStudentId(event.target.value)}
              maxLength={12}
              required
              placeholder="vd: 2351050001"
              className="w-full rounded-lg border border-slate-300 px-3 py-2.5"
            />
            <button disabled={isBusy} className="w-full rounded-lg bg-slate-900 px-4 py-2.5 text-white disabled:opacity-50">
              Lưu và tiếp tục
            </button>
          </form>
        )}
        {errorMessage && <p role="alert" className="text-sm text-red-700">{errorMessage}</p>}
        <button type="button" onClick={switchAccount} disabled={isBusy} className="text-sm font-medium text-slate-700">
          Đổi tài khoản
        </button>
      </section>
    </main>
  );
}

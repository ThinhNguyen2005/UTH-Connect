"use client";

import React, { useState, useEffect, useRef } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { getPostLoginRedirect } from "@/utils/roles";
import { hasVerifiedStudentId, normalizeAndValidateUthIdentifier, verificationPath } from "@/utils/uth-auth";
import { ArrowLeft, ShieldAlert, CheckCircle2 } from "lucide-react";

const OTP_PATTERN = /^\d{6,8}$/;
const OTP_MAX_LENGTH = 8;

const sanitizeOtp = (raw: string) => raw.replace(/\D/g, "").slice(0, OTP_MAX_LENGTH);

export default function VerifyOtpPage() {
  const router = useRouter();
  const [email, setEmail] = useState<string>("");
  const [otp, setOtp] = useState<string>("");
  const [timeLeft, setTimeLeft] = useState<number>(0);
  const [isVerifying, setIsVerifying] = useState<boolean>(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [successMessage, setSuccessMessage] = useState<string | null>(null);

  const [isResending, setIsResending] = useState(false);
  const requestInProgress = useRef(false);
  const inputRef = useRef<HTMLInputElement | null>(null);

  useEffect(() => {
    const params = new URLSearchParams(window.location.search);
    const queryEmail = params.get("email");
    const normalized = normalizeAndValidateUthIdentifier(queryEmail);
    if (normalized) {
      setEmail(normalized);
      if (params.get("sent") === "1") setTimeLeft(30);
    } else {
      router.replace("/verify-email");
    }
  }, [router]);

  // Countdown timer from 30 seconds
  useEffect(() => {
    if (timeLeft <= 0) return;

    const interval = setInterval(() => {
      setTimeLeft((prev) => prev - 1);
    }, 1000);

    return () => clearInterval(interval);
  }, [timeLeft]);

  // Focus OTP input once email is resolved
  useEffect(() => {
    if (email) {
      inputRef.current?.focus();
    }
  }, [email]);

  const isComplete = OTP_PATTERN.test(otp);

  const handleOtpChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    setOtp(sanitizeOtp(e.target.value));
    setErrorMessage(null);
  };

  const handlePaste = (e: React.ClipboardEvent<HTMLInputElement>) => {
    e.preventDefault();
    const cleaned = sanitizeOtp(e.clipboardData.getData("text"));
    if (!cleaned) return;
    setOtp(cleaned);
    setErrorMessage(null);
  };

  const handleVerify = async (e?: React.FormEvent) => {
    if (e) e.preventDefault();
    if (!email || !isComplete || requestInProgress.current) return;

    requestInProgress.current = true;
    setIsVerifying(true);
    setErrorMessage(null);
    setSuccessMessage(null);
    try {
      const { data, error } = await supabaseBrowserClient.auth.verifyOtp({
        email,
        token: otp,
        type: "email",
      });
      if (error) {
        setErrorMessage(error.message || "Mã xác thực không hợp lệ hoặc đã hết hạn.");
        return;
      }
      if (data.session?.user?.id) {
        const { data: profile } = await supabaseBrowserClient
          .from("profiles")
          .select("student_id, student_id_verified, role")
          .eq("id", data.session.user.id)
          .maybeSingle();
        router.replace(
          getPostLoginRedirect(
            profile?.role,
            hasVerifiedStudentId(profile),
            verificationPath
          )
        );
        return;
      }
      router.replace("/login?verified=true");
    } catch {
      setErrorMessage("Không thể xác thực mã. Vui lòng kiểm tra kết nối và thử lại.");
    } finally {
      requestInProgress.current = false;
      setIsVerifying(false);
    }
  };

  const handleResend = async () => {
    if (!email || timeLeft > 0 || requestInProgress.current) return;
    requestInProgress.current = true;
    setIsResending(true);
    setErrorMessage(null);
    setSuccessMessage(null);
    try {
      const { error } = await supabaseBrowserClient.auth.resend({
        type: "signup",
        email,
        options: { emailRedirectTo: `${window.location.origin}/auth/callback` },
      });
      if (error) {
        setErrorMessage(error.status === 429
          ? "Bạn đã gửi quá nhiều yêu cầu. Vui lòng đợi rồi thử lại."
          : error.message || "Không thể gửi lại mã xác thực.");
        return;
      }
      setTimeLeft(30);
      setOtp("");
      setSuccessMessage("Đã gửi mã xác thực mới vào email.");
      inputRef.current?.focus();
    } catch {
      setErrorMessage("Không thể gửi lại mã. Vui lòng kiểm tra kết nối và thử lại.");
    } finally {
      requestInProgress.current = false;
      setIsResending(false);
    }
  };

  if (!email) return null;

  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-50 p-6">
      <div className="w-full max-w-sm rounded-xl bg-white p-8 text-center">
        {/* Back Link */}
        <div className="mb-4 flex items-center justify-start">
          <Link
            href="/login"
            className="inline-flex items-center gap-1.5 text-xs font-medium text-slate-500 transition hover:text-slate-900"
          >
            <ArrowLeft className="h-4 w-4" strokeWidth={1.5} />
            <span>Quay lại</span>
          </Link>
        </div>

        <h1 className="text-lg font-semibold leading-tight tracking-tight text-slate-900">Kiểm tra email</h1>
        <p className="mt-1 text-sm leading-relaxed text-slate-600">
          Nhập mã xác thực (6–8 chữ số) đã gửi tới <span className="font-medium text-slate-900">{email}</span>
        </p>

        {/* Feedback message */}
        {errorMessage && (
          <div className="mt-4 flex items-center justify-center gap-2 rounded-lg bg-red-50 p-3 text-left text-xs text-red-700">
            <ShieldAlert className="h-4 w-4 shrink-0 text-red-600" strokeWidth={1.5} />
            <span>{errorMessage}</span>
          </div>
        )}

        {successMessage && (
          <div className="mt-4 flex items-center justify-center gap-2 rounded-lg bg-emerald-50 p-3 text-left text-xs text-emerald-800">
            <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" strokeWidth={1.5} />
            <span>{successMessage}</span>
          </div>
        )}

        {/* OTP Input Form (supports 6–8 digit codes) */}
        <form onSubmit={handleVerify} className="mt-6">
          <label htmlFor="otp" className="sr-only">
            Mã xác thực OTP (6–8 chữ số)
          </label>
          <input
            id="otp"
            ref={inputRef}
            type="text"
            inputMode="numeric"
            pattern="[0-9]{6,8}"
            maxLength={OTP_MAX_LENGTH}
            autoComplete="one-time-code"
            value={otp}
            onChange={handleOtpChange}
            onPaste={handlePaste}
            placeholder="12345678"
            className="w-full rounded-lg bg-slate-100 px-4 py-3 text-center font-mono text-xl font-semibold tracking-widest tabular-nums text-slate-900 outline-none transition placeholder:text-slate-400 focus:bg-white focus:ring-2 focus:ring-slate-900"
          />

          {/* Verify Button */}
          <button
            id="verify"
            type="submit"
            disabled={!isComplete || isVerifying || isResending}
            className="mt-6 w-full rounded-lg bg-slate-900 py-2.5 text-sm font-medium text-white transition hover:bg-slate-800 active:scale-[0.98] disabled:cursor-not-allowed disabled:opacity-40"
          >
            {isVerifying ? "Đang xác thực…" : "Xác thực"}
          </button>
        </form>

        {/* Resend Countdown */}
        <div id="resend" className="mt-4 space-y-2 text-xs text-slate-500">
          {timeLeft > 0 ? (
            <div className="tabular-nums">
              Gửi lại mã sau 0:{timeLeft < 10 ? `0${timeLeft}` : timeLeft}
            </div>
          ) : (
            <div>
              Chưa nhận được mã?{" "}
              <button
                type="button"
                onClick={handleResend}
                disabled={isResending || isVerifying}
                className="font-medium text-slate-900 underline hover:text-black"
              >
                {isResending ? "Đang gửi…" : "Gửi lại mã"}
              </button>
            </div>
          )}
          <div>
            <Link
              href={`/verify-email?email=${encodeURIComponent(email)}`}
              className="text-slate-500 underline hover:text-slate-900"
            >
              Hoặc gửi lại liên kết xác thực qua email
            </Link>
          </div>
        </div>
      </div>
    </div>
  );
}

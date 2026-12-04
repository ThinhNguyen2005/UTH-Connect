"use client";

import React, { useState, useEffect, useRef } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { hasVerifiedStudentId, normalizeAndValidateUthIdentifier, verificationPath } from "@/utils/uth-auth";
import { ArrowLeft, ShieldAlert, CheckCircle2 } from "lucide-react";

export default function VerifyOtpPage() {
  const router = useRouter();
  const [email, setEmail] = useState<string>("");
  const [digits, setDigits] = useState<string[]>(["", "", "", "", "", ""]);
  const [timeLeft, setTimeLeft] = useState<number>(0);
  const [isVerifying, setIsVerifying] = useState<boolean>(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [successMessage, setSuccessMessage] = useState<string | null>(null);

  const [isResending, setIsResending] = useState(false);
  const requestInProgress = useRef(false);
  const inputRefs = useRef<(HTMLInputElement | null)[]>([]);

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

  // Focus first input on mount
  useEffect(() => {
    inputRefs.current[0]?.focus();
  }, []);

  const isComplete = digits.every((d) => d.trim() !== "");

  const handleInputChange = (e: React.ChangeEvent<HTMLInputElement>, index: number) => {
    const rawVal = e.target.value.replace(/\D/g, "");
    const singleDigit = rawVal.slice(-1); // Take last digit if user types over

    const newDigits = [...digits];
    newDigits[index] = singleDigit;
    setDigits(newDigits);
    setErrorMessage(null);

    // Advance to next box if digit entered
    if (singleDigit && index < digits.length - 1) {
      inputRefs.current[index + 1]?.focus();
    }
  };

  const handleKeyDown = (e: React.KeyboardEvent<HTMLInputElement>, index: number) => {
    if (e.key === "Backspace" && !digits[index] && index > 0) {
      // Step back on Backspace from an empty box
      inputRefs.current[index - 1]?.focus();
    } else if (e.key === "ArrowLeft" && index > 0) {
      inputRefs.current[index - 1]?.focus();
    } else if (e.key === "ArrowRight" && index < digits.length - 1) {
      inputRefs.current[index + 1]?.focus();
    }
  };

  const handlePaste = (e: React.ClipboardEvent<HTMLInputElement>, startIndex: number) => {
    e.preventDefault();
    const pastedText = e.clipboardData.getData("text");
    const cleanDigits = pastedText.replace(/\D/g, "");

    if (!cleanDigits) return;

    const newDigits = [...digits];
    for (let k = 0; k < digits.length; k++) {
      if (cleanDigits[k]) {
        newDigits[k] = cleanDigits[k];
      }
    }
    setDigits(newDigits);
    setErrorMessage(null);

    // Focus the box right after the last pasted digit (up to 5)
    const nextFocus = Math.min(cleanDigits.length, digits.length - 1);
    inputRefs.current[nextFocus]?.focus();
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
        token: digits.join(""),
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
        if (profile?.role === "admin") {
          router.replace("/admin");
          return;
        }
        router.replace(hasVerifiedStudentId(profile) ? "/" : verificationPath);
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
      setDigits(["", "", "", "", "", ""]);
      setSuccessMessage("Đã gửi mã xác thực mới vào email.");
      inputRefs.current[0]?.focus();
    } catch {
      setErrorMessage("Không thể gửi lại mã. Vui lòng kiểm tra kết nối và thử lại.");
    } finally {
      requestInProgress.current = false;
      setIsResending(false);
    }
  };

  if (!email) return null;

  return (
    <div className="flex min-h-screen items-center justify-center bg-neutral-100 p-6">
      <div className="w-full max-w-sm rounded-2xl border border-neutral-200 bg-white p-8 text-center shadow-sm">
        {/* Back Link */}
        <div className="flex items-center justify-start mb-4">
          <Link
            href="/login"
            className="inline-flex items-center gap-1.5 text-xs text-neutral-500 hover:text-neutral-900 transition font-medium"
          >
            <ArrowLeft className="w-3.5 h-3.5" />
            <span>Quay lại</span>
          </Link>
        </div>

        <h1 className="text-lg font-semibold text-neutral-900">Kiểm tra email</h1>
        <p className="mt-1 text-sm text-neutral-500">
          Nhập mã 6 chữ số đã gửi tới <span className="font-medium text-neutral-800">{email}</span>
        </p>

        {/* Feedback message */}
        {errorMessage && (
          <div className="mt-4 p-3 rounded-xl bg-red-50 text-red-700 text-xs flex items-center justify-center gap-2 text-left">
            <ShieldAlert className="w-4 h-4 shrink-0 text-red-600" />
            <span>{errorMessage}</span>
          </div>
        )}

        {successMessage && (
          <div className="mt-4 p-3 rounded-xl bg-emerald-50 text-emerald-800 text-xs flex items-center justify-center gap-2 text-left">
            <CheckCircle2 className="w-4 h-4 shrink-0 text-emerald-600" />
            <span>{successMessage}</span>
          </div>
        )}

        {/* 6-digit OTP Inputs */}
        <div id="otp" className="mt-6 flex justify-center gap-2">
          {digits.map((digit, i) => (
            <input
              key={i}
              ref={(el) => {
                inputRefs.current[i] = el;
              }}
              type="text"
              inputMode="numeric"
              maxLength={1}
              autoComplete={i === 0 ? "one-time-code" : "off"}
              value={digit}
              onChange={(e) => handleInputChange(e, i)}
              onKeyDown={(e) => handleKeyDown(e, i)}
              onPaste={(e) => handlePaste(e, i)}
              className="size-12 rounded-xl border border-neutral-200 text-center text-lg font-semibold outline-none transition focus:border-neutral-900 focus:ring-4 focus:ring-neutral-900/10"
            />
          ))}
        </div>

        {/* Verify Button */}
        <button
          id="verify"
          type="button"
          onClick={() => handleVerify()}
          disabled={!isComplete || isVerifying || isResending}
          className={`mt-6 w-full rounded-xl bg-neutral-900 py-2.5 text-sm font-medium text-white transition hover:bg-neutral-800 ${
            !isComplete || isVerifying ? "cursor-not-allowed opacity-40" : ""
          }`}
        >
          {isVerifying ? "Đang xác thực…" : "Xác thực"}
        </button>

        {/* Resend Countdown */}
        <div id="resend" className="mt-4 text-xs text-neutral-400 space-y-2">
          {timeLeft > 0 ? (
            <div>
              Gửi lại mã sau 0:{timeLeft < 10 ? `0${timeLeft}` : timeLeft}
            </div>
          ) : (
            <div>
              Chưa nhận được mã?{" "}
              <button
                type="button"
                onClick={handleResend}
                disabled={isResending || isVerifying}
                className="font-medium text-neutral-900 underline hover:text-black"
              >
                {isResending ? "Đang gửi…" : "Gửi lại mã"}
              </button>
            </div>
          )}
          <div>
            <Link
              href={`/verify-email?email=${encodeURIComponent(email)}`}
              className="text-neutral-500 underline hover:text-neutral-800"
            >
              Hoặc gửi lại liên kết xác thực qua email
            </Link>
          </div>
        </div>
      </div>
    </div>
  );
}

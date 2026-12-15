"use client";

import React, { useState, useEffect } from "react";
import Link from "next/link";
import { Check, Mail } from "lucide-react";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { invalidIdentifierMessage, normalizeAndValidateUthIdentifier } from "@/utils/uth-auth";

export default function VerifyEmailPage() {
  const [email, setEmail] = useState("");
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [sends, setSends] = useState(0);
  const [wait, setWait] = useState(30);
  const [left, setLeft] = useState(0);
  const [isResending, setIsResending] = useState(false);

  useEffect(() => {
    if (typeof window !== "undefined") {
      const params = new URLSearchParams(window.location.search);
      const queryEmail = params.get("email")?.trim() || "";
      const alreadySent = params.get("sent") === "1";
      if (queryEmail) {
        setEmail(queryEmail);
        if (alreadySent) {
          setSends(1);
          setLeft(30);
        }
      }
    }
  }, []);

  useEffect(() => {
    if (left <= 0) return;
    const interval = setInterval(() => {
      setLeft((prev) => prev - 1);
    }, 1000);
    return () => clearInterval(interval);
  }, [left]);

  const handleResend = async () => {
    if (left > 0 || isResending) return;

    const targetEmail = normalizeAndValidateUthIdentifier(email);
    if (!targetEmail) {
      setErrorMessage(invalidIdentifierMessage);
      return;
    }

    setIsResending(true);
    setErrorMessage(null);

    try {
      const origin = window.location.origin;
      const { error } = await supabaseBrowserClient.auth.resend({
        type: "signup",
        email: targetEmail,
        options: {
          emailRedirectTo: `${origin}/auth/callback`,
        },
      });
      if (error) {
        setErrorMessage(
          error.status === 429 || error.message.toLowerCase().includes("rate limit")
            ? "Bạn đã gửi quá nhiều yêu cầu. Vui lòng đợi ít phút rồi thử lại."
            : error.message || "Không thể gửi email xác thực. Vui lòng thử lại."
        );
      } else {
        setEmail(targetEmail);
        // Each retry costs a little more patience than the last
        const nextWait = sends === 0 ? 30 : Math.min(wait * 2, 120);
        setSends((prev) => prev + 1);
        setWait(nextWait);
        setLeft(nextWait);
        setErrorMessage(null);
      }
    } catch {
      setErrorMessage("Không thể kết nối đến máy chủ.");
    } finally {
      setIsResending(false);
    }
  };

  const isLocked = left > 0 || isResending || !email.trim();

  return (
    <div className="flex min-h-screen items-center justify-center bg-[#F8FAFC] px-6 py-14">
      <div className="w-full max-w-sm rounded-xl bg-white p-7 shadow-subtle">
        {/* Monochrome Lucide Mail Icon */}
        <div className="mb-4 flex items-center text-slate-500">
          <Mail className="h-5 w-5 stroke-[1.75]" aria-hidden="true" />
        </div>

        {sends > 0 ? (
          <>
            <h1 className="text-lg font-bold tracking-tight text-slate-900">
              Kiểm tra hộp thư của bạn
            </h1>
            <p className="mt-1.5 text-sm leading-relaxed text-slate-600">
              Chúng tôi đã gửi liên kết và mã xác thực OTP tới{" "}
              <span className="font-semibold text-slate-900">{email}</span>
              <Link
                href="/register"
                className="ml-1 text-slate-500 underline underline-offset-4 hover:text-slate-900"
              >
                đổi email
              </Link>
            </p>
          </>
        ) : (
          <>
            <h1 className="text-lg font-bold tracking-tight text-slate-900">
              Xác thực email sinh viên
            </h1>
            <p className="mt-1.5 text-sm leading-relaxed text-slate-600">
              Nhập email sinh viên (.edu.vn) để nhận mã OTP và liên kết xác thực.
            </p>
            <div className="mt-4">
              <input
                type="text"
                value={email}
                onChange={(e) => {
                  setEmail(e.target.value);
                  setErrorMessage(null);
                }}
                placeholder="sinhvien@ut.edu.vn"
                aria-label="Email sinh viên (.edu.vn)"
                className="w-full rounded-lg bg-[#F1F5F9] px-3.5 py-2.5 text-sm text-slate-900 placeholder:text-slate-400 outline-none focus:bg-white focus:ring-2 focus:ring-slate-900/15 transition"
              />
            </div>
          </>
        )}

        {errorMessage && (
          <div
            role="alert"
            className="mt-4 rounded-lg bg-red-50 p-3 text-left text-xs text-red-700 leading-relaxed"
          >
            {errorMessage}
          </div>
        )}

        {/* Hints Checklist (Tonal Layering, Lucide Check) */}
        <ul className="mt-5 space-y-2 rounded-lg bg-[#F8FAFC] p-4 text-left text-xs text-slate-600">
          <li className="flex items-start gap-2">
            <Check
              aria-hidden="true"
              className="mt-0.5 h-3.5 w-3.5 shrink-0 text-slate-500 stroke-[1.75]"
            />
            <span className="leading-relaxed">
              Bạn có thể nhập trực tiếp mã OTP hoặc nhấn vào liên kết trong email.
            </span>
          </li>
          <li className="flex items-start gap-2">
            <Check
              aria-hidden="true"
              className="mt-0.5 h-3.5 w-3.5 shrink-0 text-slate-500 stroke-[1.75]"
            />
            <span className="leading-relaxed tabular-nums">
              Mã và liên kết có hiệu lực trong 60 phút, dùng một lần.
            </span>
          </li>
          <li className="flex items-start gap-2">
            <Check
              aria-hidden="true"
              className="mt-0.5 h-3.5 w-3.5 shrink-0 text-slate-500 stroke-[1.75]"
            />
            <span className="leading-relaxed">
              Kiểm tra cả thư mục Spam / Junk nếu chưa thấy email đến.
            </span>
          </li>
        </ul>

        {email.trim() && (
          <Link
            href={`/verify-otp?email=${encodeURIComponent(email.trim())}`}
            className="mt-5 inline-flex w-full items-center justify-center rounded-lg bg-slate-900 py-2.5 text-sm font-semibold text-white transition hover:bg-slate-800 active:scale-[0.98]"
          >
            Nhập mã xác thực OTP
          </Link>
        )}

        {/* Resend Button (Secondary Tonal Button, no border) */}
        <button
          id="resendBtn"
          type="button"
          onClick={handleResend}
          disabled={isLocked}
          className={`mt-2.5 w-full rounded-lg bg-[#F1F5F9] py-2.5 text-sm font-medium transition tabular-nums ${isLocked
              ? "cursor-not-allowed text-slate-400"
              : "text-slate-700 hover:bg-[#E2E8F0] active:scale-[0.98]"
            }`}
        >
          {isResending
            ? "Đang gửi..."
            : left > 0
              ? `Gửi lại email sau ${left}s`
              : sends > 0
                ? "Gửi lại email xác thực"
                : "Gửi email xác thực"}
        </button>

        {/* Sent Counter Note */}
        {sends > 0 && (
          <p id="resendNote" className="mt-2.5 text-xs text-slate-400 tabular-nums">
            Đã gửi {sends === 1 ? "1 lần" : `${sends} lần`} tới địa chỉ này.
          </p>
        )}

        {/* Contact Support Footer (Whitespace separation, no border) */}
        <p className="mt-5 text-xs text-slate-400">
          Chưa nhận được email?{" "}
          <a
            href="mailto:support@ut.edu.vn"
            className="font-medium text-slate-600 underline underline-offset-4 hover:text-slate-900"
          >
            Liên hệ hỗ trợ
          </a>
        </p>
      </div>
    </div>
  );
}

"use client";

import React, { useState, useEffect } from "react";
import Link from "next/link";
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
    <div className="flex min-h-screen items-center justify-center bg-neutral-50 px-6 py-14">
      <div className="w-full max-w-sm rounded-2xl border border-neutral-200 bg-white p-7 text-center shadow-sm">
        {/* Envelope Tile */}
        <div className="mx-auto mb-5 grid h-12 w-12 place-items-center rounded-full bg-neutral-100 text-neutral-700">
          <svg
            aria-hidden="true"
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            strokeWidth="1.8"
            strokeLinecap="round"
            strokeLinejoin="round"
            className="h-5 w-5"
          >
            <rect x="3" y="5" width="18" height="14" rx="2" />
            <path d="m4 7 8 6 8-6" />
          </svg>
        </div>

        {sends > 0 ? (
          <>
            <h1 className="text-lg font-semibold text-neutral-900">Kiểm tra hộp thư của bạn</h1>
            <p className="mt-1.5 text-sm leading-relaxed text-neutral-500">
              Chúng tôi đã gửi liên kết và mã xác thực 6 chữ số tới{" "}
              <span className="font-medium text-neutral-900">{email}</span>
              <Link
                href="/register"
                className="ml-1 text-neutral-500 underline underline-offset-4 hover:text-neutral-900"
              >
                đổi email
              </Link>
            </p>
          </>
        ) : (
          <>
            <h1 className="text-lg font-semibold text-neutral-900">Xác thực email sinh viên</h1>
            <p className="mt-1.5 text-sm leading-relaxed text-neutral-500">
              Nhập email sinh viên (.edu.vn) để nhận mã OTP và liên kết xác thực.
            </p>
            <div className="mt-4 text-left">
              <input
                type="text"
                value={email}
                onChange={(e) => {
                  setEmail(e.target.value);
                  setErrorMessage(null);
                }}
                placeholder="sinhvien@ut.edu.vn"
                aria-label="Email sinh viên (.edu.vn)"
                className="w-full rounded-lg border border-neutral-200 px-3.5 py-2.5 text-sm outline-none ring-neutral-900/10 focus:border-neutral-900 focus:ring-4 transition"
              />
            </div>
          </>
        )}

        {errorMessage && (
          <div
            role="alert"
            className="mt-4 rounded-xl bg-red-50 p-3 text-left text-xs text-red-700"
          >
            {errorMessage}
          </div>
        )}

        {/* Hints Checklist */}
        <ul className="mt-6 space-y-2 rounded-xl bg-neutral-50 p-4 text-left text-xs text-neutral-600">
          <li className="flex items-start gap-2">
            <svg
              aria-hidden="true"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              strokeWidth="1.8"
              strokeLinecap="round"
              strokeLinejoin="round"
              className="mt-0.5 h-3.5 w-3.5 shrink-0 text-neutral-700"
            >
              <path d="m5 12.5 4.25 4.25L19 7" />
            </svg>
            <span>Bạn có thể nhập trực tiếp mã OTP 6 chữ số hoặc nhấn vào liên kết trong email.</span>
          </li>
          <li className="flex items-start gap-2">
            <svg
              aria-hidden="true"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              strokeWidth="1.8"
              strokeLinecap="round"
              strokeLinejoin="round"
              className="mt-0.5 h-3.5 w-3.5 shrink-0 text-neutral-700"
            >
              <path d="m5 12.5 4.25 4.25L19 7" />
            </svg>
            <span>Mã và liên kết có hiệu lực trong 60 phút, dùng một lần.</span>
          </li>
          <li className="flex items-start gap-2">
            <svg
              aria-hidden="true"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              strokeWidth="1.8"
              strokeLinecap="round"
              strokeLinejoin="round"
              className="mt-0.5 h-3.5 w-3.5 shrink-0 text-neutral-700"
            >
              <path d="m5 12.5 4.25 4.25L19 7" />
            </svg>
            <span>Kiểm tra cả thư mục Spam / Junk nếu chưa thấy email đến.</span>
          </li>
        </ul>

        {email.trim() && (
          <Link
            href={`/verify-otp?email=${encodeURIComponent(email.trim())}`}
            className="mt-5 inline-flex w-full items-center justify-center rounded-lg bg-neutral-900 py-2.5 text-sm font-medium text-white transition hover:bg-neutral-800"
          >
            Nhập mã xác thực 6 chữ số
          </Link>
        )}

        {/* Resend Button */}
        <button
          id="resendBtn"
          type="button"
          onClick={handleResend}
          disabled={isLocked}
          className={`mt-3 w-full rounded-lg border border-neutral-200 py-2.5 text-sm font-medium transition ${
            isLocked
              ? "cursor-not-allowed text-neutral-400"
              : "text-neutral-700 hover:bg-neutral-50 active:scale-[0.99]"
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
          <p id="resendNote" className="mt-2 text-xs text-neutral-400">
            Sent {sends === 1 ? "once" : `${sends} times`} to this address.
          </p>
        )}

        {/* Contact Support Footer */}
        <p className="mt-6 border-t border-neutral-200 pt-4 text-xs text-neutral-400">
          Nothing arrived?{" "}
          <a
            href="mailto:support@ut.edu.vn"
            className="font-medium text-neutral-600 underline underline-offset-4 hover:text-neutral-900"
          >
            Contact support
          </a>
        </p>
      </div>
    </div>
  );
}

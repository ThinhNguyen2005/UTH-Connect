"use client";

import { getErrorMessage } from "@/utils/errorMessage";
import React, { useEffect, useState } from "react";
import Link from "next/link";
import Image from "next/image";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { invalidIdentifierMessage, normalizeAndValidateUthIdentifier } from "@/utils/uth-auth";
import {
  ShieldAlert,
  CheckCircle2,
  Loader2,
  ArrowLeft,
  Mail,
} from "lucide-react";

export default function ForgotPasswordPage() {
  const [identifier, setIdentifier] = useState("");
  const [isLoading, setIsLoading] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [successEmail, setSuccessEmail] = useState<string | null>(null);
  const [cooldown, setCooldown] = useState(0);

  useEffect(() => {
    if (cooldown <= 0) return;
    const timer = window.setTimeout(() => setCooldown(cooldown - 1), 1000);
    return () => window.clearTimeout(timer);
  }, [cooldown]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (isLoading || cooldown > 0) return;
    const normalizedEmail = normalizeAndValidateUthIdentifier(identifier);
    setErrorMessage(null);
    if (!normalizedEmail) {
      setErrorMessage(invalidIdentifierMessage);
      return;
    }

    setIsLoading(true);

    try {
      const origin = window.location.origin;
      const { error } = await supabaseBrowserClient.auth.resetPasswordForEmail(
        normalizedEmail,
        {
          redirectTo: `${origin}/auth/callback?next=/reset-password`,
        }
      );

      if (error) {
        setErrorMessage(
          error.status === 429 || error.message.toLowerCase().includes("rate limit")
            ? "Bạn đã gửi quá nhiều yêu cầu. Vui lòng đợi ít phút rồi thử lại."
            : error.message
        );
      } else {
        setSuccessEmail(normalizedEmail);
        setCooldown(60);
      }
    } catch (err: unknown) {
      setErrorMessage(getErrorMessage(err, "Đã xảy ra lỗi kết nối. Vui lòng thử lại."));
    } finally {
      setIsLoading(false);
    }
  };

  return (
    <div className="min-h-screen bg-[#F8FAFC] flex flex-col justify-center py-12 sm:px-6 lg:px-8">
      <div className="sm:mx-auto sm:w-full sm:max-w-md px-4 sm:px-0">
        <div className="flex justify-center">
          <Image
            src="/icon-uth.png"
            alt="UTH Connect"
            width={64}
            height={64}
            className="h-16 w-16 object-contain"
            priority
          />
        </div>
        <h2 className="mt-4 text-center text-2xl font-bold tracking-tight text-slate-900">
          Quên mật khẩu
        </h2>
        <p className="mt-1 text-center text-sm text-slate-600">
          Nhận liên kết đặt lại mật khẩu an toàn qua email trường của bạn
        </p>
      </div>

      <div className="mt-8 sm:mx-auto sm:w-full sm:max-w-md px-4 sm:px-0">
        <div className="bg-white py-8 px-6 shadow-subtle rounded-xl sm:px-10">
          {errorMessage && (
            <div className="mb-5 rounded-lg bg-rose-50 p-3.5 flex items-start gap-2.5">
              <ShieldAlert className="h-5 w-5 text-rose-600 stroke-[1.75] shrink-0 mt-0.5" />
              <p className="text-sm text-rose-800 leading-relaxed">{errorMessage}</p>
            </div>
          )}

          {successEmail ? (
            <div className="space-y-5">
              <div className="rounded-lg bg-emerald-50/80 p-4 flex items-start gap-3">
                <CheckCircle2 className="h-5 w-5 text-emerald-700 stroke-[1.75] shrink-0 mt-0.5" />
                <div className="space-y-1.5 text-left">
                  <h3 className="text-sm font-semibold text-slate-900">
                    Đã gửi email khôi phục!
                  </h3>
                  <p className="text-xs text-slate-600 leading-relaxed">
                    Chúng tôi đã gửi một liên kết đặt lại mật khẩu đến{" "}
                    <span className="font-semibold text-slate-900">{successEmail}</span>.
                  </p>
                  <p className="text-xs text-slate-500 leading-relaxed">
                    Vui lòng kiểm tra hộp thư (bao gồm cả thư mục Spam/Rác) và nhấn vào liên kết để tạo mật khẩu mới.
                  </p>
                </div>
              </div>

              <div className="pt-1 flex flex-col gap-3">
                <button
                  type="button"
                  onClick={handleSubmit}
                  disabled={cooldown > 0 || isLoading}
                  className="w-full inline-flex justify-center items-center py-2.5 px-4 rounded-lg text-sm font-medium text-slate-700 bg-[#F1F5F9] hover:bg-[#E2E8F0] active:scale-[0.98] disabled:opacity-50 transition tabular-nums"
                >
                  {isLoading ? (
                    <Loader2 className="h-4 w-4 animate-spin mr-2" />
                  ) : null}
                  {cooldown > 0
                    ? `Gửi lại sau ${cooldown}s`
                    : "Gửi lại email xác nhận"}
                </button>

                <Link
                  href="/login"
                  className="inline-flex items-center justify-center gap-1.5 text-sm font-medium text-slate-600 hover:text-slate-900 pt-1 transition"
                >
                  <ArrowLeft className="h-4 w-4 stroke-[1.75]" />
                  Quay lại đăng nhập
                </Link>
              </div>
            </div>
          ) : (
            <form onSubmit={handleSubmit} className="space-y-5">
              <div>
                <label
                  htmlFor="identifier"
                  className="block text-sm font-medium text-slate-700"
                >
                  Email sinh viên hoặc MSSV
                </label>
                <div className="mt-1.5 relative rounded-lg">
                  <input
                    id="identifier"
                    type="text"
                    value={identifier}
                    onChange={(e) => setIdentifier(e.target.value)}
                    placeholder="VD: 2151120000 hoặc user@ut.edu.vn"
                    required
                    className="block w-full rounded-lg bg-[#F1F5F9] px-3.5 py-2.5 pr-9 text-slate-900 placeholder:text-slate-400 focus:bg-white focus:outline-none focus:ring-2 focus:ring-slate-900/15 sm:text-sm transition"
                  />
                  <div className="absolute inset-y-0 right-0 pr-3 flex items-center pointer-events-none text-slate-400">
                    <Mail className="h-4 w-4 stroke-[1.5]" />
                  </div>
                </div>
                <p className="mt-1.5 text-xs text-slate-500 leading-relaxed">
                  Nếu nhập MSSV, hệ thống sẽ tự động gửi đến địa chỉ <code>@ut.edu.vn</code> của bạn.
                </p>
              </div>

              <button
                type="submit"
                disabled={isLoading}
                className="w-full flex justify-center items-center py-2.5 px-4 rounded-lg text-sm font-semibold text-white bg-slate-900 hover:bg-slate-800 active:scale-[0.98] focus:outline-none focus:ring-2 focus:ring-slate-900/20 disabled:opacity-50 transition"
              >
                {isLoading ? (
                  <Loader2 className="h-4 w-4 animate-spin mr-2" />
                ) : null}
                Gửi liên kết đặt lại mật khẩu
              </button>

              <div className="text-center pt-1">
                <Link
                  href="/login"
                  className="inline-flex items-center gap-1.5 text-sm font-medium text-slate-600 hover:text-slate-900 transition"
                >
                  <ArrowLeft className="h-4 w-4 stroke-[1.75]" />
                  Quay lại đăng nhập
                </Link>
              </div>
            </form>
          )}
        </div>
      </div>
    </div>
  );
}

"use client";

import React, { useState, useEffect } from "react";
import Link from "next/link";
import Image from "next/image";
import { authProvider } from "@/providers/auth-provider";
import { normalizeAndValidateUthIdentifier } from "@/utils/uth-auth";
import {
  ShieldAlert,
  CheckCircle2,
  Eye,
  EyeOff,
  Loader2,
} from "lucide-react";

export default function LoginPage() {
  const [mode, setMode] = useState<"login" | "register">("login");
  const [email, setEmail] = useState("");
  const [studentId, setStudentId] = useState("");
  const [password, setPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [fullName, setFullName] = useState("");
  const [rememberMe, setRememberMe] = useState(true);
  const [showPassword, setShowPassword] = useState(false);

  const [isLoading, setIsLoading] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [successMessage, setSuccessMessage] = useState<string | null>(null);
  const [unconfirmedEmail, setUnconfirmedEmail] = useState<string | null>(null);

  useEffect(() => {
    if (typeof window !== "undefined") {
      const params = new URLSearchParams(window.location.search);
      const hash = window.location.hash.substring(1);
      const hashParams = new URLSearchParams(hash);

      const type = hashParams.get("type");
      if (type === "recovery") {
        window.location.href = `/reset-password${window.location.hash}`;
        return;
      }

      const err = params.get("error") || hashParams.get("error");
      const errCode = hashParams.get("error_code");
      const errDesc = hashParams.get("error_description");
      const msg = params.get("message");
      const verified = params.get("verified");

      if (errCode === "otp_expired") {
        setErrorMessage("Liên kết xác thực hoặc đặt lại mật khẩu đã hết hạn. Vui lòng gửi lại yêu cầu.");
      } else if (err === "auth_callback_failed") {
        setErrorMessage("Xác thực không thành công hoặc phiên làm việc đã hết hạn.");
      } else if (err === "domain_restriction") {
        setErrorMessage("Chỉ chấp nhận email sinh viên có đuôi .edu.vn.");
      } else if (errDesc || err || errCode) {
        setErrorMessage("Xác thực không thành công. Vui lòng thử lại.");
      }

      if (verified === "true") {
        setSuccessMessage("Xác thực email thành công! Bạn có thể đăng nhập ngay bây giờ.");
      } else if (msg === "password_reset") {
        setSuccessMessage("Đặt lại mật khẩu thành công. Vui lòng đăng nhập bằng mật khẩu mới.");
      } else if (msg === "check_email") {
        setSuccessMessage("Đăng ký thành công! Vui lòng kiểm tra email trường để xác nhận tài khoản.");
      }
    }
  }, []);

  const handleTabChange = (newMode: "login" | "register") => {
    setMode(newMode);
    setErrorMessage(null);
    setSuccessMessage(null);
    setUnconfirmedEmail(null);
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMessage(null);
    setSuccessMessage(null);
    setUnconfirmedEmail(null);

    const cleanEmail = email.trim();
    if (!cleanEmail) {
      setErrorMessage("Vui lòng nhập email sinh viên (.edu.vn) hoặc MSSV.");
      return;
    }

    if (!password) {
      setErrorMessage("Vui lòng nhập mật khẩu.");
      return;
    }

    setIsLoading(true);

    if (mode === "register") {
      if (!fullName.trim()) {
        setErrorMessage("Vui lòng nhập họ và tên của bạn.");
        setIsLoading(false);
        return;
      }
      const cleanStudentId = studentId.trim();
      if (cleanStudentId && !/^[0-9]{8,12}$/.test(cleanStudentId)) {
        setErrorMessage("Mã số sinh viên (MSSV) phải gồm 8–12 chữ số.");
        setIsLoading(false);
        return;
      }
      if (password.length < 6) {
        setErrorMessage("Mật khẩu phải có tối thiểu 6 ký tự.");
        setIsLoading(false);
        return;
      }
      if (password !== confirmPassword) {
        setErrorMessage("Mật khẩu xác nhận không khớp.");
        setIsLoading(false);
        return;
      }

      try {
        const res = await authProvider.register?.({
          email: cleanEmail,
          password,
          name: fullName.trim(),
          studentId: cleanStudentId || undefined,
        });

        if (res?.success) {
          if (res.redirectTo?.includes("check_email")) {
            setSuccessMessage("Đăng ký thành công! Vui lòng kiểm tra hộp thư email .edu.vn để xác thực.");
            setIsLoading(false);
          } else {
            setSuccessMessage("Đăng ký thành công! Đang chuyển hướng...");
            window.location.href = res.redirectTo || `/verify-otp?email=${encodeURIComponent(cleanEmail)}&sent=1`;
          }
        } else {
          setErrorMessage(res?.error?.message || "Đăng ký không thành công. Vui lòng thử lại.");
          setIsLoading(false);
        }
      } catch {
        setErrorMessage("Đăng ký thất bại. Vui lòng thử lại.");
        setIsLoading(false);
      }
      return;
    }

    // Login mode
    try {
      const params = new URLSearchParams(window.location.search);
      const requestedRedirect = params.get("redirect") || params.get("next");
      const res = await authProvider.login({
        email: cleanEmail,
        password,
        remember: rememberMe,
        redirectTo: requestedRedirect,
      });

      if (res?.success) {
        setSuccessMessage("Đăng nhập thành công! Đang chuyển hướng...");
        const target = res.redirectTo || "/";
        window.location.href = target;
      } else {
        if (res?.error?.name === "EmailNotConfirmedError" && res.redirectTo) {
          setUnconfirmedEmail(res.redirectTo);
        }
        setErrorMessage(res?.error?.message || "Tài khoản hoặc mật khẩu không chính xác.");
        setIsLoading(false);
      }
    } catch {
      setErrorMessage("Đăng nhập thất bại. Vui lòng thử lại.");
      setIsLoading(false);
    }
  };

  const handleGoogleLogin = async () => {
    setErrorMessage(null);
    setSuccessMessage("Đang chuyển hướng tới Google...");
    setIsLoading(true);

    try {
      const params = new URLSearchParams(window.location.search);
      const requestedRedirect = params.get("redirect") || params.get("next");
      const res = await authProvider.login({
        providerName: "google",
        redirectTo: requestedRedirect,
      });
      if (!res?.success) {
        setErrorMessage(res?.error?.message || "Đăng nhập Google thất bại.");
        setIsLoading(false);
        setSuccessMessage(null);
      }
    } catch {
      setErrorMessage("Đăng nhập bằng Google thất bại. Vui lòng thử lại.");
      setIsLoading(false);
      setSuccessMessage(null);
    }
  };

  const otpEmail = normalizeAndValidateUthIdentifier(email);
  const otpHref = otpEmail ? `/verify-otp?email=${encodeURIComponent(otpEmail)}` : "/verify-email";

  return (
    <div className="flex min-h-screen bg-white">
      {/* Form Left Side */}
      <div className="flex w-full items-center justify-center px-6 py-12 lg:w-1/2">
        <div className="w-full max-w-sm">
          {/* Header Branding */}
          <div className="mb-8">
            <div className="mb-6 flex h-11 w-11 items-center justify-center rounded-lg bg-slate-50 p-2">
              <Image
                src="/images/icon-uth.png"
                alt="UTH Connect"
                width={36}
                height={36}
                priority
                className="h-auto w-auto object-contain"
              />
            </div>
            <h1 className="text-2xl font-semibold text-neutral-900 tracking-tight">
              {mode === "login" ? "Chào mừng bạn trở lại" : "Tạo tài khoản"}
            </h1>
            <p className="mt-1 text-sm text-neutral-500">
              {mode === "login"
                ? "Đăng nhập để tiếp tục sử dụng UTH Connect."
                : "Đăng ký tài khoản trên cổng thông tin UTH Connect."}
            </p>
          </div>

          {/* Mode Switcher Tabs */}
          <div role="group" aria-label="Chọn thao tác với tài khoản" className="mb-6 flex rounded-xl bg-slate-100 p-1 text-xs font-medium text-neutral-600">
            <button
              type="button"
              onClick={() => handleTabChange("login")}
              aria-pressed={mode === "login"}
              className={`flex-1 rounded-lg py-1.5 transition ${
                mode === "login"
                  ? "bg-neutral-900 font-semibold text-white shadow-sm"
                  : "hover:text-neutral-900"
              }`}
            >
              Đăng nhập
            </button>
            <button
              type="button"
              onClick={() => handleTabChange("register")}
              aria-pressed={mode === "register"}
              className={`flex-1 rounded-lg py-1.5 transition ${
                mode === "register"
                  ? "bg-neutral-900 font-semibold text-white shadow-sm"
                  : "hover:text-neutral-900"
              }`}
            >
              Đăng ký
            </button>
          </div>

          {/* Feedback alerts */}
          {errorMessage && (
            <div className="mb-4 rounded-xl bg-red-50 p-3 text-xs text-red-700 animate-in fade-in duration-200 space-y-1.5">
              <div role="alert" className="flex items-start gap-2.5">
                <ShieldAlert className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
                <span>{errorMessage}</span>
              </div>
              {unconfirmedEmail && (
                <Link
                  href={unconfirmedEmail}
                  className="inline-block pl-6 font-semibold text-red-800 underline hover:text-red-950"
                >
                  Nhập mã xác thực OTP →
                </Link>
              )}
            </div>
          )}

          {successMessage && (
            <div role="status" className="mb-4 flex items-start gap-2.5 rounded-xl bg-emerald-50 p-3 text-xs text-emerald-800 animate-in fade-in duration-200">
              <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" />
              <span>{successMessage}</span>
            </div>
          )}

          {/* Form */}
          <form onSubmit={handleSubmit} className="space-y-4">
            {mode === "register" && (
              <>
                <div>
                  <label htmlFor="full-name" className="mb-1.5 block text-sm font-medium text-neutral-700">
                    Họ và tên
                  </label>
                  <input
                    id="full-name"
                    type="text"
                    autoComplete="name"
                    required
                    value={fullName}
                    onChange={(e) => setFullName(e.target.value)}
                    placeholder="Nguyễn Văn A"
                    className="w-full rounded-lg bg-slate-100 px-3.5 py-2.5 text-sm outline-none focus:ring-2 focus:ring-slate-900 transition"
                  />
                </div>
                <div>
                  <label htmlFor="student-id" className="mb-1.5 block text-sm font-medium text-neutral-700">
                    Mã số sinh viên (8–12 chữ số, tùy chọn)
                  </label>
                  <input
                    id="student-id"
                    type="text"
                    inputMode="numeric"
                    maxLength={12}
                    value={studentId}
                    onChange={(e) => setStudentId(e.target.value)}
                    placeholder="vd: 2351050001"
                    className="w-full rounded-lg bg-slate-100 px-3.5 py-2.5 text-sm outline-none focus:ring-2 focus:ring-slate-900 transition"
                  />
                </div>
              </>
            )}

            <div>
              <label htmlFor="email" className="mb-1.5 block text-sm font-medium text-neutral-700">
                {mode === "register" ? "Email sinh viên (.edu.vn)" : "Email (.edu.vn) hoặc MSSV"}
              </label>
              <input
                id="email"
                type={mode === "register" ? "email" : "text"}
                autoComplete={mode === "register" ? "email" : "username"}
                required
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder={mode === "register" ? "sinhvien@ut.edu.vn" : "sinhvien@ut.edu.vn hoặc MSSV"}
                className="w-full rounded-lg bg-slate-100 px-3.5 py-2.5 text-sm outline-none focus:ring-2 focus:ring-slate-900 transition"
              />
            </div>

            <div>
              <label htmlFor="password" className="mb-1.5 block text-sm font-medium text-neutral-700">
                Mật khẩu
              </label>
              <div className="relative">
                <input
                  id="password"
                  type={showPassword ? "text" : "password"}
                  autoComplete={mode === "register" ? "new-password" : "current-password"}
                  required
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="••••••••"
                  className="w-full rounded-lg bg-slate-100 px-3.5 py-2.5 pr-10 text-sm outline-none focus:ring-2 focus:ring-slate-900 transition"
                />
                <button
                  type="button"
                  onClick={() => setShowPassword(!showPassword)}
                  aria-label={showPassword ? "Ẩn mật khẩu" : "Hiện mật khẩu"}
                  aria-controls={mode === "register" ? "password confirm-password" : "password"}
                  className="absolute inset-y-0 right-0 flex w-10 items-center justify-center rounded-lg text-neutral-500 hover:text-neutral-900 transition"
                >
                  {showPassword ? (
                    <EyeOff aria-hidden="true" className="h-4 w-4" />
                  ) : (
                    <Eye aria-hidden="true" className="h-4 w-4" />
                  )}
                </button>
              </div>
            </div>

            {mode === "register" && (
              <div>
                <label htmlFor="confirm-password" className="mb-1.5 block text-sm font-medium text-neutral-700">
                  Xác nhận mật khẩu
                </label>
                <input
                  id="confirm-password"
                  type={showPassword ? "text" : "password"}
                  autoComplete="new-password"
                  required
                  value={confirmPassword}
                  onChange={(e) => setConfirmPassword(e.target.value)}
                  placeholder="••••••••"
                  className="w-full rounded-lg bg-slate-100 px-3.5 py-2.5 text-sm outline-none focus:ring-2 focus:ring-slate-900 transition"
                />
              </div>
            )}

            {mode === "login" && (
              <div className="flex items-center justify-between text-sm">
                <label className="flex items-center gap-2 text-neutral-600 cursor-pointer select-none">
                  <input
                    type="checkbox"
                    checked={rememberMe}
                    onChange={(e) => setRememberMe(e.target.checked)}
                    className="rounded border-neutral-300 text-neutral-900 focus:ring-neutral-900"
                  />
                  Ghi nhớ đăng nhập
                </label>
                <div className="flex items-center gap-3">
                  <Link
                    href={otpHref}
                    className="font-medium text-neutral-600 hover:text-neutral-900 hover:underline text-xs"
                  >
                    Xác thực OTP...
                  </Link>
                  <Link
                    href="/forgot-password"
                    className="font-medium text-neutral-900 hover:underline text-xs"
                  >
                    Quên mật khẩu?
                  </Link>
                </div>
              </div>
            )}

            <button
              type="submit"
              disabled={isLoading}
              className="w-full rounded-lg bg-neutral-900 py-2.5 text-sm font-medium text-white transition hover:bg-neutral-800 disabled:opacity-50 flex items-center justify-center gap-2 active:scale-[0.99]"
            >
              {isLoading && <Loader2 className="h-4 w-4 animate-spin" />}
              <span>
                {isLoading
                  ? "Đang xử lý…"
                  : mode === "login"
                  ? "Đăng nhập"
                  : "Tạo tài khoản"}
              </span>
            </button>
          </form>

          {/* Divider */}
          <div className="my-6 flex items-center gap-3 text-xs text-neutral-400">
            <span className="h-px flex-1 bg-neutral-200"></span>
            HOẶC
            <span className="h-px flex-1 bg-neutral-200"></span>
          </div>

          {/* Google OAuth Button */}
          <button
            type="button"
            disabled={isLoading}
            onClick={handleGoogleLogin}
            className="flex w-full items-center justify-center gap-2.5 rounded-lg bg-slate-100 py-2.5 text-sm font-medium text-neutral-700 transition hover:bg-slate-200 active:scale-[0.99] disabled:opacity-50"
          >
            <svg aria-hidden="true" className="h-4 w-4" viewBox="0 0 24 24">
              <path
                fill="#4285F4"
                d="M22.56 12.25c0-.78-.07-1.53-.2-2.25H12v4.26h5.92c-.26 1.37-1.04 2.53-2.21 3.31v2.77h3.57c2.08-1.92 3.28-4.74 3.28-8.09z"
              />
              <path
                fill="#34A853"
                d="M12 23c2.97 0 5.46-.98 7.28-2.66l-3.57-2.77c-.98.66-2.23 1.06-3.71 1.06-2.86 0-5.29-1.93-6.16-4.53H2.18v2.84C3.99 20.53 7.7 23 12 23z"
              />
              <path
                fill="#FBBC05"
                d="M5.84 14.09c-.22-.66-.35-1.36-.35-2.09s.13-1.43.35-2.09V7.06H2.18C1.43 8.55 1 10.22 1 12s.43 3.45 1.18 4.94l2.85-2.22.81-.63z"
              />
              <path
                fill="#EA4335"
                d="M12 5.38c1.62 0 3.06.56 4.21 1.64l3.15-3.15C17.45 2.09 14.97 1 12 1 7.7 1 3.99 3.47 2.18 7.06l3.66 2.84c.87-2.6 3.3-4.52 6.16-4.52z"
              />
            </svg>
            Tiếp tục với Google
          </button>
        </div>
      </div>

      {/* Visual Right Side with Real Authentic UTH Campus Photography */}
      <div className="relative hidden overflow-hidden bg-neutral-950 lg:flex lg:w-1/2 lg:flex-col lg:justify-between lg:p-12">
        {/* Real Campus Photo Background */}
        <Image
          src="/images/uth-campus.jpg"
          alt="Trường Đại học Giao thông vận tải TP.HCM - Cơ sở chính"
          fill
          priority
          sizes="50vw"
          quality={90}
          className="object-cover object-center"
        />

        {/* Sophisticated Multi-layer Overlay for AAA Legibility & Photographic Depth */}
        <div className="absolute inset-0 bg-gradient-to-t from-neutral-950/95 via-neutral-950/60 to-neutral-950/40" />
        <div className="absolute inset-0 bg-neutral-950/20 backdrop-brightness-[0.9]" />

        {/* Bottom Hero Card */}
        <div className="relative z-10">
          <p className="mt-4 text-xs text-neutral-400/80 text-center lg:text-left">
            Trụ sở chính: Số 2, Đường Võ Oanh, Phường Thạnh Mỹ Tây, TP.HCM
          </p>
        </div>
      </div>
    </div>
  );
}

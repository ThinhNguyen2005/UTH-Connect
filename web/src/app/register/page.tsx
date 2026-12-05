"use client";

import React, { useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { authProvider } from "@/providers/auth-provider";
import { ShieldAlert, Loader2, CheckCircle2, GraduationCap } from "lucide-react";

const UTH_FACULTIES = [
  "Viện Công nghệ Thông tin",
  "Khoa Kinh tế Vận tải",
  "Khoa Cơ khí",
  "Khoa Điện - Điện tử viễn thông",
  "Viện Hàng hải",
  "Khoa Kỹ thuật Xây dựng",
  "Khoa Vận tải & Logistics",
];

export default function RegisterPage() {
  const router = useRouter();

  const [studentId, setStudentId] = useState("");
  const [fullName, setFullName] = useState("");
  const [email, setEmail] = useState("");
  const [faculty, setFaculty] = useState(UTH_FACULTIES[0]);
  const [major, setMajor] = useState("");
  const [className, setClassName] = useState("");
  const [phoneNumber, setPhoneNumber] = useState("");
  const [password, setPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");

  const [isLoading, setIsLoading] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  const handleGoogleSignUp = async () => {
    setErrorMessage(null);
    setIsLoading(true);
    try {
      const res = await authProvider.login({ providerName: "google" });
      if (!res?.success) {
        setErrorMessage(res?.error?.message || "Đăng nhập Google thất bại.");
        setIsLoading(false);
      }
    } catch {
      setErrorMessage("Đăng nhập bằng Google thất bại. Vui lòng thử lại.");
      setIsLoading(false);
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMessage(null);

    const cleanStudentId = studentId.trim();
    const cleanName = fullName.trim();
    const cleanEmail = email.trim();

    if (!cleanStudentId || !/^[0-9]{8,12}$/.test(cleanStudentId)) {
      setErrorMessage("Vui lòng nhập Mã số sinh viên (MSSV) gồm 8–12 chữ số.");
      return;
    }
    if (!cleanName) {
      setErrorMessage("Vui lòng nhập Họ và tên sinh viên.");
      return;
    }
    if (!cleanEmail) {
      setErrorMessage("Vui lòng nhập Email sinh viên (.edu.vn).");
      return;
    }
    if (!password) {
      setErrorMessage("Vui lòng nhập Mật khẩu.");
      return;
    }
    if (password.length < 6) {
      setErrorMessage("Mật khẩu phải có tối thiểu 6 ký tự.");
      return;
    }
    if (password !== confirmPassword) {
      setErrorMessage("Mật khẩu xác nhận không trùng khớp.");
      return;
    }

    setIsLoading(true);

    try {
      const res = await authProvider.register?.({
        email: cleanEmail,
        password,
        name: cleanName,
        studentId: cleanStudentId,
        faculty,
        major: major.trim(),
        className: className.trim(),
        phoneNumber: phoneNumber.trim(),
      });

      if (res?.success) {
        const dest = res.redirectTo || `/verify-otp?email=${encodeURIComponent(cleanEmail)}&sent=1`;
        router.push(dest);
      } else {
        setErrorMessage(res?.error?.message || "Đăng ký không thành công. Vui lòng thử lại.");
        setIsLoading(false);
      }
    } catch {
      setErrorMessage("Đã xảy ra lỗi khi tạo tài khoản. Vui lòng thử lại.");
      setIsLoading(false);
    }
  };

  return (
    <div className="flex min-h-screen items-center justify-center bg-[#F8FAFC] py-12 px-4 sm:px-6">
      <div className="w-full max-w-lg rounded-xl bg-white p-7 sm:p-9">
        {/* Header */}
        <div className="flex items-center gap-3 mb-6">
          <div className="h-10 w-10 rounded-xl bg-slate-900 flex items-center justify-center text-white">
            <GraduationCap className="h-5 w-5 stroke-[1.75]" />
          </div>
          <div>
            <h1 className="text-xl font-bold text-slate-900 tracking-tight">
              Tạo tài khoản sinh viên UTH
            </h1>
            <p className="text-xs text-slate-500 mt-0.5">
              Đã có tài khoản?{" "}
              <Link href="/login" className="font-semibold text-slate-900 hover:underline">
                Đăng nhập
              </Link>
            </p>
          </div>
        </div>

        {errorMessage && (
          <div role="alert" className="mb-5 flex items-start gap-2.5 rounded-xl bg-red-50 p-3.5 text-xs text-red-700">
            <ShieldAlert className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
            <span>{errorMessage}</span>
          </div>
        )}

        <form onSubmit={handleSubmit} className="space-y-4">
          {/* MSSV & Full name */}
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
            <div>
              <label htmlFor="student-id" className="mb-1 block text-xs font-semibold text-slate-700">
                Mã số sinh viên (MSSV) *
              </label>
              <input
                id="student-id"
                type="text"
                inputMode="numeric"
                maxLength={12}
                required
                value={studentId}
                onChange={(e) => setStudentId(e.target.value)}
                placeholder="vd: 2351050001"
                className="w-full rounded-lg bg-slate-100 px-3.5 py-2.5 text-xs outline-none transition focus:ring-2 focus:ring-slate-900 font-mono"
              />
            </div>
            <div>
              <label htmlFor="full-name" className="mb-1 block text-xs font-semibold text-slate-700">
                Họ và tên sinh viên *
              </label>
              <input
                id="full-name"
                type="text"
                required
                value={fullName}
                onChange={(e) => setFullName(e.target.value)}
                placeholder="Nguyễn Văn A"
                className="w-full rounded-lg bg-slate-100 px-3.5 py-2.5 text-xs outline-none transition focus:ring-2 focus:ring-slate-900"
              />
            </div>
          </div>

          {/* Email */}
          <div>
            <label htmlFor="email" className="mb-1 block text-xs font-semibold text-slate-700">
              Email sinh viên (.edu.vn) *
            </label>
            <input
              id="email"
              type="email"
              required
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="sinhvien@ut.edu.vn"
              className="w-full rounded-lg bg-slate-100 px-3.5 py-2.5 text-xs outline-none transition focus:ring-2 focus:ring-slate-900 font-mono"
            />
          </div>

          {/* Khoa / Viện */}
          <div>
            <label htmlFor="faculty" className="mb-1 block text-xs font-semibold text-slate-700">
              Khoa / Viện đào tạo *
            </label>
            <select
              id="faculty"
              value={faculty}
              onChange={(e) => setFaculty(e.target.value)}
              className="w-full rounded-lg bg-slate-100 px-3.5 py-2.5 text-xs outline-none transition focus:ring-2 focus:ring-slate-900"
            >
              {UTH_FACULTIES.map((f) => (
                <option key={f} value={f}>
                  {f}
                </option>
              ))}
            </select>
          </div>

          {/* Chuyên ngành & Lớp */}
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
            <div>
              <label htmlFor="major" className="mb-1 block text-xs font-semibold text-slate-700">
                Chuyên ngành
              </label>
              <input
                id="major"
                type="text"
                value={major}
                onChange={(e) => setMajor(e.target.value)}
                placeholder="vd: Kỹ thuật phần mềm"
                className="w-full rounded-lg bg-slate-100 px-3.5 py-2.5 text-xs outline-none transition focus:ring-2 focus:ring-slate-900"
              />
            </div>
            <div>
              <label htmlFor="class-name" className="mb-1 block text-xs font-semibold text-slate-700">
                Lớp sinh hoạt
              </label>
              <input
                id="class-name"
                type="text"
                value={className}
                onChange={(e) => setClassName(e.target.value)}
                placeholder="vd: CN23A"
                className="w-full rounded-lg bg-slate-100 px-3.5 py-2.5 text-xs outline-none transition focus:ring-2 focus:ring-slate-900 uppercase"
              />
            </div>
          </div>

          {/* Số điện thoại */}
          <div>
            <label htmlFor="phone-number" className="mb-1 block text-xs font-semibold text-slate-700">
              Số điện thoại liên lạc
            </label>
            <input
              id="phone-number"
              type="tel"
              value={phoneNumber}
              onChange={(e) => setPhoneNumber(e.target.value)}
              placeholder="0912345678"
              className="w-full rounded-lg bg-slate-100 px-3.5 py-2.5 text-xs outline-none transition focus:ring-2 focus:ring-slate-900"
            />
          </div>

          {/* Password & Confirm */}
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
            <div>
              <label htmlFor="password" className="mb-1 block text-xs font-semibold text-slate-700">
                Mật khẩu *
              </label>
              <input
                id="password"
                type="password"
                required
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="••••••••"
                className="w-full rounded-lg bg-slate-100 px-3.5 py-2.5 text-xs outline-none transition focus:ring-2 focus:ring-slate-900"
              />
            </div>
            <div>
              <label htmlFor="confirm-password" className="mb-1 block text-xs font-semibold text-slate-700">
                Xác nhận mật khẩu *
              </label>
              <input
                id="confirm-password"
                type="password"
                required
                value={confirmPassword}
                onChange={(e) => setConfirmPassword(e.target.value)}
                placeholder="••••••••"
                className="w-full rounded-lg bg-slate-100 px-3.5 py-2.5 text-xs outline-none transition focus:ring-2 focus:ring-slate-900"
              />
            </div>
          </div>
          <p className="text-[11px] text-slate-400">
            Sử dụng tối thiểu 6 ký tự kết hợp chữ cái và số để đảm bảo an toàn.
          </p>

          <button
            type="submit"
            disabled={isLoading}
            className="w-full mt-2 rounded-lg bg-slate-900 py-3 text-xs font-semibold text-white transition hover:bg-slate-800 disabled:opacity-50 flex items-center justify-center gap-2 active:scale-[0.99] shadow-sm"
          >
            {isLoading ? (
              <>
                <Loader2 className="h-4 w-4 animate-spin" />
                <span>Đang khởi tạo tài khoản...</span>
              </>
            ) : (
              <span>Đăng ký tài khoản sinh viên</span>
            )}
          </button>
        </form>

        <div className="my-5 flex items-center gap-3 text-[11px] text-slate-400">
          <span className="h-px flex-1 bg-slate-200" />
          HOẶC
          <span className="h-px flex-1 bg-slate-200" />
        </div>

        <button
          type="button"
          disabled={isLoading}
          onClick={handleGoogleSignUp}
          className="flex w-full items-center justify-center gap-2.5 rounded-lg bg-slate-100 py-2.5 text-xs font-semibold text-slate-700 transition hover:bg-slate-200 active:scale-[0.99] disabled:opacity-50"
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

        <p className="mt-6 text-center text-[11px] leading-relaxed text-slate-400">
          Bằng việc đăng ký, bạn đồng ý với{" "}
          <a
            href="https://daotao.ut.edu.vn/quyet-dinh-ban-hanh-quy-che-cong-tac-sinh-vien/"
            target="_blank"
            rel="noreferrer"
            className="underline hover:text-slate-900"
          >
            Quy chế sinh viên UTH <span className="sr-only">(mở trong thẻ mới)</span>
          </a>{" "}
          và{" "}
          <Link href="/privacy" target="_blank" rel="noreferrer" className="underline hover:text-slate-900">
            Chính sách bảo mật <span className="sr-only">(mở trong thẻ mới)</span>
          </Link>
          .
        </p>
      </div>
    </div>
  );
}

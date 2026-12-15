import type { Metadata } from "next";
import Link from "next/link";

export const metadata: Metadata = { title: "Chính sách bảo mật | UTH Connect" };

export default function PrivacyPage() {
  return (
    <main className="min-h-screen bg-slate-50 px-4 py-12 sm:px-6">
      <article className="mx-auto max-w-2xl space-y-6 rounded-xl bg-white p-6 sm:p-9">
        <h1 className="text-2xl font-semibold tracking-tight text-slate-900">Chính sách bảo mật</h1>
        <section className="space-y-2">
          <h2 className="text-base font-semibold text-slate-900">Thông tin tài khoản</h2>
          <p className="text-sm leading-relaxed text-slate-600">
            UTH Connect sử dụng email trường, họ tên và mã số sinh viên để tạo tài khoản và xác minh danh tính.
            Thông tin khoa, chuyên ngành, lớp và số điện thoại do bạn nhập được dùng cho hồ sơ sinh viên.
          </p>
        </section>
        <section className="space-y-2">
          <h2 className="text-base font-semibold text-slate-900">Đăng nhập và xác thực</h2>
          <p className="text-sm leading-relaxed text-slate-600">
            Supabase xử lý đăng nhập, xác thực email và đặt lại mật khẩu.
            Khi bạn chọn đăng nhập bằng Google, Google tham gia xác thực tài khoản.
            Trình duyệt dùng cookie để duy trì phiên đăng nhập.
          </p>
        </section>
        <section className="space-y-2">
          <h2 className="text-base font-semibold text-slate-900">Quyền truy cập</h2>
          <p className="text-sm leading-relaxed text-slate-600">
            Quyền truy cập hồ sơ và tính năng quản trị phụ thuộc vào tài khoản và vai trò trong UTH Connect.
            Bạn có thể đăng xuất để kết thúc phiên hoặc dùng chức năng quên mật khẩu để yêu cầu đặt lại mật khẩu qua email.
          </p>
        </section>
        <Link href="/register" className="inline-flex rounded-lg bg-slate-100 px-3 py-2 text-sm font-semibold text-slate-800 hover:bg-slate-200">
          Về trang đăng ký
        </Link>
      </article>
    </main>
  );
}

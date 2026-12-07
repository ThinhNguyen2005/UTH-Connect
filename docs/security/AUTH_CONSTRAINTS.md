# Quy chuẩn & Ràng buộc Xác thực (Authentication Constraints & Security Architecture)

Tài liệu này quy định đầy đủ các ràng buộc nghiệp vụ, chính sách bảo mật, quy tắc xác minh danh tính và vòng đời phiên đăng nhập của hệ thống UTH Connect.

## 1. Ràng buộc tên miền email sinh viên

### 1.1. Mục tiêu bảo mật

UTH Connect là hệ thống phục vụ riêng cho cộng đồng sinh viên, giảng viên và cán bộ Trường Đại học Giao thông vận tải TP.HCM (UTH). Mọi cơ chế đăng nhập đều phải kiểm soát chặt chẽ danh tính thuộc miền quản lý của nhà trường.

### 1.2. Quy tắc áp dụng cho đăng nhập và đăng ký

- Đăng nhập và yêu cầu đặt lại mật khẩu chấp nhận mã số sinh viên (MSSV) gồm 8–12 chữ số hoặc email sinh viên kết thúc bằng `.edu.vn` (ví dụ `@ut.edu.vn`, `@uth.edu.vn`, `@sv.ut.edu.vn`...). Đăng ký mới yêu cầu email `.edu.vn` hợp lệ (tùy chọn kèm MSSV 8–12 chữ số do sinh viên tự nhập).
- Migration `20261204220000_edu_vn_auth_and_self_student_id.sql` (kế thừa `20261104000000_auth_security_expansion.sql`) kiểm tra miền `.edu.vn` khi tạo hoặc đổi email trong Supabase Auth (giữ ngoại lệ tài khoản admin hiện hữu). Ứng dụng và Web kiểm tra lại miền `.edu.vn` sau Google OAuth và thu hồi phiên nếu không hợp lệ.

### 1.3. Callback xác thực trên Web

- Callback xác thực chỉ chuyển tới đường dẫn nội bộ đã kiểm tra. Đặt `NEXT_PUBLIC_SITE_URL` thành origin tin cậy của từng môi trường. Mặc định production dùng `https://uth-connect-web.vercel.app`. Khi phát triển cục bộ, callback có thể dùng origin loopback. Cấu hình URL được Supabase cho phép phải bao gồm `/auth/callback` của môi trường tương ứng.

**Demo trên Vercel Preview**

1. Chọn URL HTTPS cố định của bản demo. Trong Vercel, đặt `NEXT_PUBLIC_SITE_URL` cho môi trường **Preview** của nhánh demo bằng chính origin đó, ví dụ `https://<demo-host>`. Sau khi lưu biến, redeploy bản Preview.
2. Trong Supabase **Authentication → URL Configuration → Redirect URLs**, thêm đúng URL `https://<demo-host>/auth/callback`. Khi người trình bày đổi sang URL Preview khác, cập nhật cả hai cấu hình.
3. Mở bản Preview bằng cửa sổ riêng tư và đăng nhập Google bằng tài khoản trường. Sau callback, xác nhận thanh địa chỉ vẫn ở domain Preview và phiên đăng nhập hoạt động.

Tham khảo [Vercel Environment Variables](https://vercel.com/docs/environment-variables) và [Supabase Redirect URLs](https://supabase.com/docs/guides/auth/redirect-urls).

## 2. Quy trình xác minh MSSV

### 2.1. Trigger tự động trong cơ sở dữ liệu Postgres

Khi tạo người dùng, trigger `handle_new_user()` tạo hồ sơ với `student_id = NULL` và `student_id_verified = false`. Định nghĩa hiện tại nằm trong `20261107000000_auth_rbac_and_housing.sql`.

### 2.2. Trạng thái chờ xác minh

- Quyền truy cập vào ứng dụng dựa trên MSSV có giá trị trong `profiles.student_id` và `profiles.student_id_verified = true`. Hồ sơ chưa xác minh dùng phiên để gọi `submit_student_verification_request` và theo dõi yêu cầu của chính mình.
- Android hiển thị màn chờ xác minh và xóa thông tin xác thực cục bộ khi người dùng chọn đổi tài khoản hoặc rời luồng chờ. Web chuyển tới `/student-verification` và kết thúc phiên trước khi quay lại form đăng nhập khi người dùng chọn đổi tài khoản.
- Middleware xác thực người dùng bằng `getUser()` trước khi cho truy cập `/admin`, `/settings`, các trang tạo nội dung và trang xác minh MSSV. Vai trò được đọc từ `profiles.role`, kể cả khi access token vẫn chứa vai trò cũ.

### 2.3. Tự kích hoạt MSSV sau khi xác thực email `.edu.vn`

- Khi email `.edu.vn` đã được xác thực (`email_confirmed_at IS NOT NULL`), trigger `on_auth_user_email_confirmed` tự động kích hoạt `student_id_verified = true` nếu sinh viên đã nhập MSSV lúc đăng ký.
- Trường hợp sinh viên đăng nhập qua Google hoặc chưa nhập MSSV lúc đăng ký, RPC `submit_student_verification_request(p_student_id)` kiểm tra email `.edu.vn` đã xác thực, định dạng MSSV 8–12 chữ số và tính duy nhất trên `profiles`, rồi cập nhật ngay `student_id` và `student_id_verified = true` (trả trạng thái `APPROVED`) mà không cần chờ quản trị viên duyệt thủ công.
- Index `profiles_verified_student_id_unique` trong `20261103050000_identity_uniqueness.sql` bảo đảm mỗi MSSV đã xác minh chỉ gắn với một hồ sơ.

### 2.4. Kiểm tra quyền ở máy chủ

Các RPC đăng ký sự kiện, cấp vé QR và điểm danh vẫn kiểm tra trạng thái xác minh hoặc vai trò theo nghiệp vụ. Quyền truy cập dữ liệu tiếp tục được thực thi bằng RLS và kiểm tra trong RPC.

## 3. Kiến trúc lưu trữ và quản lý phiên đăng nhập Android

### 3.1. Lưu trữ token

- `SupabaseRestClient` giữ access token trong RAM. Nếu chọn **Ghi nhớ đăng nhập**, `SecureSessionStore` chỉ lưu mã hồ sơ và refresh token đã mã hóa AES-GCM với khóa Android Keystore trong `uth_secure_session.xml`. Khi khởi động lại, app dùng refresh token đã mã hóa để khôi phục và kiểm tra lại hồ sơ.
- `backup_rules.xml` loại trừ `uth_secure_session.xml`, `uth_auth_demo.xml` và `uth_auth_demo_account.xml` trên Android dùng quy tắc backup cũ. `data_extraction_rules.xml` loại trừ cả ba tệp cho cloud backup và device transfer.

### 3.2. Ghi nhớ đăng nhập và sinh trắc học

- Đăng xuất tắt ghi nhớ và xóa phiên đã lưu. Đăng nhập sinh trắc học qua Supabase hiện chưa được hỗ trợ.

## 4. Đặt lại mật khẩu và xác nhận email

- Android dùng `BuildConfig.WEB_BASE_URL` và đường dẫn `/auth/callback?next=/reset-password` cho yêu cầu đặt lại mật khẩu. Có thể đặt origin HTTPS tin cậy qua `-PwebBaseUrl=...`. Token phục hồi chỉ dùng để đổi mật khẩu và yêu cầu thu hồi phiên.
- Web chờ xác thực phiên từ Supabase. Sau khi cập nhật mật khẩu, ứng dụng kết thúc phiên phục hồi rồi quay về trang đăng nhập. Gửi lại mã đăng ký dùng loại `signup`.

# UTH Connect — Standards revision · 2026-12-12

**Status:** đề xuất chuẩn đích, chờ chủ repo review/merge. Chỉ chỉnh tài liệu, không sửa code, theme, database, Git hoặc CI. Bộ tài liệu gốc được giữ riêng. Không khẳng định các gate đã chạy.

## Cách áp dụng

Copy 5 file trong thư mục `docs/` của gói này vào đúng vị trí tương ứng trong repo; `ANTI_AI_DESIGN_SYSTEM.md` đặt tại `docs/web/` theo tham chiếu gốc của Design System. Kiểm tra cây thực tế nếu repo đang lưu khác vị trí. Không giữ hai bản quy chuẩn hoạt động song song. Review `git diff --check` và `git diff -- docs` trước commit. Không copy `CHANGELOG.md` nếu dự án đã có changelog riêng.

## Phạm vi sửa

| File | Thay đổi chính |
|---|---|
| Design.md | Bảng ownership theo phạm vi; kiến trúc Android/Web; security, ADR, Web NFR, DoD; giữ scope và chuyển mô tả quyền desk từ playbook về đúng owner. |
| CODING_STANDARDS.md | 5 trách nhiệm thay đúng 5 file; feature packaging, auth boundaries, Next.js/Refine, state-first, security/data access, test và AI quality gates. |
| Design-system.md | Giữ brand hex và token Android, chuẩn token Web/Portal/Admin, auth adaptive footer, contrast trên nền thật; sửa yêu cầu countdown không phù hợp QR ổn định. |
| UI-UX.md | Enterprise shell, table/list report/form/bulk actions, responsive, WCAG 2.2 AA/APG, test matrix và acceptance evidence. |
| web/ANTI_AI_DESIGN_SYSTEM.md | Thay cấm tuyệt đối bằng anti-patterns có ngữ cảnh, bỏ palette trùng, cho phép border/selection/focus đúng chức năng, review theo bằng chứng. |

## Quyết định cần reviewer xác nhận

- Mẫu 5 file chỉ là baseline, không bắt buộc chia tất cả feature. Feature phức tạp tách theo ownership; không tự tạo module Gradle hay dependency.
- State-first cho kết quả nghiệp vụ quan trọng; giữ Channel hiện hữu cho hiệu ứng nhất thời, không migration toàn repo nếu chưa có ADR. Naming/comment kỹ thuật mới ưu tiên English.
- Chốt layout Auth có Google icon tròn gần đáy khi đủ chỗ, không bắt buộc decorative Canvas; giữ đường recovery/verification/sửa tài khoản. Đây là design target đã trao đổi, chưa triển khai.
- Admin data pages fluid, nav/table 14px mặc định, border có mục đích được phép; các con số là specification UTH chứ không phải tiêu chuẩn bắt buộc của IBM/SAP. Palette không đổi; hạn chế các cặp màu không đạt contrast.
- Preview theo trạng thái áp dụng thay vì ép 8 preview cho mọi form; Web dark mode chỉ khi đã hỗ trợ. Không nâng version. Số phiên bản SDK/KSP/CI trong bản cũ cần kiểm tra từ repo.

## Xác minh

Đã đọc cả năm file nguồn, đối chiếu mâu thuẫn được thấy, kiểm tra UTF-8, fenced blocks, sự hiện diện của file đích và phép tính contrast các cặp màu web bị nêu. Đã tham chiếu Android Developers, Next.js, W3C WCAG/APG, Carbon, SAP Learning, Google Identity, OWASP và web.dev; nguồn sách trong bản cũ được giữ dưới dạng tham chiếu lịch sử, không đọc lại sách trong revision này. Không có toàn bộ repo/manifest/CI/REPO_TREE/GIT_WORKFLOW hoặc môi trường build, nên trạng thái implementation, quyền backend, đường dẫn repo thực tế và mọi gate code đều chưa được xác nhận. Cần cập nhật REPO_TREE và ADR tương ứng khi thực sự triển khai, không tự thêm quyền hay thay nghiệp vụ.

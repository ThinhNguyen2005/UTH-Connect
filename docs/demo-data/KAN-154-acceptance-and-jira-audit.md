# KAN-154 — Demo-data quality gate (chưa nhập DB)

**GitHub:** https://github.com/ThinhNguyen2005/UTH-Connect/issues/154  
**Jira đã đối chiếu:** [KAN-82](https://nguyenthinhk52005.atlassian.net/browse/KAN-82), [KAN-84](https://nguyenthinhk52005.atlassian.net/browse/KAN-84), [KAN-88](https://nguyenthinhk52005.atlassian.net/browse/KAN-88), [KAN-91](https://nguyenthinhk52005.atlassian.net/browse/KAN-91), [KAN-109](https://nguyenthinhk52005.atlassian.net/browse/KAN-109), [KAN-203](https://nguyenthinhk52005.atlassian.net/browse/KAN-203). Các Jira này đang Done, nhưng **không chứng minh dữ liệu demo đã được nạp lên Supabase**.

## Mục tiêu nghiệp vụ

- 10 tin sách: **8 AVAILABLE, 2 SOLD**; cả SALE (35.000–150.000đ) và EXCHANGE (giá NULL).
- 8 tin ghép trọ: **6 OPEN, 2 PENDING**; phân bố Bình Thạnh, Quận 12, Thủ Đức; giá 1.200.000–3.500.000đ/tháng.
- 1–2 ảnh bìa thật/tin sách và 2–3 ảnh phòng thật/tin trọ; phải chứng minh ảnh thuộc đúng sách/phòng. Không dùng ảnh minh họa sai chủ thể.
- Không còn "ygjj", "CS1 uth", nội dung mang tên riêng không phù hợp từ issue.
- Có video/ảnh thật ở Android/Web và kết quả truy vấn DB sau mỗi giai đoạn.

## Sai khác contract phải xử lý trước nhập

1. **KAN-109** mô tả cột `image_urls` và trạng thái `approved`, nhưng migration `20261114000000_housing_pre_moderation.sql` dùng `images` và `OPEN`. DB thực tế + migrations mới nhất là nguồn quyết định; không viết mù vào một trong hai.
2. Migration housing: đăng tin mới tự về `PENDING`, chỉ Admin có RPC duyệt sang `OPEN`; không chạy UPDATE status trực tiếp để lách bảo vệ.
3. Trigger giới hạn **2 tin OPEN/PENDING/chủ tin**. Cần tối thiểu 4 chủ tin demo hợp lệ, không tạo user giả và không tắt RLS.
4. Book Market `image_path` hiện là một đường dẫn ảnh trên schema gốc. Issue đòi 1–2 ảnh/tin: kiểm tra migration mới, domain và UI; nếu thiếu hỗ trợ multi-image, sửa contract/schema bằng migration độc lập + test trước khi nhập.
5. Tọa độ `CampusReference` là điểm tham chiếu trường, **không được dùng giả làm vị trí phòng trọ thật**. Xác minh OpenStreetMap/địa chỉ phòng riêng.
6. Bucket sách `book_listings` ≤5MB, còn `media_uploads` WebP ≤150KB. Ảnh housing đúng bucket `housing-images` theo guard. Phân biệt bucket trước khi upload.

## Quy trình an toàn

1. Kiểm tra Supabase project ID, biến môi trường và migration thực đã apply; chỉ thao tác staging/demo.
2. Backup bản ghi và đường dẫn ảnh định xóa; dò chính xác bằng ID/owner, không TRUNCATE hoặc xóa mọi thứ theo keyword.
3. Lấy ảnh bản quyền/được phép dùng và xác thực sách/phòng; mẫu trong `kan154-dataset-draft.json` chỉ là **kế hoạch** với nhiều trường NULL/ảnh trống có chủ đích.
4. Nhập trước qua Android/Web bằng tài khoản demo hợp lệ, lưu UUID trả về; dùng công cụ seed đặc biệt chỉ nếu UI không hỗ trợ và có kiểm soát quyền/migration.
5. Thử moderation trên admin bằng RPC; giữ lại 2 tin PENDING. Xác minh trạng thái bất biến và ownership.
6. Chạy `kan154_db_readonly_audit.sql` trên **staging** để chụp inventory, rồi đối chiếu danh sách UUID demo với 18 bản ghi; query toàn bảng không tự chứng minh số lượng demo.
7. Chụp: database trước/sau dọn, 10 sách, ảnh sách, 8 tin trọ, ba khu vực trên map, moderation, hai PENDING, Android emulator chạy app, portal web, network/RLS và log test.
8. Chỉ đóng Issue #154 khi các acceptance criteria có bằng chứng thật, ảnh URL hợp lệ, test Android/Web và review/CI đạt.

## Definition of Done

| Hạng mục | Kết quả trước khi kết nối staging |
| --- | --- |
| Đối chiếu GitHub/Jira/schema | Đã khảo sát mã nguồn, còn phải xác minh DB thật |
| Kế hoạch 10 sách / 8 tin trọ | Có tệp draft, **không phải tin đã đăng** |
| Xóa rác DB, upload ảnh, tạo tin | BLOCKED: không có kết nối Supabase/ảnh xác minh |
| Đối chiếu trạng thái, permissions, UAT | BLOCKED: chưa chạy end-to-end |
| Đóng GitHub issue/Jira | **KHÔNG** cho đến khi đủ evidence |

### Lưu ý

Các ví dụ trong manifest **không được nhập nguyên trạng lên production**. Thông tin chủ tin, ảnh, tọa độ, giá phòng thực tế và giáo trình/mã môn cần xác minh bằng nguồn và tài khoản được phép sử dụng. Mọi kết quả kiểm thử phải tách rõ PASS/FAIL/BLOCKED/NOT RUN.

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
6. Chạy `supabase/tests/kan154_demo_db_audit.sql` trên **staging** để chụp inventory, rồi đối chiếu danh sách UUID demo với 18 bản ghi; query toàn bảng không tự chứng minh số lượng demo.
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

## Acceptance Criteria chính thức Issue #154 — bổ sung ngày 10/12/2026

Nguồn yêu cầu: https://github.com/ThinhNguyen2005/UTH-Connect/issues/154 . Phần này **bắt buộc** và ưu tiên hơn số lượng tùy chọn của kế hoạch nội bộ.

### Nội dung & dọn dữ liệu

- [ ] Dữ liệu tiếng Việt có dấu đầy đủ, chính tả đúng, nội dung nghiêm túc, gần thực tế sinh viên UTH.
- [ ] Không còn tin `ygjj` trong `public.book_listings`.
- [ ] Đã xóa hoặc chỉnh sửa tin `CS1 uth` và `Phòng trọ gác lửng Thích Trọng Nghĩa` trong `public.housing_posts`, theo đúng ID đã xác minh, có bản sao lưu.
- [ ] Không có tên cá nhân không phù hợp, lorem ipsum, ảnh meme, URL gãy hay dữ liệu placeholder.
- [ ] Danh sách khu vực phủ cả **Bình Thạnh / Nguyễn Tất Thành, Quận 12 / Quang Trung và TP. Thủ Đức**, nhưng **không đánh đồng nhãn khu vực mô tả trong issue với enum campus trong database**. Đối chiếu các mapping mới nhất `CS1_QUANG_TRUNG`, `CS2_THU_DUC`, `CS3_TO_KY`, tên hiển thị UI, hồ sơ cơ sở UTH và địa chỉ thật. Tránh lỗi gán Quận 12 vào campus Thủ Đức hoặc ngược lại.

### Book Market — public.book_listings

- [ ] Có **8–10** tin sách được tạo và kiểm chứng bằng UUID thật; lựa chọn mục tiêu 10 tin.
- [ ] Có cả `SALE` và `EXCHANGE`.
- [ ] Giá bán `SALE` trong khoảng **35.000–150.000 VNĐ**. `EXCHANGE` bắt buộc `price_vnd = NULL`.
- [ ] Có **6–8 tin AVAILABLE và đúng 2 SOLD**; mục tiêu 8 AVAILABLE / 2 SOLD.
- [ ] Tên giáo trình, mã môn và mô tả được xác thực với thực tế UTH (gồm Cấu trúc dữ liệu và Giải thuật, Giải tích 1, Xác suất thống kê, Kinh tế vận tải biển, Quản trị chuỗi cung ứng & Logistics, Mạng máy tính, Anh văn chuyên ngành Hàng hải/CNTT hoặc môn thực tế khác).
- [ ] Mỗi tin có **1–2 ảnh đúng sách**, bìa hoặc mục lục rõ chữ, có quyền sử dụng; kiểm tra nguồn và đúng phiên bản sách. Ảnh sách được lưu theo contract chính thức, không tạo ảnh bịa hoặc lấy ảnh của sách khác.
- [ ] Bucket `book_listings`: mỗi ảnh **≤ 5MB**, MIME theo policy.
- [ ] Có ảnh chụp màn danh sách, SALE, EXCHANGE, SOLD, chi tiết và URL ảnh tải thành công.

### Housing — public.housing_posts

- [ ] Có **6–8** tin trọ được tạo và kiểm chứng UUID thật; lựa chọn mục tiêu 8.
- [ ] Có mặt cả ba khu vực Bình Thạnh, Quận 12 và TP. Thủ Đức.
- [ ] Giá thuê **1.200.000–3.500.000 VNĐ/tháng** (giá từng tin phải tương ứng tài sản minh họa, không khẳng định tin đang được cho thuê thật nếu là demo).
- [ ] Mỗi tin có giá cọc, đơn giá điện/nước, diện tích m², số chỗ trống, giới tính/giờ giấc ưu tiên và `amenities` hợp lệ.
- [ ] `latitude` và `longitude` chỉ được ghi sau khi đối chiếu **địa chỉ thực tế của phòng trên OpenStreetMap**. Không dùng tọa độ trường làm tọa độ nhà trọ.
- [ ] Có **5–6 OPEN và 1–2 PENDING**; mục tiêu 6 OPEN / 2 PENDING.
- [ ] Có **2–3 ảnh thật đúng từng phòng** (toàn cảnh phòng, gác lửng/bếp/WC tương ứng), rõ, sạch, không ảnh cá nhân/meme và không URL hỏng.
- [ ] Dùng bucket `housing-images` theo guard nếu DB đã triển khai contract hiện tại. Nếu quy trình ảnh đi qua `media_uploads` thì ảnh phải đúng `image/webp` ≤ **150KB**; không tự động áp giới hạn đó sang bucket khác.
- [ ] Tạo tin bằng App Android/Web Portal theo ưu tiên của issue và duyệt qua `/admin/moderation` thật; không bypass trigger và không tự đổi trạng thái `OPEN`.
- [ ] Giới hạn tối đa 2 tin `OPEN + PENDING` trên một chủ tin được kiểm tra, không dùng user giả hay service-role để né RLS.

### Bằng chứng nghiệm thu và trạng thái

- [ ] Lưu bằng chứng DB trước/sau cleanup, UUID 18 tin, đường dẫn ảnh, bảng trạng thái, ảnh OSM, screenshot Web/Android, moderation và log lỗi nếu có.
- [ ] Kiểm tra `SELECT` với user công khai/chủ tin/admin để chứng minh `PENDING` không lên feed nhưng admin xem được.
- [ ] Kiểm tra các tin `SOLD` vẫn hiển thị trạng thái đúng và `EXCHANGE` không có giá tiền.
- [ ] Chạy test schema + RLS + UI + Android/Web E2E; kết quả thực tế PASS/FAIL/BLOCKED/NOT RUN, không ghi PASS bằng suy đoán.
- [ ] Có báo cáo tổng kết, review, xác nhận các tiêu chí trước khi chuyển GitHub Issue #154 sang Done.

**Hiện trạng:** mọi checkbox trên là **NOT VERIFIED** cho đến khi đọc được database đang chạy và có ảnh thật. Không được đồng nhất task Jira đã Done với Issue #154 đã Done.

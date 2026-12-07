---
name: uth-quality
description: Hướng dẫn chọn hướng làm, dọn comment/catch, tự review diff và kiểm tra chất lượng cho UTH Connect.
---

# Quy trình chất lượng UTH Connect

1. Trước khi dọn comment hoặc `catch`, đọc implementation và tìm caller/test liên quan; không tin comment nếu chưa xác nhận hành vi từ code. Chạy test trước và sau chỉnh sửa.
2. Với công việc phức tạp, đưa 2–3 lựa chọn rồi tự phản biện từng lựa chọn trước khi chốt hướng ngắn nhất đáp ứng yêu cầu.
3. Tự review diff theo nhánh: kiểm tra nhánh lỗi, thay đổi comment/catch, file dài và nhánh điều kiện lồng sâu. `dslop` so diff hiện tại từ merge-base `main` tới working tree, cộng file chưa theo dõi; nếu đã stage rồi hoàn tác ở working tree, xem riêng `git diff --cached` trước commit. Lệnh `node scripts/agent-quality.mjs dslop` chỉ gợi ý heuristic, cần đọc diff và xác minh thủ công.
4. Nếu hai lần sửa theo cùng một giả thuyết đều thất bại, dừng patch. Nêu giả thuyết ban đầu và bằng chứng, kiểm tra giả thuyết đó rồi quan sát kết quả trước patch tiếp theo; chỉ sau đó mới nêu giả thuyết mới và kiểm thử riêng.

## Lệnh

```sh
node scripts/agent-quality.mjs verify android
node scripts/agent-quality.mjs verify web
node scripts/agent-quality.mjs verify all
node scripts/agent-quality.mjs dslop
node scripts/agent-quality.mjs verify smoke http://localhost:3000
```

`verify` chạy Android: Gradle `detekt`, `spotlessCheck`, unit test và assemble debug; Web: `npx tsc --noEmit`, `npm run lint` và mọi `web/*.test.[cm]js`. Lệnh con lỗi giữ nguyên exit code. Smoke là tùy chọn qua `verify smoke`, chỉ dùng loopback, kiểm tra HTTP 200 ở `/login` và HTTP 307 từ `/admin` tới cùng origin `/login`; cần khởi động app web cục bộ trước đó. Không tự động stage, commit hoặc gọi backend.

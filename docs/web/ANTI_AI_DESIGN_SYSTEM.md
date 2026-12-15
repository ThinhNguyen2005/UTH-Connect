# UTH Connect — Anti-AI Design System Playbook

> **Phiên bản đề xuất:** v2.0 · 2026-12-12 · Quy chuẩn thẩm mỹ Web Portal/Admin. Mục tiêu: thiết kế có chủ đích, dễ đọc, data-first, tránh mẫu UI rập khuôn. Không phải chứng nhận “human-crafted” hay cam kết loại 100% dấu hiệu AI.
> **Quyền ưu tiên:** `docs/Design.md` quyết định nghiệp vụ/quyền; `docs/Design-system.md` mục 11 là nguồn token Web; `docs/UI-UX.md` mục 11–13 quyết định UX/accessibility; `docs/CODING_STANDARDS.md` quyết định kiến trúc. File này bổ trợ visual direction, không override các file đó. Không tự thay màu/stack/behavior. MUST/SHOULD/MAY theo Design.md.

---

## 1. Anti-patterns thị giác — áp dụng theo ngữ cảnh

1. **Không đóng hộp mọi thứ:** SHOULD dùng tonal layering và whitespace thay viền trang trí card. MUST giữ viền control, divider/table row/header, focus ring hoặc separator khi cần đọc/nhận diện. Không cấm `border`, `<hr>` hay `divide-y` tuyệt đối; dùng semantic token, không dùng viền nặng như đồ trang trí. Admin data density là ngoại lệ có chủ đích.
2. **Không icon trong bubble rập khuôn:** tránh khối tròn/vuông màu cạnh mọi heading hoặc KPI; cho phép avatar, provider logo đúng branding, status/selection icon và feature tile có lý do. Không dùng emoji làm icon hệ thống.
3. **Không gradient/glow trang trí:** không gradient text neon, CTA cầu vồng, background blob, glass effect hoặc illustration generic để lấp chỗ trống. Nếu spec đã có gradient semantic, giữ khi refactor và đo tương phản; thay phải được duyệt.
4. **Không over-rounding/card lồng card:** radius theo Design-system mục 11, pill/circle chỉ đúng chức năng; không cấm shape hợp lệ của modal hoặc provider button.
5. **Không shadow nặng đồng loạt:** dùng tonal surfaces, border hữu ích và ambient elevation của token; floating surface có depth đủ nhận biết, không để shadow là focus indicator duy nhất.
6. **Không center text dài hoặc hierarchy giả:** body/form/table canh theo trục đọc, title ngắn theo context; không dùng overline uppercase, badge, headline cực lớn, KPI card hoặc bento grid đồng loạt chỉ vì một mẫu đang phổ biến.
7. **Không fake affordance:** không nút/link giả, icon trang trí giống action, status giả, số liệu/trend giả, security badge chưa có evidence hoặc CTA chưa có nghiệp vụ. Không ép UI giống Linear/Stripe/Vercel nếu tác vụ khác.

Các rule về visual không được áp dụng máy móc để làm giảm contrast, xóa label, thu target hoặc bỏ thao tác. Khi cần ngoại lệ thẩm mỹ, ghi lý do UX và screenshot ở PR; accessibility/security không được miễn.

---

## 2. Shape và spacing

Dùng đúng scale ở Design-system mục 11 (không có bảng số độc lập tại đây). Radius card/button/modal phân cấp, góc con theo padding và hình dạng thực tế; công thức đồng tâm là heuristic, không phải phương trình bắt buộc cho mọi nested surface. Không bo góc chỉ để che phân cấp kém. Nhịp khoảng cách 4/8/12/16/24/32… theo token; dense admin và portal dùng mật độ phù hợp thay vì cùng một bộ padding lớn.

---

## 3. Tonal layering, border và elevation

Dùng background/surface/subtle từ Design-system mục 11 và token thực tế của web. Không tạo thêm bảng màu `slate` hoặc `cool mist` song song; migration theo PR riêng nếu hiện trạng lệch. Card thường không cần shadow; nếu nền không đủ phân biệt hoặc table cần đường dẫn thị giác, border/token separator mảnh có chủ đích. Modal/popover/header floating dùng ambient shadow token, không ép toàn bộ card có bóng, không dùng blur động gây mất readability. Đo trên cả theme đang hỗ trợ, kể cả focus/selected/hover.

---

## 4. Typography và số liệu

Dùng font, scale, line-height và màu chữ semantic ở Design-system mục 11. Inter/system-ui theo stack đang có; heading gọn, sentence case, text nhỏ chỉ metadata; admin menu/table mặc định 14px, không dùng 10–11px cho nội dung chính. `tabular-nums` cho giá trị cần so sánh, canh phải số; ID có leading zero giữ kiểu dữ liệu đúng. Không dùng `#94A3B8` làm chữ/placeholder có nghĩa trên trắng (2.56:1); không dùng muted trên nền subtle nếu fail contrast. Không tự thay font toàn web.

---

## 5. Iconography

Tái dùng Lucide cho system icons, stroke 1.5/1.75px và kích thước 16–20px theo scale hiện có. Icon mang thông tin cần đạt non-text contrast khi áp dụng, có accessible name cho icon-only action. Icon trang trí ẩn AT; trạng thái không chỉ màu. Logo Google/nhận diện nhà cung cấp là ngoại lệ: dùng asset chính thức, không ép monochrome hoặc chỉnh màu. Không dùng icon thay label quan trọng nếu người dùng phải đoán.

---

## 6. Button, accent và micro-interaction

Brand Teal tiết chế theo vai trò; tỷ lệ 60-30-10/5–10% chỉ là heuristic thị giác, không phải KPI hoặc yêu cầu đo diện tích. Portal primary, Admin charcoal action và các semantic status dùng cặp đã chốt trong Design-system mục 11. Không dùng trắng trên brand vibrant, không dùng brand vibrant làm focus indicator duy nhất trên trắng. Active admin nav giữ token đã duyệt và semantic state; không tự đổi toàn bộ sang teal/charcoal ngoài scope.

Một CTA nổi bật mỗi ngữ cảnh; secondary/tertiary giảm độ nhấn; destructive theo hậu quả. Focus/hover/pressed/disabled/loading đủ trạng thái, target theo UI-UX. Press scale nhẹ có thể dùng nếu không làm khó click hoặc layout shift; tôn trọng `prefers-reduced-motion`, không bắt animation mặc định ở mọi row/table. Không thêm motion library chỉ để tạo hiệu ứng.

---

## 7. Không gian làm việc Web

| Web Portal | Admin/Organizer/Lecturer Desk |
|---|---|
| Self-service, mobile-first, đọc/khám phá | Enterprise data-first, xử lý nhanh và chính xác |
| Navigation nhẹ, nội dung cá nhân đúng quyền | Sidebar theo nhóm nghiệp vụ, header/context, role-aware drawer |
| Card/list khi phù hợp nội dung | Table/list report, detail/form, filter toolbar, batch actions khi được hỗ trợ |
| Reading/forms có width giới hạn | Data pages fluid, detail/forms constrained riêng |
| Accent thương hiệu đúng vai trò | Neutral surfaces, accent tiết chế, status có label |

Quyền route/action lấy từ Design.md và policy thật; không suy diễn từ bảng này. `AdminGuard`, role-filtered menu không phải security boundary. Không tự cấp quyền organizer/lecturer, không chuyển tất cả chức năng lên root. UI layout/data table/modal/responsive/accessibility theo UI-UX mục 11–13; kiến trúc shell và provider theo Coding Standards mục 14.

## 8. Human-crafted review gate (Web)

- [ ] Có mục tiêu tác vụ, hierarchy, canh lề, mật độ và nhóm nội dung rõ; không dùng khoảng trắng/lớp trang trí để lấp viewport.
- [ ] Token semantic, typography dễ đọc, contrast, focus và targets đúng chuẩn; không custom palette, font hoặc primitive trùng.
- [ ] Không lặp một template card/KPI/bubble/gradient lên mọi trang; dùng bảng/danh sách/form phù hợp nghiệp vụ. Không copy nguyên mẫu thương hiệu khác.
- [ ] Desktop và mobile đều hoàn thành tác vụ; dữ liệu nhiều, tiếng Việt dài, trạng thái lỗi/loading/empty/403, reduced motion đã kiểm tra khi áp dụng.
- [ ] Có screenshot/preview thực tế và rationale cho thay đổi; không claim WCAG/production-ready/human-crafted từ nhận xét chủ quan. Gate chức năng/kiến trúc/bảo mật theo Coding Standards và UI-UX.

Tham chiếu: [Carbon Design System](https://carbondesignsystem.com/), [Carbon Data Table](https://carbondesignsystem.com/components/data-table/usage/), [WCAG 2.2](https://www.w3.org/TR/WCAG22/), [NN/g heuristics](https://www.nngroup.com/articles/ten-usability-heuristics/). Đây là nguồn pattern/nguyên tắc, không phải bộ palette thứ hai hoặc yêu cầu cài dependency.

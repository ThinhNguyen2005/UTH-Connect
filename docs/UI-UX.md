# UTH Connect — UI/UX Engineering Rules

> **Loại file:** quy chuẩn thiết kế và checklist triển khai cho người thiết kế, lập trình viên và AI agent.
> **Phiên bản đề xuất:** v2.0 · 2026-12-12 · **Phạm vi:** Android (Jetpack Compose/Material 3), Web Portal (self-service), Admin/Organizer/Lecturer Desk (enterprise, data-first). Chuẩn đích, không phải báo cáo nghiệm thu.
> **Trạng thái:** checklist UX và accessibility bổ trợ cho Design System; tài liệu được duy trì dưới tên `UI-UX.md`.
> **Mục tiêu:** giao diện hiện đại, dễ hiểu, nhất quán, dễ truy cập, có chiều sâu vừa đủ, hoạt động tốt trong tình huống thực tế.

## 0. Cách sử dụng và thứ tự ưu tiên

Khi thiết kế, sửa UI hoặc review, đọc các nguồn đúng phạm vi theo bảng tại `docs/Design.md`. Tài liệu này quyết định luồng, interaction, responsive, accessibility và UX acceptance; `Design-system.md` quyết định token/nhận diện; `CODING_STANDARDS.md` quyết định tổ chức code; `docs/web/ANTI_AI_DESIGN_SYSTEM.md` bổ trợ thẩm mỹ web, không được override accessibility hoặc nghiệp vụ.

Mục 1–10 là nguyên tắc chung và đặc tả Android (giá trị dp, Compose và TalkBack áp dụng cho native Android); mục 11–13 bổ sung Web Portal/Admin và kiểm tra chung. Không áp các giới hạn Android Home lên admin data table, không ép Web dùng giao diện mobile. `MUST/SHOULD/MAY` theo Design.md. Khi xung đột, ưu tiên bảo mật, đúng dữ liệu, accessibility; đề xuất sửa đúng tài liệu/token, không tự đổi theme. Không sao chép tài sản hoặc layout nguyên bản từ tài liệu tham khảo.

---

## 1. Tư duy UX — thiết kế đúng vấn đề trước khi làm đẹp

**Mỗi màn hình phải trả lời được:** Ai sử dụng? Họ đang muốn làm gì? Hành động quan trọng nhất là gì? Tác vụ thành công trông như thế nào? Thất bại được xử lý ra sao?

- Chọn **một primary action** rõ ràng ở mỗi ngữ cảnh (mỗi tác vụ/nhóm thao tác, không nhất thiết một nút cho cả dashboard); hành động phụ giảm nhấn bằng text/outlined button. Không để 3–4 nút cùng độ nổi bật.
- Sắp thông tin theo mức độ quan trọng với người dùng, không theo độ dễ code hay sở thích trang trí: tiêu đề → dữ liệu quyết định → hành động → chi tiết bổ sung.
- Áp dụng **visual hierarchy, proximity, alignment, contrast, whitespace**: nhóm thông tin liên quan gần nhau, tách nhóm bằng khoảng trắng; canh theo cùng trục; giữ nhịp khoảng cách nhất quán.
- Ưu tiên **recognition over recall**: nhãn dễ hiểu, trạng thái rõ, filter đang chọn hiển thị, vị trí hiện tại có dấu hiệu; không buộc người dùng nhớ dữ liệu từ màn hình trước.
- Giảm **interaction cost**: ít bước, ít lần nhập lại, giữ lựa chọn khi quay lại, đưa thao tác phổ biến tới gần nội dung, tự điền khi có dữ liệu hợp lệ và quyền sử dụng.
- **Progressive disclosure**: chỉ hiển thị thông tin cần để quyết định ngay; chi tiết nâng cao mở khi có nhu cầu. Không giấu thông tin quan trọng để giao diện trông tối giản.
- Mỗi thao tác có phản hồi trong thời điểm hợp lý: pressed, đang xử lý, hoàn tất/thất bại; ngăn gửi nhiều lần khi request đang chạy.
- Không dùng dark pattern: không ép chấp thuận, không đánh tráo lựa chọn, không tạo khẩn cấp giả, không che hành động hủy/quay lại.
- Không thêm animation, gradient, ảnh hero, glass effect hoặc thẻ nổi chỉ để lấp khoảng trống.
- Trước khi dựng UI, viết luồng **happy path + loading + empty + error + offline + permission denied + retry**; bổ sung các trường hợp thực tế của tính năng.

### Nguyên tắc Đơn giản hóa Layout (Layout Simplification Gate — Android Home)

- **Giới hạn mật độ Trang chủ:** tối đa **4 vùng thị giác** trên màn tổng quan (`Light Minimal Top Bar` → `1 Priority Hero Card` → `Hàng 4 Quick Actions` → `Bảng tin rút gọn`). Không đặt header màu đậm tràn đỉnh màn hình chiếm quá 25 % viewport đầu tiên.
- **Một việc ưu tiên trên màn đầu:** mỗi màn hình giữ tối đa 1 Hero Card và 1 Primary CTA rõ ràng ngay above-the-fold.
- **Gom cụm Cộng đồng đúng chỗ:** không xếp chồng nhiều carousel/card cộng đồng (`Tìm trọ`, `Chợ sách`, `Đồ thất lạc`) trực tiếp lên luồng cuộn Trang chủ; dùng hàng 4 Quick Actions để mở nhanh và đặt danh mục đầy đủ tại tab `Tiện ích`.
- **Phân tầng theo 4 vai trò RBAC:** hiển thị pill vai trò và CTA ưu tiên riêng cho `Student`, `Organizer`, `Lecturer`, `Admin` bằng progressive disclosure; giữ giao diện mặc định của sinh viên luôn nhẹ và thoáng.

### Gắn với UTH Connect

- **Sự kiện:** card cho biết *tên, ngày giờ, địa điểm/cơ sở, trạng thái đăng ký* trước thông tin phụ. CTA chính phù hợp trạng thái: `Đăng ký` / `Xem vé` / `Đã kết thúc`.
- **Vé/QR:** ưu tiên mã rõ nét, trạng thái check-in và mã dự phòng theo tài liệu nghiệp vụ. Chỉ hiển thị thời hạn/countdown nếu backend có expiry thật; với QR ổn định theo Design.md mục 4.2, không giả lập hết hạn. Khi token không còn hợp lệ/đang cấp lại, không hiển thị mã cũ như còn hợp lệ.
- **Máy quét:** phân biệt `thành công`, `đã quét`, `hết hạn`, `sai sự kiện`, `mất mạng` bằng **chữ + biểu tượng + phản hồi phù hợp**, không chỉ màu hoặc âm thanh.
- **Thời khóa biểu:** hiện thời điểm bắt đầu/kết thúc, phòng/cơ sở và deadline gần nhất, ưu tiên ngữ cảnh "Hôm nay".
- **Đồ thất lạc:** xem nhanh hình, địa điểm, thời gian, tình trạng; giảm rủi ro lộ thông tin cá nhân từ ảnh/giấy tờ.
- Không tự thêm tính năng, tab hoặc luồng nghiệp vụ ngoài `docs/Design.md` chỉ vì thấy một mẫu thiết kế đẹp.

## 2. Ngôn ngữ thị giác và design tokens

### 2.1. Nhận diện và màu sắc (tóm tắt Android; giá trị chuẩn ở Design-system, Web xem mục 11 của Design-system)

| Vai trò | Dùng trong UTH Connect | Quy tắc |
| --- | --- | --- |
| Brand Vibrant (`UthTealBrand`) | `#15BEC3` | Nút Quét QR nổi ở thanh đáy, CTA trong Hero Card, ngày đang chọn trên Lịch, sọc accent timeline; **chỉ đi với chữ/icon tối `#062426` (7.13:1 AAA)** — cấm đặt chữ trắng trực tiếp trên `#15BEC3` (2.29:1). |
| Primary | Deep Teal `#086F73` (Light) / `#4DD8DC` (Dark) | Nút chính nền đậm chữ trắng (**5.95:1 AA**), tab điều hướng đang chọn, liên kết, viền focus Input. Dark mode dùng `#4DD8DC` kèm chữ `#042F2E` (**8.39:1 AAA**). |
| Primary Container | `#E0F7F8` / `#064E51` (Light) · `#0D383B` / `#B2F0F2` (Dark) | Pill vai trò RBAC, ô icon Tiện ích, indicator thanh đáy (**8.50:1 AAA** Light / **10.11:1 AAA** Dark). |
| Secondary / Warm Accent | Amber `#F59E0B` (`#FEF3C7` / `#92400E`) | Huy hiệu MVP / nhắc deadline tiết chế (**6.37:1 AA** trên container); không dùng làm nút chính toàn màn. |
| Background / Surface Container Ramp | `#F7FAFA` / `#FFFFFF` / `#F3F8F9..#DCE9EC` (Light) · `#0B1618` / `#122225` / `#091315..#254046` (Dark) | Phân tầng bằng **5 bậc `surfaceContainerLowest..Highest`** (M3 Expressive); card ưu tiên không viền trên nền Cool Mist, nhóm danh sách dùng `UthSegmentedListItem`. |
| Nội dung / Viền | `onSurface`, `outline` (`#5F767B`), `UthTheme.extendedColors` | Màu theo **vai trò ngữ nghĩa**, không lấy màu trực tiếp từ `Color.kt` trong từng màn. |
| Success / Warning / Error / Info | `UthTheme.extendedColors.*Container` + `on*Container` | Ghép icon và chữ; không dùng màu thuần có độ tương phản kém cho body text. |

- Tái sử dụng `UTHConnectTheme`, `MaterialTheme.colorScheme`, `MaterialTheme.typography`, `MaterialTheme.shapes`, `UthTheme.extendedColors`.
- `dynamicColor` đang mặc định **false** vì nhận diện UTH; chỉ bật sau khi kiểm tra lại các cặp tương phản và phê duyệt thay đổi.
- Thiết kế **cả light/dark** với semantic roles thay vì đảo màu thủ công. Màu trạng thái phải nhất quán giữa các module.
- Không đưa hex tùy ý, `Color(0x...)`, `.sp`, `.dp` tùy ý vào Composable; nếu thực sự thiếu token, đề xuất bổ sung vào theme/design spec trước.
- Sử dụng tối đa 1 màu nhấn mạnh chủ đạo trong một vùng, tránh nhiều accent cạnh tranh. Gradient dùng rất tiết chế, chỉ khi có tác dụng phân tầng nội dung và không hạ tương phản.

### 2.2. Khoảng cách, lưới và mật độ

**Dùng token Android đã có (không coi là token Web):** `UthDimens.Spacing.Xxs=2`, `Xs=4`, `Sm=8`, `Md=12`, `Lg=16`, `Xl=24`, `Xxl=32`, `Section=40` (dp).

- Ưu tiên nhịp **8dp**; dùng 4/12dp cho điều chỉnh nhỏ theo vai trò. Không tạo gap 7, 13, 19dp chỉ vì nhìn "vừa mắt".
- Màn hình điện thoại: lề ngang theo token `Xl` (=24dp) của dự án, trừ khi component đã xử lý hoặc trải ảnh sát mép theo thiết kế.
- Nội dung trong card: padding chuẩn `Lg` (=16dp). Khoảng giữa các nhóm độc lập lớn hơn khoảng giữa label và giá trị.
- Căn theo baseline/đường biên ổn định. Canh trái nội dung tiếng Việt dài; canh phải số trong bảng; không center paragraph dài.
- Dùng đường viền/divider có mục đích. Khoảng trắng phải tạo nhịp đọc, không biến thành vùng trống lãng phí.
- Không cố định chiều cao ô chứa đoạn chữ có thể tăng khi font scale; ưu tiên `wrapContentHeight` và scroll hợp lý.

### 2.3. Bo góc (corner radius)

**Tuân thủ `UthDimens.Radius` và `UthShapes`:**

| Token | Giá trị | Thành phần chuẩn |
| --- | --- | --- |
| `Sm` | 4dp | Badge nhỏ, tag, checkbox thông thường. Ô ghi nhớ đăng nhập dùng `Md` (8dp). |
| `Md` | 8dp | Nút và trường nhập mặc định. Trường Auth dùng `authInputShape` (12dp) và bóng nhẹ `authInputShadow()` theo mục 4.11 của Design System. |
| `Lg` | 16dp | Card, ảnh trong thẻ, khối nội dung. |
| `Xl` | 24dp | Bottom sheet, dialog/surface lớn theo spec. |
| `CircleShape` | Tròn | Avatar và hình tròn chuyên dụng; không tạo radius 999dp tùy ý. |

- Bo góc **theo chức năng và kích thước**; không dùng 24dp cho mọi card rồi lồng 3 lớp card 24dp.
- Trong nested surfaces, bán kính ngoài phải có tương quan với padding/bán kính trong; tránh viền "đứt", mất góc hoặc lệch clipping.
- Ảnh phải được clip cùng shape của container; shadow đặt trên **surface** bao ngoài, không đổ bóng riêng lên text/icon.
- Cân nhắc `MaterialTheme.shapes.medium` / token của dự án trước khi tạo `RoundedCornerShape` mới.
- Không dùng bo góc để che thiếu phân cấp, tương phản hoặc khoảng trắng.

### 2.4. Shadow, elevation và chiều sâu

- Ưu tiên phân cấp bằng cỡ chữ, khoảng cách và màu nền. Với `Surface` thông thường của Material 3, `tonalElevation` điều chỉnh sắc độ và `shadowElevation` tạo bóng. Cả hai mặc định là 0dp.
- Giữ hiệu ứng tương tác có sẵn của nút và công tắc. Bộ chọn VI/EN dùng màu để thể hiện lựa chọn. Trường Auth dùng bóng 1dp theo [mục 4.11](Design-system.md).
- Chỉ dùng `Modifier.uthCardShadow(shape)` cho thẻ nội dung cần tách lớp. `UthCard` đã có bóng mềm 6dp ở giao diện sáng và 4dp ở giao diện tối. Thanh điều hướng dưới có token riêng `UthDimens.Elevation.BottomBar` (2dp).
- Shadow rõ hơn chỉ phù hợp cho thành phần **nổi tạm thời** (dialog, menu, sheet, floating control) khi thực sự cần tách khỏi background. Chưa có token cho các mức đó: bổ sung vào `UthDimens.Elevation` và design spec trước khi dùng.
- Trong dark theme, ưu tiên surface tone và viền nhẹ để phân lớp. Đừng dùng một lớp bóng đen dày làm phương tiện phân cấp duy nhất.
- Bóng phải theo shape, không bị parent clip sai, không làm chữ/viền mờ. Tránh đổ bóng nhiều lớp, neon glow và floating card không có lý do UX.
- **Không dùng shadow thay cho focus/selection state**; trạng thái tương tác cần indicator, semantic state và tương phản rõ.
- Glassmorphism/blur chỉ sử dụng khi nội dung phía sau không làm giảm readability, có phương án opaque/high contrast và có lợi ích UX cụ thể.

### 2.5. Typography và iconography

- Font hệ thống hiện dùng **Roboto**, thang chữ dùng `UthTypography` trong `Type.kt`.
- Sử dụng `headline*` cho tiêu đề lớn hiếm gặp; `title*` cho tên/section; `body*` cho nội dung; `label*` cho controls. Không dùng tiêu đề lớn trên từng item.
- Text chính có thể chọn `bodyLarge` (16sp / 24sp) khi phải đọc lâu. Text 11–12sp chỉ dùng nhãn phụ, không để nội dung quan trọng đọc bằng chữ tí hon.
- Tôn trọng **font scaling từ hệ thống**, không khóa fontScale; dòng, container, icon và touch target phải thích nghi.
- Tiếng Việt có dấu cần line-height đủ rộng và không cắt dấu; thử tên dài, mã số dài, ngày tháng, empty state dài, locale tiếng Anh.
- Dùng `Typography.tabularFigures` hoặc font hỗ trợ số đều cột cho MSSV, số liệu, giá và thời gian.
- Icon cùng hệ nét (stroke), kích thước/optical alignment nhất quán. Icon phải **có nhãn/ý nghĩa** khi cần, không sử dụng biểu tượng mơ hồ thay cho chữ.
- Nút chủ đạo theo `docs/Design-system.md`; nhãn động từ, sentence case theo locale, kiểm tra đọc hiểu và TalkBack trước khi đổi style.

## 3. Navigation, responsive và adaptive layout

- Mobile-first nhưng **không khóa theo một kích thước máy**. Kiểm tra cửa sổ compact/medium/expanded (portrait, landscape, split screen, tablet, foldable nếu hỗ trợ).
- Thiết kế theo **kích thước cửa sổ hiện tại**, không phỏng đoán chỉ từ model thiết bị. Nếu cần Material 3 Adaptive API, kiểm tra dependency đang có trước khi thêm.
- Với cửa sổ rộng, dùng max content width, danh sách–chi tiết hoặc nhiều cột khi có lợi; đừng kéo giãn card 1 cột tới hết chiều ngang tablet.
- Top bar/bottom navigation theo `UthDimens.Size.TopBar` và `BottomBar` hiện có; nhãn tab chính luôn rõ nghĩa. Không vượt quá số điểm điều hướng mà tài liệu nghiệp vụ xác định.
- Áp dụng `WindowInsets` / `Scaffold` padding đúng cách để nội dung không bị status bar, navigation bar, bàn phím hoặc display cutout che; không cộng padding hệ thống hai lần.
- Khi mở keyboard, CTA nhập liệu và lỗi phải nhìn thấy hoặc cuộn tới được; không che text field ở cuối màn.
- Screen state cần khôi phục khi quay lại nếu hợp lý (scroll, filter, form draft), tránh reset chỉ vì recomposition.
- Không lồng nhiều vùng scroll cùng chiều khiến cuộn kẹt; danh sách dài dùng lazy list, key ổn định.

## 4. Accessibility — tiêu chuẩn chặn merge

**Mục tiêu:** Web tuân WCAG 2.2 AA (chi tiết mục 12); Android native áp dụng các tiêu chí phù hợp và Android Accessibility/Material 3 với target riêng **48×48dp**. Không quy đổi CSS pixels thành dp như một yêu cầu WCAG native; kiểm tra thực tế theo nền tảng.

| Kiểm tra | Mức yêu cầu |
| --- | --- |
| Chữ thông thường | **≥ 4.5:1** trên nền thực tế ở cả light/dark. |
| Chữ lớn (≥24px thường hoặc ≥18.66px đậm, tương đương tiêu chí WCAG) | **≥ 3:1**; không dùng ngoại lệ này tùy tiện cho body text. |
| Icon mang thông tin, border của control, focus indicator | **≥ 3:1** với màu liền kề khi tiêu chí WCAG áp dụng. |
| Touch targets Android | Vùng tương tác **≥ 48×48dp**, kể cả icon nhỏ/chip; tránh vùng chạm chồng lấn. |
| Dynamic text | Không cắt, mất chức năng hay giấu action tại **font scale 200%** (kiểm tra thực tế). |
| Screen reader | TalkBack đọc đúng nhãn, vai trò, trạng thái, thứ tự; mọi tác vụ chính dùng được. |
| Điều hướng ngoài cảm ứng | Hỗ trợ focus bàn phím/D-pad/hardware input nơi thích hợp; luôn nhìn thấy focus. |
| Motion | Giảm/tắt chuyển động không thiết yếu khi hệ thống yêu cầu, không tạo nhấp nháy/scroll tự động gây khó chịu. |

**Quy tắc bắt buộc:**

1. Icon trang trí: `contentDescription = null`; icon-only action: label rõ bằng `stringResource(...)`. Không gán description trùng lặp cho icon có Text ngay cạnh nếu khiến TalkBack lặp.
2. Với nút tùy biến dùng role, state và `Modifier.semantics { ... }`/`stateDescription` phù hợp; nhóm semantics cẩn thận. **Không dùng `clearAndSetSemantics` trên container** nếu làm mất hành động của con.
3. Selected/checked/expanded/error/disabled không chỉ có màu; kèm trạng thái trực quan và semantic. Focus rõ ràng, không bị sheet/header che.
4. Live updates (ví dụ kết quả quét, hoàn thành đăng ký) cần announcement hoặc live region khi thích hợp, không spam TalkBack theo từng giây countdown.
5. Không ẩn nhãn input chỉ bằng placeholder; TextField có label thật và thông báo lỗi cụ thể gắn với trường cần sửa.
6. Error phải nói **điều gì sai + cách sửa**, ở nơi dễ tìm; không chỉ rung/đổi viền đỏ. Hành động nguy hiểm cần confirm rõ hậu quả.
7. Không dùng swipe/drag/pinch là **cách duy nhất** để thực hiện một thao tác; cung cấp nút tương đương.
8. Ảnh có ý nghĩa cần nội dung thay thế có ích; ảnh trang trí không đọc. QR cần cả nhãn và phương án thay thế theo nghiệp vụ.
9. Không tự tăng mật độ bằng cách giảm font, vùng chạm hoặc tương phản khi màn hình hẹp.
10. Kiểm tra ở chế độ grayscale, tăng kích thước chữ, TalkBack và dark mode; trạng thái quan trọng vẫn phải phân biệt được.

**Các cặp màu dễ sai trong dự án:** **CẤM dùng chữ trắng trên `#15BEC3` (chỉ 2.29:1)** và **CẤM dùng `#15BEC3` làm chữ body trên nền trắng (2.29:1)** — chữ/icon trên nền `#15BEC3` phải dùng `#062426` (**7.13:1 AAA**), còn chữ/link màu teal trên nền trắng phải dùng `#086F73` (**5.95:1 AA**). Tương tự, tránh chữ trắng trên Amber `#F59E0B`, dùng `TextTertiary` cho chữ chính, hoặc màu `success/warning/error` thuần làm body text trên nền trắng; luôn dùng `on*Container` với container phù hợp và kiểm tra contrast thực tế.

## 5. Thành phần và interaction states

Mọi component tương tác cần định nghĩa ít nhất: **default, pressed/focused, disabled, loading, success, error**; thêm **selected/expanded/empty** khi có ý nghĩa.

| Thành phần | Quy tắc thiết kế và hành vi |
| --- | --- |
| Primary button | Tối thiểu 48dp vùng chạm; một CTA nổi bật; nhãn là động từ rõ ràng; loading giữ width, chống click trùng. Tái sử dụng `UthPrimaryButton`. |
| Cards | Bo 16dp, padding 16dp, **không viền**, tách lớp bằng bóng mềm (`uthCardShadow`); vùng bấm rõ và tách action phụ để tránh click nhầm. Tái sử dụng `UthCard`. |
| Text fields | Label/hint/helper rõ và bền vững; IME đúng, autofill/paste/password manager; lỗi tại chỗ, giữ dữ liệu hợp lệ đã nhập; không validate gây gián đoạn khi chưa xong. |
| Chips/filters (Pill Tabs) | Dùng `UthPillTab`: cao hiển thị `36dp`, vùng chạm `48dp` trong suốt qua `minimumInteractiveComponentSize()`, không viền ngoài, cuộn ngang edge-to-edge bằng `LazyRow(contentPadding = ...)`, selected có icon `✓` + `SemiBold` + `semantics { selected }`. |
| Status badges | Dùng `UthStatusBadge(text, tone)`; ngữ nghĩa nhất quán; không biến badge thành nút nếu thiếu affordance. |
| Top Bar màn chi tiết | Ưu tiên **`UthMinimalTopBar`** trên nền `background` (`#F7FAFA` / `#0B1618`) với nút Back `≥ 48dp` và `titleLarge`; tránh lạm dụng header màu đậm toàn phần làm nặng màn hình nhỏ. |
| Grouped Lists & Settings | Nhóm danh sách dày (Cài đặt, Danh bạ, Bảng kê học phí, Tiêu chí rèn luyện) dùng **`UthSegmentedListItem`** (góc ngoài `16.dp`, góc trong `4.dp`, khe `2.dp` trên nền `surface`) thay cho card rời từng dòng; sẽ nâng lên `SegmentedListItem` gốc khi BOM có `material3:1.5+`. |
| Segmented Choices (Ngôn ngữ/Theme) | Dùng `UthPillTab` đặt trong `FlowRow` (chọn có icon `✓` + `semantics { selected }`, `≥ 48dp` hitbox) để tự xuống dòng khi `fontScale = 200%`, bỏ khung viền `1.dp` kiểu Material 2. |
| Empty state | Nói vì sao chưa có nội dung + bước tiếp theo, không chỉ ghi "Không có dữ liệu". Tái sử dụng `UthEmptyState`. |
| Error state | Mô tả lỗi hữu ích + `Thử lại` hoặc phương án thay thế; giữ phần dữ liệu trước đó nếu vẫn hợp lệ. |
| Loading | Chỗ tải có skeleton phù hợp cấu trúc; không phủ modal blocking toàn màn hình khi chỉ đang refresh danh sách. |
| Snackbars/feedback | Một thông điệp ngắn, có action nếu cần; feedback thành công không ngắt luồng. Lỗi nghiêm trọng có nơi hiển thị ổn định. |
| Images | Tỷ lệ hợp lý, crop có chủ đích, placeholder ổn định để tránh layout shift; nội dung chữ không đặt trực tiếp lên ảnh mà không có lớp bảo đảm tương phản. |

**Microcopy:** ưu tiên tiếng Việt tự nhiên, ngắn, cụ thể (`Đã đăng ký thành công`, `Mã đã hết hạn — đang tạo mã mới`, `Không thể kết nối. Thử lại`). Không trách người dùng, không dùng thông báo lỗi chung chung khi có nguyên nhân xác định.

## 6. Motion và phản hồi

- Bám `UthDimens.Motion`: press **100ms**, route fade **200ms**, sheet **250ms**, QR refresh **150ms**, shimmer **1200ms** theo spec hiện có.
- Chuyển động giúp người dùng nhận ra thay đổi trạng thái, duy trì ngữ cảnh hoặc nhận phản hồi. Tránh hiệu ứng trang trí lặp liên tục trên màn nội dung.
- Riêng nền sóng Auth có thể trôi nhẹ trong lúc chờ nhập. Dừng nhịp trôi khi mở bàn phím, gửi biểu mẫu, khôi phục tài khoản, rời màn hoặc đăng nhập xong. Sau đăng nhập, kiểm tra lưới chấm biến mất và nền chỉ còn sắc màu tĩnh rất nhẹ. Khi tắt chuyển động, bố cục tĩnh vẫn phải đủ rõ. Nếu nền phản hồi chạm, thử chạm nút, đặt con trỏ và kéo cuộn để xác nhận nền không nhận focus hay chặn thao tác.
- Với thông tin nhạy thời gian (QR, scanner), hiệu lực và tính đúng phải đến từ state/logic; hiệu ứng hình ảnh không được tạo ảo giác token còn hiệu lực.
- Dùng haptic/âm thanh theo trạng thái khi phù hợp, nhưng luôn có phản hồi **bằng chữ và biểu tượng**; cung cấp khả năng sử dụng khi tắt âm/rung.
- Kiểm tra `animator_duration_scale` / cài đặt giảm chuyển động được hỗ trợ bởi nền tảng, tránh phụ thuộc duy nhất vào animation để báo trạng thái.
- Tối ưu animation cho máy tầm trung; tránh blur động hoặc shadow nặng gây drop frame trong danh sách.

## 7. Triển khai Jetpack Compose — tránh dựng lại component đã có

1. Trước khi sửa màn hình, kiểm tra `core/designsystem/component/`, `core/designsystem/theme/`, `docs/Design-system.md`, screen liên quan và `UiState`/`ViewModel` hiện tại.
2. Reuse `UthCard`, `UthPrimaryButton`, `UthStatusBadge`, `UthEmptyState`, `UthPreview` khi đúng nhu cầu. Chỉ tách component mới nếu được tái sử dụng hoặc thực sự giảm độ phức tạp.
3. UI hiển thị theo **state**; business logic, network, validation nghiệp vụ ở ViewModel/use case. Route nối ViewModel; screen nhận `UiState` và callbacks, thuận tiện `@Preview`/test.
4. Không đưa logic chạy mạng, tạo UUID, format ngẫu nhiên hoặc mutate state vào body composable. Không tạo nhiều nguồn sự thật cho selection/loading.
5. Khi cần shadow, dùng thuộc tính M3 như `Surface(shadowElevation = ..., tonalElevation = ...)` hoặc elevation đúng của `Card`; **dùng token**. Không hardcode blur `graphicsLayer`/Canvas cho card thông thường.
6. Khi cần touch target lớn cho icon 24dp, dùng `IconButton` hoặc `Modifier.sizeIn(minWidth = UthDimens.Size.MinTouchTarget, minHeight = UthDimens.Size.MinTouchTarget)` trên đúng vùng click, tránh chồng lên action khác.
7. Dùng `stringResource` cho text, `contentDescription` và lỗi; giữ hỗ trợ ngôn ngữ đã có. Không hardcode text tiếng Việt trong màn khi đã có localization.
8. Sử dụng `Scaffold`/insets, lazy list + stable key, state hoisting và immutable state phù hợp; không xây lại hệ thống điều hướng, button, shadow, ripple hay spacing.
9. Nếu cần API mới (Material 3 Adaptive, animation, icon), **đọc tài liệu Android hiện hành và kiểm tra dependency/version** của dự án trước khi giới thiệu.
10. Giữ backward compatibility với UI đang dùng; mọi thay đổi theme dùng chung phải preview/test các module liên quan.

### Mẫu Compose cho nhóm nội dung phẳng

```kotlin
Surface(
    shape = MaterialTheme.shapes.medium, // bo 16dp từ UthShapes hiện tại
    color = MaterialTheme.colorScheme.surfaceContainerLow,
) {
    // Nội dung dùng UthDimens.Spacing.Lg và MaterialTheme.typography.*
}
```

Mẫu này tách nhóm bằng màu nền. Khi cần thẻ nội dung nổi, dùng `UthCard` và tránh thêm lớp bóng thứ hai.

## 8. Quy trình bắt buộc khi được yêu cầu thiết kế / sửa UI

**Bước 1 — Hiểu:** mô tả tác vụ chính, người dùng, dữ liệu cần quyết định, luồng, giả định, giới hạn nghiệp vụ.

**Bước 2 — Audit:** tìm trong UI/code hiện tại các lỗi về hierarchy, navigation, affordance, trạng thái, tính nhất quán, khả năng đọc, accessibility; ưu tiên lỗi **P0: không hoàn thành tác vụ / mất dữ liệu / không truy cập**, **P1: dễ nhầm / thiếu phản hồi / layout vỡ**, rồi mới **P2: thẩm mỹ**.

**Bước 3 — Thiết kế:** nêu cấu trúc thông tin và 1 CTA chính; đề xuất component, token, bo góc, shadow, empty/loading/error, adaptive layout, TalkBack. Nếu có phương án khác, giải thích trade-off.

**Bước 4 — Implement:** thay đổi nhỏ, tái sử dụng design system, tránh hardcode, giữ behavior nghiệp vụ. Không cài dependency hay tạo framework mới nếu component đang có đáp ứng.

**Bước 5 — Verify:** Android preview light/dark, font 200%, vùng chạm, TalkBack, orientation/window resize; Web browser, keyboard/screen reader, 320 CSS px, zoom, responsive, a11y. Cả hai: trạng thái áp dụng, nội dung dài, screenshot thực tế, build/test theo risk. Ghi rõ phần chưa chạy được.

**Bước 6 — Handoff:** mô tả **đã thay đổi gì, vì sao tốt hơn cho người dùng, file/component nào, kết quả kiểm tra, rủi ro còn lại**. Không nói "đã đạt WCAG" nếu chưa kiểm tra đủ.

## 9. Definition of Done / review gate (chung + Android; Web bổ sung mục 13)

- [ ] Với Android dùng nền sóng, so sánh lúc mở màn, nhập sai và chuyển bước ở cả hai giao diện sáng/tối. Kiểm tra chấm không lẫn với chữ, bóng không ôm dòng lỗi và nền không nháy khi đổi màn. Xem [cách tự đánh giá qua ví dụ](Android-visual-guide.md).

Không coi UI là hoàn tất cho đến khi kiểm tra được các điều sau:

- [ ] Có mục tiêu và CTA chính rõ theo tác vụ; luồng hoàn thành được trong ít bước cần thiết.
- [ ] Typography, spacing, shape, color, elevation đúng token UTH; không hardcode mới trong Composable.
- [ ] Không có card lồng card, bo góc vô tội vạ, shadow quá mạnh, gradient/blur gây rối.
- [ ] Light/dark có phân cấp rõ ở nền tảng/theme được hỗ trợ; đo tương phản theo **nền thực tế** đạt yêu cầu.
- [ ] Mọi target Android ≥48×48dp; các touch targets không chồng lấn.
- [ ] TalkBack đọc đúng tên, vai trò, trạng thái và thứ tự, sử dụng được tác vụ chính.
- [ ] Focus nhìn thấy; status/error/selected có chữ hoặc icon thay vì chỉ màu.
- [ ] Font 200%, tiếng Việt dài, locale tiếng Anh (nếu được hỗ trợ), màn nhỏ và rộng không mất nội dung hoặc action.
- [ ] Insets, keyboard, bottom nav và chế độ landscape không che CTA hoặc nội dung chính.
- [ ] Đủ các trạng thái áp dụng `loading / empty / error / success / offline / permission denied`, hành động retry và chống submit lặp phù hợp.
- [ ] Motion không gây khó chịu, tôn trọng tùy chọn giảm chuyển động; feedback không chỉ bằng haptic/âm thanh.
- [ ] Android có `@Preview` cho state trọng yếu, light/dark; cập nhật test khi behavior thay đổi.
- [ ] Không tạo component/dependency/logic trùng lặp; UI state tách khỏi business logic.
- [ ] Không làm sai nghiệp vụ, đặc biệt hiệu lực QR thực tế, check-in trùng, trạng thái đăng ký và deadline.
- [ ] Reviewer có thể đối chiếu thay đổi với spec, screenshot và kết quả kiểm tra thực tế.

## 10. Nguồn, phạm vi áp dụng và cập nhật

**Hai tài liệu nền tảng (ghi nhận đối chiếu từ bản trước, không được đọc lại trong revision này; số trang là trang in/PDF):**

- *App Design Apprentice, 2nd Edition*, Prateek Prasad (2022), file người dùng: `D:\Sách android bản quyền\app-design-apprentice-2nd.pdf`. Tham chiếu **Ch. 4** wireframe/screen layout (tr. 80–109), **Ch. 5** reusable elements (110–154), **Ch. 6** typography (155–177), **Ch. 7–8** color/design systems (178–220), **Ch. 9** transitions (222–251), **Ch. 10** feedback/testing (252–281).
- *UXPeak UI/UX Playbook*, file người dùng: `D:\Sách android bản quyền\uxpeak-ui-ux-playbook.pdf`. Tham chiếu hierarchy (trang in 6–11), proximity (12), clarity (13–15), alignment (16–19), contrast (20–21), whitespace/layout (24–34), visual cues (46–48), depth/shadow (49–64), color (65–70), typography (71–96), interaction cost (97–108), các mẹo về confirmation, forms và error states (109+). **Trang in của sách bắt đầu tại PDF page 2**, tức số trang in +1 ≈ số trang PDF.

**Nguồn chuẩn hiện đại (đọc bản mới nếu API/chuẩn thay đổi):**

- W3C WCAG 2.2: https://www.w3.org/TR/WCAG22/ — contrast, non-text contrast, focus, dragging alternative, accessible authentication, target size (web).
- Android Accessibility: https://developer.android.com/develop/ui/compose/accessibility — semantics, TalkBack, touch targets ≥48dp và kiểm tra thực tế.
- Android adaptive apps: https://developer.android.com/develop/adaptive-apps — window size classes, layout theo kích thước cửa sổ.
- AndroidX Material 3 Compose API (`material3:1.4.0` hiện dùng; `1.5.0+` cho Expressive native): https://developer.android.com/reference/kotlin/androidx/compose/material3/package-summary — `MaterialTheme`, `SurfaceContainer*`, `ListItem`, `Card`, semantics và elevation (`MotionScheme.expressive()` và `SegmentedListItem` khả dụng khi nâng lên 1.5+).
- Material 3 Expressive Guidelines: https://m3.material.io/ — Tonal Surface Containers, Segmented Lists, Emphasized Typography & Expressive Motion.

**Diễn giải nguồn:** hai sách dạy nguyên tắc thiết kế, **không mặc nhiên là tiêu chuẩn kỹ thuật mới nhất**. Giá trị số và lựa chọn implementation được chốt bằng design system hiện có, hướng dẫn Android và quy chuẩn accessibility cập nhật; không chép nguyên layout, asset hoặc mã nguồn bản quyền của sách.

**Cập nhật quy chuẩn:** nếu xuất hiện component, radius/elevation hoặc palette mới, cập nhật `docs/Design-system.md` cùng token implementation và test trước khi coi chúng là chuẩn sử dụng chung.

---

## 11. Web UX — phân biệt Portal và Admin Console

**Nguồn pattern:** IBM Carbon (enterprise shell/data table), SAP Fiori (list report/object page, nếu phù hợp), NN/g (usability), WCAG/APG (accessibility). Đây là tài liệu tham khảo thiết kế, không phải yêu cầu cài thư viện Carbon/Fiori hay sao chép palette. Giá trị token ở `Design-system.md` mục 11, thẩm mỹ ở `docs/web/ANTI_AI_DESIGN_SYSTEM.md`.

### 11.1. Web Portal — self-service và nội dung

- Navigation theo tác vụ sinh viên: tìm thông báo/sự kiện, tra cứu, đăng ký, quản lý dữ liệu của mình theo quyền hiện có; ưu tiên nội dung hữu ích above-the-fold. Không biến Portal thành admin nhiều bảng, không thêm hero marketing hoặc carousel mặc định.
- Mobile-first, semantic header/nav/main/footer, responsive list/detail; nội dung đọc có chiều rộng hợp lý (khoảng 60–75 ký tự mỗi dòng là mục tiêu, không ép), form có max-width theo độ phức tạp; CTA dễ tìm, không che nội dung với sticky elements.
- Card chỉ khi mỗi đối tượng là một cụm thông tin độc lập; danh sách đồng loại có thể dùng row. Search/filter/sort và trạng thái chọn có nhãn; quay lại giữ filter/page/scroll khi phù hợp. Không bắt đăng nhập sớm hơn nghiệp vụ yêu cầu, không mở dữ liệu riêng để SEO.
- Public route có metadata, heading logic, nội dung thật, ảnh alt phù hợp; protected routes không index. Không chạy popup, notification prompt hoặc ads cản tác vụ; nếu có chính sách quảng cáo được phê duyệt riêng, accessibility/performance/consent vẫn là gate.

### 11.2. Admin Shell — enterprise, data-first

MUST sử dụng navigation ổn định và phân cấp theo nghiệp vụ, không theo thứ tự route hoặc người phát triển. Mẫu đích cho UTH Connect (không mở thêm quyền/route):

```text
Admin shell
├── Header: brand/desk, context hoặc breadcrumb, account/role, portal link
├── Navigation (desktop sidebar / mobile drawer)
│   ├── Tổng quan: dashboard
│   ├── Quản trị: thành viên & phân quyền
│   ├── Nội dung & dịch vụ: tin trọ, sách, sự kiện, thông báo
│   └── Vận hành: sự cố, báo cáo & thống kê
└── Main
    ├── Page heading + mô tả hữu ích + primary action theo quyền
    ├── Filters / summary (chỉ nếu giúp ra quyết định)
    ├── List/table/detail/form theo nghiệp vụ
    └── Feedback / pagination / action context
```

- Hiển thị nhóm có quyền và ẩn nhóm rỗng; organizer/lecturer desk chỉ có chức năng đã được cấp. Vai trò hiện tại, vị trí hiện tại, scope tổ chức phải dễ nhận biết. Route active được xác định theo path/segment; `aria-current="page"` chỉ cho link trang hiện tại, ancestor active có cách mô tả phù hợp; không giả link thành ARIA menu. Header và mobile drawer chia sẻ cùng cấu hình navigation; không duplicate logic quyền. Không trưng card “bảo mật cao”/audit log chưa có evidence.
- Desktop dùng sidebar theo token, header ổn định và vùng main fluid cho data page. Form/detail có max-width riêng; không áp `max-w-7xl` cho mọi table. Một vùng scroll chính và table overflow riêng khi cần; sidebar dài cuộn riêng, header không che focus. Mobile drawer có label, modal semantics, focus ban đầu, tab containment, Escape/dismiss, restore focus khi đóng không điều hướng; khi đổi route đặt focus hợp lý vào heading/main. Đóng drawer khi chuyển sang desktop; không để body locked sau close/unmount. Không bắt mọi trang dùng drawer nếu một số chức năng không có navigation phụ.
- Breadcrumb cho phân cấp sâu (không tạo breadcrumb giả cho root), heading trang rõ, title trình duyệt theo route; `403` có giải thích và đường về hợp lệ; không dùng blank/redirect loop khi quyền bị từ chối. Action account có tên/role, logout dễ tìm và xóa cache theo contract.
- Density mặc định comfortable theo Design-system mục 11, compact chỉ khi có tác vụ xử lý số lượng lớn; không giảm font hoặc target để nhét nhiều item. Dùng 1 CTA chính tại page/toolbar, secondary/tertiary giảm độ nổi; không thêm KPI card vào mọi trang. KPI có định nghĩa, phạm vi, thời gian cập nhật, đơn vị và nguồn; không fabricate số liệu/trend.

### 11.3. Data table, list report và bulk actions

MUST ưu tiên dữ liệu cần quyết định; không dùng card lưới cho hàng trăm bản ghi cần so sánh. Dùng native table với `caption`/accessible name, `thead/tbody/th` và scope phù hợp; chỉ dùng ARIA grid khi thực sự là widget tương tác kiểu spreadsheet và đã thực hiện keyboard pattern. Không biến mọi row thành một focus trap.

- Toolbar: search có label, bộ lọc theo nghiệp vụ, active filter và reset; sort có `aria-sort` trên header đang sort; page size/pagination, tổng số nếu backend cung cấp chính xác. Giữ state khi back/refresh nếu hợp lý; URL state không chứa PII/bí mật. Search debounce/abort phù hợp, không ghi đè filter bằng response cũ.
- Stable row identity, header/cột có nghĩa, text trái và số so sánh phải (tabular nums), ngày giờ rõ locale/timezone. Dữ liệu thiếu khác số 0, không suy ra trạng thái từ màu. Ellipsis chỉ khi vẫn mở/đọc được giá trị đầy đủ bằng touch/keyboard; không dựa riêng tooltip hover.
- Trên desktop, bảng rộng theo nội dung; mobile ưu tiên cột quan trọng, detail/disclosure cho cột phụ hoặc table scroll ngang riêng có nhãn, không làm trang scroll ngang toàn cục. Không bỏ dữ liệu/action cần thiết vì breakpoint. Sticky header/columns phải không che focus, kiểm tra zoom và màn hẹp.
- Row action phổ biến rõ; action phụ trong menu theo APG nếu dùng menu. Checkbox selection có count và select-all scope rõ (trang hiện tại hay tất cả kết quả); batch bar khi chọn, có cancel/clear. Không âm thầm áp bulk lên cả dataset. Xóa/khóa/đổi vai trò hoặc export nhạy cảm phải hiển thị đối tượng/phạm vi/hậu quả, xác nhận theo risk; backend vẫn check mọi resource. Bulk partial failure hiển thị số thành công/thất bại và retry các mục lỗi; không báo success toàn phần giả.
- Loading lần đầu khác refresh; skeleton giữ bố cục hợp lý. Empty do chưa có dữ liệu khác no-results do filter; lỗi tải có retry, lỗi row không làm mất toàn bảng khi không cần. Khi query/permission đổi, không để dữ liệu cũ từ role khác lóe lên. Dữ liệu phân trang server-side theo Coding Standards.
- Với chart, dùng cho so sánh/trend thật sự; title/đơn vị/time range, text/table thay thế cho dữ liệu quan trọng, legend/label không chỉ màu, không dùng 3D hoặc trang trí. Không thay bảng cần thao tác bằng chart chỉ để đẹp dashboard.

### 11.4. Form nghiệp vụ và thao tác nguy hiểm

- Group theo nhiệm vụ; label persistent, phân biệt required/optional, helper gần field. Không yêu cầu nhập lại dữ liệu đã biết trong cùng process nếu có thể reuse an toàn; hỗ trợ paste/autofill/password manager. Lỗi tại field và summary khi dài; focus vào lỗi phù hợp, không xóa input hợp lệ. Hỗ trợ submit bằng keyboard, tránh submit lặp, bảo vệ unsaved changes theo risk.
- Long form dùng page/detail; modal chỉ cho tác vụ ngắn, giữ focus và scroll hợp lý; drawer mobile không chứa nhiều tầng modal lồng nhau. Confirm chỉ khi tác vụ phá hủy/khó đảo ngược/nhạy cảm, nêu đối tượng và hậu quả; dùng action label cụ thể, có Cancel rõ. Nếu undo thật sự khả thi thì cung cấp, không giả undo khi backend không hỗ trợ.
- Feedback thành công có state thật; toast/status cho thông tin nhẹ, lỗi nghiêm trọng tồn tại gần nơi xử lý. Tác vụ dài có progress nếu đo được; không giả phần trăm. Dữ liệu nhạy cảm chỉ hiện đúng quyền, mask theo spec; export cho biết scope/format/quyền, không bao gồm cột ngoài quyền.

### 11.5. Responsive/adaptive — mọi nền tảng

| Context | Quy chuẩn UTH |
|---|---|
| Android | Window size/constraints thực tế; compact/medium/expanded, portrait/landscape/split, font 200%, IME, system insets; không đổi navigation nghiệp vụ chỉ vì rộng |
| Web hẹp | 320/360/390 CSS px test đại diện; drawer/stack, form full width, table overflow cục bộ; controls touch SHOULD ≥44px |
| Web tablet | 768/1024 CSS px test đại diện; phù hợp fit, không ép sidebar + table khi main không đủ rộng |
| Web desktop | 1280/1440/1920 CSS px test đại diện; fluid data pages, constrained reading/forms, không lãng phí diện tích |

Các viewport là **test matrix của dự án**, không phải breakpoint bắt buộc của framework. Zoom 200% text và reflow 320 CSS px (tương đương 400% zoom ở viewport 1280px), có ngoại lệ cho nội dung thực sự cần bố cục hai chiều. Kiểm tra focus/scroll sau route change, rotation/resize, keyboard mở, text dài, locale và dữ liệu thật đại diện. Không dùng `overflow-hidden` toàn trang để che lỗi layout.

---

## 12. Web Accessibility — WCAG 2.2 AA và WAI-ARIA APG

| Tiêu chí chính | MUST trong phạm vi áp dụng |
|---|---|
| 1.4.3 Contrast | ≥4.5:1 chữ thường; ≥3:1 chữ lớn (24 CSS px thường hoặc khoảng 18.66px đậm) |
| 1.4.11 Non-text contrast | ≥3:1 cho thông tin thị giác cần nhận diện component/trạng thái/đồ họa, theo ngoại lệ tiêu chí |
| 1.4.4 Resize text / 1.4.10 Reflow | 200% text không mất chức năng; reflow 320 CSS px không cuộn hai chiều toàn trang, ngoại lệ nội dung thiết yếu |
| 1.4.12 Text spacing | Nội dung không mất khi override line-height 1.5, paragraph 2em, letter 0.12em, word 0.16em (trong phạm vi tiêu chí) |
| 2.1.1/2.1.2 Keyboard | Mọi chức năng dùng được bằng keyboard, không trap; modal chỉ giữ focus khi đang mở và có lối đóng |
| 2.4.1/2.4.3/2.4.7/2.4.11 | Skip to main, thứ tự focus hợp lý, focus nhìn thấy, không bị sticky content che hoàn toàn |
| 2.5.3/2.5.7/2.5.8 | Accessible name chứa visible label; alternative cho drag; target ≥24×24 CSS px hoặc ngoại lệ đúng tiêu chí. UTH ưu tiên ≥44px cho touch |
| 3.3.1/3.3.2/3.3.3/3.3.4 | Label/instruction, error/suggestion phù hợp, phòng lỗi dữ liệu/hành động quan trọng theo tiêu chí |
| 3.3.7/3.3.8 | Không bắt nhập lại không cần thiết; auth không chỉ dựa cognitive test nếu không có cơ chế/ngoại lệ phù hợp; cho phép password manager, paste OTP/password |
| 4.1.2/4.1.3 | Name/role/value, status messages được AT đọc khi cần, không chuyển focus vô cớ |

- HTML native trước ARIA; `nav` có accessible label nếu nhiều nav, `main` chính có target skip link; heading hierarchy và page title, `lang` đúng. Icon trang trí `aria-hidden`, icon-only button có accessible name; active/disabled/expanded/sort/selection rõ semantics.
- Dialog/drawer dùng native `<dialog>` hoặc primitive a11y đã có, theo APG; tooltip không chứa action cần focus (dùng popover phù hợp), menu/combobox/tabs theo keyboard pattern nếu thực sự dùng các role này. Không custom focus trap nếu primitive đã xử lý đúng. Test bằng Tab/Shift+Tab, Enter/Space, Escape, arrow keys khi pattern yêu cầu. `aria-live` cho status hợp lý, không spam mỗi tick.
- Focus không chỉ bằng màu nhạt; không remove outline nếu không có indicator tương đương. Reduced motion qua `prefers-reduced-motion`, không bắt xem animation để lấy thông tin. Không dùng placeholder thay label, không báo lỗi chỉ màu, không ẩn hành động chỉ bằng hover.
- Scanner/axe nếu có + manual keyboard, screen reader (ví dụ NVDA/Chrome hoặc VoiceOver/Safari theo nền tảng test), contrast trên nền render, zoom/reflow và complete flow. **Đạt một số tiêu chí trên không đồng nghĩa toàn bộ Web đạt WCAG 2.2 AA.** Muốn tuyên bố conformance phải đánh giá đầy đủ tiêu chí áp dụng và complete processes.

---

## 13. UX quality gate — evidence chung

| Gate | Kiểm tra bắt buộc cho thay đổi liên quan |
|---|---|
| Tác vụ & IA | Role, mục tiêu, happy path, failure, state phù hợp; không mở quyền/tính năng ngoài spec |
| Consistency | Token và component hiện có, thứ bậc rõ; Android và Web dùng đúng chuẩn nền tảng; không đổi palette/font ngoài scope |
| Responsive | Matrix đại diện mục 11.5; không cắt text/action, không overflow toàn trang; keyboard/insets phù hợp |
| Accessibility | Android TalkBack/48dp/font 200%; Web WCAG/APG/keyboard/contrast/target/reflow; đánh giá tiêu chí áp dụng |
| Data/admin | Table/filter/pagination/selection/bulk/partial failure và role denial khi thay đổi liên quan; không dữ liệu fake |
| Interaction | Loading, error, retry, empty, disabled, success, permission/offline khi áp dụng; chống gửi lặp, reduced motion |
| Evidence | Screenshot hoặc recording thật (không PII), thiết bị/browser, viewport/font/theme/locale, test commands và kết quả; ghi PASS/FAIL/BLOCKED/N/A có lý do |

Không nghiệm thu chỉ từ Figma/mockup, screenshot happy path, Lighthouse score hay nhận xét “trông hiện đại”. Gate code và CI ở Coding Standards mục 15. Nếu thiếu emulator/browser/test account, ghi rõ BLOCKED và phạm vi chưa xác nhận, không claim GO. Kiểm tra thay đổi theme/primitive trên các màn hình bị ảnh hưởng; lập issue cho nợ ngoài scope.

### 13.1. Nguồn tham chiếu bổ sung

- [W3C WCAG 2.2](https://www.w3.org/TR/WCAG22/), [WAI-ARIA APG](https://www.w3.org/WAI/ARIA/apg/) — tiêu chí web và behavior widget.
- [Carbon Data Table](https://carbondesignsystem.com/components/data-table/usage/) — table, toolbar, sorting, batch actions; [Carbon UI shell header](https://www.carbondesignsystem.com/building-blocks/core/components/ui-shell-header/guidelines) và [side navigation](https://www.carbondesignsystem.com/building-blocks/core/components/ui-shell-left-panel/guidelines) — định hướng enterprise shell.
- [SAP Learning — Fiori design guidelines](https://learning.sap.com/courses/ui-development-with-sap-fiori/working-with-sap-fiori-design-guidelines_ab11c169-54de-4f51-87b9-f61c8a5198be) — tham khảo list report/object page; cần đối chiếu guideline cụ thể khi triển khai (không áp như yêu cầu cài SAP).
- [NN/g 10 usability heuristics](https://www.nngroup.com/articles/ten-usability-heuristics/) — review UX; [Google Identity branding](https://developers.google.com/identity/branding-guidelines) — sign-in button.
- [Android architecture recommendations](https://developer.android.com/topic/architecture/recommendations) — UDF/state/lifecycle; [Android accessibility](https://developer.android.com/develop/ui/compose/accessibility) — native UI.

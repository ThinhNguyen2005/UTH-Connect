# UTH Connect — Design System

> **Phiên bản đề xuất:** v2.1.0 (2026-12-12; chuẩn đích, chưa xác minh implementation) · **Nền tảng cũ:** v2.0.0 · **Trạng thái:** nâng cấp từ v1.0.0 UTH Teal (`#15BEC3` / `#086F73`) lên chuẩn **Material 3 Expressive trên Compose BOM `2026.09.00` (`material3:1.4.0`)** với thang Surface Container 5 bậc, `UthSegmentedListItem`, `UthMinimalTopBar` và `tabular()` — áp dụng đồng bộ tại `core/designsystem/` và `presentation/utilities/`
> **Phạm vi:** nguồn chân lý token, component và nhận diện Android + Web (Web tại mục 11); UX flow/acceptance ở `docs/UI-UX.md`, thẩm mỹ Web ở `docs/web/ANTI_AI_DESIGN_SYSTEM.md`. Không tự đổi palette, font hoặc stack. Quyền ưu tiên theo `docs/Design.md`.
> **Không chứa:** quy ước viết code (xem `docs/CODING_STANDARDS.md`), mô tả nghiệp vụ (xem `docs/Design.md`).
> **Nguồn:** UTH Teal v1.0.0 (`#15BEC3` / `#086F73`) + Android Jetpack Compose Material 3 (`material3:1.4.0`) và Material 3 Expressive Guidelines (`m3.material.io`).

---

## 0. Quy ước đặt tên (đã chốt trong hệ thống tài liệu)

| Thuật ngữ | Quyết định |
|---|---|
| **Tên sản phẩm** | `UTH Connect` — khớp `rootProject.name`, `applicationId = com.giathinh.uthconnect` và `res/values/strings.xml` |
| UTH Campus / CampusHub | tên cũ trong bản thảo, **không dùng trong code, tài liệu, UI** |
| Theme composable | `UTHConnectTheme(...)` trong `core/designsystem/theme/Theme.kt` |
| Prefix token tùy biến | `Uth*` — `UthTealBrand`, `UthTealDeep`, `UthDimens.Spacing.Lg`, `UthTheme.extendedColors` *(các symbol cũ như `UthNavy` trong `Color.kt` sẽ được chuyển đổi hoặc alias sạch trong bước đồng bộ code; caller tuyệt đối không hardcode hex)* |
| Package màu/chữ/khoảng cách | `core/designsystem/theme/` (Color.kt · Type.kt · Dimens.kt · Theme.kt) |
| Component dùng chung | `core/designsystem/component/` (UthCard · UthPrimaryButton · UthStatusBadge · UthEmptyState) |

**Nguyên tắc vàng:** trong Composable **không hardcode** `.dp`, `hex`, `.sp`. Mọi giá trị lấy qua token. Vi phạm = fail review.

---

## 1. Colors

### 1.1. Light (nền sáng — mặc định)

| Token (tên trong `Color.kt`) | Hex | Vai trò |
|---|---|---|
| `UthTealBrand` → `UthTheme.extendedColors.brandVibrant` | `#15BEC3` | Nút nổi Quét QR ở thanh đáy, nút CTA trong Hero Card, ngày đang chọn trên Lịch, sọc nhấn timeline, viền khung QR — **chỉ đi với chữ/icon tối `#062426`** (**7.13:1 AAA**). **Cấm** chữ trắng trên `#15BEC3` |
| `UthBrandInk` | `#062426` | Chữ/icon tối trên nền `#15BEC3` (**7.13:1 AAA**) |
| `UthTealDeep` → `colorScheme.primary` | `#086F73` | Nút chính nền đậm chữ trắng, tab đang chọn, liên kết, viền focus Input — `White` trên `#086F73` đạt **5.95:1 (AA)** |
| `White` → `onPrimary` | `#FFFFFF` | Chữ trên `colorScheme.primary` (`#086F73`) — **5.95:1 (AA)** |
| `PrimaryContainer` | `#E0F7F8` | Nền item đang chọn, pill vai trò RBAC, ô icon Tiện ích, indicator của bottom bar |
| `OnPrimaryContainer` | `#064E51` | Chữ/icon trên `PrimaryContainer` — **8.50:1 (AAA)** |
| `UthGold` → `colorScheme.secondary` | `#F59E0B` | Điểm nhấn phụ (huy hiệu MVP / thông báo nhắc nhẹ), dùng tiết chế — chữ đi kèm dùng `#062426`, cấm chữ trắng trên `#F59E0B` |
| `UthGoldContainer` → `secondaryContainer` | `#FEF3C7` | Nền badge nhấn nhạt |
| `UthGoldText` → `onSecondaryContainer` | `#92400E` | Chữ amber đậm trên container — **6.37:1 (AA)** |
| `Background` | `#F7FAFA` | Nền màn hình Cool Mist nhẹ, đồng tông Teal, chống mỏi mắt |
| `Surface` | `#FFFFFF` | Card, BottomSheet, Dialog, Bottom bar |
| `SurfaceContainerLowest` | `#FFFFFF` | Card trắng / item nổi bật trên Cool Mist |
| `SurfaceContainerLow` | `#F3F8F9` | Vùng gom nhóm phụ / card nền nhẹ |
| `SurfaceContainer` | `#EDF4F5` | Surface chứa mặc định cho khối nội dung gom nhóm |
| `SurfaceContainerHigh` | `#E4EFF1` | Container nhấn vừa cho filter, summary chip |
| `SurfaceContainerHighest` | `#DCE9EC` | Filled container nhấn rõ / track tiến độ |
| `SurfaceSubtle` | `#EDF4F5` | List item xen kẽ, ô nhập Auth, vùng inactive, skeleton |
| `Outline` | `#5F767B` | Viền control tương tác (TextField, Chip, Checkbox), **4.81:1** trên Surface |
| `OutlineVariant` | `#DCE8EA` | Viền Card mảnh (hairline) và divider phân tách nhẹ |
| `TextPrimary` | `#0F172A` | Tiêu đề, nội dung quan trọng — **17.85:1** trên Surface / **17.01:1** trên Background (AAA) |
| `TextSecondary` | `#475569` | Mô tả, subtitle — **7.58:1** trên Surface / **7.22:1** trên Background (AAA) |
| `TextTertiary` | `#64748B` | Timestamp/caption phụ khi đủ tương phản; **4.76:1** trên Surface, **4.27:1** trên SurfaceSubtle (chữ thường dùng TextSecondary) |
| `Success` / `SuccessContainer` / `SuccessOnContainer` | `#10B981` / `#ECFDF5` / `#047857` | Check-in hợp lệ, đã trả đồ, đã nộp bài |
| `Warning` / `WarningContainer` / `WarningOnContainer` | `#F59E0B` / `#FFFBEB` / `#92400E` | Deadline còn ≤ 7 ngày; cảnh báo ngoài khung giờ quét |
| `Danger` / `ErrorContainer` / `ErrorOnContainer` | `#EF4444` / `#FEF2F2` / `#B91C1C` | Màu `Danger` chỉ cho icon/nền/viền; chữ lỗi dùng `ErrorOnContainer` |
| `Info` / `InfoContainer` / `InfoOnContainer` | `#086F73` / `#E0F7F8` / `#064E51` | Gợi ý, thẻ học vụ, hướng dẫn lần đầu |

> Trung tính dùng tông **Cool Mist** (`#F7FAFA` / `#EDF4F5` / `#DCE8EA`) để đồng bộ tự nhiên với `#15BEC3` Teal mà vẫn giữ nền Card trắng `#FFFFFF` sắc nét.

### 1.2. Dark

| Token | Hex | | Token | Hex |
|---|---|---|---|---|
| `Background` | `#0B1618` | | `Primary` (Teal sáng hoá) | `#4DD8DC` |
| `Surface` | `#122225` | | `OnPrimary` | `#042F2E` |
| `SurfaceContainerLowest..High` | `#091315` / `#122225` / `#16292D` / `#1D3439` / `#254046` | Tách lớp Tonal Depth trên Dark | `PrimaryContainer` | `#0D383B` |
| `SurfaceSubtle` | `#1A2F33` | | `PrimaryContainer` | `#0D383B` |
| `Outline` | `#6E8D93` | **4.60:1** trên Surface | `OnPrimaryContainer` | `#B2F0F2` |
| `OutlineVariant` | `#264147` | | `UthTealBrand` (QR FAB / nhấn) | `#15BEC3` |
| `TextPrimary` | `#F1F8F9` | **17.10:1** trên Bg | `Secondary` (Amber sáng hoá) | `#FBBF24` |
| `TextSecondary` | `#9BB4B8` | **7.50:1** trên Surface | `OnSecondary` | `#0B1618` |
| `TextTertiary` | `#739096` | | `SecondaryContainer` / text | `#451A03` / `#FDE68A` |
| `Success` / container / text | `#34D399` / `#0E241C` / `#6EE7B7` | | `Warning` / container / text | `#FBBF24` / `#2A2110` / `#FCD34D` |
| `Error` / container / text | `#F87171` / `#2A1414` / `#FCA5A5` | | `Info` / container / text | `#4DD8DC` / `#0D383B` / `#B2F0F2` |

`#086F73` **không** dùng làm `primary` trong dark (tương phản thấp trên nền tối) → dark tự động chuyển sang `#4DD8DC` (**10.66:1 AAA** trên `#0B1618`), còn `#15BEC3` tỏa sáng làm màu nhấn thương hiệu (**8.04:1 AAA** trên `#0B1618`).

### 1.3. Ngữ nghĩa theo module (không đổi màu thương hiệu)

Module **không** có màu riêng cho nút/bảng. Chỉ badge phân loại được dùng tint, và chỉ trong 5 trường hợp (tương ứng `enum BadgeTone`):

| Badge | `BadgeTone` | Nền | Chữ |
|---|---|---|---|
| `SV đã xác thực` | `Info` | `InfoContainer` | `InfoOnContainer` |
| `Gợi ý bởi AI` | `Neutral` | `SurfaceSubtle` | `TextSecondary` |
| `MVP` / module đang mở | `Accent` | `UthGoldContainer` | `UthGoldText` |
| `Đang mở / Còn chỗ / Đã điểm danh` | `Success` | `SuccessContainer` | `SuccessOnContainer` |
| `Sắp deadline / Hết hạn / Trùng scan` | `Warning` / `Danger` | `WarningContainer` / `ErrorContainer` | `WarningOnContainer` / `ErrorOnContainer` |

### 1.4. Tương phản đã đo (WCAG 2.2)

Tỷ số dưới đây tính theo công thức WCAG cho cặp màu sRGB opaque được liệt kê (light/dark). Không phải chứng nhận screenshot/implementation; alpha, overlay và nền render phải kiểm tra lại. So ngưỡng bằng giá trị chưa làm tròn.

| Cặp | Ratio | Kết luận |
|---|---|---|
| `OnPrimary` trắng `#FFFFFF` trên `UthTealDeep` `#086F73` (nút chính) | **5.95:1** | Đạt AA (body & CTA) |
| `UthBrandInk` `#062426` trên `UthTealBrand` `#15BEC3` (FAB QR, nút Hero, ngày chọn) | **7.13:1** | Đạt AAA — **đây là cách dùng chuẩn cho nền `#15BEC3`** |
| Trắng `#FFFFFF` trên `#15BEC3` | **2.29:1** | ❌ **Cấm tuyệt đối** (fail WCAG AA) |
| `#15BEC3` làm **chữ nhỏ** trên trắng | **2.29:1** | ❌ **Cấm** → dùng `#086F73` (**5.95:1**) |
| `OnPrimaryContainer` `#064E51` trên `PrimaryContainer` `#E0F7F8` | **8.50:1** | Đạt AAA |
| `UthGoldText` `#92400E` trên `UthGoldContainer` `#FEF3C7` | **6.37:1** | Đạt AA (badge MVP/nhắc nhẹ) |
| `TextPrimary` `#0F172A` trên `Surface` `#FFFFFF` / `Background` `#F7FAFA` | **17.85:1** / **17.01:1** | Đạt AAA |
| `TextSecondary` `#475569` trên `Surface` `#FFFFFF` / `Background` `#F7FAFA` | **7.58:1** / **7.22:1** | Đạt AAA |
| `TextTertiary` `#64748B` trên `Surface` `#FFFFFF` / `SurfaceSubtle` `#EDF4F5` | **4.76:1** / **4.27:1** | AA trên Surface; trên Subtle không đủ cho chữ thường — dùng TextSecondary |
| `Outline` light `#5F767B` trên `Surface` `#FFFFFF` | **4.81:1** | Đạt non-text contrast ≥ 3:1 cho biên control |
| Dark: `Outline` `#6E8D93` trên `Surface` `#122225` | **4.60:1** | Đạt non-text contrast ≥ 3:1 |
| `Success` `#10B981` làm **chữ** trên trắng | **2.5:1** | ❌ → `SuccessOnContainer` `#047857` (5.2:1 trên container) |
| `Warning` `#F59E0B` làm **chữ** trên trắng | **2.2:1** | ❌ → `WarningOnContainer` `#92400E` (6.8:1 trên container) |
| `Danger` `#EF4444` làm **chữ** trên trắng | **3.8:1** | ❌ body → `ErrorOnContainer` `#B91C1C` (5.9:1 trên container) |
| Dark: `TextPrimary` `#F1F8F9` trên `#0B1618` | **17.10:1** | Đạt AAA |
| Dark: `TextSecondary` `#9BB4B8` trên `Surface` `#122225` | **7.50:1** | Đạt AAA |
| Dark: `UthTealBrand` `#15BEC3` trên `#0B1618` | **8.04:1** | Đạt AAA |
| Dark: `Primary` `#4DD8DC` trên `#0B1618` | **10.66:1** | Đạt AAA |
| Dark: `OnPrimary` `#042F2E` trên `#4DD8DC` | **8.39:1** | Đạt AAA |
| Dark: `OnPrimaryContainer` `#B2F0F2` trên `#0D383B` | **10.11:1** | Đạt AAA |
| Hero / Header gradient light: `White` trên `#086F73` → `#0C7D82` | **5.95:1** → **4.92:1** | Đạt AA toàn dải gradient |
| Hero / Header gradient dark: `#B2F0F2` trên `#0D383B` → `#0E4E52` | **10.11:1** → **7.46:1** | Đạt AAA toàn dải gradient |

> **Vì sao header/hero gradient dùng token riêng chứ không `Brush.verticalGradient(listOf(primary, tertiary, primary))`:** ở dark scheme `primary` là xanh sáng `#4DD8DC`. Lấy hai màu scheme làm nền rồi đặt chữ sáng lên sẽ tụt tương phản. `headerGradientStart/End/headerOnGradient` là bộ ba khoá chặt trong `UthExtendedColors`, đổi một màu là phải đo lại cả ba.

> **Kết luận quan trọng:** `Success`/`Warning`/`Error` **chỉ là màu nền, icon, viền**; `#15BEC3` **chỉ dùng với chữ/icon tối `#062426`**. Chữ trạng thái bắt buộc dùng biến `*OnContainer`. Trạng thái không được truyền tải chỉ bằng màu — phải kèm icon + chữ (colour-not-only-meaning).
> `OutlineVariant` (`#DCE8EA`) dành cho hairline card border và divider; dùng `Outline` (`#5F767B`) khi đường viền là tín hiệu cần để nhận diện ranh giới control nhập liệu.

### 1.5. Dynamic color: mặc định tắt (đã áp dụng)

Với `minSdk = 31` (Android 12+), Material You sẽ **ghi đè toàn bộ** bộ màu UTH Teal (`#15BEC3` / `#086F73`) bằng bảng màu do hình nền của thiết bị sinh ra, trên mọi thiết bị được hỗ trợ → design system này vô nghĩa nếu để bật.

`core/designsystem/theme/Theme.kt` hiện tại:

```kotlin
@Composable
fun UTHConnectTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,   // ← giữ nhận diện thương hiệu + tương phản đã đo
    content: @Composable () -> Unit,
)
```

Tham số vẫn còn để một màn hình thử nghiệm *chủ động* bật, nhưng **không được bật ở mặc định ứng dụng**, và nếu bật phải đo lại tương phản.

### 1.6. Ride-share Map Tokens (`Color.kt`)

| Token | Hex | Vai trò |
|---|---|---|
| `RideDriverPin` | `#086F73` | Pin tài xế trên bản đồ OSM |
| `RidePassengerPin` | `#D97706` | Pin hành khách trên bản đồ OSM |
| `RideCampusPin` | `#0F172A` | Pin cơ sở UTH (CS1/CS2/CS3) |
| `RideMyPin` | `#15BEC3` | Pin vị trí / chuyến của tôi |
| `RideRoute` / `RideRouteDark` | `#086F73` / `#4DD8DC` | Đường tuyến nối trên bản đồ / overlay |
| `RidePrivacyCircleFill` / `RidePrivacyCircleFillDark` | `#2815BEC3` / `#384DD8DC` | Nền vùng riêng tư 250 m |
| `RidePrivacyCircleStroke` / `RidePrivacyCircleStrokeDark` | `#A6086F73` / `#B34DD8DC` | Viền vùng riêng tư 250 m |

---

## 2. Typography

Font: **Roboto** (khai sẵn của Material 3, không cần nhúng) — tương đương thị giác với Inter. Nếu chọn Inter: nhúng qua `res/font` và cấp quyền thương mại.

| Token M3 | Cỡ / Line-height / Trọng số | Letter-spacing | Dùng cho |
|---|---|---|---|
| `headlineLarge` | 32 / 40 / 600 | 0 | Tiêu đề trang chính, số đếm thống kê to |
| `headlineMedium` | 28 / 36 / 600 | 0 | Header tab khi có hero |
| `titleLarge` | 20 / 28 / 600 | 0 | **Tên sự kiện**, tiêu đề BottomSheet |
| `titleMedium` | 16 / 22 / 600 | 0.15 | Tên người đăng Lost & Found, **tên môn học** |
| `titleSmall` | 14 / 20 / 600 | 0.1 | Label nhóm mục, section header phụ |
| `bodyLarge` | 16 / 24 / 400 | 0.5 | Nội dung bài đăng, tin nhắn |
| `bodyMedium` | 14 / 20 / 400 | 0.25 | Mô tả phòng trọ, ghi chú môn học |
| `bodySmall` | 12 / 16 / 400 | 0.4 | Tooltip AI, vị trí địa lý, timestamp |
| `labelLarge` | 14 / 20 / 500 | 0.1 | **Chữ trên nút**, tag phân loại |
| `labelMedium` | 12 / 16 / 500 | 0.5 | Chip filter, số chỗ còn lại |
| `labelSmall` | 11 / 16 / 500 | 0.5 | Nhãn trong badge nhỏ (không dùng cho nội dung đọc dài) |

**Quy tắc**
- Cỡ chữ và line-height **đã chốt ở trên**; không dùng `.sp` lẻ, không tự thêm token mới khi chưa cập nhật file này.
- Tiếng Anh dài hơn tiếng Việt ~15–20 % → mọi text phải test với cả hai locale và với font scale 200 %.
- Text xuống dòng tối đa 3 dòng rồi `ellipsis` + "Xem thêm" cho mô tả dài (mô tả sự kiện, bài đăng).
- MSSV, số tiền, thời gian: dùng `FontFamily.Monospace` hoặc `tabularFigures` để cột thẳng hàng.
- Tiền: `1.500.000đ` (dấu chấm phân nghìn), không dùng `1.5tr` trong UI chính thức.

---

## 3. Layout

### 3.1. Lưới 8 pt

| Token | Giá trị | Dùng cho |
|---|---|---|
| `Xxs` | 2.dp | Viền trong, gap biểu tượng nhỏ |
| `Xs` | 4.dp | Icon ↔ text trong cùng một thẻ |
| `Sm` | 8.dp | Title ↔ subtitle |
| `Md` | 12.dp | Padding trong Card nhỏ, badge |
| `Lg` | 16.dp | Padding chuẩn của component và nút |
| `Xl` | 24.dp | **Lề ngang mọi màn hình** |
| `Xxl` | 32.dp | Khoảng giữa các section lớn |
| `Section` | 40.dp | Khoảng trước header nhóm mới |

### 3.2. Bo góc

| Token | Giá trị | Dùng cho |
|---|---|---|
| `Sm` | 4.dp | Tag, checkbox |
| `Md` | 8.dp | Nút, TextField mặc định (trường Auth xem mục 4.11) |
| `Lg` | 16.dp | Card sự kiện, bài Lost & Found |
| `Xl` | 24.dp | BottomSheet, Dialog |
| `Full` | 50 % | Avatar; FAB dùng `CircleShape` của M3 |

**Không bo góc quá 24.dp cho phần tử chiếm toàn màn hình.** Card nằm trong `LazyColumn` có `Xl` lề → bo góc `Lg`, không dùng `Xl` lồng `Xl`.

### 3.3. Khu vực cố định

| Khu vực | Chuẩn |
|---|---|
| Top app bar | 64.dp cao, `titleLarge`, lùi `Xl` hai bên |
| Bottom navigation | Khung 5 vị trí (`UthDestination`): 4 tab (`Trang chủ`, `Shorts`, `Tiện ích`, `Tôi`) và nút Quét QR nổi ở giữa. Dock kính cao `68.dp`, viền bo tròn hết chiều cao, dùng Backdrop vibrancy + blur + lens (`16/32.dp`) khi có nền mẫu và lớp màu dự phòng khi không có. Active capsule nằm sau **cả icon lẫn nhãn**, cao bằng dock trừ inset `6.dp` mỗi cạnh, rộng theo ô tab trừ inset `1.dp` mỗi cạnh; icon `24.dp` cách nhãn `labelMedium` đúng `4.dp`, mọi baseline nhãn thẳng hàng; nhãn luôn hiển thị, không xuống dòng. Capsule trượt bằng `drawBackdrop.layerBlock` (hoặc `graphicsLayer` dự phòng), phản hồi kéo và nhấn bằng spring; vùng chạm tab giữ nguyên và không trùm nút QR. Không dùng ripple trong dock; vẫn giữ haptic, scale khi nhấn và viền focus bàn phím. Nút QR dùng mặt trượt và laser, không có halo pulse. Chế độ chữ lớn chuyển sang `LargeTextBottomBar` cuộn ngang. |
| FAB | Dùng `FloatingActionButton` Material 3 với kích thước mặc định; đặt trong `Scaffold` để giữ insets và khoảng cách hệ thống. |
| Loading indicator | `UthDimens.Size.Progress` 40.dp đường kính, nét `ProgressStroke` 3.dp, màu `primary`; đặt cạnh chữ `bodyMedium` màu `textSecondary`, cách `Md`. **Không** dùng overlay chặn tương tác khi tải danh sách |
| Touch target | **≥ 48×48.dp** cho mọi phần tử bấm được (icon trong card cũng vậy) |
| Auth form max width | `UthDimens.Layout.AuthContentMaxWidth` 480.dp |
| Auth compact thresholds | `AuthCompactScreenWidth` 360.dp, `AuthCompactHeaderWidth` 280.dp, `AuthCompactViewportHeight` 600.dp trong `UthDimens.Layout`; ngưỡng bố cục nội bộ UTH, không phải window size class |
| Auth Google footer | `UthDimens.Size.AuthGoogleButtonSize` 56.dp; `OutlinedButton` hình tròn, accessible name được bản địa hóa; chỉ hiển thị ở bước Password khi Google khả dụng |
| Auth language selector | `UthDimens.Size.AuthLanguageVisualHeight` 32.dp cho visual; vùng chọn vẫn ≥ `MinTouchTarget` 48.dp |
| Divider | 1.dp `Outline`, cách nội dung `Md` |
| Ảnh bìa sự kiện | tỉ lệ 16:9, bo góc `Lg`, mặc định `SurfaceSubtle` khi chưa tải xong |
| Khung QR trên vé | ≥ 220.dp vuông, nền trắng để tối đa tương phản với máy quét |
| Thẻ carousel Trang chủ | `HomeEventCardWidth` 280.dp · `HomeHousingCardWidth` 220.dp · `HomeLostFoundCardWidth` 200.dp · `HomeBookCardWidth` 170.dp · `HomeBookCoverHeight` 68.dp |
| Đi chung xe (`UthDimens.RideShare`) | `PinSize` 36.dp · `PinSelectedSize` 46.dp · `PinCampusSize` 40.dp · `PinMeSize` 28.dp · `RouteStroke` 4.dp · `PrivacyCircleStroke` 1.5.dp · `SheetPeekHeight` 160.dp · `SheetMaxHeight` 480.dp · `MapMinHeight` 260.dp · `MapFabClearance` 72.dp · `CampusBadgeWidth` 44.dp · `SeatButtonSize` 48.dp · `QuickReplyChipSpacing` 8.dp · `FilterBarTopPadding` 8.dp |

---

## 4. Components

### 4.1. Primary Button
- Cao 48.dp (`Size.ButtonHeight`), nền `primary` = **Deep Teal `#086F73`** (Dark `#4DD8DC`), chữ `onPrimary` trắng `labelLarge` (5.95:1 AA; Dark `#042F2E` 8.39:1 AAA), bo góc `Md`, padding ngang `Lg`. Nhãn là động từ rõ, sentence case theo locale; giữ style hiện có khi refactor thuần cấu trúc. Không bắt buộc uppercase toàn bộ; đổi style có chủ đích và test locale/TalkBack.
- Trạng thái: pressed → state layer M3 8 % (không giảm opacity chữ); disabled → nền `surfaceVariant` + chữ `TextTertiary`; loading → spinner `onPrimary`, giữ nguyên chiều rộng, chặn chạm.
- **Một** primary action nổi bật mỗi ngữ cảnh/tác vụ. Trong màn hình nhiều nghiệp vụ, phân cấp theo nhóm, không ép chỉ một button vật lý. Hành động phụ dùng Text button / Outlined.
- Nút thương hiệu nổi (`UthTealBrand` `#15BEC3`, dùng cho FAB Quét QR hoặc CTA trên nền Hero Card đậm): bắt buộc dùng chữ/icon tối `#062426` (**7.13:1 AAA**). **Không** đặt chữ trắng trên `#15BEC3` (chỉ 2.29:1).

### 4.2. Card (sự kiện, phòng trọ, sách, lost & found)
- Nền `Surface`, padding `Lg`, bo góc `Lg`, **không viền**, tách lớp bằng bóng đổ mềm khuếch tán (`UthDimens.Elevation.CardShadow` qua `uthCardShadow` — chuẩn Elevated Card của Material 3).
- Toàn card bấm được (Fitts), nhưng các control trong card (Lưu, Nhắn tin) có vùng chạm riêng ≥ 48.dp.
- Trạng thái: đang chọn / đã đăng ký → nền `PrimaryContainer`; đã kết thúc / đã bán → opacity 60 % + badge trạng thái.
- Skeleton khi tải: khối `SurfaceSubtle` cùng kích thước, animation `shimmer` 1.2 s.

### 4.3. Badge / Tag
- Cao ~24.dp (padding dọc `Xs` + `labelSmall`), padding ngang `Sm`, bo góc `Sm`, chữ `labelSmall`.
- Gọi qua **`UthStatusBadge(text, tone)`** với `tone: BadgeTone` (`Success` · `Warning` · `Danger` · `Info` · `Accent` · `Neutral`) — cặp màu nền/chữ lấy theo bảng 1.3, không truyền hex.
- Badge mặc định có icon (`Success` ✓, `Warning` ⚠, `Danger` ✕, `Info` ⓘ). `Accent`/`Neutral` bỏ icon khi chữ đã tự mô tả ("MVP", "Gợi ý bởi AI").
- Badge không được chứa quá 3 từ.

### 4.4. Filter Chip / Pill Tabs (`UthPillTab`)
- Dùng **`UthPillTab`** (`core/designsystem/component/UthPillTab.kt`) thay cho `FilterChip` đóng viền dày truyền thống.
- **Tách chiều cao hiển thị và vùng chạm:** Viên thuốc hiển thị cao **`36.dp`** (`UthDimens.Size.PillTabHeight`), còn vùng chạm `48×48.dp` được mở rộng trong suốt qua `Modifier.minimumInteractiveComponentSize()`. **Không** đặt `heightIn(min = 48.dp)` trực tiếp lên nền Pill khiến viên thuốc bị phình cao thô.
- **Không viền (Borderless Tonal Fill):** chưa chọn dùng nền `surfaceSubtle` (`#EDF4F5` / `#1A2F33`) + chữ `textSecondary` (`Medium`); đang chọn chuyển mượt `180 ms` (`UthDimens.Motion.PillSelectMillis`) sang `primary` + `onPrimary` + chữ `SemiBold` + icon `✓` (`16.dp`) + `semantics { selected = true }`.
- **Cuộn ngang tràn mép (Edge-to-Edge):** đặt `contentPadding = PaddingValues(horizontal = UthDimens.Spacing.Xl)` trực tiếp lên `LazyRow` thay vì `padding(horizontal)` lên container ngoài để pill không bị cắt ngang khi lướt.

### 4.5. TextField
- Chiều cao tối thiểu 56dp, bo góc `Md` (ngoại lệ Auth ở mục 4.11). Với `OutlinedTextField`, lấy màu từ `uthInputFieldColors()`. Giữ nhãn khi đã nhập. Ngoài luồng Auth, nhấn viền bằng `primary` khi có focus và dùng viền lỗi kèm hướng dẫn sửa ngay dưới trường.
- Số điện thoại/giá: `keyboardType` đúng loại, không dùng validate chỉ bằng màu.

### 4.6. Ticket QR (màn `TicketQr`)
- QR ≥ 220.dp, nền trắng, margin 16.dp, không đặt trên ảnh nền.
- Chỉ hiển thị countdown/tự làm mới nếu backend thực sự cấp token có hạn. QR ổn định hiện được mô tả ở Design.md mục 4.2: không dựng countdown giả hoặc khẳng định hết hạn sau 60 giây. Nếu token có hạn được duyệt sau này: dùng `bodyMedium`/`TextSecondary`, cảnh báo theo state thật.
- Khi đang cấp lại token không còn hợp lệ: hiện `SurfaceSubtle` + label "Đang làm mới mã…", không hiển thị QR cũ như còn hiệu lực. Nếu QR ổn định vẫn hợp lệ, không tự che vì refresh dữ liệu phụ.
- Mã 6 số dự phòng: `TitleLarge` Monospace, chữ "Mã dự phòng (khi không quét được)".

### 4.7. Attendance Scanner (màn `AttendanceScanner`)
- Vùng camera toàn chiều rộng, overlay khung quét `UthTealBrand` (`#15BEC3`) hoặc `primary` 3.dp, bo góc `Lg`, 4 góc đậm.
- Kết quả hiện trong panel 88.dp dưới khung:
  - Hợp lệ → `SuccessContainer` + icon ✓ + `SuccessOnContainer`: "Đã điểm danh · Họ tên · MSSV · 07:04"
  - Quét trùng → `WarningContainer` + icon ! + `WarningOnContainer`: "Đã điểm danh lúc 07:01"
  - Không tồn tại / sai sự kiện → `ErrorContainer` + icon ✕ + `ErrorOnContainer`
- Phản hồi **không chỉ thị giác**: haptic `VibrationEffect` + âm "beep" khác nhau cho OK / Trùng / Lỗi.
- Bộ đếm phiên: `TitleLarge` — Đã quét / Trùng / Vắng, luôn hiển thị, cập nhật sau thao tác hoặc tải lại; không mặc định cần WebSocket.

### 4.8. Deadline item (module thời khóa biểu)
| Điều kiện | Màu | Nội dung bắt buộc |
|---|---|---|
| > 7 ngày | `TextSecondary` | "Còn N ngày" |
| ≤ 7 ngày | `WarningOnContainer` | "Còn N ngày" + icon đồng hồ |
| ≤ 48 giờ | `ErrorOnContainer` | "Sắp hết hạn" + thời gian cụ thể |
| Quá hạn | `ErrorOnContainer` + nền `ErrorContainer` | "Quá hạn N ngày" |
| Đã nộp | `SuccessOnContainer` + strikethrough nhẹ | "Đã nộp · ngày" |

### 4.9. Empty / Error state
- Minh hoạ 120.dp (`SurfaceSubtle`), title `TitleMedium`, mô tả `BodyMedium` `TextSecondary`, 1 primary action.
- Văn phong: nói nguyên nhân + cách xử lý ("Chưa có sự kiện nào ở cơ sở Thủ Đức · Thử đổi bộ lọc"), không dùng "Không có dữ liệu".

### 4.10. BottomSheet / Dialog
- **Sheet điền thông tin (bắt buộc):** mọi modal chứa trường nhập liệu phải dùng **`UthFormBottomSheet`** (`core/designsystem/component/UthFormBottomSheet.kt`): mở thẳng toàn phần (`skipPartiallyExpanded = true`), header + hàng nút footer **ghim cố định** ngoài vùng cuộn thân `weight(1f, fill = false).verticalScroll(...)`, kết hợp `navigationBarsPadding().imePadding()` để bàn phím ảo không bao giờ che nội dung hoặc nút bấm.
- **Sheet nội dung khác:** dùng `ModalBottomSheet` của Material 3, shape `MaterialTheme.shapes.large` từ Design System và drag handle mặc định (`BottomSheetDefaults.DragHandle`). Để Material 3 quản lý insets, gesture và giới hạn chiều cao; nội dung dùng padding `UthDimens.Spacing.Lg` khi phù hợp bố cục.
- **Dialog xác nhận:** chỉ dùng `AlertDialog` cho xác nhận nhanh không có ô nhập (tối đa 2 action); action phá huỷ (xóa sự kiện, hủy đăng ký hàng loạt) dùng `ErrorOnContainer` và phải có bước xác nhận.

### 4.11. Auth Screen — native, bottom-anchored adaptive layout

Mục tiêu: một form rõ ràng, không ép lấp viewport. Giữ UTH Teal, logo, `UthTypography`, color roles hiện có; dùng `AuthScaffold` có header/content/footer khi nhiều bước chia sẻ layout, theo Coding Standards mục 3.2. Thiết kế đích, không khẳng định code đã chuyển.

#### A. Bố cục

- `AuthRoute` đặt một lớp `AuthWave` dưới cả luồng xác thực và nội dung sau đăng nhập. Khi vào Trang chủ, lưới chấm mờ dần trong 650 ms. Sóng lắng xuống trong 1,4 giây rồi đứng yên ở 8% cường độ ban đầu. Khi khôi phục phiên đã đăng nhập, hiển thị ngay nền tĩnh này. Giữ nền đặc khi cần bảo vệ độ tương phản, ví dụ trên bề mặt đọc hoặc trình xem toàn màn hình.
- Dồn sắc teal và chấm theo đường sóng ở hai mép trên, dưới. Giữ khoảng giữa dịu để đọc và nhập liệu. Bản dự phòng dùng chuyển sắc và chấm khi không dùng được shader. Xem [bài thực hành bố cục Android](Android-visual-guide.md).

- Header gọn: `UthBrandMark` + tên app + chọn VI/EN theo token; visual control nhỏ gọn nhưng target ≥ 48dp, trạng thái selected rõ và xuống dòng khi cần.
- Content: tiêu đề trực tiếp (ví dụ `Đăng nhập`), mô tả ngắn không lặp; label bền vững, identifier/password, options, phản hồi, CTA chính và link đăng ký. Giữ spacing theo nhóm 8/12/16/24dp; không bọc cả form bằng card, không bắt buộc Canvas ambient hay decorative circle. Không dùng spacer lớn theo tỷ lệ chỉ để đẩy form xuống giữa.
- Footer social login: ở bước hỗ trợ Google, có separator/label rõ và nút Google icon-only tròn theo branding chính thức, gần đáy khi đủ chiều cao. Target đề xuất 56dp, tối thiểu 48dp; icon asset và khoảng đệm theo Google (không đổi màu logo/tự vẽ); có accessible name `Đăng nhập với Google`, loading/disabled và lỗi có nghĩa. Không thêm provider chưa hỗ trợ. Nếu Google là lựa chọn quan trọng cần giữ đủ prominence. Không đưa form verification vào footer social.
- Chiều rộng form tối đa `UthDimens.Layout.AuthContentMaxWidth` (480dp); ngưỡng layout gọn là `AuthCompactScreenWidth` (360dp), `AuthCompactHeaderWidth` (280dp) và `AuthCompactViewportHeight` (600dp), các giá trị nội bộ UTH không phải window size classes. Lề 24dp theo token; kiểm tra compact/landscape/split screen/font scale 200%. Header/content/footer cùng flow có thể cuộn; khi bàn phím/màn thấp, footer trở về luồng, không che trường/nút. Dùng constraints hữu hạn cho spacer thích ứng, không dựa vào `weight` trong vùng scroll vô hạn. Insets chỉ do một owner xử lý; status/nav bar icon tương phản theo theme.
- Google footer dùng `UthDimens.Size.AuthGoogleButtonSize` (56dp) và chỉ xuất hiện ở bước Password khi khả dụng; ngôn ngữ trong separator/action phải lấy từ resource. Lựa chọn ngôn ngữ có visual height `AuthLanguageVisualHeight` (32dp) nhưng hitbox vẫn tối thiểu 48dp.
- Không có entry point độc lập `auth_change_identifier`, `auth_verify_email_prompt`/`auth_verify_email_action` trên login theo yêu cầu thiết kế trước đó; vẫn giữ đường sửa identifier/quay lại hợp lệ và luồng verify email/recovery từ state/deep link theo nghiệp vụ. Không xóa action/resource khi còn caller.

#### B. Trường và CTA

- Trường Auth dùng `authInputShape` (`UthDimens.Radius.UtilityIconShape`, 12dp) và `authInputShadow()` trong `AuthInput.kt`. Bóng màu `brandInk` cùng góc bo, cao `Elevation.Card` (1dp). Tránh chồng bóng thẻ lên trường.
- Giữ hiệu ứng Material 3 có sẵn cho nút chính, nút phụ và công tắc. Bộ chọn VI/EN dùng `Surface` mặc định (0dp), phân biệt lựa chọn bằng màu. Dành bóng `uthCardShadow` cho thẻ nội dung.
- `authInputColors()` kế thừa màu ở mục 4.5. Trường Auth không có viền. Lúc nghỉ dùng nền `surface` và nhãn `onSurfaceVariant`. Khi nhận focus, nền chuyển sang `primaryContainer`, nhãn và biểu tượng dùng `primary`. Khi lỗi, dùng nền `errorContainer` và giữ thông báo lỗi cạnh trường.
- Ô ghi nhớ đăng nhập rộng 24dp, bo góc 8dp theo tỷ lệ của nút chính. Cả hàng cao tối thiểu 48dp dùng chung một hành động và một vai trò `Role.Checkbox`.
- Hỗ trợ autofill/paste/password manager, IME Next/Done và nút hiện hoặc ẩn mật khẩu có nhãn truy cập.
- Viền control dùng `outline` khi cần ranh giới; `outlineVariant` alpha thấp chỉ cho đường trang trí nếu fill/ràng buộc khác đã đạt non-text contrast. Focus dùng `primary`, lỗi có text/semantic; không tự giảm opacity chữ hoặc target.
- Primary CTA dùng token button `Size.ButtonHeight` (48dp min hiện tại), có thể đề xuất Auth token 52–56dp nếu cần (cập nhật spec + token cùng PR). Nhãn dễ đọc, không bắt buộc uppercase. Một CTA chính, trạng thái loading không đổi kích thước; không disable pathway recovery ngoài ý đồ nghiệp vụ.
- Không hiển thị footer “bảo mật cấp cao” như bằng chứng bảo mật; chỉ hiển thị thông tin quyền riêng tư/hỗ trợ nếu hữu ích, có nội dung xác thực. Không dùng alpha làm giảm chữ cần đọc xuống dưới ngưỡng.

#### C. Trạng thái và phương thức

- Idle/content, submitting, field error, invalid credentials, Google unavailable, pending student verification, recovery/verify và success khi áp dụng; preview và test luồng thật.
- Auth UI không có pill/tab sinh trắc học; giữ hai phương thức đăng nhập đã chốt (mật khẩu và Google SSO). Không tự thay domain email, OTP, cooldown, deep links hoặc session. Kiểm tra spec và policy thực tế ở Design.md trước khi sửa.
- [Google Identity branding](https://developers.google.com/identity/branding-guidelines) là nguồn cho asset và nút Google, ngoại lệ hợp lệ với icon đơn sắc của hệ thống.

---

### 4.12. Utility Hub (`presentation/utilities/UtilitiesScreen.kt`)

Trang Tiện ích dùng tiêu đề `headlineSmall` và ba nhóm `UthSectionHeader` trong một cột cuộn dọc. Mỗi hàng `UthSegmentedListItem` có biểu tượng, tên chức năng và mũi tên điều hướng. Toàn bộ hàng là vùng chạm.

1. **Sự kiện** gồm Sự kiện & CLB, Vé của tôi và Lịch sự kiện. Lịch sự kiện mở `ScheduleDestination` và chỉ xuất hiện một lần, kể cả khi danh mục bật `TIMETABLE`.
2. **Hỗ trợ** gồm Đồ thất lạc, Chợ sách giáo trình, Ghép trọ, Báo cáo sự cố và Cơ sở & Danh bạ.
3. **Hệ thống** gồm Đăng thông báo nếu người dùng có quyền và Cài đặt.

Chỉ hiển thị các module đã bật và được phép truy cập. Tab này ẩn Tra cứu học phí, Điểm rèn luyện và nhóm Dịch vụ đang phát triển. Các hàng cố định vẫn dùng được khi danh mục đang tải (`UthContentSkeleton`), trống hoặc gặp lỗi (`UthEmptyState` có nút Thử lại khi lỗi).

### 4.13. Cài đặt, Danh bạ & Màn hình Tiện ích con (Material 3 Expressive `UthSegmentedListItem`)

Các màn hình con trong `presentation/utilities/` (`SettingsScreen`, `CampusesScreen`, `TuitionScreen`, `TrainingPointScreen`) áp dụng các mẫu **Material 3 Expressive** trên `compose-bom:2026.09.00` (`material3:1.4.0`):

- **Top Bar nhẹ (`UthMinimalTopBar`):** dùng `TopAppBar` nền `MaterialTheme.colorScheme.background` (thay thế `UthBrandTopBar` màu đặc cũ trên nhóm Tiện ích), nút Back `>= 48.dp`, tiêu đề `titleLarge` tương phản AAA (`17.01:1` Light / `17.10:1` Dark).
- **Gom nhóm bằng `UthSegmentedListItem`:** thay thế kiểu xếp nhiều card rời rạc từng dòng hoặc row viền `1.dp` kiểu Material 2 *(chuyển sang `SegmentedListItem` gốc khi Compose BOM nâng lên `material3:1.5.0+` stable)*:
  - Bọc trong `Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xxs))` (`2.dp`).
  - Mỗi item truyền `index` và `count`: item đầu/cuối bo góc ngoài `16.dp` (`UthDimens.Radius.Lg`), góc tiếp giáp và item giữa bo `4.dp` (`UthDimens.Radius.Sm`).
  - Màu nền dùng `MaterialTheme.colorScheme.surface` (`#FFFFFF` Light / `#122225` Dark).
- **Chọn Ngôn ngữ / Giao diện (`SettingsScreen`):** dùng `UthPillTab` (không viền ngoài, cao `36.dp` + vùng chạm `48.dp`, icon `Icons.Filled.Check` + `semantics { selected }`) đặt trong `FlowRow` để tự xuống dòng gọn gàng ở `fontScale >= 1.5f` / 200%.
- **Số liệu thẳng cột (`.tabular()` / `tabularFigures`):** toàn bộ điểm rèn luyện, số tiền `đ`, số tín chỉ, số điện thoại hotline, số tài khoản, phiên bản build phải bật `fontFeatureSettings = "tnum"`.
- **Chi tiết Tiện ích con:**
  - `TuitionScreen`: Hero summary dùng `uiState.isPaid` (không so sánh chuỗi `"0 VNĐ"`), bảng kê học phần dùng `UthSegmentedListItem`, khung chuyển khoản có nút **Sao chép số tài khoản** `>= 48.dp`.
  - `TrainingPointScreen`: bảo vệ chia cho `0` (`maxScore > 0`), màu thanh tiến độ theo ngưỡng (`Success >= 80`, `Primary >= 65`, `Warning >= 50`, `Danger < 50`), 5 tiêu chí xếp bằng `UthSegmentedListItem`.
  - `CampusesScreen`: 3 thẻ Cơ sở nâng độ thoáng + nút gọi/chỉ đường `>= 48.dp` (`testTag("campus_directions_button")`), toàn bộ Danh bạ phòng ban dùng `UthSegmentedListItem` kèm nút gọi `>= 48.dp`.

### 4.14. Tab Thời khóa biểu (`presentation/schedule/ScheduleScreen.kt`)

Màn này từng chứa hex tự do, nay chạy hoàn toàn bằng token; đây là các quyết định cần giữ khi nối dữ liệu thật:

- **Header**: ưu tiên Top Bar nhẹ cùng nền `Background` (`#F7FAFA` / `#0B1618`) kèm chip tháng `PrimaryContainer`; chỉ dùng `Brush.verticalGradient(listOf(ext.headerGradientStart, ext.headerGradientEnd))` với chữ `ext.headerOnGradient` khi có khối Hero tóm tắt gọn. Không hardcode hex dải màu.
- **Badge trạng thái**: mọi pill "Đã điểm danh / Sắp tới / Quá hạn" là `UthStatusBadge(tone = Success | Info | Warning)`, không tự vẽ `Surface` nền màu — badge đã kèm icon nên trạng thái không chỉ bằng màu.
- **Việc nhỏ mang token**: sọc accent trái card = `Size.AccentStripe` (6.dp, màu `UthTealBrand` `#15BEC3`), ngày đang chọn trên dải 7 ngày dùng `#15BEC3` + chữ `#062426`, chấm chỉ ngày có lịch = `Size.IndicatorDot` (8.dp) và **luôn đi kèm chữ** trong `contentDescription`; bo góc dùng `MaterialTheme.shapes.*` (pill = `shapes.full`), viền = `Size.Stroke`, elevation = `Elevation.Card`.
- **Typography**: không `.copy(fontSize = 10.sp/11.sp, letterSpacing = 0.5.sp)` — `labelSmall`/`labelMedium` đã mang letter-spacing của riêng nó.
- Chuỗi hiển thị nằm trong `strings.xml` với prefix `schedule_` (cả vi lẫn en); bộ lọc nhóm sự kiện là `stringResource` chứ không so chuỗi tiếng Anh trong Screen.

### 4.15. Quy chuẩn Đơn giản hóa Trang chủ (`presentation/home/HomeScreen.kt`)

Loại bỏ bố cục cũ nặng nề (header xanh đặc tràn toàn phần + 5 khối cuộn dài: Header → Tiêu điểm → Sự kiện → Cộng đồng → Bảng tin). Trang chủ mới tuân theo cấu trúc **4 vùng thoáng mắt**:

1. **Light Minimal Top Bar:** lời chào (`Chào <Tên>`) + 1 pill vai trò RBAC (`Sinh viên` / `Ban tổ chức` / `Giảng viên` / `Admin` dùng `primaryContainer` / `onPrimaryContainer`) + 1 nút Chuông thông báo (`≥ 48.dp`) có chấm chưa đọc `#15BEC3`. Không phủ header màu đậm tràn đỉnh màn hình.
2. **Duy nhất 1 Priority Hero Card (`Sắp diễn ra hôm nay`):** gradient `headerGradientStart` (`#086F73`) → `headerGradientEnd` (`#0C7D82`) ở Light (`#0D383B` → `#0E4E52` ở Dark), hiển thị 1 việc ưu tiên nhất theo vai trò kèm 1 CTA chính (`#15BEC3` nền + `#062426` chữ/icon — VD: *Sinh viên*: `Xem vé QR`; *Ban tổ chức*: `Mở máy quét điểm danh`; *Giảng viên*: `Gửi thông báo lớp`; *Admin*: `Mở hàng đợi duyệt`).
3. **Hàng 4 Quick Actions gọn:** 4 ô squircle (`Sự kiện`, `Tìm trọ`, `Chợ sách`, `Đồ thất lạc`) dùng nền `primaryContainer` + icon `onPrimaryContainer`, thay cho khối Cộng đồng xếp dọc dài trên Trang chủ; toàn bộ danh mục chi tiết 8 tiện ích nằm ở tab `Tiện ích`.
4. **Bảng tin rút gọn:** dải chip lọc nhanh (`Tất cả`, `Học vụ`, `Đoàn - Hội`) + danh sách card tối giản trên nền `Surface` (`#FFFFFF`), viền mảnh `OutlineVariant` (`#DCE8EA`), tiêu đề tối đa 2 dòng, không lồng card trong card.

---

## 5. Motion

| Loại | Duration | Easing |
|---|---|---|
| `UthDimens.Motion` + `spring` Compose | Token thời lượng chuẩn (`200–280ms`, `180ms` Pill, `150/200ms` Nav) | Chuyển sang `MotionScheme.expressive()` mặc định trên `MaterialTheme` khi Compose BOM nâng lên `material3:1.5.0+` stable |
| Route fade / Horizontal slide | 200–280 ms (`UthDimens.Motion.RouteFadeMillis`) | `tween` / `slideIntoContainer` + Predictive Back parallax (`UthNavTransitions.kt`) |
| Navigation Bar Active Indicator | Alpha `150 ms`, màu `200 ms`, dock sang Shorts `280 ms` | Capsule bo tròn bao icon và nhãn, rộng theo ô tab, trượt bằng spring có độ đàn hồi nhẹ; dock không dùng ripple; hiệu ứng kính dùng `drawBackdrop.layerBlock` để nền mẫu không di chuyển theo capsule. |
| Home loading shimmer | 1200 ms (`UthDimens.Motion.ShimmerMillis`) | `LinearEasing`; dừng khi hệ thống tắt animator |
| Press/focus state và ModalBottomSheet | Mặc định Material 3 | Không khai báo duration token riêng |

- Tôn trọng thiết lập hệ thống giảm/tắt chuyển động: animation mặc định của Compose/Material 3 theo duration scale; shimmer vô hạn chỉ chạy khi `ValueAnimator.areAnimatorsEnabled()` và render skeleton tĩnh khi hệ thống tắt animator.
- Chỉ thêm `UthDimens.Motion` khi animation có hành vi thực tế. Dùng API animation/transition có sẵn của Compose và Material 3 trước khi tạo helper riêng.
- Không dùng animation để chờ dữ liệu thay vì skeleton.

---

## 6. Accessibility (bắt buộc, không phải nice-to-have)

| Yêu cầu | Chuẩn áp dụng |
|---|---|
| Tương phản chữ | ≥ 4.5:1 (body), ≥ 3:1 (chữ lớn theo WCAG: 18pt thường hoặc 14pt đậm; tương đương 24px/18.66px web; icon/control mang thông tin theo tiêu chí áp dụng) — theo bảng 1.4 |
| Vùng chạm | ≥ 48×48.dp, gap ≥ 8.dp |
| TalkBack | Mọi icon-only button có `contentDescription`; QR có description tên vé và thời hạn nếu backend thật sự có expiry; kết quả quét đọc to trạng thái |
| Không chỉ bằng màu | Trạng thái luôn = icon + chữ (mục 1.4, 4.7, 4.8) |
| Font scale | Layout không vỡ ở 200 %; ảnh bìa co lại trước, text không co |
| Cảm ứng | Haptic cho kết quả check-in, không dùng khi scroll |
| Nội dung nhạy cảm | Ảnh CCCD/giấy tờ trong Lost & Found phải làm mờ trước khi đăng (mã hoá ở data layer) |
| Locale | Chuỗi ở `res/values/strings.xml` (vi) + `res/values-en/strings.xml` (en); không hardcode trong Composable |

---

## 7. Ánh xạ vào code (ghi nhận từ bản trước; kiểm tra lại repo/build khi nghiệm thu)

| Token | File | Trạng thái |
|---|---|---|
| Bảng màu light/dark + Surface Container 5 bậc | `core/designsystem/theme/Color.kt` | ✅ v2.0.0 UTH Teal (`#15BEC3` / `#086F73`) + Cool Mist `SurfaceContainer*` |
| `Typography` + `.tabular()` | `core/designsystem/theme/Type.kt` → `UthTypography` | ✅ Roboto + `tabularFigures` / `TextStyle.tabular()` cho số liệu thẳng cột |
| Spacing / radius / kích thước / motion / opacity / tỷ lệ | `core/designsystem/theme/Dimens.kt` → `UthDimens.Spacing·Radius·Size·Motion·Opacity·Layout` | ✅ các giá trị dùng trong Compose tập trung tại token; `UthShapes` được đưa vào `MaterialTheme.shapes` |
| `lightColorScheme` / `darkColorScheme` + 5 bậc `surfaceContainer*` | `core/designsystem/theme/Theme.kt` | ✅ `dynamicColor = false` mặc định; gán đủ 5 vai trò `surfaceContainerLowest..Highest` trên `material3:1.4.0` |
| Màu mở rộng (surfaceSubtle, textSecondary/Tertiary, 4 nhóm trạng thái, accent) | `Theme.kt` → `UthExtendedColors` + `LocalUthExtendedColors`, đọc qua `UthTheme.extendedColors` | ✅ đã có `brandVibrant`/`brandInk`, gradient hero và semantic pairs |
| Component dùng chung | `core/designsystem/component/UthComponents.kt` (`UthCard`, `uthCardShadow`, `UthMinimalTopBar`, `UthSegmentedListItem`, `UthSectionHeader`, `UthPrimaryButton`, `UthEmptyState`) · `UthFormBottomSheet.kt` · `UthPillTab.kt` | ✅ |
| Badge trạng thái | `core/designsystem/component/UthStatusBadge.kt` — `enum BadgeTone` | ✅ 6 tone theo mục 1.3 |
| Đơn giản hóa Trang chủ (4 vùng thoáng) | `presentation/home/HomeScreen.kt` | ✅ 4 vùng thoáng + Light Minimal Top Bar |
| Bản mẫu Material 3 Expressive | `presentation/utilities/` (`UtilitiesScreen`, `CampusesScreen`, `SettingsScreen`, `TrainingPointScreen`, `TuitionScreen`) | ✅ `UthMinimalTopBar`, `UthSegmentedListItem`, `tabular()`, `UthPillTab` + `FlowRow` (font scale 200%), 4 trạng thái |
| Icon | `androidx.compose.material:material-icons-core:1.7.8` | ⚠ thư viện đã đóng băng (không cập nhật nữa); chỉ dùng cho khung nav + badge. Icon nghiệp vụ là **vector duotone gốc của Material Icons** (`materialiconstwotone`) copy vào `res/drawable/ic_*.xml`, gọi qua `painterResource` — không thêm dependency icon, không tự vẽ path |

Toàn bộ màu phải đi qua `MaterialTheme.colorScheme.*`; token chưa có chỗ trong `ColorScheme` (VD `surfaceSubtle`, `textSecondary`, `successContainer`) lấy từ `UthTheme.extendedColors`. **Không rải hex, không tạo `Color(0x…)` trong Composable.**

---

## 8. Definition of Done cho UI

Checklist dưới đây kiểm tra **kết quả thị giác**; cách viết code để đạt được nó (lệnh grep quét literal, ranh giới tầng, quy ước token) ở `docs/CODING_STANDARDS.md` mục 7 và mục 12.

- [ ] Không có `.dp`, `hex`, `.sp` hardcode trong Composable mới (ngoại trừ file token)
- [ ] `@Preview` cho các trạng thái áp dụng (loading / empty / error / content hoặc form-specific), cả light + dark
- [ ] `@Preview(fontScale = 2f)` và kiểm tra thiết bị/font scale 200% khi phù hợp, locale `en` không tràn/không cắt
- [ ] TalkBack đi hết luồng chính mà không gặp phần tử vô nghĩa
- [ ] Tương phản đạt trên nền render thật (alpha, pressed/selected, dark); bảng 1.4 là phép tính màu opaque, không thay test thực tế
- [ ] Trạng thái có icon + chữ, không chỉ màu
- [ ] Ảnh/Figma khớp với spec này; lệch phải ghi chú ở PR

---

## 9. Đã chỉnh gì so với spec *CampusHub* gốc

| Spec gốc | Vấn đề | Bản này |
|---|---|---|
| Tên "CampusHub" / "UTH Campus" | lệch `applicationId` + `app_name` = UTH Connect | thống nhất **UTH Connect** (mục 0) |
| Chỉ có bảng màu sáng | `Theme.kt` đang có `DarkColorScheme` → thiếu spec | bổ sung bảng dark 1.2 |
| `Success/Warning/Error` dùng làm chữ | tương phản 2.2–3.8:1, **fail WCAG** | tách `*Bg` / `*Text` + bảng đo 1.4 |
| `TextTertiary` #A1A1AA | 2.5:1 | giới hạn cho disabled/trang trí |
| Không có letter-spacing | thiếu để implement đúng M3 | cấp letter-spacing từng role (mục 2) |
| Typography liệt kê 7 token | thiếu `headlineMedium`, `titleSmall`, `labelMedium`, `labelSmall` | đủ 11 role M3 |
| "Hover/Pressed giảm opacity 80 %" | Android không có hover; dễ thành trạng thái duy nhất | dùng state layer M3 + yêu cầu icon/chữ kèm màu |
| Radius FAB "Full 50 %" | FAB M3 đã là `CircleShape` | giữ `CircleShape`, bỏ token tự chế |
| Không đề cập dynamic color | `dynamicColor = true` sẽ **ghi đè** `PrimaryAccent` trên mọi thiết bị hỗ trợ (minSdk 31) | quy tắc tắt ở mục 1.5 |
| Không có motion, a11y, scanner spec | module QR check-in là trung tâm demo | thêm mục 4.6–4.7, 5, 6 |

### 9.1. Đã chỉnh ở v0.3 (chuyển sang nhận diện UTH)

| v0.2 | v0.3 | Lý do |
|---|---|---|
| `PrimaryAccent` `#4F46E5` (indigo) | `primary` **Navy `#003366`** | màu nhận diện trường UTH; trắng trên Navy 12.6:1 (tốt hơn indigo 6.3:1) |
| `Secondary` không dùng | **Gold `#F5A623`** cho FAB/badge nhấn | dùng được nhưng **bắt buộc** chữ Navy (6.2:1); trắng trên Gold chỉ 2.0:1 |
| Trung tính kẽm `#F4F4F5`/`#E4E4E7`/`#18181B` | Trung tính xanh lạnh `#F0F3F6`/`#768696`/`#14213D` | đồng tông với Navy; Outline đạt non-text contrast trên Surface |
| Dark `Primary` `#A5B4FC` | Dark `Primary` `#7FB2E5` (Navy sáng hoá) | đo lại 8.1:1 trên nền `#0B1622` |
| Badge `VERIFIED`/`AI` dùng tint indigo | `BadgeTone` 6 giá trị, `Accent` =Gold cho MVP | khớp `UthStatusBadge` trong code |
| Spec trên giấy | Token + component đã compile (`:app:compileDebugKotlin` BUILD SUCCESSFUL) | tên API trong code là hợp đồng, đổi phải cập nhật mục 7 |

---

### 9.2. Đã bổ sung ở v0.3.1 (khi dựng sườn MVVM)

| Bổ sung | Lý do |
|---|---|
| Token `UthDimens.Size.Progress` (40.dp) và `ProgressStroke` (3.dp), ghi ở mục 3.3 | `UtilitiesScreen` cần indicator loading; không được viết `.dp` tự do trong Composable nên phải thành token |
| Dòng "Bản mẫu một màn hình" ở mục 7 | checklist mục 8 yêu cầu 4 trạng thái × light/dark; từ v0.3.1 đã có một màn hình thật đạt để làm chuẩn, thay vì chỉ mô tả trên giấy |

---

### 9.3. Đã chốt ở v1.0.0 (2026-12-08 — Đổi sang UTH Teal `#15BEC3` & Đơn giản hóa layout)

| Trước (`v0.3` / `Cobalt`) | Chuẩn mới (`v1.0.0`) | Lý do |
|---|---|---|
| Navy `#003366` (tài liệu) lệch Cobalt `#0F5FC2` (code) | **UTH Teal `#15BEC3`** (`UthTealBrand`) + **Deep Teal `#086F73`** (`Primary`) | Thống nhất một nguồn sự thật cho toàn đội; chữ trắng trên `#15BEC3` chỉ 2.29:1 nên tách `#086F73` cho nút chữ trắng (5.95:1 AA) và `#062426` trên `#15BEC3` (7.13:1 AAA) |
| Trang chủ 5 tầng cuộn dài + header xanh đặc tràn đỉnh | **4 vùng thoáng mắt** (mục 4.15): Light Top Bar + 1 Hero Card + 4 Quick Actions + Bảng tin gọn | Giảm quá tải thị giác, đưa hành động ưu tiên theo 4 vai trò RBAC lên ngay màn hình đầu |
| Thanh đáy 4 tab | **Khung 5 vị trí** (`Trang chủ`, `Lịch`, nút giữa `#15BEC3` `Quét QR`, `Tiện ích`, `Cá nhân`) | Khớp `UthDestination.kt` thực tế, giữ chuẩn 3–5 điểm đến ngang hàng của Google |

---

### 9.4. Nâng cấp lên v2.0.0 (2026-12-10 — Material 3 Expressive trên `material3:1.4.0` & Thiết kế lại nhóm Tiện ích)

| Trước (`v1.0.0`) | Chuẩn mới (`v2.0.0` M3 Expressive) | Lý do |
|---|---|---|
| Chưa khai báo thang `surfaceContainerLowest..Highest` trong `ColorScheme` | Đủ **5 bậc `surfaceContainer*`** cho cả Cool Mist (Light) và Deep Teal Night (Dark) | Tách lớp theo chiều sâu sắc độ tự nhiên (Tonal Layering), giảm phụ thuộc shadow hoặc viền dày |
| Nhóm danh sách/cài đặt xếp card rời từng dòng hoặc row viền `1.dp` (`SettingsChoiceRow`) | **`UthSegmentedListItem`** (`16.dp`/`4.dp`, `Spacing.Xxs = 2.dp`, `surface`) + `UthPillTab` trong `FlowRow` | Đồng bộ mẫu Segmented List M3 Expressive trên `compose-bom:2026.09.00` (`material3:1.4.0`), không tràn chữ ở `fontScale = 200%` *(sẽ nâng lên `SegmentedListItem` / `MotionScheme.expressive()` khi BOM hỗ trợ `1.5.0+`)* |
| Các màn Tiện ích dùng header màu đặc `UthBrandTopBar` nặng nề | **`UthMinimalTopBar`** trên nền `background` (`#F7FAFA` / `#0B1618`) | Nhẹ mắt, đồng nhất phong cách tối giản của Trang chủ & Auth |

---

## 10. Câu hỏi còn mở

1. Chốt font **Roboto** (mặc định, không nhúng — đang dùng) hay **Inter** (nhúng `res/font`)? Ảnh hưởng tới metric line-height.
2. ~~Navy `#003366` + Gold `#F5A623` đã lấy đúng bộ nhận diện chưa?~~ **Đã chốt (2026-12-08):** chuyển sang **UTH Teal `#15BEC3` + `#086F73`** theo v1.0.0; Android chỉnh hex ở `Color.kt`; Web ở token/theme CSS hiện có. Thay đổi palette phải được duyệt.
3. ~~`material-icons-core` đã đóng băng...~~ **Đã chốt (2026-11-05):** giữ `material-icons-core` cho khung nav + badge, icon nghiệp vụ là vector duotone đặt trong `res/drawable`.
4. Admin Dashboard (web) dùng lại tông `#F7FAFA` / `#FFFFFF` / `#15BEC3` / `#086F73` kết hợp Tonal Layering của `docs/web/ANTI_AI_DESIGN_SYSTEM.md`.
5. `#10B981`/`#F59E0B`/`#EF4444` là bảng Tailwind — giữ đồng bộ cặp `*Container`/`*OnContainer` đạt WCAG AA ở bảng 1.4.
6. ~~Tab Cá nhân đã đăng nhập thì bottom nav giữ 4 tab hay thêm tab?~~ **Đã chốt:** khung 5 vị trí (`Trang chủ`, `Lịch`, `Quét QR` ở giữa, `Tiện ích`, `Cá nhân`); organizer và admin đi qua hành động theo vai trò hoặc màn quản lý trong tab Cá nhân.


---

## 11. Web Design Tokens — Portal và Admin Console

**Nguồn token duy nhất cho Web:** mục này cùng mục 1 (semantic colors). Anti-AI Playbook quy định cách sử dụng/thẩm mỹ, không định nghĩa palette thứ hai. Dùng biến CSS/Tailwind theme hiện có; mapping dưới là hợp đồng vai trò (tên CSS minh họa, adapt vào token hiện hành). Không tự thay màu đang dùng trong PR refactor; nếu hiện trạng lệch, migration token riêng có preview/contrast test và phê duyệt. Không bắt buộc Web và Android dùng cùng radius/density/font; cùng nhận diện/ngữ nghĩa.

### 11.1. Color roles

| Semantic role | Light (giá trị đã có trong tài liệu) | Dark (khi Web hỗ trợ; từ mục 1.2) |
|---|---|---|
| Background / surface / subtle | `#F7FAFA` / `#FFFFFF` / `#EDF4F5` | `#0B1618` / `#122225` / `#1A2F33` |
| Text primary / secondary | `#0F172A` / `#475569` | `#F1F8F9` / `#9BB4B8` |
| Text muted, có điều kiện nền | `#64748B` trên trắng/Cool Mist | `#739096` trên Surface khi đạt 4.5:1 |
| Brand / on brand | `#15BEC3` / `#062426` | cùng brand pair |
| Portal primary / on primary | `#086F73` / `#FFFFFF` | `#4DD8DC` / `#042F2E` |
| Admin action / on action (ngoại lệ đã có trong Anti-AI) | `#0F172A` / `#FFFFFF` | dùng primary pair của dark nếu được phê duyệt và kiểm chứng, không tự phát minh dark admin palette |
| Outline control / subtle divider | `#5F767B` / `#DCE8EA` | `#6E8D93` / `#264147` |
| Semantic status | Success/Warning/Error/Info container + onContainer ở mục 1 | cặp dark tương ứng ở mục 1.2 |

- Brand vibrant trên trắng chỉ 2.29:1; không dùng làm chữ hoặc **focus indicator duy nhất** trên trắng. Focus/control dùng outline hoặc primary có contrast ≥3:1 khi tiêu chí áp dụng. Không dùng `#94A3B8` cho text/placeholder có ý nghĩa (2.56:1 trên trắng); chỉ trang trí/disabled thật, không làm mất thông tin. `#64748B` trên `#EDF4F5` chỉ 4.27:1; dùng text secondary khi nền subtle. Các tỷ số này tính từ sRGB opaque; alpha/overlay cần đo lại.
- Active nav admin giữ cặp charcoal/white hoặc cặp brand được phê duyệt; phân biệt thêm bằng state/indicator, không chỉ màu. Các giá trị slate tương thích đang có chỉ được map qua token semantic, không tạo palette song song mới.
- Không tự bật Dark Mode toàn Web nếu chưa có theme support; khi feature/theme đã hỗ trợ phải kiểm thử cả hai. Không bỏ dark mode Android.

### 11.2. Typography, density và spacing (project design specification)

| Vai trò | Portal | Admin |
|---|---:|---:|
| Page title | 24–32px / 1.25 | 24–28px / 1.25 |
| Section heading | 18–20px | 16–20px |
| Body | 14–16px / 1.5–1.6 | 14px / 1.5 |
| Navigation | 14–16px | 14px / 20px |
| Metadata/label phụ | 12–13px | 12–13px |
| Data table | 14px | 14px; compact 13px khi có lý do và test |

Inter hoặc system-ui theo code đã có; dùng rem/relative unit cho font, không khóa zoom; tiếng Việt đủ glyph/line height. Tabular numbers và canh phải cho số liệu so sánh, không ép mọi ID thành số. Không dùng 10–11px cho nội dung thao tác chính. Không tự đổi font toàn hệ thống. Các giá trị là mặc định UTH, không phải WCAG quy định cỡ chữ chung.

Spacing tokens: 4/8/12/16/24/32/40/48px (2px micro gap khi cần); radius 4–6px tag, 8px input/button, 12px content card/popover/toast, 16px dialog. Circle/pill chỉ cho avatar, trạng thái/segmented control hoặc brand button đúng đặc tả. Ưu tiên tonal layering; border 1px/token cho ranh giới control, bảng, focus, separator hoặc điều hướng khi giúp đọc; không dùng viền để trang trí mọi card. Shadow token ambient đã có: `0 4px 20px -2px rgba(15,23,42,.04), 0 2px 6px -1px rgba(15,23,42,.02)` cho floating surface khi cần; không ép shadow thay contrast.

| Layout/control | Giá trị mặc định |
|---|---|
| Desktop sidebar | 240–256px; collapsed 64px nếu thật sự cần |
| Header | 56–64px |
| Navigation row | 36–44px; vùng tương tác đáp ứng mục UX accessibility |
| Data table row | 40–48px; cho phép cao hơn khi wrap; compact có kiểm thử |
| Desktop controls | 32–40px visual height; target ≥24 CSS px hoặc ngoại lệ WCAG hợp lệ |
| Touch controls Web | SHOULD ≥44×44 CSS px (khuyến nghị UTH); Android MUST ≥48×48dp |
| Content padding | 16/24/32px theo viewport |
| Breakpoint sidebar | 1024px mặc định; điều chỉnh theo fit thực tế |
| Width | data pages fluid; form/detail/reading có max-width riêng theo UX |

Không hardcode breakpoint vào JS khác CSS; dùng cùng cấu hình hoặc test đồng bộ. Chi tiết responsive, admin shell, data table, form, accessibility và motion theo UI-UX mục 11–13. Motion web dùng token 120–200ms cho phản hồi ngắn, `prefers-reduced-motion` tắt chuyển động không thiết yếu; không animate kích thước bảng gây layout shift.

## 12. Governance và tham chiếu

- Token có semantic name, platform mapping, role/state, light/dark khi hỗ trợ, mẫu sử dụng và contrast evidence. Thay token ảnh hưởng nhiều module cần review phạm vi và regression; không chép nguyên palette Carbon/Fiori, không nâng Material 3/Tailwind vì tên guideline.
- Tài liệu tham chiếu: [Material 3](https://m3.material.io/), [Android adaptive apps](https://developer.android.com/develop/adaptive-apps), [WCAG 2.2](https://www.w3.org/TR/WCAG22/), [Carbon data table](https://carbondesignsystem.com/components/data-table/usage/), [Google branding](https://developers.google.com/identity/branding-guidelines). Phân biệt chuẩn kỹ thuật với lựa chọn design UTH.

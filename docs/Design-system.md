# UTH Connect — Design System

> **Phiên bản:** v1.0.0 · **Trạng thái:** đã chốt hệ màu UTH Teal (`#15BEC3` / `#086F73`) và quy chuẩn đơn giản hóa layout Material 3 — chuẩn bị áp dụng đồng bộ vào `core/designsystem/theme/` và các màn hình
> **Phạm vi:** token màu, chữ, khoảng cách, bo góc, component, dark mode, đơn giản hóa layout, khả năng truy cập.
> **Không chứa:** quy ước viết code (xem `docs/CODING_STANDARDS.md`), mô tả nghiệp vụ (xem `docs/Design.md`).
> **Nguồn:** chuyển thể từ spec *CampusHub Design System* + nhận diện mới UTH Connect (**UTH Teal `#15BEC3`**, Deep Teal `#086F73`, Trắng `#FFFFFF`).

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
| `SurfaceSubtle` | `#EDF4F5` | List item xen kẽ, ô nhập Auth, vùng inactive, skeleton |
| `Outline` | `#5F767B` | Viền control tương tác (TextField, Chip, Checkbox), **4.81:1** trên Surface |
| `OutlineVariant` | `#DCE8EA` | Viền Card mảnh (hairline) và divider phân tách nhẹ |
| `TextPrimary` | `#0F172A` | Tiêu đề, nội dung quan trọng — **17.85:1** trên Surface / **17.01:1** trên Background (AAA) |
| `TextSecondary` | `#475569` | Mô tả, subtitle — **7.58:1** trên Surface / **7.22:1** trên Background (AAA) |
| `TextTertiary` | `#64748B` | Timestamp, caption phụ, trạng thái disabled — **4.76:1** trên Surface |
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

Tất cả tỷ số dưới đây tính theo công thức WCAG trên nền thực tế (light đo trước, dark đo sau).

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
| `TextTertiary` `#64748B` trên `Surface` `#FFFFFF` | **4.76:1** | Đạt AA (dùng cho timestamp, caption, disabled) |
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
| `Md` | 8.dp | Nút, TextField |
| `Lg` | 16.dp | Card sự kiện, bài Lost & Found |
| `Xl` | 24.dp | BottomSheet, Dialog |
| `Full` | 50 % | Avatar; FAB dùng `CircleShape` của M3 |

**Không bo góc quá 24.dp cho phần tử chiếm toàn màn hình.** Card nằm trong `LazyColumn` có `Xl` lề → bo góc `Lg`, không dùng `Xl` lồng `Xl`.

### 3.3. Khu vực cố định

| Khu vực | Chuẩn |
|---|---|
| Top app bar | 64.dp cao, `titleLarge`, lùi `Xl` hai bên |
| Bottom navigation | **Khung 5 vị trí (`UthDestination` — Frosted Glass Dock)**: 4 tab (`Trang chủ`, `Lịch`, `Tiện ích`, `Tôi`) kèm nút nổi giữa **Quét QR** (`#15BEC3` squircle + icon `#062426`, ripple giới hạn trong hình squircle). Nhãn tab dài tối đa 1–2 từ ngắn, không xuống dòng, không thu nhỏ chữ và không tràn cột (`Lịch`, không dùng `"Lịch sự kiện"`). Tab đang chọn: **Active Indicator `56×32.dp` hình viên thuốc** (`UthDimens.Size.NavIndicatorWidth` × `NavIndicatorHeight`) đặt sau icon `24.dp`, icon+chữ `onPrimaryContainer` / `primary`, mở rộng **1 trục ngang (X)** từ tâm (`DampingRatioNoBouncy`) bằng `graphicsLayer`, **touch ripple giới hạn gọn trong viên thuốc Active Indicator** (`ripple(bounded = true)` qua `indication(interactionSource)`), `BlurEffect` được cache bằng `remember`, **label luôn hiện** (TalkBack). Khi font scale từ `UthDimens.Layout.LargeTextScale`, chuyển sang `LargeTextBottomBar` cuộn ngang giữ mỗi mục tối thiểu `UthDimens.Layout.LargeTextNavigationItemWidth`. |
| FAB | Dùng `FloatingActionButton` Material 3 với kích thước mặc định; đặt trong `Scaffold` để giữ insets và khoảng cách hệ thống. |
| Loading indicator | `UthDimens.Size.Progress` 40.dp đường kính, nét `ProgressStroke` 3.dp, màu `primary`; đặt cạnh chữ `bodyMedium` màu `textSecondary`, cách `Md`. **Không** dùng overlay chặn tương tác khi tải danh sách |
| Touch target | **≥ 48×48.dp** cho mọi phần tử bấm được (icon trong card cũng vậy) |
| Divider | 1.dp `Outline`, cách nội dung `Md` |
| Ảnh bìa sự kiện | tỉ lệ 16:9, bo góc `Lg`, mặc định `SurfaceSubtle` khi chưa tải xong |
| Khung QR trên vé | ≥ 220.dp vuông, nền trắng để tối đa tương phản với máy quét |

---

## 4. Components

### 4.1. Primary Button
- Cao 48.dp (`Size.ButtonHeight`), nền `primary` = **Deep Teal `#086F73`** (Dark `#4DD8DC`), chữ `onPrimary` trắng `labelLarge` (5.95:1 AA; Dark `#042F2E` 8.39:1 AAA), bo góc `Md`, padding ngang `Lg`. Text trên nút viết hoa bằng `text.uppercase()` — không nhập hoa sẵn trong `strings.xml`.
- Trạng thái: pressed → state layer M3 8 % (không giảm opacity chữ); disabled → nền `surfaceVariant` + chữ `TextTertiary`; loading → spinner `onPrimary`, giữ nguyên chiều rộng, chặn chạm.
- **Một** primary button mỗi màn hình. Hành động phụ dùng Text button / Outlined.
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
- Cao 56.dp, bo góc `Md`, nền `Surface`, viền 1.dp `Outline`; focus: viền 2.dp `primary` (`#086F73` / `#4DD8DC`) + label `bodySmall` màu `primary`; lỗi: viền `Error` + `ErrorOnContainer` helper **có icon**.
- Số điện thoại/giá: `keyboardType` đúng loại, không dùng validate chỉ bằng màu.

### 4.6. Ticket QR (màn `TicketQr`)
- QR ≥ 220.dp, nền trắng, margin 16.dp, không đặt trên ảnh nền.
- Đồng hồ đếm ngược hiệu lực token: `bodyMedium` `TextSecondary`; còn ≤ 10 giây → `WarningOnContainer` + tự làm mới.
- Trong lúc refresh: hiện `SurfaceSubtle` mờ + label "Đang làm mới mã…", **không** hiện QR cũ.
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

### 4.11. Auth Screen (Giao diện Xác thực / Đăng nhập Modern Minimalist)

Màn hình đăng nhập áp dụng triết lý Modern Minimalist ("Hello Again"), tối giản phân cấp thị giác để tạo cảm giác nhẹ nhàng, hiện đại và tập trung cho sinh viên UTH.

#### A. Nguyên lý Bố cục
- **Trực tiếp trên Canvas**: Không sử dụng `UthCard` bọc toàn bộ form đăng nhập (loại bỏ kiểu form-in-card thô cứng). Các input field, nút bấm và liên kết hỗ trợ nằm trực tiếp trên nền `MaterialTheme.colorScheme.background`.
- **Lớp nền mỹ thuật (Artistic Ambient Canvas)**:
  - Một `Canvas` đặt làm layer nền ngay bên trong `Box` gốc (`Modifier.fillMaxSize()`).
  - Vẽ một hình tròn ambient mềm mại ở góc trên bên phải:
    - Bán kính: `size.width * UthDimens.Layout.AuthAmbientRadiusFraction` (0.45f).
    - Tâm vẽ: `Offset(size.width * UthDimens.Layout.AuthAmbientCenterFractionX, size.height * UthDimens.Layout.AuthAmbientCenterFractionY)` (1.05f, -0.05f).
    - Màu sắc: `MaterialTheme.colorScheme.primaryContainer.copy(alpha = UthDimens.Opacity.AuthAmbientShape)` (0.45f).
- **Window Insets bắt buộc**:
  - `statusBarsPadding()`: Đẩy nội dung xuống dưới status bar / camera cutout.
  - `navigationBarsPadding()`: Đẩy nội dung lên trên gesture pill hoặc thanh 3 phím điều hướng đáy.
  - `imePadding()`: Tự động nâng nội dung khi bàn phím ảo xuất hiện.
  - `verticalScroll(rememberScrollState())`: Cho phép cuộn form linh hoạt trên thiết bị có chiều cao khiêm tốn.
  - Lề ngang màn hình: `UthDimens.Spacing.Xl` (24.dp).

#### B. Trường nhập liệu (Auth TextFields)
- **Bo góc**: `UthDimens.Radius.Lg` = **16.dp** (`UthDimens.Radius.LgShape`), mang lại cảm giác bo tròn thân thiện hơn so với 8.dp (`Md`) của form thông thường.
- **Nền input**: `UthTheme.extendedColors.surfaceSubtle` (sáng: `#EDF4F5`, tối: `#1A2F33`).
- **Viền bình thường (unfocused)**: `MaterialTheme.colorScheme.outlineVariant` kết hợp alpha `UthDimens.Opacity.AuthInputUnfocusedBorder` (0.40f). Độ dày viền: `UthDimens.Size.Stroke` (1.dp).
- **Viền đang nhập (focused)**: `MaterialTheme.colorScheme.primary` (`#086F73` / `#4DD8DC`).
- **Chiều cao tối thiểu**: 56.dp (chuẩn Material 3).
- **Icon đại diện**: `UthDimens.Size.Icon` (24.dp), màu `textSecondary`.

#### C. Chữ & Tương phản (WCAG AA/AAA)
- **Tiêu đề "Chào bạn trở lại! / Hello Again!"**: `MaterialTheme.typography.headlineLarge` (32sp / 40sp / 600) màu `onBackground` — đạt **17.01:1 (AAA)**.
- **Phụ đề**: `MaterialTheme.typography.bodyMedium` (14sp / 20sp / 400) màu `textSecondary` — đạt **7.22:1 (AAA)**.
- **Nút đăng nhập chính**: `UthPrimaryButton` cao 48dp (`Size.ButtonHeight`), nền `primary` (`#086F73`), chữ trắng in hoa `labelLarge` (14sp / 20sp / 500) — đạt **5.95:1 (AA)**.
- **Nút Google SSO**: `OutlinedButton` nền `surfaceSubtle`, viền `outlineVariant` alpha 0.45f, chữ `labelLarge` màu `onSurface`, icon Google kích thước `UthDimens.Size.IconInline` (18.dp).
- **Footer Bảo mật**: Icon ổ khóa `UthDimens.Size.SecurityIconSize` (16.dp) + text `labelSmall` màu `textTertiary`, toàn bộ footer có độ mờ nhẹ `alpha = UthDimens.Opacity.AuthFooter` (0.45f).

#### D. Loại bỏ hoàn toàn Sinh trắc học (No Biometrics)
- Màn hình Auth **không** chứa tab hoặc pill chuyển đổi giữa Mật khẩu và Sinh trắc học.
- Đăng nhập chỉ gồm 2 phương thức: Mật khẩu (luồng thông minh Identifier -> Password) và Google SSO (@ut.edu.vn).

### 4.12. Utility tile (lưới Tiện ích — `presentation/utilities/UtilitiesScreen.kt`)

Trang Tiện ích là **lưới**, không phải danh sách dạng hàng. Hai mật độ, một template:

| Khu vực | Mật độ | Nội dung một ô | Khung icon | Nền/không bấm được |
|---|---|---|---|---|
| "Tiện ích của tôi" (`utilities_section_mine`) | 2 cột | icon + `titleMedium` + `bodySmall` mô tả | `Size.UtilityFeatureIconContainer` (56.dp), glyph `Size.UtilityFeatureIcon` (32.dp) | `UthCard(onClick = …)`, nền `primaryContainer` / glyph `onPrimaryContainer` — **12.3:1 (AAA)** |
| "Dịch vụ đang phát triển" (`utilities_section_upcoming`) | 3 cột | icon + `labelLarge` + lộ trình `labelSmall` | `Size.UtilityServiceIconContainer` (44.dp), glyph `Size.Icon` (24.dp) | `UthCard(onClick = null)` — không ripple, không phải control |

- Ô 2 cột gộp **cả 4 tiện ích tra cứu tĩnh lẫn module đã bật** (`UtilityModule.enabled`) trong một hàng đợi: sau khi bottom nav rút còn 4 tab, đây là điểm vào duy nhất của *Sự kiện* và *Đồ thất lạc*.
- Ô 3 cột dùng `contentPadding = false` và padding `Spacing.Sm`/`Spacing.Md` riêng: với lề `Spacing.Xl` của màn hình, mỗi ô chỉ còn hơn 80dp bề ngang, padding chuẩn `Lg` sẽ bóp nhãn thành 3 dòng.
- **Chữ trong ô luôn có đường lui**: mọi `Text` của tile đặt `maxLines` (title 2, subtitle 2, nhãn 2, lộ trình 1) **kèm `overflow = TextOverflow.Ellipsis`**. Không có `overflow`, M3 cắt kiểu `Clip` — người dùng mất chữ mà không thấy dấu "…", chính xác là lỗi đã phá lưới hôm 05/11.
- **Đáy card cùng hàng**: `Row` của mỗi hàng grid mang `height(IntrinsicSize.Min)`, mỗi ô `weight(1f).fillMaxHeight()` (khuôn của `TicketsScreen`). `Spacer(weight(1f))` chèn ở hàng lẻ chỉ để độn chỗ trống — ô thật không bị kéo giãn, khoảng trống bên phải là chủ đích.
- **Lưới co theo font scale**: `Layout.ServiceGridColumns` = 3, hạ về `Layout.ServiceGridColumnsLargeText` = 2 khi `LocalDensity.current.fontScale >= Layout.LargeTextScale`; hàng 2 cột giữ nguyên `Layout.FeatureGridColumns`. Ôm cả hai con số trong token, không viết `chunked(3)` cứng.
- `data class UtilityTile` là **`@Immutable` và không giữ lambda**: ý định bấm đi ra ngoài qua `onTileClick(target: UtilityTileTarget)`, nếu không mọi ô recompose mỗi lần state đổi.
- **Không badge màu trong ô 3 cột**: trạng thái lộ trình diễn đạt bằng chữ `phase_*` màu `textSecondary` (**5.5:1 (AA)** trên Surface; `textTertiary` chỉ đạt ~2.9:1 nên bị loại cho chữ nhỏ) — đúng mục 6 "không truyền trạng thái chỉ bằng màu".
- Grid tự cân hàng lẻ: mỗi ô `weight(1f)`, hàng thiếu ô chèn `Spacer(weight(1f))` để ô cuối không bị kéo giãn.
- Glyph là **vector duotone chính chủ** (xem mục 7); `Icon(tint = …)` giữ `fillAlpha` từng lớp của file vector nên duotone không bị ép về flat.
- `@Preview` đủ 4 trạng thái × light/dark, thêm một preview `fontScale = 1.5f` cho lưới.

### 4.13. Choice row (hàng chọn phân đoạn — `presentation/utilities/settings/SettingsScreen.kt`)

Dùng cho **Ngôn ngữ** (2 lựa chọn) và **Giao diện Hệ thống/Sáng/Tối** (3 lựa chọn) trong màn Cài đặt. Đây là control tự chứa trong package settings, **không** nâng lên `UthComponents.kt` (file nóng — mục 12 DoD) cho tới khi có màn thứ hai cần.

- Một `UthCard` chứa các `SettingsChoiceRow`: `Column(weight(1f))` (title `titleMedium` + desc `bodySmall` `textSecondary`) rồi hàng nút; các row phân cách bằng `HorizontalDivider`.
- Nút chọn là `Surface(onClick = …)` cao `Size.SegmentedControlHeight` (= `Size.MinTouchTarget` 48.dp), `widthIn(min = Size.MinTouchTarget)`, `shapes.small`, viền `Size.Stroke`: nền `primaryContainer`/`onPrimaryContainer` khi đang chọn, `surfaceSubtle`/`onSurfaceVariant` khi không.
- **Trạng thái chọn không chỉ bằng màu**: nút đang chọn thêm `Icons.Filled.Check` (`Size.IconBadge`) và `Modifier.semantics { selected = … }` để TalkBack đọc "đã chọn".
- Chọn lại đúng giá trị đang bật thì **không** phát hiệu ứng phụ: `UtilitiesViewModel.selectLanguage()` chặn `recreate()` thừa để tránh trắng màn hình.
- Đổi ngôn ngữ là hành vi toàn app: chuỗi mới bắt buộc có mặt ở **cả** `values/` và `values-en/` trước khi merged, nếu không người dùng English gặp key trống.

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
| Route fade | 200 ms (`UthDimens.Motion.RouteFadeMillis`) | `tween` mặc định của Compose |
| Navigation Bar Active Indicator | Alpha `150 ms` (`NavIndicatorAlphaMillis`), màu `200 ms` (`NavContentColorMillis`), độ rộng `scaleX` (`spring(DampingRatioNoBouncy, StiffnessMedium)`) | `FastOutSlowInEasing` + `graphicsLayer` (chỉ co giãn 1 trục X, giữ ripple trong viên thuốc `56×32.dp`) |
| Home loading shimmer | 1200 ms (`UthDimens.Motion.ShimmerMillis`) | `LinearEasing`; dừng khi hệ thống tắt animator |
| Press/focus state và ModalBottomSheet | Mặc định Material 3 | Không khai báo duration token riêng |

- Tôn trọng thiết lập hệ thống giảm/tắt chuyển động: animation mặc định của Compose/Material 3 theo duration scale; shimmer vô hạn chỉ chạy khi `ValueAnimator.areAnimatorsEnabled()` và render skeleton tĩnh khi hệ thống tắt animator.
- Chỉ thêm `UthDimens.Motion` khi animation có hành vi thực tế. Dùng API animation/transition có sẵn của Compose và Material 3 trước khi tạo helper riêng.
- Không dùng animation để chờ dữ liệu thay vì skeleton.

---

## 6. Accessibility (bắt buộc, không phải nice-to-have)

| Yêu cầu | Chuẩn áp dụng |
|---|---|
| Tương phản chữ | ≥ 4.5:1 (body), ≥ 3:1 (≥ 18 pt / icon UI) — theo bảng 1.4 |
| Vùng chạm | ≥ 48×48.dp, gap ≥ 8.dp |
| TalkBack | Mọi icon-only button có `contentDescription`; QR có description "Mã vé sự kiện X, còn hiệu lực N giây"; kết quả quét đọc to trạng thái |
| Không chỉ bằng màu | Trạng thái luôn = icon + chữ (mục 1.4, 4.7, 4.8) |
| Font scale | Layout không vỡ ở 200 %; ảnh bìa co lại trước, text không co |
| Cảm ứng | Haptic cho kết quả check-in, không dùng khi scroll |
| Nội dung nhạy cảm | Ảnh CCCD/giấy tờ trong Lost & Found phải làm mờ trước khi đăng (mã hoá ở data layer) |
| Locale | Chuỗi ở `res/values/strings.xml` (vi) + `res/values-en/strings.xml` (en); không hardcode trong Composable |

---

## 7. Ánh xạ vào code (kiểm tra lại build khi nghiệm thu)

| Token | File | Trạng thái |
|---|---|---|
| Bảng màu light/dark | `core/designsystem/theme/Color.kt` | ⏳ chuẩn v1.0.0 (`#15BEC3` / `#086F73`) đã chốt trong spec — cần đồng bộ từ bản Cobalt `#0F5FC2` hiện tại |
| `Typography` 11 role | `core/designsystem/theme/Type.kt` → `UthTypography` | ✅ Roboto, có `Typography.tabularFigures` cho MSSV/giờ/số liệu |
| Spacing / radius / kích thước / motion / opacity / tỷ lệ | `core/designsystem/theme/Dimens.kt` → `UthDimens.Spacing·Radius·Size·Motion·Opacity·Layout` | ✅ các giá trị dùng trong Compose tập trung tại token; `UthShapes` được đưa vào `MaterialTheme.shapes` |
| `lightColorScheme` / `darkColorScheme` | `core/designsystem/theme/Theme.kt` | ⏳ `dynamicColor = false` mặc định; cần đồng bộ token Teal v1.0.0 theo `Color.kt` |
| Màu mở rộng (surfaceSubtle, textSecondary/Tertiary, 4 nhóm trạng thái, accent) | `Theme.kt` → `UthExtendedColors` + `LocalUthExtendedColors`, đọc qua `UthTheme.extendedColors` | ⏳ cần bổ sung `brandVibrant`/`brandInk` và cặp Teal v1.0.0 khi cập nhật code |
| Component dùng chung | `core/designsystem/component/UthComponents.kt` (`UthCard`, `uthCardShadow`, `UthSectionHeader`, `UthPrimaryButton`, `UthEmptyState`) · `UthFormBottomSheet.kt` (`UthFormBottomSheet`) · `UthPillTab.kt` (`UthPillTab`) | ✅ |
| Badge trạng thái | `core/designsystem/component/UthStatusBadge.kt` — `enum BadgeTone` | ✅ 6 tone theo mục 1.3 |
| Đơn giản hóa Trang chủ (4 vùng thoáng) | `presentation/home/HomeScreen.kt` | ⏳ chuẩn mục 4.15 đã chốt trong spec — chờ refactor từ bố cục 5 khối cũ |
| Skeleton + shimmer (mục 4.2) | `presentation/home/HomeScreen.kt` | ✅ Home loading, vô hiệu hoá shimmer khi duration scale = 0; chưa trích thành component chung vì hiện chỉ một nơi dùng |
| Bản mẫu một màn hình đạt checklist mục 8 | `presentation/utilities/` — `UtilitiesScreen` stateless nhận `UiState`, `UtilitiesRoute` nối `UtilitiesViewModel` | ✅ 8 `@Preview` (4 trạng thái × light/dark) + 4 unit test; `:app:assembleDebug`/`testDebugUnitTest` xanh. Màn hình mới copy cấu trúc này, không tự bày lại |
| Icon | `androidx.compose.material:material-icons-core:1.7.8` | ⚠ thư viện đã đóng băng (không cập nhật nữa); chỉ dùng cho khung nav + badge. Icon nghiệp vụ là **vector duotone gốc của Material Icons** (`materialiconstwotone`) copy vào `res/drawable/ic_*.xml`, gọi qua `painterResource` — không thêm dependency icon, không tự vẽ path |

Toàn bộ màu phải đi qua `MaterialTheme.colorScheme.*`; token chưa có chỗ trong `ColorScheme` (VD `surfaceSubtle`, `textSecondary`, `successContainer`) lấy từ `UthTheme.extendedColors`. **Không rải hex, không tạo `Color(0x…)` trong Composable.**

---

## 8. Definition of Done cho UI

Checklist dưới đây kiểm tra **kết quả thị giác**; cách viết code để đạt được nó (lệnh grep quét literal, ranh giới tầng, quy ước token) ở `docs/CODING_STANDARDS.md` mục 7 và mục 12.

- [ ] Không có `.dp`, `hex`, `.sp` hardcode trong Composable mới (ngoại trừ file token)
- [ ] `@Preview` cho 4 trạng thái: loading / empty / error / có dữ liệu, cả light + dark
- [ ] `@Preview(fontScale = 1.3f)` và test locale `en` không tràn/không cắt
- [ ] TalkBack đi hết luồng chính mà không gặp phần tử vô nghĩa
- [ ] Tương phản đạt theo bảng 1.4 (dùng plugin contrast checker trong Android Studio)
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

## 10. Câu hỏi còn mở

1. Chốt font **Roboto** (mặc định, không nhúng — đang dùng) hay **Inter** (nhúng `res/font`)? Ảnh hưởng tới metric line-height.
2. ~~Navy `#003366` + Gold `#F5A623` đã lấy đúng bộ nhận diện chưa?~~ **Đã chốt (2026-12-08):** chuyển sang **UTH Teal `#15BEC3` + `#086F73`** theo v1.0.0; mọi chỉnh sửa hex chỉ làm trong `Color.kt`.
3. ~~`material-icons-core` đã đóng băng...~~ **Đã chốt (2026-11-05):** giữ `material-icons-core` cho khung nav + badge, icon nghiệp vụ là vector duotone đặt trong `res/drawable`.
4. Admin Dashboard (web) dùng lại tông `#F7FAFA` / `#FFFFFF` / `#15BEC3` / `#086F73` kết hợp Tonal Layering của `docs/web/ANTI_AI_DESIGN_SYSTEM.md`.
5. `#10B981`/`#F59E0B`/`#EF4444` là bảng Tailwind — giữ đồng bộ cặp `*Container`/`*OnContainer` đạt WCAG AA ở bảng 1.4.
6. ~~Tab Cá nhân đã đăng nhập thì bottom nav giữ 4 tab hay thêm tab?~~ **Đã chốt:** khung 5 vị trí (`Trang chủ`, `Lịch`, `Quét QR` ở giữa, `Tiện ích`, `Cá nhân`); organizer và admin đi qua hành động theo vai trò hoặc màn quản lý trong tab Cá nhân.

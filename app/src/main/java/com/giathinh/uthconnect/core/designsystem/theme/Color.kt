package com.giathinh.uthconnect.core.designsystem.theme

import androidx.compose.ui.graphics.Color

// Bảng màu UTH Connect v1.0.0 — UTH Teal (#15BEC3 / #086F73) & Cool Mist.
// Tài liệu chuẩn: `docs/Design-system.md` mục 1.
//
// KHÔNG dùng màu này trực tiếp trong Composable. Hãy lấy qua
// `MaterialTheme.colorScheme.*` hoặc `UthTheme.extendedColors` (xem `Theme.kt`).
//
// Tỷ số tương phản đã đo theo WCAG 2.2 trên các nền Surface/Background.

// ───────────────────────── Brand (Nhận diện UTH Teal v1.0.0) ─────────────────────────

/**
 * Xanh Teal thương hiệu #15BEC3 — dùng cho nút nổi Quét QR, Hero CTA, ngày chọn trên Lịch
 * và sọc nhấn timeline. BẮT BUỘC đi với chữ/icon tối [UthBrandInk] (#062426 = 7.13:1 AAA).
 * CẤM đặt chữ trắng trực tiếp trên #15BEC3 (chỉ 2.29:1 — fail WCAG AA).
 */
val UthTealBrand = Color(0xFF15BEC3)

/** Chữ/icon tối trên nền [UthTealBrand] (#15BEC3) — đạt 7.13:1 (AAA). */
val UthBrandInk = Color(0xFF062426)

/**
 * Deep Teal #086F73 — Primary trên Light Mode cho nút nền đậm chữ trắng (5.95:1 AA),
 * tab đang chọn, liên kết và viền focus Input. Giữ alias `UthNavy` cho tương thích caller.
 */
val UthNavy = Color(0xFF086F73)

/** Deep Teal nhạt dùng làm điểm cuối gradient Hero/Header trên Light (4.92:1 AA với White). */
val UthNavyLight = Color(0xFF0C7D82)

/** Điểm cuối gradient Hero/Header trên Dark Mode (#B2F0F2 đạt 7.46:1 AAA). */
val UthHeaderGradientEndDark = Color(0xFF0E4E52)

/** Vàng Amber #F59E0B — điểm nhấn phụ (MVP / nhắc deadline), dùng tiết chế với chữ tối. */
val UthGold = Color(0xFFF59E0B)

/** Nền badge/tooltip amber nhạt, êm mắt. */
val UthGoldContainer = Color(0xFFFEF3C7)

/** Chữ amber đậm trên nền [UthGoldContainer] đạt 6.37:1 (AA). */
val UthGoldText = Color(0xFF92400E)

val White = Color(0xFFFFFFFF)
val Black = Color(0xFF000000)

// ───────────────────────── Neutral (light - Cool Mist) ─────────────────────────

/** Nền màn hình Cool Mist siêu nhẹ, đồng tông Teal, tạo cảm giác thoáng đãng. */
val UthBackgroundLight = Color(0xFFF7FAFA)

/** Card / BottomSheet / Dialog — trắng tinh khiết nổi bật trên nền Cool Mist. */
val UthSurfaceLight = Color(0xFFFFFFFF)

/** 5-step Material 3 Expressive tonal surface ramp (Light: Cool Mist -> White). */
val UthSurfaceContainerLowestLight = Color(0xFFFFFFFF)
val UthSurfaceContainerLowLight = Color(0xFFF3F8F9)
val UthSurfaceContainerLight = Color(0xFFEDF4F5)
val UthSurfaceContainerHighLight = Color(0xFFE4EFF1)
val UthSurfaceContainerHighestLight = Color(0xFFDCE9EC)

/** List item xen kẽ, vùng inactive, skeleton — Cool Mist nhạt. */
val UthSurfaceSubtleLight = UthSurfaceContainerLight

/** Viền control tương tác (TextField, Chip, Checkbox): đạt 4.81:1 non-text AA trên Surface. */
val UthOutlineLight = Color(0xFF5F767B)

/** Viền hairline mảnh của Card và divider phân tách nhẹ. */
val UthOutlineVariantLight = Color(0xFFDCE8EA)

/** Nền `primaryContainer` — xanh Teal băng thanh mờ cho pill vai trò, ô Tiện ích, chip chọn. */
val UthNavyContainerLight = Color(0xFFE0F7F8)

/** Chữ/icon trên [UthNavyContainerLight] đạt 8.50:1 (AAA). */
val UthOnNavyContainerLight = Color(0xFF064E51)

/** Nền `tertiaryContainer` — Teal pastel trong trẻo. */
val UthTertiaryContainerLight = Color(0xFFCCF2F4)

/** Chữ chính Slate 900 — 17.85:1 trên Surface (AAA). */
val UthTextPrimaryLight = Color(0xFF0F172A)

/** Chữ phụ, mô tả — Slate 600, 7.58:1 trên Surface (AAA). */
val UthTextSecondaryLight = Color(0xFF475569)

/** Timestamp, caption phụ, trạng thái disabled — Slate 500, 4.76:1 trên Surface (AA). */
val UthTextTertiaryLight = Color(0xFF64748B)

// ───────────────────────── Neutral (dark - Deep Teal Night) ─────────────────────────

val UthBackgroundDark = Color(0xFF0B1618)
val UthSurfaceDark = Color(0xFF122225)
val UthSurfaceContainerLowestDark = Color(0xFF091315)
val UthSurfaceContainerLowDark = Color(0xFF122225)
val UthSurfaceContainerDark = Color(0xFF16292D)
val UthSurfaceContainerHighDark = Color(0xFF1D3439)
val UthSurfaceContainerHighestDark = Color(0xFF254046)
val UthSurfaceSubtleDark = UthSurfaceContainerDark

/** Viền control tương tác dark: đạt 4.60:1 trên Surface. */
val UthOutlineDark = Color(0xFF6E8D93)
val UthTextPrimaryDark = Color(0xFFF1F8F9)
val UthTextSecondaryDark = Color(0xFF9BB4B8)
val UthTextTertiaryDark = Color(0xFF739096)

/** Viền hairline và divider nhẹ trong dark mode. */
val UthOutlineVariantDark = Color(0xFF264147)

/** Chữ trên `primary` sáng của dark-mode (8.39:1 AAA). */
val UthOnNavyDark = Color(0xFF042F2E)

/** Chữ tối trên nền Gold sáng [UthGoldOnDark]. */
val UthOnGoldDark = Color(0xFF0B1618)
val UthGoldContainerDark = Color(0xFF451A03)
val UthOnGoldContainerDark = Color(0xFFFDE68A)

/** Chữ trên `error` đỏ sáng trong dark. */
val UthOnErrorDark = Color(0xFF2A1414)

/** Primary trên dark mode — Teal sáng 10.66:1 AAA trên #0B1618. */
val UthNavyOnDark = Color(0xFF4DD8DC)
val UthNavyContainerDark = Color(0xFF0D383B)
val UthOnNavyContainerDark = Color(0xFFB2F0F2)
val UthGoldOnDark = Color(0xFFFBBF24)

// ───────────────────────── Semantic (light) ─────────────────────────
// Quy tắc: màu thuần (*.main) chỉ cho icon/nền trạng thái/viền.
// Chữ BẮT BUỘC dùng *.container + *.onContainer.

/** Trạng thái 10B981 — làm chữ trên trắng chỉ 2.5:1 nên không dùng cho text. */
val SuccessMainLight = Color(0xFF10B981)
val SuccessContainerLight = Color(0xFFECFDF5)
val SuccessOnContainerLight = Color(0xFF047857) // 5.2:1 trên container (AA)

val WarningMainLight = Color(0xFFF59E0B)
val WarningContainerLight = Color(0xFFFFFBEB)
val WarningOnContainerLight = Color(0xFF92400E) // 6.8:1 (AA)

val ErrorMainLight = Color(0xFFEF4444)
val ErrorContainerLight = Color(0xFFFEF2F2)
val ErrorOnContainerLight = Color(0xFFB91C1C) // 5.9:1 (AA)

val InfoMainLight = Color(0xFF086F73)
val InfoContainerLight = Color(0xFFE0F7F8)
val InfoOnContainerLight = Color(0xFF064E51)

// ───────────────────────── Semantic (dark) ─────────────────────────

val SuccessMainDark = Color(0xFF34D399)
val SuccessContainerDark = Color(0xFF0E241C)
val SuccessOnContainerDark = Color(0xFF6EE7B7)

val WarningMainDark = Color(0xFFFBBF24)
val WarningContainerDark = Color(0xFF2A2110)
val WarningOnContainerDark = Color(0xFFFCD34D)

val ErrorMainDark = Color(0xFFF87171)
val ErrorContainerDark = Color(0xFF2A1414)
val ErrorOnContainerDark = Color(0xFFFCA5A5)

val InfoMainDark = Color(0xFF4DD8DC)
val InfoContainerDark = Color(0xFF0D383B)
val InfoOnContainerDark = Color(0xFFB2F0F2)

// ───────────────────────── Scanner overlay ─────────────────────────

val ScannerTorchActive = Color(0xFFFFD54F)
val ScannerNeutralBanner = Color(0xFF1F2428)
val ScannerPreviewBackground = Color(0xFF263238)
// ───────────────────────── Background effects ─────────────────────────

val SnowFlakeLight = Color(0xFF4A5F7A)
val PetalHighlightDark = Color(0xFFFFDFDB)
val PetalShadowDark = Color(0xFFFF85A9)
val PetalHighlightLight = Color(0xFFFFB5C3)
val PetalShadowLight = Color(0xFFD94D79)

// ───────────────────────── Ride-share map ─────────────────────────

val RideDriverPin = Color(0xFF086F73)
val RidePassengerPin = Color(0xFFD97706)
val RideCampusPin = Color(0xFF0F172A)
val RideMyPin = Color(0xFF15BEC3)
val RideRoute = Color(0xFF086F73)
val RideRouteDark = Color(0xFF4DD8DC)
val RidePrivacyCircleFill = Color(0x2815BEC3)
val RidePrivacyCircleStroke = Color(0xA6086F73)
val RidePrivacyCircleFillDark = Color(0x384DD8DC)
val RidePrivacyCircleStrokeDark = Color(0xB34DD8DC)

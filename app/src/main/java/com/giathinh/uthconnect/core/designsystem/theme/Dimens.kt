package com.giathinh.uthconnect.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Token khoảng cách / bo góc / kích thước / chuyển động.
 * Nguồn sự thật: `docs/Design-system.md` mục 3 và mục 5.
 *
 * Quy tắc: Composable không được phép xuất hiện `.dp` tự do ngoài object này.
 */
object UthDimens {

    /** Lưới 8pt. */
    object Spacing {
        /** 2.dp — viền trong, gap biểu tượng nhỏ. */
        val Xxs: Dp = 2.dp

        /** 4.dp — icon ↔ text trong cùng một thẻ. */
        val Xs: Dp = 4.dp

        /** 8.dp — title ↔ subtitle. */
        val Sm: Dp = 8.dp

        /** 12.dp — padding trong card nhỏ, badge. */
        val Md: Dp = 12.dp

        /** 16.dp — padding chuẩn của component và nút. */
        val Lg: Dp = 16.dp

        /** 24.dp — lề ngang mọi màn hình. */
        val Xl: Dp = 24.dp

        /** 32.dp — khoảng giữa các section lớn. */
        val Xxl: Dp = 32.dp

        /** 40.dp — khoảng trước header của một nhóm nội dung mới. */
        val Section: Dp = 40.dp
    }

    object Radius {
        /** 4.dp — tag, checkbox. */
        val Sm: Dp = 4.dp

        /** 8.dp — nút bấm, text field. */
        val Md: Dp = 8.dp

        /** 16.dp — card sự kiện, bài đăng. */
        val Lg: Dp = 16.dp

        /** 24.dp — bottom sheet, dialog. */
        val Xl: Dp = 24.dp

        val SmShape = RoundedCornerShape(Sm)
        val MdShape = RoundedCornerShape(Md)
        val LgShape = RoundedCornerShape(Lg)
        val XlShape = RoundedCornerShape(topStart = Xl, topEnd = Xl, bottomStart = 0.dp, bottomEnd = 0.dp)

        /** Bo góc nút CTA trong Hero Card (10.dp). */
        val HeroCta: Dp = 10.dp
        val HeroCtaShape = RoundedCornerShape(HeroCta)

        /** Bo góc khung icon ô Tiện ích (12.dp). */
        val UtilityIcon: Dp = 12.dp
        val UtilityIconShape = RoundedCornerShape(UtilityIcon)

        /**
         * Bo góc bán nguyệt theo tỉ lệ (50%) — hình viên thuốc cho filter chip
         * (`docs/Design-system.md` mục 4.4). Dùng percent thay vì `Shapes.full` vì
         * bản Material 3 trong dự án chưa có `full`.
         */
        val PillShape = RoundedCornerShape(percent = 50)

        /** Thanh điều hướng kính mờ nổi bo tròn hết chiều cao. */
        val BottomBarGlassShape = PillShape

        /** Bong bóng tin nhắn và ô nhập liệu UTH Buddy. */
        val ChatUserBubbleShape = RoundedCornerShape(topStart = Lg, topEnd = Lg, bottomStart = Lg, bottomEnd = Sm)
        val ChatAssistantBubbleShape = RoundedCornerShape(topStart = Lg, topEnd = Lg, bottomStart = Sm, bottomEnd = Lg)
        val ChatComposerInputShape = RoundedCornerShape(Lg)
    }

    object Size {
        /** Chiều cao nút primary. */
        val ButtonHeight: Dp = 48.dp

        /** Vùng chạm tối thiểu cho mọi phần tử bấm được (WCAG / Material). */
        val MinTouchTarget: Dp = 48.dp

        /** Top app bar. */
        val TopBar: Dp = 64.dp

        /** Avatar. */
        val Avatar: Dp = 40.dp
        val AvatarLarge: Dp = 56.dp

        /** Vùng ảnh bìa phía trên thẻ sự kiện (UthEventCard). */
        val EventCover: Dp = 100.dp

        /** Ảnh bìa lớn đầu bài viết chi tiết sự kiện. */
        val EventDetailCover: Dp = 220.dp

        /** Badge/tag cao 24dp. */
        val Badge: Dp = 24.dp

        /** Cạnh tối thiểu của QR để máy quét ở bàn check-in đọc được. */
        val QrMin: Dp = 220.dp

        /** Dải màu nhấn dọc bên trái thẻ sự kiện/tuần trong tab Thời khóa biểu. */
        val AccentStripe: Dp = 6.dp

        /** Sọc timeline thanh mảnh trên thẻ Lịch (4.dp). */
        val TimelineStripe: Dp = 4.dp

        /** Khung nút Chuông thông báo bo góc trên Trang chủ (bọc trong hitbox 48.dp). */
        val NotificationButton: Dp = 44.dp

        /** Khung icon Quick Actions 4 ô trên Trang chủ (52.dp). */
        val QuickActionIconContainer: Dp = 52.dp

        /** Viền chuẩn của card / text field. */
        val Stroke: Dp = 1.dp
        val StrokeFocused: Dp = 2.dp

        /** CircularProgressBar trạng thái loading (đường kính / nét quay). */
        val Progress: Dp = 40.dp
        val ProgressStroke: Dp = 3.dp

        /** Vòng loading nhỏ nhúng **trong nút** — nhỏ hơn indicator toàn màn hình. */
        val ProgressInline: Dp = 20.dp
        val ProgressInlineStroke: Dp = 2.dp

        /** Reels player sizing and caption scroll bounds. */
        val ReelPlayerMinimum: Dp = 200.dp
        val ReelDescriptionMaxHeight: Dp = 150.dp
        val ReelPauseBadge: Dp = 64.dp
        val ReelAuthorAvatar: Dp = 32.dp
        val ReelActionRailWidth: Dp = 68.dp
        val ReelMetadataEndPadding: Dp = 84.dp
        val ReelBottomScrimExtraPadding: Dp = 16.dp

        /** Icon inline: 18.dp trong nút, 14.dp trong badge. */
        val IconInline: Dp = 18.dp
        val IconBadge: Dp = 14.dp

        /** Icon chuẩn 24.dp — nút icon-only (chuông thông báo) và icon đại diện khi ảnh chưa có. */
        val Icon: Dp = 24.dp

        /** Icon trong CTA nhỏ (điện thoại/email); không dùng cho vùng chạm. */
        val IconCompact: Dp = 16.dp

        /** Nền icon trong ô Tiện ích; vùng chạm do UthCard của Material 3 cung cấp. */
        val UtilityIconContainer: Dp = 44.dp

        /**
         * Ô Tiện ích hạng nhất (2 cột, có mô tả): nền icon 56.dp và glyph duotone 32.dp.
         * Nhỏ hơn [UtilityIconContainer] sẽ biến tile thành nút icon, lớn hơn sẽ đẩy mô tả
         * xuống quá màn hình đầu tiên.
         */
        val UtilityFeatureIconContainer: Dp = 56.dp
        val UtilityFeatureIcon: Dp = 32.dp

        /** Ô dịch vụ mật độ cao (3 cột, không mô tả): nền 44.dp, glyph [Icon] 24.dp. */
        val UtilityServiceIconContainer: Dp = 44.dp

        /** Kích thước monogram logo UTH trên header thương hiệu. */
        val BrandLogoMonogram: Dp = 48.dp

        /** Bề rộng và biên độ trượt của cụm logo / chữ trên màn splash toàn màn hình. */
        val SplashLogoWidth: Dp = 104.dp
        val SplashLogoRevealOffset: Dp = 22.dp
        val SplashWordmarkRevealOffset: Dp = 14.dp
        val SplashHoldFloatOffset: Dp = 4.dp
        val SplashExitTravel: Dp = 88.dp
        val SplashContentRevealOffset: Dp = 24.dp

        /** Khoảng đệm ngoài màn cho hạt tuyết tan dần ở mép khung hình. */
        val SnowfallEdgeMargin: Dp = 17.dp

        /** Chiều cao thanh segmented control chuyển đổi mode đăng nhập (≥ 48dp). */
        val SegmentedControlHeight: Dp = 48.dp

        /** Pill chuyển đổi ngôn ngữ VI / EN. */
        val LanguagePillWidth: Dp = 48.dp
        val LanguagePillHeight: Dp = 36.dp

        /** Chiều cao visual của lựa chọn ngôn ngữ; hitbox vẫn dùng MinTouchTarget. */
        val AuthLanguageVisualHeight: Dp = 32.dp

        /** Kích thước nút Google icon-only ở footer đăng nhập. */
        val AuthGoogleButtonSize: Dp = 56.dp
        val SecurityIconSize: Dp = 16.dp

        /**
         * Chiều cao / cạnh ô của nút icon và nút "Hôm nay" nằm trong header gradient
         * (tab Thời khóa biểu). Nhỏ hơn [Avatar] thì nhãn `labelSmall` không vừa;
         * bằng [MinTouchTarget] thì hai nút chiếm hết bề ngang header màn hẹp.
         */
        val HeaderAction: Dp = 36.dp

        /** Chiều cao thanh tiến độ điểm rèn luyện. */
        val TrainingProgressTrack: Dp = 6.dp

        /** Ảnh thumbnail vuông trong danh sách bảng tin (trang chủ). */
        val Thumbnail: Dp = 80.dp

        /** Chiều cao khung xem lớn ảnh hiện trạng sự cố trong dialog phóng to. */
        val IncidentPhotoPreview: Dp = 320.dp

        /** Dải màu nhận diện bên trái thẻ vé dạng boarding pass (tab Vé). */
        val TicketStripe: Dp = 4.dp

        /** Bề ngang cuống vé bên phải — đủ chỗ cho QR mini và nhãn mở vé. */
        val TicketStub: Dp = 88.dp

        /** Cạnh QR mini in trên cuống vé; QR thật khi mở vé vẫn dùng [QrMin]. */
        val TicketStubQr: Dp = 44.dp

        /** Khuyết tròn hai đầu đường xé của thẻ vé ở màn chi tiết (rộng × cao). */
        val TicketNotchWidth: Dp = 16.dp
        val TicketNotchHeight: Dp = 32.dp

        /** Cạnh ô góc ngắm (4 chữ L) trong khung QR của màn chi tiết. */
        val QrDesignator: Dp = 16.dp

        /** Ô vuông chữ "UTH" đặt giữa mã QR — che phần lõi nên chỉ dùng cho QR mô phỏng. */
        val QrMonogram: Dp = 40.dp

        /** Khung ngắm vuông của máy quét QR điểm danh — lớn hơn [QrMin] để vùng lấy nét dư dật. */
        val ScannerFrame: Dp = 260.dp

        /** Nét vẽ khung ngắm + vạch quét đang chạy trên màn máy quét. */
        val ScannerStroke: Dp = 3.dp

        /** Vòng bao hình chữ nhật của nút đèn pin / đóng trên nền camera. */
        val ScannerIconButton: Dp = 44.dp
        val ScannerBottomScrimHeight: Dp = 64.dp
        val ScannerCloseIcon: Dp = 28.dp
        val ScannerTorchIcon: Dp = 26.dp

        /**
         * Filter chip cao 32.dp (`docs/Design-system.md` mục 4.4). Phần nhìn thấy cao
         * 32.dp nhưng phải bọc trong vùng chạm [MinTouchTarget] — chip không tự đạt 48.dp.
         */
        val ChipHeight: Dp = 32.dp

        /** Chiều cao hiển thị chuẩn của Pill Tab hiện đại (36.dp; hitbox 48.dp qua minimumInteractiveComponentSize). */
        val PillTabHeight: Dp = 36.dp

        /** Chấm trạng thái 8.dp — dot "chưa đọc", chấm trang trí cạnh lời chào. */
        val IndicatorDot: Dp = 8.dp

        /** Chiều ngang pill của page indicator đang chọn (cao bằng [IndicatorDot]). */
        val IndicatorBar: Dp = 20.dp

        /** Container icon for notification cards (36.dp). */
        val NotificationIconContainer: Dp = 36.dp

        /** Bề rộng card sự kiện / phòng trọ / sách / đồ thất lạc trong carousel ngang Trang chủ. */
        val HomeEventCardWidth: Dp = 280.dp
        val HomeHousingCardWidth: Dp = 220.dp
        val HomeBookCardWidth: Dp = 170.dp
        val HomeBookCoverHeight: Dp = 68.dp
        val HomeLostFoundCardWidth: Dp = 200.dp

        /** Khung xem trước bản đồ ở màn chi tiết Ghép trọ (deep-link Chỉ đường, không embed map). */
        val MapPreviewHeight: Dp = 160.dp

        /** Chiều cao ảnh bìa và ảnh giữ chỗ ở Chợ sách giáo trình. */
        val BookCardImageHeight: Dp = 176.dp
        val BookPlaceholderHeight: Dp = 112.dp
        val BookFormImageHeight: Dp = 160.dp

        /** Khoảng đệm đáy danh sách để không bị FAB che mất nút ở thẻ cuối. */
        val FabBottomClearance: Dp = 88.dp

        /** Nút quét QR nổi giữa thanh điều hướng đáy (kiểu MoMo). */
        val QrFabButton: Dp = 56.dp

        /** Kích thước glyph QR bên trong nút nổi. */
        val QrFabGlyph: Dp = 28.dp

        /** Độ nhô lên của nút QR so với mép trên NavigationBar. */
        val QrFabProtrusion: Dp = 14.dp

        /** Viền cắt nền surface quanh nút QR nổi. */
        val QrFabRingBorder: Dp = 3.dp

        /** Bán kính bo góc ngoài và trong đồng tâm cho nút QR squircle. */
        val QrFabOuterRadius: Dp = 21.dp
        val QrFabInnerRadius: Dp = 18.dp

        /** Kích thước & khoảng đệm thanh điều hướng kính mờ nổi (Kiểu 4). */
        val BottomBarGlassHeight: Dp = 68.dp
        val BottomBarGlassBlurRadius: Dp = 28.dp
        val DockLensBlur: Dp = 4.dp
        val DockLensEdge: Dp = 16.dp
        val DockLensDepth: Dp = 32.dp
        val BottomBarGlassQrProtrusion: Dp = 20.dp
        val BottomBarGlassBorder: Dp = 1.25.dp
        val BottomBarGlassBottomMargin: Dp = 8.dp
        val BottomBarGlassClearance: Dp = 110.dp

        /** Đệm đỉnh căn khối Active Indicator 32dp + gap 2dp + nhãn thẳng hàng nút QR giữa. */
        val BottomBarActivePillInset: Dp = 6.dp

        /** Bề rộng capsule trước lần đo đầu tiên của dock. */
        val BottomBarPillInitialWidth: Dp = 56.dp

        /** Bong bóng nổi tròn UTH Buddy và các nút/avatar trong khung chat. */
        val AssistantBubble: Dp = 56.dp
        val AssistantAvatarSmall: Dp = 32.dp
        val AssistantWelcomeAvatar: Dp = 72.dp
        val AssistantSendButton: Dp = 54.dp
    }

    /** Kích thước riêng cho module Đi chung xe (bản đồ OSM, pin, vòng riêng tư, bottom sheet). */
    object RideShare {
        val PinSize: Dp = 36.dp
        val PinSelectedSize: Dp = 46.dp
        val PinCampusSize: Dp = 40.dp
        val PinMeSize: Dp = 28.dp
        val RouteStroke: Dp = 4.dp
        val PrivacyCircleStroke: Dp = 1.5.dp
        val SheetPeekHeight: Dp = 160.dp
        val SheetMaxHeight: Dp = 480.dp
        val MapMinHeight: Dp = 260.dp
        val MapFabClearance: Dp = 72.dp
        val CampusBadgeWidth: Dp = 44.dp
        val SeatButtonSize: Dp = 48.dp
        val QuickReplyChipSpacing: Dp = 8.dp
        val FilterBarTopPadding: Dp = 8.dp
    }

    /**
     * Nền nâng (elevation) — cũng phải token hoá, vì `tonalElevation`/`defaultElevation`
     * nhận `Dp` nên rất dễ bị viết số lẻ trực tiếp trong Composable.
     */
    object Elevation {
        /** Surface phẳng: ô ngày chưa chọn, chip chưa chọn — không đổ bóng. */
        val None: Dp = 0.dp

        /** Card 1.dp — dùng cho component cũ cần elevation nhẹ. */
        val Card: Dp = 1.dp

        /** Bóng đổ mềm khuếch tán cho Card hiện đại không viền (Elevated Card). */
        val CardShadow: Dp = 6.dp
        val CardShadowDark: Dp = 4.dp

        /** Bottom navigation 2.dp. */
        val BottomBar: Dp = 2.dp

        /** Bóng đổ cho thanh điều hướng kính mờ nổi. */
        val BottomBarGlass: Dp = 16.dp

        /** Bóng đổ cho nút QR nổi giữa thanh điều hướng. */
        val QrFab: Dp = 6.dp
    }

    /** Duration (ms) cho các hiệu ứng được dự án quản lý trực tiếp. */
    // Token giữ tên theo vai trò (`RouteFadeMillis`) vì `docs/Design-system.md` mục 5
    // và mọi màn hình đang tham chiếu tên này; SCREAMING_SNAKE chỉ thêm viết hoa thô.
    @Suppress("ktlint:standard:property-naming")
    object Motion {
        const val RouteFadeMillis = 200
        const val RouteSlideMillis = 280
        const val ShimmerMillis = 1200

        /** Một lượt quét vạch sáng đi hết khung ngắm trên màn máy quét QR. */
        const val ScannerSweepMillis = 1600

        /** Chuyển màu trạng thái chọn Pill Tab hiện đại (180 ms). */
        const val PillSelectMillis = 180

        /** Chuyển độ mờ Active Indicator và màu tab Navigation Bar chuẩn Material 3. */
        const val NavIndicatorAlphaMillis = 150
        const val NavContentColorMillis = 200
        const val DockTintMillis = 280

        /** Chuyển màu tim và bộ đếm Like bất đồng bộ trên Shorts. */
        const val LikeColorMillis = 180
        const val LikeCounterMillis = 200

        /** Chu kỳ và độ trễ giữa các chấm đang suy nghĩ của UTH Buddy. */
        const val TypingDotCycleMillis = 900
        const val TypingDotStaggerMillis = 150

        /** Thời lượng chuyển cảnh splash toàn màn hình và chuyển tiếp giữa các màn. */
        const val SplashGradientMillis = 620
        const val SplashLogoDelayMillis = 120
        const val SplashLogoMillis = 520
        const val SplashWordmarkDelayMillis = 320
        const val SplashWordmarkMillis = 460
        const val SplashMinIntroMillis = 1050
        const val SplashExitMillis = 560
        const val SplashBreathCycleMillis = 2200
        const val ScreenTransitionEnterMillis = 420
        const val ScreenTransitionExitMillis = 240
    }

    /** Độ trong suốt của lớp trang trí; màu chữ quan trọng vẫn dùng semantic color. */
    @Suppress("ktlint:standard:property-naming")
    object Opacity {
        const val HeaderMetadata = 0.78f
        const val HeaderActionFill = 0.14f
        const val HeaderActionBorder = 0.22f
        const val HomeHeaderRing = 0.06f
        const val HomeHeaderAccentRing = 0.10f
        const val CoverPlaceholder = 0.28f
        const val CoverLabelSurface = 0.92f

        /** Lớp phủ tối đáy ảnh bìa phòng trọ để chữ giá nổi trên cả ảnh sáng lẫn tối. */
        const val HousingCoverScrim = 0.62f
        const val ShimmerHighlight = 0.70f
        const val TicketHeaderRing = 0.14f
        const val TicketSelectedCount = 0.24f
        const val TicketStub = 0.50f
        const val SubtleDivider = 0.50f

        // Modern Minimalist Auth & Translucent Borders

        /** Lớp nền mỹ thuật ambient Canvas góc trên phải. */
        const val AuthAmbientShape = 0.45f

        /** Viền mờ cho nút phụ OutlinedButton (Google SSO). */
        const val AuthOutlineButtonBorder = 0.45f

        /** Viền không focus của input field trên nền Canvas. */
        const val AuthInputUnfocusedBorder = 0.40f

        /** Viền cho banner thông báo thành công. */
        const val AuthSuccessBannerBorder = 0.40f

        /** Viền cho banner thông báo thông tin / pending. */
        const val AuthInfoBannerBorder = 0.30f

        /** Đường kẻ phân cách "hoặc tiếp tục với". */
        const val AuthDivider = 0.35f

        /** Lớp phủ tối quanh khung ngắm để vạch quét nổi lên trên hình camera thật. */
        const val ScannerScrim = 0.55f

        /** Nền panel kết quả / thanh công cụ nổi trên preview của máy quét. */
        const val ScannerPanel = 0.92f

        /** Độ trong suốt lớp kính mờ và viền sáng của thanh điều hướng Kiểu 4. */
        const val GlassLightTop = 0.26f
        const val GlassLightBottom = 0.36f
        const val GlassFallbackLightTop = 0.70f
        const val GlassFallbackLightBottom = 0.82f
        const val GlassLightTint = 0.05f
        const val GlassLightSheenTop = 0.58f
        const val GlassDarkTop = 0.36f
        const val GlassDarkBottom = 0.48f
        const val GlassFallbackDarkTop = 0.70f
        const val GlassFallbackDarkBottom = 0.82f
        const val GlassDarkSheenTop = 0.14f
        const val GlassLightRimTop = 0.72f
        const val GlassLightRimBottom = 0.30f
        const val GlassDarkRimTop = 0.42f
        const val GlassDarkRimBottom = 0.12f
        const val NavIndicatorFillLight = 0.64f
        const val GlassActivePillDark = 0.52f
        const val GlassActivePillSheenTop = 0.24f
        const val GlassActivePillRimLight = 0.70f
        const val GlassActivePillRimDark = 0.20f
        const val GlassShadowLight = 0.18f
        const val GlassShadowDark = 0.50f
        const val CardShadowLight = 0.12f
        const val CardShadowDark = 0.35f
        const val ReelScrimBottom = 0.82f
        const val ReelOverlayChip = 0.55f
        const val ReelScrimMid = 0.36f
        const val ReelGlassButtonBg = 0.62f
        const val ReelGlassButtonBorder = 0.18f
    }

    /** Tỷ lệ bố cục và hình trang trí của các màn hiện có; không thay thế quy tắc đo của M3. */
    @Suppress("ktlint:standard:property-naming")
    object Layout {
        const val CoverAspectRatio = 16f / 9f

        /** Cho phép mục điều hướng có đủ chỗ khi chữ được phóng lớn. */
        val LargeTextNavigationItemWidth: Dp = 144.dp
        const val LargeTextScale = 1.5f

        /** Auth layout constraints; thresholds are UTH layout values, not window size classes. */
        val AuthContentMaxWidth: Dp = 480.dp
        val AuthCompactScreenWidth: Dp = 360.dp
        val AuthCompactHeaderWidth: Dp = 280.dp
        val AuthCompactViewportHeight: Dp = 600.dp

        /**
         * Mật độ lưới Tiện ích (`docs/Design-system.md` mục 4.12): khu "Tiện ích của tôi"
         * 2 cột, khu "Dịch vụ đang phát triển" 3 cột. Ở cỡ chữ phóng lớn, 3 cột chỉ còn
         * ~66dp bề ngang chữ nên khu nén hạ về [ServiceGridColumnsLargeText].
         */
        const val FeatureGridColumns = 2
        const val ServiceGridColumns = 3
        const val ServiceGridColumnsLargeText = 2
        const val HomeBannerWidthFraction = 0.86f

        // Auth Screen Artistic Background

        /** Tỉ lệ bán kính hình tròn ambient Canvas so với chiều rộng màn hình. */
        const val AuthAmbientRadiusFraction = 0.45f

        /** Vị trí tâm X hình tròn ambient (lệch nhẹ sang mép phải ngoài màn hình). */
        const val AuthAmbientCenterFractionX = 1.05f

        /** Vị trí tâm Y hình tròn ambient (lệch nhẹ lên mép trên ngoài màn hình). */
        const val AuthAmbientCenterFractionY = -0.05f

        const val HomeRingRadiusFraction = 0.42f
        const val HomeRingStrokeFraction = 0.055f
        const val HomeRingOffsetFraction = 0.30f
        const val HomeAccentRingRadiusFactor = 0.66f
        const val HomeAccentRingCenterFraction = 0.92f
        const val HomeAccentRingStrokeFactor = 0.60f

        const val TicketRingRadiusFraction = 0.62f
        const val TicketRingStrokeFraction = 0.008f
        const val TicketRingCenterFraction = 0.95f
        const val TicketDashedLineDashFactor = 1f
        const val TicketDashedLineGapFactor = 1.2f

        const val HomeSkeletonRowCount = 3
        const val HomeSkeletonTitleFraction = 0.62f
        const val HomeSkeletonMetadataFraction = 0.38f
        const val ShimmerBandFraction = 0.60f

        /** Lưới ảnh phòng ở form đăng tin Ghép trọ (3 cột, ô vuông co theo bề ngang). */
        const val HousingPhotoGridColumns = 3

        /** Lưới ô tiện ích ở màn chi tiết Ghép trọ (2 cột: icon + nhãn, theo mockup detail). */
        const val HousingAmenityGridColumns = 2

        /** Tỉ lệ gallery ảnh phòng màn chi tiết Ghép trọ (4:3 theo mockup detail). */
        const val HousingGalleryAspectRatio = 4f / 3f

        /** Skeleton feed Ghép trọ: bề ngang khối tiêu đề / khối nội dung so với khổ card. */
        const val HousingSkeletonTitleFraction = 0.62f
        const val HousingSkeletonBodyFraction = 0.9f

        /** Skeleton Ghép trọ: bề ngang khối badge xác minh / nhãn phụ so với khổ card. */
        const val HousingSkeletonBadgeFraction = 0.38f

        /** Bề ngang khối chip diện tích cạnh tiêu đề trong skeleton feed Ghép trọ. */
        val HousingSkeletonChipWidth: Dp = 56.dp

        /** Chiều cao khối hộp nhấn trong skeleton Ghép trọ (note box feed / proximity box detail). */
        val HousingSkeletonInsetBoxHeight: Dp = 76.dp

        /** Bề rộng tối đa của bong bóng tin nhắn người dùng trong UTH Buddy. */
        const val ChatBubbleMaxWidthFraction = 0.85f
    }
}

/** Bộ bo góc đưa vào `MaterialTheme.shapes`; mọi shape lấy từ đây, không tạo mới trong Composable. */
val UthShapes = Shapes(
    extraSmall = UthDimens.Radius.SmShape,
    small = UthDimens.Radius.MdShape,
    medium = UthDimens.Radius.LgShape,
    large = UthDimens.Radius.XlShape,
)

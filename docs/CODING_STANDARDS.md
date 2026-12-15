# UTH Connect — Coding Standards

> **Phiên bản đề xuất:** v2.0 · 2026-12-12 · **Phạm vi:** kiến trúc và chất lượng code Android, Web Portal, Admin Console; không phải xác nhận repository đã tuân thủ.
> **Không chứa:** nghiệp vụ & phạm vi (xem `docs/Design.md`), token màu/chữ/spacing (xem `docs/Design-system.md`), nhánh & phân quyền Git (xem `docs/process/GIT_WORKFLOW.md`), cây thư mục & quyền sở hữu file (xem `docs/process/REPO_TREE.md`), spec từng module (xem `README.md`).
> **Kiểm chứng:** khám phá task/script thực tế, chạy gate Android/Web ở mục 15; không coi task chưa tồn tại là đã pass.

## 0. Quyền ưu tiên khi mâu thuẫn

Áp dụng bảng quyền ưu tiên và định nghĩa MUST/SHOULD/MAY tại `docs/Design.md` đầu tài liệu. File này quyết định ranh giới tầng, tổ chức code, kiểm thử kỹ thuật. `REPO_TREE.md` ghi cây thực tế/ownership, không ép kiến trúc sai. `UI-UX.md` quyết định UX acceptance; `Design-system.md` quyết định token; `docs/web/ANTI_AI_DESIGN_SYSTEM.md` bổ trợ thẩm mỹ Web.

Các mục 1–13 là Android (trừ ghi chú dùng chung); mục 14 là Web, mục 15–16 áp dụng cả hai. Kiểm tra Gradle, package manifest, lockfile và CI trước khi dùng tên task hoặc API. Không tự nâng dependency vì tài liệu nguồn dùng phiên bản mới hơn.

---

## 1. Nền tảng

| Hạng mục | Chuẩn |
|---|---|
| Ngôn ngữ | Kotlin (không viết Java trong `app/src/main`) |
| UI | Jetpack Compose + Material 3, không XML layout, không View |
| Indent | 4 space, không tab |
| Bề rộng dòng | mềm 120 ký tự; vượt thì xuống dòng theo tham số |
| Brace | cùng dòng khai báo (`fun x(y: Int) {`), K&R |
| import | không dùng wildcard `*`; IDE remove unused import trước mỗi commit |
| Files cuối chuỗi | LF, kết thúc file có một dòng trống |

---

## 2. Đặt tên

| Đối tượng | Khuôn | Ví dụ |
|---|---|---|
| Package module | `presentation/<module>` — tên feature có nghĩa, lowercase, không `_`; giữ package hiện có | `presentation/utilities` |
| File của module | 5 trách nhiệm nền tảng ở mục 3.2, có thể chia package | `UtilitiesScreen.kt`, `UtilitiesViewModel.kt` |
| Module Hilt | `<Module>DataModule.kt`, đặt trong `data/di/` của **chính module** | `UtilitiesDataModule`, `EventsDataModule` |
| Application | `<TênApp>Application` mở đầu bằng tên app | `UTHConnectApplication` |
| Component design system | mở đầu `Uth` | `UthCard`, `UthStatusBadge`, `UthPreview` |
| Token | `UthDimens.<Nhóm>.<Tên>`, `UthTheme.extendedColors.<tên>` | `UthDimens.Size.IconBadge` |
| Màu | `Uth<Tên>` + hậu tố `Light`/`Dark`/`Container`/`OnContainer` | `UthTealContainerLight`, `SuccessOnContainerDark` *(giữ alias `UthNavy*` trong thời gian chuyển tiếp)* |
| Hàm public | verb-first, không `get` vô nghĩa | `collectTicket()`, không `getCollectTicket()` |
| Composable | PascalCase, **danh từ / tính từ**; dùng `Screen` cho màn hình cấp route, không thêm hậu tố `View`/`Screen` cho component lá | `UthModuleRow`, `UtilitiesScreen` |
| Tham số Composable | `modifier: Modifier = Modifier` đặt **ngay sau tham số bắt buộc, trước mọi tham số tuỳ chọn** (chuẩn API Compose) | `UtilitiesScreen(uiState, onAction, modifier)` · `UthEmptyState(title, body, modifier, icon, …)` |
| Trạng thái riêng trong VM | `_uiState` / expose `uiState` | xem `UtilitiesViewModel` |
| Resource Android | `snake_case`, prefix module | `utilities_error_title`, `common_retry` |
| Drawable | `ic_<tên>`, `img_<tên>`, không prefix module dài | `ic_qr_ticket` |
| Test | tên lớp `<Class>Test`; method backtick mô tả hành vi | `` `action Retry - ViewModel nạp lại và xoá failure` `` |

Không đặt tên theo tầng ở cuối file: `UtilitiesViewModel`, **không** `UtilitiesViewModelClass`/`UtilitiesVM`/`UtilitiesUtil`.

---

## 3. Ranh giới tầng — phần hay bị phạm nhất

### 3.1. Chiều được phép / bị cấm

| Tầng | Được import | Bị cấm |
|---|---|---|
| `presentation/<module>/…Screen.kt` hoặc `ui/` | contract của feature, `core/designsystem`, `domain/model`, Compose | repository, use case, `hiltViewModel()`, SDK/backend, `Context` để gọi nghiệp vụ/DI; thao tác platform chuyển qua Route/integration |
| `presentation/<module>/…Route.kt` | như Screen cộng ViewModel, lifecycle, navigation/integration riêng của feature, `hiltViewModel()` | logic nghiệp vụ, gọi repository thẳng, tự dựng `ViewModelProvider.Factory` |
| `presentation/<module>/…ViewModel.kt` | contract của feature, `domain/usecase`, `domain/model`, lifecycle, Hilt, coroutines | Android Context, UI resource ID, Modifier, Compose runtime/UI, kiểu SDK/backend |
| `domain/` | thuần Kotlin (`kotlin.*`) + `javax.inject` (JSR-330 — `@Inject`, `@Singleton`) | **mọi** `androidx.*`/`android.*`/`dagger.*`/`javax.hilt`, `Result` của SDK/backend, enum UI |
| `data/` | `domain`, Supabase/Room/Ktor, `dagger.*` (khai binding) | `presentation`, Compose |
| `data/di/<Module>DataModule.kt` | `domain/repository`, `data/repository`, `dagger`, `dagger.hilt` | `presentation`, Compose, binding **hộ** module khác |
| `core/designsystem` | `androidx.compose.*` | `domain`, `data`, `presentation` (design system không biết nghiệp vụ) |

Quy tắc nén lại một dòng: `presentation → domain ← data`, và trong `presentation`: `Route → ViewModel → UseCase`. **Không nhảy cóc.** Feature A không import implementation nội bộ của feature B; điều hướng qua graph/public contract được duyệt, nghiệp vụ dùng chung qua domain, UI primitive qua design system. Không đưa code đặc thù vào core chỉ để né import rule.

### 3.2. Chuẩn hóa feature: 5 trách nhiệm, không phải 5 file

Feature nhỏ bắt đầu với `Screen`, `Route`, `ViewModel`, `UiState`, `Action` (mẫu utilities); giữ đơn giản khi đủ. **MUST** duy trì separation of concerns, single owner, UDF và chiều phụ thuộc; không bắt buộc đúng số file, không tự tạo file/lớp trống. Với feature lớn (Auth, Events, Profile), tách theo trách nhiệm khi có nhiều màn, reusable UI hoặc platform integration:

```text
presentation/<feature>/
├── <Feature>Route.kt           # public entry point cho NavHost
├── <Feature>ViewModel.kt       # điều phối state/use cases
├── contract/                  # UiState, Action, Failure/Message; chỉ khi cần tách
├── ui/
│   ├── <Feature>Screen.kt     # chọn nội dung theo state
│   ├── <Feature>Scaffold.kt   # slot layout dùng chung khi có nhiều màn
│   ├── screens/               # mỗi màn hoặc step riêng
│   ├── components/            # UI tái sử dụng trong feature
│   ├── sheets/                # modal/sheet phức tạp, khi có
│   └── preview/               # preview/sample state không chứa dữ liệu thật
├── navigation/                # graph/deep link parser nếu có
└── integration/               # SDK launcher/platform adapter thuộc presentation
```

- `Route` kết nối lifecycle, VM, navigation và platform launcher; `Screen` nhận state/callback, không biết repository/SDK. Scaffold chỉ biết layout slots/insets. Screen con nhận phần state/callback cần dùng; component dùng chung không import screen/route/viewmodel. Helper chỉ dùng trong một file giữ `private`. Preview không nằm trên đường chạy production.
- Ví dụ Auth: `IdentifierScreen`, `PasswordScreen`, `FirstTimeSetupScreen`, `ResetPasswordScreen`, `VerifyEmailScreen`; `AuthSocialLogin`, `AuthStudentVerification`, `ForgotPasswordSheet`; giữ một ViewModel theo scope auth khi state liên quan. Không tạo một VM mỗi composable, không giữ wrapper `Modern*` trùng logic. Xác minh references trước khi đổi tên hoặc xóa. Tách Google UI khỏi xử lý verification/registration để footer đổi độc lập.
- `core/designsystem` chứa UI primitives độc lập nghiệp vụ, không import feature/domain/data; component chỉ dùng trong feature ở lại feature. DI `data/di/<Module>DataModule.kt` thuộc owner tương ứng. Không khôi phục `AppContainer`, service locator, `ViewModelFactory` đã bỏ. Type-safe graph con vẫn dùng quy tắc mục 3.2.1.
- Ngưỡng mềm của mục 4 là tín hiệu review, không phải mục tiêu cắt file. Tách khi nhiều lý do thay đổi, test khó, ownership lẫn hoặc reuse thật; không tạo `Utils/Manager/Helper` chung chung, lớp pass-through vô nghĩa hay Gradle module mới chỉ để đẹp cây.
- Với module mới/di chuyển file: xác nhận owner và tree thực tế trong `REPO_TREE.md`, sửa package/import/test/preview/DI trong cùng thay đổi; không giữ bản cũ song song. Việc tách Gradle module phải có ADR và đo lợi ích build/test/ownership.

**Lưu ý:** mẫu cây trên là chuẩn đích linh hoạt, không mô tả trạng thái repo đã được kiểm chứng. Chọn cấu trúc nhỏ nhất đáp ứng boundary.

---

### 3.2.1. Route là type-safe, không phải chuỗi

Destination cấp 1 khai ở `presentation/navigation/UthDestination.kt` dưới dạng `@Serializable object` (không có tham số) hoặc `@Serializable data class` (có tham số). NavHost đăng ký bằng `composable<T> { }`, chuyển hướng bằng `navController.navigate(T)`, `popUpTo(T)`; tab đang chọn suy ra bằng `NavDestination.hasRoute(T::class)` — **không** so chuỗi route, **không** `"home"`/`"schedule"` tự do. Route con của một module đặt trong `<Module>Navigation.kt` của chính module, vẫn dùng `composable<T>`. Cần `@Serializable` → plugin `org.jetbrains.kotlin.plugin.serialization` (đã bật) + runtime `kotlinx-serialization-json`.

### 3.3. Model và lỗi

- `UiState`: immutable `data class` hoặc sealed state khi trạng thái loại trừ nhau; default an toàn lúc mở. Không buộc default giả cho trường bắt buộc.
- `isLoading` và `isEmpty` là hai trạng thái khác nhau. Mặc định loading nếu đang chờ dữ liệu; form nhập liệu hoặc nội dung local sẵn có có thể bắt đầu idle/content. Không nháy empty trước khi có kết quả tải.
- Lỗi trong `UiState` là **enum/sealed type có nghĩa** (`UtilitiesFailure.LoadFailed`), không phải `String` hay throwable. Map enum → chuỗi đặt ở Screen. Lý do: tránh ghép state nghiệp vụ với resource giao diện và giữ localization/test độc lập. Resource ID không tự làm mất khả năng đổi ngôn ngữ, nhưng không thuộc hợp đồng nghiệp vụ của dự án.
- Repository one-shot theo hợp đồng `suspend`/`Result<T>` hiện có; dữ liệu quan sát có thể dùng `Flow` khi thật sự cần. UseCase điều phối nghiệp vụ, không tạo wrapper thừa, không nuốt exception/cancellation hoặc đổi contract ngoài scope.
- Không dùng `String` trần cho giá trị có tập hữu hạn: dùng `enum` (`DeliveryPhase`, `UtilityModuleId`) hoặc `value class`.
- Không leak type của backend: `DocumentSnapshot`, `@DocumentId`, Entity Room **dừng lại ở `data/`**.

---

## 4. Kotlin

- Ưu tiên `val`; `var` chỉ khi thật sự cần tích luỹ.
- Bất biến trước: danh sách trả về là `List`, không `MutableList`. Sao chép bằng `copy(...)` với data class.
- Không `!!`. Rủi ro null thì `?.`/`?:` với lý do tường minh, hoặc `requireNotNull(x) { "lý do" }` ở ranh giới.
- `when` phải phủ mọi `sealed`/`enum` branch (không `else` khi compiler đã biết hết). Muốn "chưa xử lý" → viết nhánh trống kèm comment giải thích *vì sao* để trống, như `OpenModule` trong `UtilitiesViewModel`.
- Không `runBlocking` ở bất cứ đâu ngoài test/benchmark.
- Không `object` làm service locator toàn cục; dependency đi qua `@Inject constructor` và do Hilt dựng. Không `LocalContext.current` để lách dependency.
- Extension function: đặt cạnh type bị mở rộng (`Typography.tabularFigures`, `DeliveryPhase.badgeSpec()`), private nếu chỉ dùng trong file.
- Hàm mềm ≤ 40 dòng, độ sâu lồng ≤ 3; chạm ngưỡng thì tách composable/helper private — nhưng **không** tách thành file "Utils" chung.
- File mềm ≤ 250 dòng; Screen nhiều trạng thái được phép dài hơn vì mỗi trạng thái là một composable riêng.
- Code identifiers, comment kỹ thuật, log/exception kỹ thuật mới dùng tiếng Anh nhất quán; **chuỗi hiển thị** bắt buộc qua `strings.xml` (vi/en). Không dịch tên lỗi backend trực tiếp ra UI, không log bí mật.

---

## 5. Jetpack Compose

- Composable **stateless khi có thể**: nhận data + callback, không tự giữ trạng thái nghiệp vụ. Hoist state theo owner thấp nhất phù hợp; scroll/focus/expanded thuần UI có thể local, state nghiệp vụ cấp màn hình ở ViewModel. Không lưu password/OTP/token vào `rememberSaveable`, `SavedStateHandle`, log hoặc preview.
- `remember` phải có khoá đúng: `remember(moduleId) { … }`, không `remember { … }` khi nội dung phụ thuộc input.
- **Không có tác dụng phụ trong composition.** I/O/nghiệp vụ ở state holder/data boundary; UI effect ở `LaunchedEffect`/`DisposableEffect` đúng key và cleanup khi cần. Không đưa network vào `SideEffect` chạy mỗi recomposition.
- Không gọi `hiltViewModel()` trong composable lá; `…Route.kt` là chỗ duy nhất (khai ở giá trị mặc định của tham số `viewModel` để preview/test vẫn truyền fake được). Cấm `@Inject` field trong composable. Ngoại lệ có chủ đích: getter theme (`UthTheme.extendedColors`, `MaterialTheme.*`).
- `Flow` trạng thái trong Composable luôn thu thập bằng `collectAsStateWithLifecycle()`, không `collectAsState()`. **Ngoại lệ legacy:** event nhất thời bằng Channel chỉ thu một consumer ở Route với lifecycle phù hợp (mục 6); không bảo đảm exactly-once qua lifecycle/process death. Kết quả nghiệp vụ quan trọng phải phản ánh vào state.
- Danh sách dài: `LazyColumn`/`LazyRow` bắt buộc `key = { … }`; nội dung tính lại đắt dùng `derivedStateOf`.
- Chỉ đánh dấu `@Immutable`/`@Stable` khi hợp đồng stability thật sự đúng; không dùng annotation che mutable collection hoặc object có thể đổi ngầm. Giữ domain độc lập Compose.
- `modifier` đặt ngay sau tham số bắt buộc, trước tham số tuỳ chọn; `content: @Composable` luôn cuối cùng. Mọi composable public đều nhận `modifier`.
  - **Ngoại lệ có chủ đích** (không vẽ khung riêng nên không nhận `modifier`): `UTHConnectTheme`, `UthPreview`, `UthApp`. Thêm ngoại lệ khác phải ghi ở PR.
- Mỗi màn hình có `@Preview` cho loading/empty/error/content khi áp dụng, light/dark, font lớn; form test idle/submitting/validation error/success thay cho state không có nghĩa. Dùng `UthPreview`, không tạo preview trùng vô ích.
- Không `Icon`/`AsyncImage` thiếu `contentDescription` có nghĩa; ảnh trang trí truyền `null` một cách có chủ đích, ảnh tải thì có nhãn bằng `stringResource`.

---

## 6. Coroutines & Flow

- Khởi tạo load/observe tại ViewModel khi phù hợp với vòng đời; có retry/refresh khi dữ liệu có thể lỗi. Không nạp lại mỗi recomposition. Repository suspend main-safe; chuyển dispatcher cho blocking I/O/CPU thật, inject khi cần test.
- Một nguồn sự thật cho mỗi dữ liệu/trạng thái; ưu tiên `StateFlow<UiState>` cấp màn hình. Flow độc lập hợp lý có thể tách khi không nhân bản state.
- Cập nhật `MutableStateFlow` bằng `_uiState.update { ... }` khi read-modify-write; với data class dùng `copy`. Hàm update thuần, không side effect vì có thể chạy lại; kiểm tra stale response/atomicity xuyên nhiều thao tác.
- Scope: `viewModelScope` cho công việc gắn VM; dispatcher phù hợp ở nơi thực hiện blocking I/O/CPU, không bọc mọi suspend API bằng IO. Inject dispatcher tại lớp sở hữu công việc nếu cần kiểm thử. Duy trì structured concurrency, không nuốt `CancellationException`; chống request trùng và response cũ ghi đè state mới.
- ViewModel luôn là `@HiltViewModel class X @Inject constructor(...)`. Cấm `new` ViewModel trong code app; nhưng **test thì new trực tiếp bằng fake** — Hilt dựng ViewModel qua `ViewModelProvider`, còn constructor vẫn là Kotlin thường, nên unit test không cần `HiltAndroidRule`.
- Việc chạy nền ngoài ViewModel phải có lý do sống-sót ghi bằng comment (`WorkManager`/`Service`).
- **State trước, event sau:** kết quả auth, thanh toán (nếu được duyệt), ghi dữ liệu, permission, navigation quyết định bởi kết quả nghiệp vụ phải là state có thể quan sát/khôi phục từ nguồn thật. UI xử lý điều hướng từ state theo lifecycle, có chống lặp bằng back stack/transition và test. Không để tác vụ quan trọng phụ thuộc event nhất thời.
- `Channel` + `receiveAsFlow()` là cơ chế legacy đã chọn của dự án cho hiệu ứng không trọng yếu (ví dụ snackbar), không được mở rộng thành cơ chế duy nhất cho state. Nếu giữ: một consumer ở Route, thu với lifecycle phù hợp, kiểm thử background/foreground, xoay màn, cancellation; chấp nhận và ghi rõ semantics mất event. Không khẳng định exactly-once. Event chứa mã lỗi/message có nghĩa, không chứa `R.string` ở VM; map sang text tại UI. Thay đổi cơ chế event toàn dự án cần ADR/migration riêng.
- Không dùng `GlobalScope`; không nuốt cancellation bằng `runCatching`/catch tổng quát. Retry có giới hạn, chỉ cho lỗi thích hợp; mutation cần idempotency phía server khi có nguy cơ gửi lại.

---

## 7. Thiết kế giao diện trong code

Tóm tắt; chi tiết và số đo tương phản ở `docs/Design-system.md`.

| Cấm | Thay bằng |
|---|---|
| `Color(0xFF…)` ngoài `theme/Color.kt` | `MaterialTheme.colorScheme.<role>` hoặc `UthTheme.extendedColors.<token>` |
| `<số>.dp` ngoài `theme/Dimens.kt` | `UthDimens.Spacing·Radius·Size·Elevation` — thiếu thì **thêm token**, không viết số |
| `<số>.sp` / `FontWeight` rời ngoài `theme/Type.kt` (trừ trường hợp tokenized style có phê duyệt) | `MaterialTheme.typography.<role>` |
| Chuỗi hardcode trong Composable | `stringResource(R.string…)` + thêm cả `values/` và `values-en/` trong cùng commit |
| Tự tạo `Shape`, `BorderStroke` số mới | `MaterialTheme.shapes.*` + `UthDimens.Size.Stroke` |
| Đóng khung `BorderStroke` quanh Content Card | `UthCard` hoặc `Modifier.uthCardShadow(shape)` (bóng mềm không viền) |
| `FilterChip` cao cứng `48.dp` hoặc bọc `LazyRow` trong `padding(horizontal)` | `UthPillTab` (`36.dp` + `minimumInteractiveComponentSize()`) và `LazyRow(contentPadding = ...)` |
| `dynamicColor = true` | giữ `false` mặc định (`minSdk 31` → Material You đè màu nhận diện) |

Ba file **được phép** chứa literal: `Color.kt`, `Dimens.kt`, `Type.kt`. Kiểm tra nhanh trước khi push (regex chỉ để phát hiện ứng viên, quét cả comment và không bắt mọi dạng literal; xác minh từng kết quả, không xóa comment để làm sạch grep):

> Trạng thái đã kiểm chứng ở v1.0 và **lại một lần nữa ngày 05/11/2026**: lệnh dưới đây trả rỗng trên toàn bộ `app/src/main`. Lần kiểm tra thứ hai có giá trị hơn vì `presentation/schedule/ScheduleScreen.kt` — file duy nhất từng khiến lệnh này in kết quả — đã được token-hoá hết.

```powershell
# Run from repository root; regex is a triage check, not a parser.
Get-ChildItem .\app\src\main -Recurse -Filter *.kt | Where-Object Name -notin 'Dimens.kt','Color.kt','Type.kt' |
  Select-String -Pattern '[0-9]+\.dp|Color\(0x|[0-9.]+\.sp'
```

Icon: `material-icons-core 1.7.8` đã đóng băng, chỉ dùng cho khung nav/badge. Icon nghiệp vụ lấy vector **two-tone** gốc từ `google/material-design-icons` (Apache-2.0), copy vào `res/drawable/ic_<chuc_nang>.xml`, bỏ `android:tint="?attr/colorControlNormal"` và thay `@android:color/white` bằng `#FF000000` để màu do `Icon(tint = …)` cấp theo token; gọi qua `painterResource`. Không thêm dependency icon, không tự viết path data. Spec mật độ lưới ở `docs/Design-system.md` mục 4.12.

Ghi chú khi thêm token mới: token phải có **tên theo vai trò** (`IconBadge`, không `Size14`), có comment nói dùng ở đâu, và cập nhật bảng tương ứng trong `docs/Design-system.md` mục 3.

---

## 8. Tài nguyên & ngôn ngữ

- Tiếng Việt là locale mặc định (`res/values/strings.xml`); tiếng Anh ở `res/values-en/`. **Thiếu một trong hai là fail review.**
- Một key = một nghĩa. Không dùng `common_generic_2`.
- Số đếm dùng `<plurals>`; ngày giờ dùng `java.time` + `DateTimeFormatter` theo locale trường (dd/MM/yyyy HH:mm); tiền `1.500.000đ`.
- MSSV, giờ, số liệu trong bảng: `MaterialTheme.typography.tabularFigures` để thẳng cột.
- Không ghép chuỗi bằng `+` để dựng câu có nghĩa: dùng placeholder `%1$d`, `%2$s`.

### 8.1. Cơ chế đổi ngôn ngữ/giao diện đã chọn (05/11/2026)

Áp dụng khi người dùng bấm hàng **Ngôn ngữ** / **Giao diện** trong `presentation/utilities/settings/`:

- Trạng thái nằm ở `domain/model/AppSettings` (`languageTag`, `themeMode`), repository là `PreferencesSettingsRepository` — **không** thêm dependency thư viện theme/ngôn ngữ nào.
- `ThemeMode.resolveDarkTheme(systemInDarkTheme)` là hàm của **enum trong domain**, không đặt ở `core/designsystem/theme/`: mục 3.1 cấm `core/designsystem` import `domain`.
- Locale áp trong `MainActivity.attachBaseContext` bằng `applyOverrideConfiguration(Configuration(...).apply { setLocale(tag) })` — chạy trước mọi Composable nên **phải đọc đồng bộ**; vì field injection của Hilt chưa chạy tại thời điểm đó, repository lấy qua `@EntryPoint` + `EntryPointAccessors.fromApplication` (`SettingsEntryPoint.kt`), không qua `@Inject` của activity.
- Đổi ngôn ngữ ⇒ ghi store trước, rồi Route áp/recreate theo cơ chế hiện có (`UtilitiesEvent.LanguageChanged`/`AuthEvent.LanguageChanged` legacy). Store là nguồn chân lý; kiểm tra khôi phục/đối soát nếu mất event theo mục 6. Thứ tự ngược lại có thể dựng lại activity với locale cũ.
- Chọn lại đúng giá trị đang bật ⇒ **không** recreate.
- `android:localeConfig="@xml/locales_config"` khai `vi` + `en` để Android 13+ hiện lựa chọn trong Settings hệ thống; thêm locale mới phải vào cả file xml lẫn `values-<locale>/`.
- Giao diện sáng/tối áp ngay qua tham số `darkTheme` của `UTHConnectTheme`, không recreate.

---

## 9. Test

| Loại | Ở đâu | Bắt buộc khi |
|---|---|---|
| Unit test ViewModel/UseCase | `app/src/test/java/…` (mirror package) | mọi module |
| Compose UI test | `app/src/androidTest/java/…` | luồng chính của module (không test mọi pixel) |
| RLS/RPC Supabase | migration và kiểm thử staging | bảng, policy hoặc RPC có thay đổi về quyền/dữ liệu |

Chuẩn viết test:

- Một test = một hành vi. Bố cục AAA, tên method backtick nói rõ kỳ vọng (`` `repository thất bại - UiState báo LoadFailed` ``).
- Test ViewModel cần `MainDispatcherRule` (`app/src/test/java/…/testing/`) vì `viewModelScope` pin `Dispatchers.Main`.
- **Fake trước mock:** repository giả là `class FakeRepository : UtilityModuleRepository` như trong `UtilitiesViewModelTest`. Chỉ dùng MockK khi đối tượng quá đắt để giả.
- Unit test phải chạy offline, không cần thiết bị, không `sleep()`. UI/integration/staging tests được dùng môi trường phù hợp; tách suite và ghi yêu cầu chạy.
- Ít nhất test hành vi success, failure, retry/refresh và loading ≠ empty khi có tải dữ liệu; form kiểm tra validation/submit/recovery theo nghiệp vụ. Không viết test trạng thái vô nghĩa chỉ để đủ số lượng.
- Không `Thread.sleep`, không đo thời gian thật, không phụ thuộc thứ tự test.

---

## 10. Comment, tài liệu nội bộ, TODO

- Comment giải thích **vì sao**, không giải thích **cái gì**. Code tự mô tả được thì xoá comment.
- KDoc bắt buộc cho: mọi public API trong `core/`, mọi file tầng trong `presentation/<module>/`, quy tắc tương phản/elevation trong token.
- Tỷ lệ: code mới phải có comment đặc tả ở các điểm dễ hiểu sai (cấm chữ trắng trên `#15BEC3`, saveState của tab, `popUpTo`) — tài liệu `docs/Design.md`/`docs/Design-system.md` là chỗ dẫn nguồn, ghi `Xem docs/Design-system.md mục 1.4`.
- `TODO(<tên>): <việc> — <issue/PR>` — không có tên người thì không được merge.
- Không commit code bị comment-out, không giữ `println`/`Log.d` tạm (dùng `Log` có tag khi thật sự cần chẩn đoán, và ghi rõ lý do).
- Mỗi folder module có `README.md` ngắn: luồng chính, ai phụ trách, màn hình nào chưa làm.

---

## 11. Lệnh kiểm tra trước khi push

```powershell
# Run from repository root.
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest '-Pkotlin.compiler.execution.strategy=in-process'
```

| Điều | Ghi chú |
|---|---|
| PowerShell dùng `;`, **không** dùng `&&` | máy nhóm chạy Windows |
| Property `-P…` phải **bọc dấu nháy đơn** | không nháy, PowerShell tách thành task name và build fail |
| `in-process` là workaround máy RAM thấp | Kotlin daemon chết với "The paging file is too small (errno 1455)"; bỏ flag khi máy đủ nhớ |
| errno 1455 cũng **giết luôn Gradle Test Executor** | triệu chứng: `:app:testDebugUnitTest FAILED` + `java.io.IOException: The pipe is being closed`, không phải lỗi test. Chạy `.\gradlew.bat --stop` rồi build lại; Hilt + KSP ăn RAM nhiều hơn trước nên đừng chạy song song với Android Studio index |
| SDK platform | kiểm tra `compileSdk` thực tế trong Gradle/version catalog (bản cũ ghi 37.1); thiếu SDK có thể fail AAR metadata/build |
| `targetSdk` vẫn 36, `minSdk` 31 | đừng đổi `targetSdk` để "sửa" lỗi build |

## 12. Checklist tự review (điền vào PR)

- [ ] Không có literal UI mới ngoài token/ngoại lệ được duyệt; grep mục 7 chỉ triage, đối chiếu code/comment/generated trước kết luận
- [ ] Screen stateless, không repository; Route là chỗ nối duy nhất bằng `hiltViewModel()`
- [ ] Module đủ trách nhiệm nền tảng, tách theo mục 3.2 khi cần; có interface repository thì thêm `data/di/<Module>DataModule.kt` **trong cây của mình**, không sửa DI module khác
- [ ] Không tạo lại `AppContainer`/`CompositionLocal` mang dependency/`ViewModelFactory`
- [ ] Route dẫn đường bằng `composable<T>`/`navigate(T)` type-safe (`@Serializable`), không chuỗi route trần; tab chọn suy ra bằng `hasRoute`, không bằng biến state riêng
- [ ] Kết quả nghiệp vụ phản ánh vào state; event legacy không trọng yếu thu theo lifecycle, có test mất/lặp event theo mục 6
- [ ] `UiState` bất biến, mặc định an toàn, loading ≠ empty khi tải, lỗi bằng enum/sealed type, không resource ID UI trong ViewModel
- [ ] Dependency đúng chiều, không import implementation nội bộ feature khác, không vòng phụ thuộc
- [ ] Chuỗi đủ cả `values/` và `values-en/`
- [ ] `@Preview` trạng thái áp dụng × light/dark, font lớn
- [ ] Test: success / failure / retry, chạy không cần mạng
- [ ] `:app:assembleDebug` + `:app:testDebugUnitTest` xanh trên máy mình
- [ ] Không đổi file nóng (`UthApp.kt`, `libs.versions.toml`, `strings.xml`, theme, `MainActivity.kt`, `UTHConnectApplication.kt`) quá mức cần thiết — thay đổi tối thiểu theo trách nhiệm; không áp giới hạn một dòng máy móc
- [ ] Đổi cấu trúc thư mục (thêm/xoá package, tầng, file chung) → đã cập nhật `docs/process/REPO_TREE.md` mục 2/3/8 trong cùng commit

---

## 13. Nợ kỹ thuật và câu hỏi còn mở (ghi nhận lịch sử; kiểm tra repo trước khi dùng)

| # | Hiện trạng | Cần quyết |
|---|---|---|
| 1 | Ghi nhận cũ: trạng thái ktlint/spotless/CI chưa rõ | kiểm tra config/task thực tế, dùng gate hiện có; thiếu thì tạo issue, không mặc định chưa bật hoặc đã bật |
| 2 | DI đã chuyển sang **Hilt** (2.60.1 + KSP (kiểm tra version catalog)): `@HiltAndroidApp` · `@AndroidEntryPoint` · `@Binds` trong `data/di/` · `@HiltViewModel` · `hiltViewModel()`. `AppContainer` và các `ViewModelFactory` đã xoá hẳn | chưa thêm `hilt-android-testing` + `kspAndroidTest` — chỉ cần khi viết Compose UI test có `HiltAndroidRule` (M1) |
| 3 | Event một lần từng chốt: `Channel` + `receiveAsFlow()`; giữ tương thích và áp dụng giới hạn state-first ở mục 6 | chỉ dùng khi hiệu ứng không trọng yếu và có contract rõ; state nghiệp vụ/điều hướng quan trọng không phụ thuộc kênh nhất thời |
| 4 | Navigation **đã chuyển type-safe**: 4 destination là `@Serializable object`, plugin serialization + `kotlinx-serialization-json` đã bật | khi module có route con kèm tham số, khai `@Serializable data class` trong `<Module>Navigation.kt` của module đó |
| 5 | `kotlinx-coroutines` dùng bản resolve qua BOM (1.9.0), chưa khai trong catalog | khai tường minh để tránh bị BOM đổi bản âm thầm |
| 6 | Icon từ `material-icons-core` đã đóng băng | thay toàn bộ bằng vector drawable hay giữ cho khung app (`docs/Design-system.md` mục 10) |
| 7 | `docs/CODING_STANDARDS.md` chưa có `docs/adr/` | ADR đầu tiên nên là quyết định #3 hoặc #4 |
| 8 | `hiltViewModel()` đã dời package sang `androidx.hilt.lifecycle.viewmodel.compose`; bản trong `hilt-navigation-compose` bị deprecated | nếu Android Studio gợi ý import cũ (navigation-compose), sửa lại import — code này chỉ dùng artifact mới |


---

## 14. Web — Next.js App Router + TypeScript + React + Refine

### 14.1. Kiến trúc feature-first, server/client boundary (MUST)

Giữ stack hiện có; kiểm tra `web/package.json`, lockfile, `tsconfig`, `next.config`, aliases và route tree trước khi chọn API. Mẫu dưới là đích trách nhiệm, có thể giữ thư mục tương đương hiện hữu; không bắt buộc di chuyển toàn bộ một lần hoặc thêm `src/` nếu repo không dùng.

```text
web/<source-root>/
├── app/                       # App Router: page/layout/loading/error/not-found/route
│   ├── (portal)/              # route group nếu phù hợp, không đổi public URL
│   └── admin/                 # admin routes và layout
├── features/<feature>/        # nghiệp vụ theo feature: auth, events, users...
│   ├── components/           # UI đặc thù
│   ├── hooks/                # state và orchestration client khi cần
│   ├── model/                # types, validation, mapping, pure domain rules
│   └── data/                 # adapter/service/query theo boundary runtime
├── components/
│   ├── ui/                   # primitive design system, không phụ thuộc feature
│   └── admin/layout/         # shell, navigation, header, drawer/account
├── providers/                # Refine auth/data provider và integration
├── lib/                      # hạ tầng shared, module server/client tách rõ
└── styles/                   # token/theme nếu repo dùng thư mục này
```

- `app` chỉ composition/routing, metadata, error/loading boundaries, auth orchestration; feature không import `app` hoặc implementation của feature khác. `components/ui` không biết RBAC, API hay route nghiệp vụ. Không barrel export kéo module server vào client. Ưu tiên explicit public entry points khi cần; tránh circular imports.
- Server Component là mặc định ở App Router; `"use client"` ở boundary thấp nhất cần hook/event/browser API hoặc provider Refine, không thêm toàn cây. Không ép Refine hooks vào Server Component; giữ admin client boundary cần thiết. Module bí mật/server-only không được import trực tiếp hay gián tiếp từ client. Dùng bảo vệ `server-only` nếu dependency/version hỗ trợ, có build/test import boundary.
- Luồng đọc/mutation: route/UI → hook hoặc server entry point → service/data provider/DAL → API/DB; dữ liệu đi ngược về UI qua model/DTO. UI không chứa query SQL, secret, role policy tự chế. Client Supabase có thể dùng user session/public key theo policy, không cần tự dựng proxy cho mọi query nếu RLS đã phù hợp. Mọi thao tác đặc quyền thực thi tại server đáng tin cậy/RPC có authz; test direct access.
- Tái dùng `authProvider` / `dataProvider` Refine hiện hữu và query/cache của chúng; không thêm fetch wrapper, Redux/Zustand, query client thứ hai hoặc repository pass-through trùng chức năng. Cache theo resource, filter, pagination, identity; invalidate/reset đúng khi mutation, đổi role hoặc logout; không cache chung response riêng tư.
- State phân biệt server state, URL state (filter/sort/page có thể chia sẻ), form state, UI local state. Không duplicate nguồn state; computed value tính từ nguồn, không đồng bộ bằng useEffect vô cớ. Effect chỉ đồng bộ external system, có cleanup, cancellation/stale response protection.
- Validate dữ liệu ngoài boundary ở runtime bằng schema/validator đã có; TypeScript không thay runtime validation. Mapping lỗi → mã có nghĩa + UI copy; không hiển thị raw exception hay PII. Hợp đồng API dùng types rõ ràng, không leak secret DTO.

### 14.2. Admin shell và access control

`AdminLayout` chịu composition shell, guard và slots. Tách `AdminHeader`, `AdminNavigation`, `AdminSidebar`, `AdminMobileDrawer`, `AdminAccountMenu` nếu có trách nhiệm riêng; config `admin-navigation.ts` chứa route/icon/label/capability. Desktop/mobile dùng cùng config và active-route logic. Không copy hai bộ menu/role filter. Định nghĩa capability map ở nơi policy hiện tại sở hữu; không hardcode quyền trái spec. `AdminGuard` chỉ UX/route gate, không thay policy backend; đọc/ghi/export luôn có permission + ownership phía tin cậy. Không mở route mới hay cấp thêm quyền trong refactor shell. Xóa tuyên bố audit/RLS chưa chứng minh khỏi UI, không xóa audit thật.

### 14.3. TypeScript/React coding rules

- MUST `strict` theo tsconfig chuẩn dự án; không introduce `any`, `@ts-ignore`, non-null assertion hoặc cast để bỏ qua lỗi (ngoại lệ interop hẹp, comment + test). Dùng discriminated unions cho state loại trừ; exhaustive checks. Không dùng array index làm key khi reorder/filter.
- PascalCase cho component/type, camelCase cho function/hook/variable, hook `useX`; route filenames theo Next conventions, file service/model theo naming repo. CSS theo semantic token, không inline hex/px tùy tiện; Tailwind utility có trong scale chuẩn được phép. Không đổi theme/font/token ngoài scope.
- Ưu tiên semantic HTML và component có sẵn; dùng button cho action, link cho navigation, form label thật; không thêm role/aria thừa. Không dùng div clickable thay button; không render HTML không tin cậy nếu chưa sanitize theo policy. Form không submit trùng; lỗi field/server, giữ draft khi hợp lệ, xử lý loading/empty/error/403/404; không nuốt error hoặc giả success.
- File mềm ≤ 250–300 dòng và function mềm ≤ 40–60 dòng là tín hiệu review (không tính generated code); xét complexity, cohesion, testability trước khi tách. Không tạo wrapper/helper chỉ đổi tên props. Import boundary, type safety, ownership và kiểm thử quan trọng hơn số dòng.
- Không đọc/ghi `window`/`document` lúc server render; không random/date phụ thuộc timezone trong render gây hydration mismatch. Không disable SSR/hydration warning để che bug. Format locale và timezone theo spec, ngày ISO ở data boundary, số tiền/ID không parse từ text hiển thị.

### 14.4. Web security, accessibility, performance

- Server authn/authz cho resource/action, validate input và hạn chế field trả về; cookie/session theo threat model, chống CSRF đối với mutation dựa cookie khi áp dụng, kiểm tra origin/callback redirect allowlist. Không tin client role, query params, `NEXT_PUBLIC_*` secret; dùng HTTPS, không log OTP/token/PII.
- Phân trang/filter/sort phía data source cho dataset lớn; query có giới hạn và order ổn định; kiểm tra N+1, index/migration theo evidence. Không tải toàn bộ người dùng rồi lọc client. Không dùng optimistic UI cho thao tác nhạy cảm nếu không rollback/đối soát được.
- Error/loading boundaries phù hợp phiên bản router; không render protected children trước khi quyền được xác nhận. Tránh hydration/client bundle không cần thiết, ưu tiên lazy loading phù hợp, kích thước ảnh ổn định; đo performance trước/sau trên flow thật. UX/semantic, admin data table, keyboard, responsive theo `UI-UX.md` mục 11–13.
- SEO chỉ cho public routes: metadata/title/description, canonical/sitemap theo thực tế, nội dung semantic; protected routes không index/không cache public; SEO/GEO không vượt quyền truy cập. Không thêm nội dung giả hay structured data không phản ánh nghiệp vụ.

### 14.5. Test và kiểm tra Web

Dùng toolchain và package manager được lockfile/CI xác nhận; không tự chuyển package manager hoặc thêm test framework nếu đã có. Chạy script typecheck, lint, unit/integration, build, E2E theo manifest; thiếu script quan trọng phải ghi gap, đề xuất CI gate riêng. `tsc --noEmit` chỉ khi dự án hỗ trợ trực tiếp. Test logic pure/schema/policy, hook/provider ở boundary, route/mutation, keyboard/drawer/focus, bảng/filter/pagination và role-denial trên API, không chỉ snapshot. Dùng browser automation/a11y scanner hiện có; automated scanner không thay manual keyboard/screen-reader. Ghi command, exit code, scope, môi trường.

---

## 15. Quality gates chung (MUST trước merge trong phạm vi thay đổi)

| Gate | Evidence tối thiểu |
|---|---|
| Architecture | Tree/diff đúng owner; import boundary acyclic; không duplicate state/logic, SDK leak, lớp rỗng; `REPO_TREE.md` cập nhật nếu đổi cây |
| Correctness | Happy path + failure + retry/cancellation khi áp dụng; regression test có assertion behavior, không chỉ mock call; không disable test/lint |
| Android | Discover Gradle tasks, assemble/compile, unit test, detekt/spotless/lint khi có; Compose test cho auth/navigation/critical flow, release/R8 smoke cho thay đổi ảnh hưởng release |
| Web | Script lint/typecheck/build/test đã khai báo, browser smoke/E2E theo risk; mobile/desktop, 403/direct request, accessibility |
| Data/security | Kiểm tra policy, RPC, migration trên staging/test DB cho thay đổi liên quan; test deny/allow theo role/ownership, concurrency/idempotency khi có; rollback/forward-fix plan |
| UI | `Design-system.md` token + `UI-UX.md` gates; screenshot/preview thực tế và báo môi trường; không giả ảnh test |
| Performance | Baseline trước/sau khi thay đổi đường nóng; Android Macrobenchmark/release khi phù hợp; Web lab/field phân biệt, không suy ra số liệu chưa đo |

Phân loại `PASS / FAIL / BLOCKED / NOT APPLICABLE` theo evidence. Fail mới do thay đổi phải sửa; lỗi có sẵn ghi riêng và owner xử lý; gate bắt buộc bị BLOCKED không được gọi là GO/production-ready (ngoại lệ quy trình được phê duyệt và ghi rõ risk, không miễn authz/secret/data loss). Không giảm R8/strict/lint/test coverage để qua gate. CI kiểm tra lint/format/import boundary bằng công cụ sẵn có; nếu chưa có, review thủ công có bằng chứng và lập issue bổ sung tự động hóa. Không tự khẳng định đã bật CI.

## 16. Quy trình refactor và AI coding

1. Đọc đúng các nguồn chân lý theo `Design.md`, AGENTS/rules hiện hữu, Git status/diff, tree, manifest/lockfile; audit symbol/references trước khi sửa. Không đoán API, dùng tài liệu chính thức theo version hoặc Context7 khi có; tool không có thì ghi giới hạn.
2. Chốt scope/AC, boundary, dữ liệu nhạy cảm, owner và file cần sửa; dùng tìm kiếm symbol có mục tiêu, không nạp lại cả repo. Giữ working tree người dùng, không reset/force push/xóa untracked.
3. Refactor cơ học trước: move/rename package/import/test, kiểm tra compile, rồi mới thay behavior/layout trong thay đổi tách biệt nếu phù hợp. Không đổi public routes/auth semantics/schema chỉ để đẹp cây. Xóa code cũ khi xác minh không còn caller.
4. Implement minimal diff, tái dùng component/SDK, test failure/negative case. Không thêm dependency/framework, nâng version, sửa palette hoặc mở quyền ngoài scope nếu chưa được duyệt. Không tạo bánh xe mới khi có giải pháp đã kiểm chứng.
5. Chạy gates mục 15, cập nhật tài liệu đúng owner, đưa bằng chứng, diff summary, issue còn lại và rollback; không tự commit/push/merge ngoài quyền được giao. Không khai hoàn thành nếu chỉ đọc code hoặc chỉ viết plan.

### 16.1. Nguồn kỹ thuật (tham chiếu, không tự nâng version)

- [Android architecture recommendations](https://developer.android.com/topic/architecture/recommendations), [Architecture guide](https://developer.android.com/topic/architecture), [UI events](https://developer.android.com/topic/architecture/ui-layer/events).
- [Next.js 14 project structure](https://nextjs.org/docs/14/getting-started/project-structure), [composition patterns](https://nextjs.org/docs/14/app/building-your-application/rendering/composition-patterns), [authentication guide](https://nextjs.org/docs/app/guides/authentication) (API theo version cài đặt).
- [OWASP authorization](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html), [WCAG 2.2](https://www.w3.org/TR/WCAG22/), [WAI-ARIA APG](https://www.w3.org/WAI/ARIA/apg/).

# Startup Liquid Logo Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the `MainActivity` startup `CircularProgressIndicator` with a rising-liquid wave animation inside the existing UTH Connect vector logo (`ic_uth_connect_logo.xml`), respecting early exit, >1s full-hold ripple, reduced motion, and unchanged background.

**Architecture:** Add a reusable Compose component `UthStartupLiquidLogo` using `CompositingStrategy.Offscreen`, `BlendMode.DstIn` (rising wave mask), and `BlendMode.SrcAtop` (top-edge shimmer band) over `painterResource(R.drawable.ic_uth_connect_logo)`, backed by pure Kotlin wave math helpers. Extract `StartupGateContent` inside `MainActivity.kt` so both runtime and Compose UI tests share the exact availability switching logic without altering `RemoteConfigGateCoordinator`.

**Tech Stack:** Kotlin 2.4.21, Jetpack Compose (BOM 2026.09.00, Material 3 1.5.0), Android `minSdk 31`, JUnit 4, `androidx.compose.ui.test.junit4`, Detekt, Spotless.

**Spec:** [2026-12-22-startup-liquid-logo-design.md](../specs/2026-12-22-startup-liquid-logo-design.md)

## Global Constraints
- Background outside the logo must remain unchanged (no extra background color/Surface on the loading container).
- Rise duration ~1 second (`1000ms`), exiting immediately on early result and skipping completely when `availability != null` on frame 1.
- When still loading past 1s, logo remains 100% full with a subtle rippling highlight band near the top edge, strictly inside logo strokes.
- When animations are disabled (`!ValueAnimator.areAnimatorsEnabled()`), render static full logo with no `Animatable` or `rememberInfiniteTransition`.
- Keep all `.dp`, duration, and opacity constants in `UthDimens`.
- Preserve unrelated working-tree changes (`BackgroundPreference.kt`, `core/designsystem/background/` tests).
- Required verification gates: `./gradlew detekt spotlessCheck`, `./gradlew :app:testDebugUnitTest` (plus compile check for `androidTest`).

## Review Focus
- `fillFraction` clamped outside `[0f, 1f]` must never under-fill at `1f` or leak pixels at `0f`.
- Zero or tiny canvas size (`width <= 0f || height <= 0f`) must return safely without divide-by-zero or NaN coordinates.
- When `animationsEnabled = false`, no infinite animation ticks occur and the logo renders at full opacity immediately.
- When `availability` changes from `null` to `AVAILABLE`/`MAINTENANCE`/`UPDATE_REQUIRED` before 1000ms, the liquid logo leaves composition immediately without waiting for `animateTo` to finish.
- Top-edge shimmer ribbon must use `BlendMode.SrcAtop` inside the `CompositingStrategy.Offscreen` layer so no highlight leaks onto the background or the `evenOdd` logo cutout.

---

### Task 1: Add Design Tokens & Pure Liquid Wave Math (TDD)

**Files:**
- Modify: `app/src/main/java/com/giathinh/uthconnect/core/designsystem/theme/Dimens.kt`
- Create: `app/src/main/java/com/giathinh/uthconnect/core/designsystem/component/UthStartupLiquidLogo.kt`
- Test: `app/src/test/java/com/giathinh/uthconnect/core/designsystem/component/UthStartupLiquidLogoMathTest.kt`

**Interfaces:**
- Produces:
  - `UthDimens.Size.StartupLogoWidth: Dp = 96.dp`
  - `UthDimens.Motion.StartupLogoFillMillis = 1000`
  - `UthDimens.Motion.StartupLogoWaveCycleMillis = 1400`
  - `UthDimens.Motion.StartupLogoShimmerCycleMillis = 1800`
  - `UthDimens.Opacity.StartupLogoSilhouette = 0.16f`
  - `UthDimens.Opacity.StartupLogoShimmerBase = 0.12f`
  - `UthDimens.Opacity.StartupLogoShimmerPeak = 0.45f`
  - `internal fun calculateWaterLevelY(height: Float, fillFraction: Float, waveAmplitude: Float): Float`
  - `internal fun calculateWaveCrestY(x: Float, width: Float, waterLevelY: Float, waveAmplitude: Float, phaseRadians: Float): Float`
  - `internal fun calculateShimmerCenterX(width: Float, bandWidth: Float, shimmerPhase: Float): Float`
  - `internal fun calculateShimmerAlpha(fillFraction: Float): Float`

- [ ] **Step 1: Write failing unit tests in `UthStartupLiquidLogoMathTest.kt`**
  - Verify `calculateWaterLevelY` places the surface at `height + amp` at `0f`, `-amp` at `1f`, clamps values `< 0f` and `> 1f`, and handles `height <= 0f`.
  - Verify `calculateWaveCrestY` stays within `[waterLevelY - amp, waterLevelY + amp]`, varies with phase/x, and returns `waterLevelY` when `width <= 0f` (no NaN).
  - Verify `calculateShimmerCenterX` sweeps smoothly from `-bandWidth` to `width + bandWidth` as `shimmerPhase` goes `0f..1f`.
  - Verify `calculateShimmerAlpha` is `0f` during early/mid rise (`0f`, `0.5f`, `0.85f`), ramps smoothly between `0.85f` and `1f`, and equals `1f` at `>= 1f`.
- [ ] **Step 2: Run unit test to confirm it fails**
  - Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.giathinh.uthconnect.core.designsystem.component.UthStartupLiquidLogoMathTest"`
  - Expected: compilation error (missing functions).
- [ ] **Step 3: Add `UthDimens` tokens and implement `UthStartupLiquidLogo.kt`**
  - Implement the 4 pure math helpers with clamping and `<= 0f` guards.
  - Implement `@Composable internal fun UthStartupLiquidLogo(modifier: Modifier = Modifier, animationsEnabled: Boolean = ValueAnimator.areAnimatorsEnabled())`:
    - Size uses `UthDimens.Size.StartupLogoWidth` and `aspectRatio(243f / 211f)`.
    - Semantics: `clearAndSetSemantics { contentDescription = stringResource(R.string.common_loading) }` and `testTag("startup_liquid_logo")` (or constant exposed internally for `androidTest`).
    - When `!animationsEnabled`: draw `logoPainter` statically at `alpha = 1f` and return without creating `Animatable` or `rememberInfiniteTransition`.
    - When `animationsEnabled`: run `Animatable(0f)` to `1f` in `StartupLogoFillMillis` with `FastOutSlowInEasing`, plus `rememberInfiniteTransition` driving `wavePhaseRadians` (`0f..2π`) and `shimmerPhase` (`0f..1f`).
    - Draw faint silhouette (`StartupLogoSilhouette`) outside the offscreen layer.
    - Draw full-color `logoPainter` inside a `CompositingStrategy.Offscreen` layer; while `fillFraction < 1f`, apply cached `wavePath` with `BlendMode.DstIn`; when `shimmerAlpha > 0f`, apply cached top-edge undulating `shimmerRibbonPath` with `Brush.linearGradient` and `BlendMode.SrcAtop`.
- [ ] **Step 4: Run unit tests to verify pass**
  - Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.giathinh.uthconnect.core.designsystem.component.UthStartupLiquidLogoMathTest"`
  - Expected: PASS.

### Task 2: Wire `StartupGateContent` in `MainActivity.kt` & Add Compose UI Tests

**Files:**
- Modify: `app/src/main/java/com/giathinh/uthconnect/MainActivity.kt`
- Test: `app/src/androidTest/java/com/giathinh/uthconnect/StartupGateUiTest.kt`

**Interfaces:**
- Consumes: `UthStartupLiquidLogo`, `RemoteGateUiState`, `AppAvailability`, `AvailabilityScreen`
- Produces: `@Composable internal fun StartupGateContent(gateUiState: RemoteGateUiState, onRetry: () -> Unit, availableContent: @Composable () -> Unit, modifier: Modifier = Modifier, animationsEnabled: Boolean = ValueAnimator.areAnimatorsEnabled())`

- [ ] **Step 1: Update `MainActivity.kt` to extract `StartupGateContent` using `UthStartupLiquidLogo`**
  - Replace `CircularProgressIndicator()` inside `null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center)` with `UthStartupLiquidLogo(animationsEnabled = animationsEnabled)`.
  - Keep zero extra background fill on the `Box`.
  - Keep `AVAILABLE` and `else -> AvailabilityScreen(...)` branches identical in behavior.
- [ ] **Step 2: Write Compose UI tests in `StartupGateUiTest.kt`**
  - Use `createComposeRule()` with `mainClock.autoAdvance = false`.
  - Test frame-1 `AVAILABLE`, `MAINTENANCE`, and `UPDATE_REQUIRED` skip `UthStartupLiquidLogo`.
  - Test fast load (`null` -> `AVAILABLE` at `300ms`) shows loader at `0ms`, swaps to `availableContent` immediately at `300ms` without waiting for `1000ms`.
  - Test slow load (`null` past `1000ms` to `1600ms`) keeps logo visible and full with shimmering phase (`stateDescription` or dedicated semantics? Verify exact `StartupLiquidLogoState` semantics!), then exits immediately on result (`MAINTENANCE`, `UPDATE_REQUIRED`, `AVAILABLE`).
  - Test `animationsEnabled = false` immediately renders static logo (`stateDescription` = static/full) without motion.
- [ ] **Step 3: Compile & run verification gates**
  - Run: `.\gradlew.bat detekt spotlessCheck :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin`
  - If an emulator/device is attached, run `connectedDebugAndroidTest` for `StartupGateUiTest`; otherwise explicitly report it as not run due to no device.

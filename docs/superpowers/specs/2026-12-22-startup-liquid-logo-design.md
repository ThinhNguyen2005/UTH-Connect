# Startup Liquid Logo Design

**Date:** 2026-12-22
**Scope:** Small change (Android launch loading state in `MainActivity`)
**Status:** Approved

## Intent & Why
Replace the generic `CircularProgressIndicator` shown while `MainActivity` waits for the initial app availability check with a branded rising-liquid animation inside the existing UTH Connect teal (`#029E95`) and orange (`#FCA606`) vector logo.

## Goals
- Fill the existing `R.drawable.ic_uth_connect_logo` vector (`243x211`) from bottom to top over ~1 second (`1000ms`) with a gentle undulating wave crest while waiting (`gateUiState.availability == null`).
- Keep the background outside the logo completely unchanged (no added `Surface`/background fill).
- Exit immediately without waiting for the 1-second fill to finish as soon as `availability != null`, and skip the effect completely if `availability` is already non-null on the first frame.
- If still loading past 1 second, hold the logo 100% full and continue a subtle rippling bright highlight band near the top edge, strictly clipped inside the logo strokes.
- When system animations are disabled (`!ValueAnimator.areAnimatorsEnabled()`), render the full static vector logo with zero infinite animation or frame loops.
- Preserve accessibility semantics (`R.string.common_loading`).

## Non-Goals & Anti-Goals
- Do not change `RemoteConfigGateCoordinator`, `SavedGate`, or fail-open/fast-path startup timing.
- Do not add new dependencies, duplicate SVG `pathData` strings into Kotlin, or introduce AGSL shaders.
- Do not modify existing unrelated working-tree changes (`BackgroundPreference.kt`, `core/designsystem/background/` tests).

## Approaches Considered
1. **Offscreen vector masking with `BlendMode.DstIn` + `BlendMode.SrcAtop` (Selected):** Renders `painterResource(R.drawable.ic_uth_connect_logo)` directly into a `CompositingStrategy.Offscreen` layer, masks rising water below a cached sine wave `Path` using `BlendMode.DstIn`, and composites the top-edge shimmer ribbon using `BlendMode.SrcAtop`. Preserves multi-color paths and the `evenOdd` cutout automatically with zero SVG duplication.
2. **Duplicated `Path` strings in Kotlin:** Duplicates 3 SVG path definitions (`evenOdd` + `nonZero`) from XML; drifts if branding updates. Rejected.
3. **AGSL `RuntimeShader`:** Overkill for a 1-second masked wave + highlight ribbon and harder to maintain/test on JVM/low-end hardware. Rejected.

## Key Design Decisions (Builder Calls)
- **Unfilled silhouette:** Draw a faint (`0.16f` alpha) static logo behind the rising layer so the UTH Connect mark reads immediately while filling.
- **Dimensions & tokens:** Define all sizing, timing, and opacity constants in `UthDimens` (`StartupLogoWidth = 96.dp`, `StartupLogoFillMillis = 1000`, `StartupLogoWaveCycleMillis = 1400`, `StartupLogoShimmerCycleMillis = 1800`, and related opacity tokens).
- **Semantics & testability:** Reuse `R.string.common_loading` for `contentDescription`. Extract `StartupGateContent(...)` in `MainActivity.kt` so `androidTest` exercises the exact gate switch with deterministic `mainClock` control and an `animationsEnabled` parameter defaulting to `ValueAnimator.areAnimatorsEnabled()`.
- **Pure wave math:** Keep `calculateWaterLevelY`, `calculateWaveCrestY`, `calculateShimmerCenterX`, and `calculateShimmerAlpha` pure JVM functions in `UthStartupLiquidLogo.kt` for fast unit testing.

## What's Left to Verification
- Unit tests for pure liquid/wave/shimmer geometry and timing bounds.
- Compose UI tests (`androidTest`) for frame-1 non-null skip, fast load (<1s), slow load (>1s), maintenance, force update, and animations-disabled static fallback.
- Required repository gates: `./gradlew detekt spotlessCheck` and `./gradlew :app:testDebugUnitTest`.
- Note: On devices where Firebase is unconfigured or `SavedGate` resolves from `SharedPreferences` within a few milliseconds, `availability == null` ends early by design.

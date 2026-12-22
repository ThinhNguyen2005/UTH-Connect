# Full-Screen Startup Splash & Screen Transition Design

**Date:** 2026-12-22
**Scope:** Android cold launch splash overlay and screen-to-screen transitions (`MainActivity`, `UthApp`, `AuthRoute`)
**Status:** Approved (Option A)

## Intent & Why
Replace the isolated 96dp liquid logo with a full-screen choreographed splash inspired by the provided reference video (`Good_Air_Animated_Splash_Screen__Mobile_App_Onboarding_Intro.mp4`), rendered in UTH Connect's own teal palette and transitioning smoothly across `MainActivity` → `AuthRoute` → `Home` / `AvailabilityScreen`.

## Choreography (~1.4s total on fast cold launch)
1. **0ms – 460ms:** Full-screen atmospheric vertical gradient (`UthNavy` → `UthNavyLight` → `UthTealBrand` → `UthNavyContainerLight` → `UthBackgroundLight`) sweeps softly down from the top over a white base (no dark flash on frame 0).
2. **160ms – 620ms:** Centered white `ic_uth_connect_logo` fades, scales (`0.82 -> 1.0`), and glides upward into place over the AA-contrast deep teal upper band.
3. **420ms – 820ms:** `"UTH Connect"` wordmark (`R.string.app_name`) fades and slides upward beneath the logo.
4. **980ms+ (holding if still loading):** Ambient slow vertical gradient breathing runs only until both `gateUiState.availability != null` and (when `AVAILABLE`) `!isAuthRestoring`.
5. **440ms exit:** Logo + wordmark glide upward (`-112.dp`) and fade out as the gradient dissolves upward to reveal the already-mounted destination screen underneath, then the overlay leaves composition cleanly.

## Screen-to-Screen Transitions
- `StartupGateContent`: `AnimatedContent` with `uthScreenTransitionSpec` (fade + subtle vertical slide, `SizeTransform(clip = false)`) across `AVAILABLE` / `MAINTENANCE` / `UPDATE_REQUIRED`.
- `AuthRoute`: `AnimatedContent(targetState = state.student != null)` with the same `uthScreenTransitionSpec`, keeping `AuthWave`/`FallingBackground` steady behind the transition.
- **Skip / Reduced Motion:** Skipped immediately when `!ValueAnimator.areAnimatorsEnabled()` or `savedInstanceState != null` (rotation/language switch).

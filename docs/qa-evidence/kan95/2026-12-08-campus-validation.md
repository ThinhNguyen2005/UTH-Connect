# KAN-95: exact-address correction validation

Date: 2026-12-08 (Asia/Bangkok). Code commit: 7b085a6a. Base: f21d61a9.

The correction restores all three address strings exactly as requested in the original acceptance criteria. UtilitiesSubScreensTest asserts each string, including punctuation. No Maps/Dialer behavior or UI layout is changed in this correction.

| Requirement | Static evidence | Runtime acceptance |
|---|---|---|
| Campuses route | UtilitiesRoute branches on UtilityModuleId.CAMPUSES and opens CampusesScreen | Device NOT RUN |
| Three exact addresses | CampusesUiState.kt, UtilitiesSubScreensTest.kt | 636 unit tests PASS, 0 failure/error/skip |
| Directions | CampusesScreen.kt:52 uses geo:0,0?q= plus Uri.encode(address), Google Maps package, fallback with ActivityNotFoundException handling | Maps launch/screenshot NOT RUN |
| Hotline | CampusesScreen.kt:71 uses ACTION_DIAL and tel:, catches ActivityNotFoundException; no ACTION_CALL/CALL_PHONE | Dialer launch/screenshot NOT RUN |
| Design system | Existing CampusesScreen uses core.designsystem; this diff changes only data and tests | Visual review NOT RUN |

## Official address evidence and administrative names

The [official 2024 admissions PDF](https://tuyensinh.ut.edu.vn/wp-content/uploads/2024/07/THONG-TIN-TUYEN-SINH_UTH.pdf) and [official ERP contact page](https://erp.ut.edu.vn/contactus) support the historical street/ward names used by the original task. The [current admissions website](https://tuyensinh.ut.edu.vn/) footer checked on 08/12 uses the newer wards Thanh My Tay for Vo Oanh and Trung My Tay for To Ky; An Khanh remains for campus 2. Therefore these exact Jira strings must not be described as the latest administrative address labels. The owner should decide whether to revise the acceptance criteria in a separate correction. This change follows the expressly requested strings.

## Checks

Gradle with JBR 21: :app:detekt :app:spotlessCheck :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease. Detekt, Spotless and 636 unit tests PASS (0 failure/error/skip). assembleDebug PASS. The first combined invocation failed at hiltJavaCompileRelease with OutOfMemoryError: Metaspace under a 512 MB cap. Retrying only assembleRelease with 1024 MB Metaspace and one worker passed: BUILD SUCCESSFUL in 9m 57s, exit 0, 55 tasks (38 executed, 17 up-to-date). No source or repository JVM setting was changed. Release lintVital also passed; this is not a full lint run.
Committed diff --check: PASS. Device Maps/Dialer checks: NOT RUN (ADB found no device on 08/12). Android lint not rerun in this address correction. Existing Jira Done status is preserved; no ticket is reopened and no runtime PASS is fabricated.

## Local artifact hashes

- app/build/outputs/apk/debug/app-debug.apk: SHA-256 `17c031e7e4ab091b6fad644f6985b51e20072fc57e09cc723ada345c6c009aae`.
- app/build/outputs/apk/release/app-release-unsigned.apk: SHA-256 `d0a2f5681a064404d36e577c948becc347b87d22cce318524a62fef6e248086d`.

These are local build artifacts, not proof of Maps/Dialer execution or Firebase-enabled signed CI release acceptance.

# KAN-102: Release Firebase guard validation

Date: 2026-12-08 (Asia/Bangkok). Base f21d61a9; initial code commit 8b577918.

## Change and regression found

Release preReleaseBuild rejects missing app/google-services.json with an actionable injection error. Local Debug still warns and omits Google Services/Crashlytics plugins when config is absent. During actual Gradle testing the original guard captured the Kotlin Gradle script in doFirst, causing a second configuration-cache serialization failure. Capture the java.io.File in a task-local value before doFirst; no new dependency, workflow change, version behavior or Analytics change is needed.

| Check | Result | Evidence / limit |
|---|---|---|
| Missing-config Release, initial implementation | FAIL regression found | Correct missing-config error plus unexpected script-object serialization failure |
| Missing-config Release after fix | PASS negative case | preReleaseBuild exits 1 with the intended missing-config message only; configuration cache entry stored |
| No-config Debug gates | PASS | Detekt and Spotless passed; 636 unit tests, 0 failures/errors/skips. The first build was deliberately interrupted before APK completion to reduce memory contention. Resumed assembleDebug passed in 2m23s, exit 0, 42 tasks (12 executed, 30 up-to-date), with config confirmed absent. |
| Firebase injection validator | PASS | Python unittest: 5 tests, OK; Disk full output is an intentionally mocked error |
| Valid-config Release | PASS | Real config project/package matched; preReleaseBuild, processReleaseGoogleServices and assembleRelease passed in 10m9s, exit 0, all 59 tasks executed; configuration cache stored. APK metadata asserts applicationId com.giathinh.uthconnect, versionCode 267, versionName 1.0.267. Temporary copy removed; original preserved. |
| CI behavior | Static PASS; new-branch CI NOT RUN | PR validation runs debug/tests only; trusted release on main push/manual injects before Gradle |
| Dynamic version / Analytics | Preserved | Existing appVersionCode/appVersionName providers unchanged; firebase-analytics remains under BOM |
| Console UID / role / Remote Config runtime | NOT RUN / BLOCKED | No authorized Firebase session or QA device; no crash or shared-template mutation |

## Existing implementation evidence (not changed by this patch)

- CrashIdentity.kt:9-10 sets userId and user_role; SupabaseAuthRepository.kt passes client.userId and profile.role.name at login and restored-profile paths, SupabaseRestClient.kt:282-285 clears identity on signOut (CrashIdentity.clear sets both values to empty strings). Runtime Supabase UID in Console remains unverified.
- MainActivity.kt:229-235 defaults force_update_min_version to 1.0.0, maintenance_mode to false, then fetchAndActivate. BuildConfig.VERSION_NAME is used for gate resolution. Existing KDoc explains cached blocking state is retained when fetch fails.
- AppAvailability.kt:49-54 uses 3600 seconds for normal Release fetch, 0 for debug or user-initiated retry. This existing manual-retry behavior is recorded explicitly, not silently claimed to be an unconditional 3600-second Release policy.
- app/build.gradle.kts:146/150 retains Firebase BOM and Analytics without separate Analytics version; manifest selects UTHConnectApplication.

No Google Services config or key is committed or printed. No shared Git history is rewritten. Local unsigned Release build cannot prove signed trusted-CI APK or Firebase service acceptance.

## Administrator follow-up (plan only, not executed)

Restrict the Google Cloud API key to the Android package and approved signing SHA-1 fingerprints. Assess App Check support/enforcement and key rotation with the Firebase administrator. Removing the current tracked file does not erase shared commit 1c31aeb0. Any future historical purge needs a fresh clone, coordinated `git filter-repo --path app/google-services.json --invert-paths`, an administrator-approved repository-wide migration plan and fresh clones for all teammates. No such rewrite, force push, key rotation or console policy change is performed here.

## Current CI contract (preserved)

Secret names only: GOOGLE_SERVICES_JSON, ANDROID_KEYSTORE_BASE64, ANDROID_KEYSTORE_PASSWORD, ANDROID_KEY_ALIAS, ANDROID_KEY_PASSWORD, GOOGLE_WEB_CLIENT_ID, SUPABASE_URL, SUPABASE_PUBLISHABLE_KEY. Repository variable: FIREBASE_PROJECT_ID. No values were printed or changed.

The merged main workflow currently passes GOOGLE_SERVICES_JSON directly to json.loads; it expects JSON text, not base64. The earlier base64 proposal is therefore not the current CI contract. This scoped fail-fast correction preserves the working workflow/secret format rather than silently changing deployment inputs. Any later format migration needs coordinated secret and workflow updates. Together with the existing user-initiated Remote Config retry interval noted above, this is explicitly not a claim of 100% compliance with every older implementation proposal.

## Commands and artifact evidence

Release command: gradlew.bat :app:preReleaseBuild :app:processReleaseGoogleServices :app:assembleRelease -x :app:uploadCrashlyticsMappingFileRelease --no-daemon --max-workers=1 -PappVersionCode=267 -PappVersionName=1.0.267 -Dorg.gradle.jvmargs="-Xmx1536m -XX:MaxMetaspaceSize=1024m" -Pkotlin.compiler.execution.strategy=in-process --console=plain.

Mapping upload was deliberately NOT RUN to avoid publishing local build telemetry to Firebase. It is not a lint/test bypass. lintVitalRelease passed as part of Release; full lint was NOT RUN in this scoped correction. No signing secrets were used locally; the Release APK is unsigned.

- app/build/outputs/apk/debug/app-debug.apk: SHA-256 `0eb5dbbce19cd93a26395421c0698130d13a1417b87ef4c4d64fa303d37a0151`.
- app/build/outputs/apk/release/app-release-unsigned.apk: SHA-256 `66a66da332f68ef4fba9172d61725311c7b795182838eebe993c4a0452f8bdfc`.

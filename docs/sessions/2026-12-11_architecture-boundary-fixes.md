# Architecture Boundary Fixes — Session Handover

## 1. Context & Diff Overview

- Auth email-link handling now crosses domain use cases and repository contracts instead of calling the Supabase client from presentation code.
- Event check-in and QR issuance/self-check-in logic are represented by domain use cases; their tests and the scanner/events ViewModel tests were updated.
- Compose annotations were removed from domain Reel models/resolver types. `REPO_TREE.md` records the resulting ownership and structure changes.
- `GIT_WORKFLOW.md` records the observed PR targets into `main` (#182 and #184) and the existing `origin/develop` ref; develop's current role and PR target remain unconfirmed.

## 2. Results & Test/Detekt Status

- Android gate: **PASS** — 799 unit tests; `detekt`, `spotlessCheck`, `assembleDebug`, and `compileDebugAndroidTestKotlin` passed.
- Xiaomi `.debug` installation: **success**.
- Google sign-in UI flow: **pending**. Debug opened an existing signed-in session. Waiting for user direction before signing out `.debug` to test the flow.
- Email/password live test: **not run**.

## 3. Lessons Learned

- Keep provider token verification behind domain use cases so deep-link parsing does not depend on Supabase data-layer types.
- Keep Compose runtime annotations out of domain models; UI stability concerns belong at the presentation boundary.
- A successful debug install does not establish that the interactive sign-in flow was exercised.

## 4. Technical Debt / `shortcut:` ledger

- No new `shortcut:` markers were recorded in the reviewed diff.
- Live Google sign-in and email/password verification remain outstanding as listed above.

## 5. Next Steps

1. After user direction on signing out `.debug`, exercise the Google sign-in UI flow and record the result.
2. Run the email/password live test and record its result.

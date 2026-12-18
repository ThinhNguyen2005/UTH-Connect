# Performance Benchmark Results — 500-Listing Book Marketplace Dataset

- **Dataset Size:** `500` synthetic `public.book_listings` records (representative lengths & JSON structure).
- **Production DB Untouched:** `bvxilfcctwmgmrwrncvd` (`row_count = 7`) was NOT mutated or loaded with synthetic rows.
- **Measurement Discipline:** Every numeric table below separates **Measured (Local Harness)** from **Estimated (Cloud RTT Projections)**. Unmeasured client hardware metrics are explicitly disclosed.

---

## 1. Web Pilot Benchmark (`scripts/benchmark_book_cache_500.mjs`)

- **Command:** `node scripts/benchmark_book_cache_500.mjs`
- **Workload:** Cold page load + duplicate mount observer + 2 non-structural title edits + revisit within stale window (`30s`) + 1 explicit refresh.
- **Runtime:** Node.js v26 + `@tanstack/react-query@^4.36.1` (`QueryClient`, `QueryObserver`) + `sessionCacheCoordinator.ts`.

| Metric (Section 8) | Before (`origin/main`) | After (`P03` + `P04`) | Delta / Reduction | Classification |
| :--- | :---: | :---: | :---: | :--- |
| **HTTP requests / workload** | `7` | `4` | **`-42.9%`** | Measured (Local) |
| **Database rows transferred** | `2,502` | `52` | **`-97.9%`** | Measured (Local) |
| **Network JSON payload size** | `1,112,045 B` (`~1.06 MiB`) | `23,108 B` (`~22.6 KiB`) | **`-97.9%`** | Measured (Local) |
| **Cache hit rate** | `0%` (`0.00`) | `67%` (`0.67`) | **`+67 pp`** | Measured (Local) |
| **Time to visible content (local CPU+cache)** | `1.808 ms` | `3.949 ms` | `+2.141 ms` overhead of QueryObserver async microtask locally | Measured (Local, 0 ms RTT) |
| **Mutation-to-UI latency (per edit)** | `1.321 ms` | `1.042 ms` | **`-21.1%`** locally | Measured (Local) |
| **Refresh latency** | `0.779 ms` | `0.511 ms` | **`-34.4%`** (25 rows vs 500) | Measured (Local) |
| **In-memory cache payload retained** | `222,397 B` (`~217 KiB`) | `11,089 B` (`~10.8 KiB`) | **`-95.0%`** | Measured (Local JSON byte size) |
| **Duplicate requests (concurrent mounts)** | `1` | `0` | **`-100%`** | Measured (Local) |
| **List state/render emissions** | `5` | `5` | Parity (`key={item.id}`, page bounded `25` DOM cards vs `500`) | Measured (`listRenderEmissions`; DOM repaint time *Not Measured*) |
| **Realtime subscription overhead** | `0` | `0` | `0` connections/RLS checks | Measured (`0` subscriptions in `P03`) |

### Estimated Cloud RTT Impact (Explicitly Labeled Estimate — Supabase `eu-central-1` ~80–160 ms RTT + serialization)
- Eliminating `3` redundant round-trips (`2` full-table reloads after 2 edits + `1` duplicate mount) + dropping `1.09 MiB` payload transfer is **estimated** to save **`~240–480 ms` of cumulative network wait time** per 2-edit + revisit flow on typical Vietnam -> EU HTTPS RTT, and eliminates rendering `500` `<BookListingCard>` DOM nodes down to **`25`**. *(Actual mobile 4G/Wi-Fi telemetry must be measured in Staging.)*

---

## 2. Android Pilot Benchmark (`BookListingCacheBenchmarkTest.kt`)

- **Command:** `.\gradlew.bat :app:testDebugUnitTest --tests "com.giathinh.uthconnect.data.repository.BookListingCacheBenchmarkTest"`
- **Workload:** Cold load + duplicate concurrent observer (`awaitAll`) + 1 `saveListing` title edit + 1 `updateStatus(SOLD)` toggle + cache read (`observeListings().first()`).
- **Runtime:** JVM unit test against real `SupabaseBookListingRepository` + `BookListingCacheStore` + fake `SupabaseRestClient`.

| Metric (Section 8) | Before (Full-Table Reload Baseline) | After (`P02` + `P04`) | Delta / Reduction | Classification |
| :--- | :---: | :---: | :---: | :--- |
| **HTTP requests / workload** | `6` (`2` cold GET + `2` PATCH + `2` reload GET) | `3` (`1` single-flight GET + `2` PATCH) | **`-50.0%`** | Measured (JVM) vs Baseline model |
| **Database rows transferred** | `2,002` (`4 * 500 + 2`) | `28` (`26` keyset probe + `2` PATCH returns) | **`-98.6%`** | Measured (JVM) vs Baseline model |
| **Network JSON payload size (After)** | `~800+ KiB` (*Estimated from 2,000 rows*) | `20,116 B` (`~19.6 KiB`) | **`~97.5%` lower (Est. vs Meas.)** | After **Measured**; Before **Estimated** |
| **Time to visible content (local JVM)** | Not separately timed in JVM baseline | `29.1971 ms` | Includes Coroutine dispatcher init + JSON parse | Measured (JVM, 0 ms RTT) |
| **Mutation-to-UI latency (avg per edit)** | Not separately timed in JVM baseline | `2.39885 ms` | Direct in-memory `Mutex` + `StateFlow` patch | Measured (JVM, 0 ms RTT) |
| **Cached entities retained in memory** | `500` items on initial load | `25` items (page 1 slice) | **`-95.0%`** initial memory items | Measured (JVM) |
| **Duplicate requests (concurrent cold load)** | `1` duplicate GET | `0` (`singleFlightPage` shared `CompletableDeferred`) | **`-100%`** | Measured (JVM) |
| **Realtime subscription overhead** | `0` | `0` | `0` channels | Measured |

---

## 3. Unmeasured Runtime Metrics (Honest Gaps)
- **Live Jetpack Compose GPU frame / recomposition counts (`LayoutInspector` / Macrobenchmark)** on a physical Android device were **NOT RUN** in this workspace (headless Gradle JVM only). Key stability (`items(..., key = { it.id })`, `rememberLazyGridState()`) and `showSkeleton` guard (`isLoading && !hasSnapshot`) were verified structurally and via `ViewModel` / `compileDebugAndroidTestKotlin`.
- **Android Heap MB (`adb dumpsys meminfo`) & Browser JS Heap (`performance.memory` / DevTools)** under 500 rendered UI cards were **NOT RUN** against a live browser/device process.

# P05 — Performance Verification & 500-Listing Benchmark

- **Status:** `VERIFIED (MEASURED LOCAL NODE & ANDROID JVM HARNESSES)`
- **Detailed Telemetry & Raw Outputs:** [BENCHMARK_RESULTS.md](../BENCHMARK_RESULTS.md)

## 1. Scope
Establish reproducible before-and-after measurements across a synthetic `500`-listing dataset (`public.book_listings` schema) covering HTTP requests, rows transferred, JSON payload size, cache hit rate, latencies, retained cache bytes, duplicate-request suppression, emission/render counts, and Realtime overhead (`0`), without touching production database `bvxilfcctwmgmrwrncvd`.

## 2. Reproducible Commands & Measured Summary
1. **Web (`node scripts/benchmark_book_cache_500.mjs`):**
   - `httpRequests`: `7` -> `4` (**`-42.9%`**)
   - `rowsTransferred`: `2,502` -> `52` (**`-97.9%`**)
   - `payloadBytes`: `1,112,045 B` -> `23,108 B` (**`-97.9%`**)
   - `retainedBytes`: `222,397 B` -> `11,089 B` (**`-95.0%`**)
   - `cacheHitRate`: `0%` -> `67%` | `duplicateRequests`: `1` -> `0` | `mutationLatencyMs`: `1.321 ms` -> `1.042 ms` | `refreshLatencyMs`: `0.779 ms` -> `0.511 ms`
2. **Android (`.\gradlew.bat :app:testDebugUnitTest --tests "com.giathinh.uthconnect.data.repository.BookListingCacheBenchmarkTest"`):**
   - `afterRequests = 3` (vs `6` baseline), `afterRows = 28` (vs `2,002` baseline, **`-98.6%`**), `afterPayloadBytes = 20,116 B`, `cachedItems = 25` (page 1 vs `500`), `ttvMs = 29.1971 ms`, `mutationAvgMs = 2.39885 ms`.

## 3. Acceptance Criteria Check
- Editing 2 out of 500 non-filter listings triggers `0` full-table reloads (`<= 2` rows transferred via mutation responses): **PASS**.
- Initial feed loads bounded `25`-row page instead of `500` rows: **PASS**.
- Measured results separated cleanly from cloud RTT estimates and unmeasured device profiler metrics: **PASS** (see [BENCHMARK_RESULTS.md](../BENCHMARK_RESULTS.md)).

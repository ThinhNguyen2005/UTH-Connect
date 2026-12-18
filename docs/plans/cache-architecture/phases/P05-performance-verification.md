# P05 — Performance Verification & 500-Listing Benchmark

## 1. Scope
Establish reproducible before-and-after measurements across a representative `500+` listing dataset for all required telemetry dimensions (Section 8) without extrapolating unmeasured figures.

## 2. Dependencies
- `P01`, `P02`, `P03`, `P04` completed.
- Isolated local benchmark harness (PGlite / local synthetic HTTP transport / React Query observer instrumentation) — zero benchmark writes on production DB `bvxilfcctwmgmrwrncvd`.

## 3. Affected Files (Planned)
- `docs/plans/cache-architecture/BENCHMARK_RESULTS.md` (raw reproducible measurements vs. clearly labeled estimates)
- Synthetic benchmark script(s) under `web/` or `scripts/` + Android unit timing harness

## 4. Risks
- Measuring against `7` production rows would hide payload, sort, and O(N) re-render bottlenecks; `500+` synthetic rows are mandatory.
- Mixing real measurements with estimates violates strict verification discipline.

## 5. Implementation Steps
1. Seed an isolated `500`-listing dataset (`book_listings` shape) locally.
2. Measure **Before** (`origin/main` @ `c456af7e`) vs **After** (`P02` + `P03` + `P04`) for:
   - HTTP requests per action (edit title, toggle status, delete, paginate, switch tab)
   - Database rows transferred
   - Network payload bytes
   - Cache hit rate (same-session revisits, remounts, and 2-row delta checks)
   - Time to visible content, mutation-to-UI latency, refresh latency
   - In-memory cache footprint & eviction bounds
   - Duplicate requests on rapid Save/Refresh double-taps
   - Compose recomposition counts / React render counts
   - Realtime overhead (`0` unless enabled in `P06`)
3. Record exact scripts, hardware/runtime environment, measured outputs, and separate clearly any estimated cloud RTT projections.

## 6. Acceptance Criteria
- Editing 2 out of 500 listings (non-filter fields) achieves `0` full-table reloads (`<= 2` rows transferred via mutation responses instead of `2 * 500 = 1000` rows).
- Initial feed renders paginated slice (`25` rows) instead of all `500` rows.
- Every metric in Section 8 has either a reproducible measurement or explicit environment note.

## 7. Test Cases
- Reproducible Node & JVM benchmark runs executed locally with output logs archived.

## 8. Rollback Strategy
Benchmark scripts/docs are non-runtime; safe to add/remove cleanly.

## 9. Verification Evidence
- *NOT RUN — awaiting `P02`–`P04`.*

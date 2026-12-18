const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");
const React = require("react");
const { renderToStaticMarkup } = require("react-dom/server");

function loadTs(relativePath, mocks = {}) {
  const src = fs.readFileSync(path.join(__dirname, relativePath), "utf8");
  const code = ts.transpileModule(src, {
    compilerOptions: {
      module: ts.ModuleKind.CommonJS,
      target: ts.ScriptTarget.ES2022,
      jsx: ts.JsxEmit.React,
      esModuleInterop: true,
    },
  }).outputText;
  const mod = { exports: {} };
  function mockRequire(id) {
    if (Object.hasOwn(mocks, id)) return mocks[id];
    return require(id);
  }
  new Function("require", "module", "exports", code)(mockRequire, mod, mod.exports);
  return mod.exports;
}

const VALID_LISTING_ID = "3f2504e0-4f89-41d3-9a0c-0305e82c3301";
const SECOND_LISTING_ID = "7a112233-4455-4677-8899-aabbccddeeff";
const ADMIN_USER_ID = "d11a7f7e-62f5-48d4-a6e5-b8bc3f8dc950";
const SUPABASE_ORIGIN = "https://uthdemo.supabase.co";

function makeSampleListing(overrides = {}) {
  return {
    id: VALID_LISTING_ID,
    title: "Phòng trọ gần CS1 Võ Oanh",
    type: "ROOM_FOR_RENT",
    campus: "CS1_QUANG_TRUNG",
    monthly_rent_vnd: 2500000,
    deposit_vnd: 2500000,
    area_m2: 20,
    available_slots: 1,
    gender_preference: "ANY",
    utilities_included: false,
    electricity_price: "3.500đ/kWh",
    water_price: "100.000đ/người",
    service_fee: null,
    schedule_note: "Giờ giấc tự do",
    address_label: "Hẻm 69 Võ Oanh, Bình Thạnh",
    description: "Phòng sạch sẽ, có gác lửng, wifi mạnh, cách UTH 5 phút đi bộ.",
    amenities: ["MEZZANINE", "HIGH_SPEED_WIFI"],
    images: [`${SUPABASE_ORIGIN}/storage/v1/object/public/housing-images/room-1.jpg`],
    status: "PENDING",
    report_count: 0,
    updated_at: "2026-12-18T03:00:00Z",
    ...overrides,
  };
}

function makeAnswers(overrides = {}) {
  return {
    scam_or_broker: { type: "noul", noul: 0.002, confidence: 0.998 },
    sensitive_document_exposure: { type: "noul", noul: 0, confidence: 1 },
    insufficient_or_unclear_info: { type: "noul", noul: 0.05, confidence: 0.95 },
    image_text_mismatch: { type: "noul", noul: 0.04, confidence: 0.96 },
    inappropriate_or_off_topic: { type: "noul", noul: 0.01, confidence: 0.99 },
    overall_risk: { type: "score", score: 0.1, confidence: 0.94 },
    ...overrides,
  };
}

function createServiceBundle() {
  const configMod = loadTs("src/features/moderation-triage/config.ts");
  const modelMod = loadTs("src/features/moderation-triage/model.ts");
  const housingImagesMod = loadTs("src/utils/housingImages.ts");
  const cacheMod = loadTs("src/features/moderation-triage/cache.ts", {
    "./model": modelMod,
  });
  const serviceMod = loadTs("src/features/moderation-triage/service.ts", {
    "@google/genai": { GoogleGenAI: class {} },
    "@/utils/housingImages": housingImagesMod,
    "./config": configMod,
    "./model": modelMod,
  });
  return { configMod, modelMod, cacheMod, serviceMod };
}

function routeHarness({
  auth = { status: "authenticated", user: { id: ADMIN_USER_ID } },
  role = "admin",
  apiKey = "test-gemini-api-key-1234567890",
  body = { listingId: VALID_LISTING_ID },
  query = "",
  rawJsonError = false,
  listing = makeSampleListing(),
  cachedRow = null,
  cachedBatchRows = [],
  triageTableError = null,
  triageError = null,
} = {}) {
  let profileReads = 0;
  let listingReads = 0;
  let triageCalls = 0;
  let cacheReads = 0;
  let cacheWrites = 0;
  const { configMod, modelMod, cacheMod, serviceMod } = createServiceBundle();
  cacheMod.clearMemoryTriageCache();

  const route = loadTs("src/app/api/admin/moderation/triage/route.ts", {
    "next/server": {
      NextResponse: {
        json(resBody, init = {}) {
          return { body: resBody, status: init.status ?? 200, headers: init.headers ?? {} };
        },
      },
    },
    "@/features/moderation-triage/cache": cacheMod,
    "@/features/moderation-triage/config": {
      isValidListingId: configMod.isValidListingId,
      readModerationTriageConfig() {
        return {
          apiKey,
          model: "gemini-decision-2",
          summaryModel: "gemini-3.5-flash-lite",
          supabaseUrl: SUPABASE_ORIGIN,
        };
      },
    },
    "@/features/moderation-triage/service": {
      SAFE_HOUSING_SELECT_COLUMNS: serviceMod.SAFE_HOUSING_SELECT_COLUMNS,
      classifyGeminiError: serviceMod.classifyGeminiError,
      async triageHousingListing(params) {
        triageCalls += 1;
        if (triageError) throw triageError;
        return modelMod.buildModerationTriageResult({
          listingId: params.listing.id,
          listingUpdatedAt: params.listing.updated_at,
          model: params.config.model,
          answers: makeAnswers(),
          analyzedImageCount: 1,
          totalImageCount: 1,
          skippedImageCount: 0,
          reportsAnalyzedCount: params.reports.length,
          inputTokens: 120,
          now: new Date("2026-12-18T03:55:00Z"),
        });
      },
    },
    "@/utils/supabase-server": {
      async getServerAuthContext() {
        return {
          ...auth,
          client: {
            from(table) {
              if (table === "profiles") {
                return {
                  select(columns) {
                    assert.equal(columns, "role");
                    return {
                      eq(column, value) {
                        assert.equal(column, "id");
                        assert.equal(value, auth.user.id);
                        return {
                          async maybeSingle() {
                            profileReads += 1;
                            return { data: { role }, error: null };
                          },
                        };
                      },
                    };
                  },
                };
              }
              if (table === "housing_posts") {
                return {
                  select(columns) {
                    assert.equal(columns, serviceMod.SAFE_HOUSING_SELECT_COLUMNS);
                    return {
                      eq(column, value) {
                        assert.equal(column, "id");
                        assert.equal(value, VALID_LISTING_ID);
                        return {
                          async maybeSingle() {
                            listingReads += 1;
                            return { data: listing, error: null };
                          },
                        };
                      },
                    };
                  },
                };
              }
              if (table === "housing_moderation_triage") {
                return {
                  select() {
                    return {
                      eq() {
                        return {
                          async maybeSingle() {
                            cacheReads += 1;
                            if (triageTableError) return { data: null, error: triageTableError };
                            return { data: cachedRow, error: null };
                          },
                        };
                      },
                      async in() {
                        cacheReads += 1;
                        if (triageTableError) return { data: null, error: triageTableError };
                        return { data: cachedBatchRows, error: null };
                      },
                    };
                  },
                  async upsert() {
                    cacheWrites += 1;
                    if (triageTableError) return { error: triageTableError };
                    return { error: null };
                  },
                };
              }
              throw new Error(`Unexpected table ${table}`);
            },
            async rpc() {
              return { data: [], error: null };
            },
          },
        };
      },
    },
  });

  return {
    async get(overrideQuery = query) {
      const req = {
        nextUrl: { searchParams: new URLSearchParams(overrideQuery) },
      };
      const res = await route.GET(req);
      return { res, profileReads, cacheReads };
    },
    async post(overrideBody = body) {
      const req = {
        async json() {
          if (rawJsonError) throw new SyntaxError("Unexpected token");
          return overrideBody;
        },
      };
      const res = await route.POST(req);
      return { res, profileReads, listingReads, triageCalls, cacheReads, cacheWrites };
    },
  };
}

test("route denies guests with 401 before touching profiles, listings, or Gemini", async () => {
  const harness = routeHarness({ auth: { status: "guest", user: null } });
  const postRes = await harness.post();
  assert.equal(postRes.res.status, 401);
  assert.equal(postRes.res.body.error, "UNAUTHENTICATED");
  assert.equal(postRes.profileReads, 0);
  assert.equal(postRes.listingReads, 0);
  assert.equal(postRes.triageCalls, 0);

  const getRes = await harness.get(`ids=${VALID_LISTING_ID}`);
  assert.equal(getRes.res.status, 401);
});

test("route denies non-admin roles with 403 before reading listings or calling Gemini", async () => {
  for (const deniedRole of ["student", "organizer", "lecturer"]) {
    const harness = routeHarness({ role: deniedRole });
    const postRes = await harness.post();
    assert.equal(postRes.res.status, 403);
    assert.equal(postRes.res.body.error, "FORBIDDEN");
    assert.equal(postRes.profileReads, 1);
    assert.equal(postRes.listingReads, 0);
    assert.equal(postRes.triageCalls, 0);

    const getRes = await harness.get(`ids=${VALID_LISTING_ID}`);
    assert.equal(getRes.res.status, 403);
  }
});

test("route returns 503 AI_NOT_CONFIGURED when GEMINI_API_KEY is absent for admin on POST", async () => {
  const { res, listingReads, triageCalls } = await routeHarness({ apiKey: null }).post();
  assert.equal(res.status, 503);
  assert.equal(res.body.error, "AI_NOT_CONFIGURED");
  assert.equal(listingReads, 0);
  assert.equal(triageCalls, 0);
});

test("route validates listingId (400) and missing listing (404)", async () => {
  const badId = await routeHarness({ body: { listingId: "not-a-uuid" } }).post();
  assert.equal(badId.res.status, 400);
  assert.equal(badId.res.body.error, "INVALID_LISTING_ID");

  const badJson = await routeHarness({ rawJsonError: true }).post();
  assert.equal(badJson.res.status, 400);

  const badGetIds = await routeHarness().get("ids=bad,123");
  assert.equal(badGetIds.res.status, 400);
  assert.equal(badGetIds.res.body.error, "INVALID_LISTING_IDS");

  const missing = await routeHarness({ listing: null }).post();
  assert.equal(missing.res.status, 404);
  assert.equal(missing.res.body.error, "LISTING_NOT_FOUND");
  assert.equal(missing.triageCalls, 0);
});

test("route returns 200 with private no-store headers and maps 429 cleanly without leaking raw provider errors", async () => {
  const ok = await routeHarness().post();
  assert.equal(ok.res.status, 200);
  assert.equal(ok.res.body.recommendation, "likely_safe");
  assert.equal(ok.res.body.storage, "supabase");
  assert.equal(ok.res.body.cached, false);
  assert.equal(ok.cacheWrites, 1);
  assert.equal(ok.res.headers["Cache-Control"], "private, no-store, max-age=0");
  assert.equal(ok.res.headers["X-Content-Type-Options"], "nosniff");

  const rateLimited = await routeHarness({
    triageError: Object.assign(new Error("SECRET_INTERNAL_TRACE sk-1234"), { status: 429 }),
  }).post();
  assert.equal(rateLimited.res.status, 429);
  assert.deepEqual(rateLimited.res.body, { error: "AI_RATE_LIMITED" });
});

test("GET and POST triage routes read Supabase cache, refresh when stale or forced, and fall back to memory when table missing", async () => {
  const { modelMod } = createServiceBundle();
  const sample = modelMod.buildModerationTriageResult({
    listingId: VALID_LISTING_ID,
    listingUpdatedAt: "2026-12-18T03:00:00+00:00",
    model: "gemini-decision-2",
    answers: makeAnswers(),
    analyzedImageCount: 1,
    totalImageCount: 1,
    skippedImageCount: 0,
    reportsAnalyzedCount: 0,
    inputTokens: 100,
  });
  const dbRow = modelMod.toTriageDbRow(sample);

  const batchHarness = routeHarness({ cachedBatchRows: [dbRow] });
  const batchRes = await batchHarness.get(`ids=${VALID_LISTING_ID},${SECOND_LISTING_ID}`);
  assert.equal(batchRes.res.status, 200);
  assert.equal(batchRes.res.body.storage, "supabase");
  assert.equal(batchRes.res.body.items[VALID_LISTING_ID].recommendation, "likely_safe");

  const cacheHitHarness = routeHarness({ cachedRow: dbRow });
  const hitRes = await cacheHitHarness.post({ listingId: VALID_LISTING_ID, force: false });
  assert.equal(hitRes.res.status, 200);
  assert.equal(hitRes.res.body.cached, true);
  assert.equal(hitRes.res.body.storage, "supabase");
  assert.equal(hitRes.triageCalls, 0);

  const forcedRes = await cacheHitHarness.post({ listingId: VALID_LISTING_ID, force: true });
  assert.equal(forcedRes.res.status, 200);
  assert.equal(forcedRes.res.body.cached, false);
  assert.equal(forcedRes.triageCalls, 1);

  const staleHarness = routeHarness({
    cachedRow: { ...dbRow, listing_updated_at: "2026-12-17T00:00:00Z" },
  });
  const staleRes = await staleHarness.post({ listingId: VALID_LISTING_ID });
  assert.equal(staleRes.res.status, 200);
  assert.equal(staleRes.res.body.cached, false);
  assert.equal(staleRes.triageCalls, 1);

  const missingTableHarness = routeHarness({
    triageTableError: { code: "PGRST205", message: "Could not find housing_moderation_triage in schema cache" },
  });
  const firstFallback = await missingTableHarness.post({ listingId: VALID_LISTING_ID });
  assert.equal(firstFallback.res.status, 200);
  assert.equal(firstFallback.res.body.storage, "memory_fallback");
  assert.equal(firstFallback.triageCalls, 1);

  const secondFallback = await missingTableHarness.post({ listingId: VALID_LISTING_ID });
  assert.equal(secondFallback.res.status, 200);
  assert.equal(secondFallback.res.body.cached, true);
  assert.equal(secondFallback.res.body.storage, "memory_fallback");
  assert.equal(secondFallback.triageCalls, 1);
});

test("triageHousingListing uses Gemini Decision 2 only without Flash-Lite text summary", async () => {
  const { serviceMod } = createServiceBundle();
  const config = {
    apiKey: "test-gemini-api-key-1234567890",
    model: "gemini-decision-2",
    summaryModel: "gemini-3.5-flash-lite",
    supabaseUrl: SUPABASE_ORIGIN,
  };
  const listing = makeSampleListing({ images: [] });

  const result = await serviceMod.triageHousingListing({
    listing,
    reports: [],
    config,
    decisionRunner: async (req) => {
      assert.equal(req.model, "gemini-decision-2");
      return {
        answers: makeAnswers({
          scam_or_broker: { type: "noul", noul: 0.88, confidence: 0.88 },
          overall_risk: { type: "score", score: 1.8, confidence: 0.9 },
        }),
        usage: { total_input_tokens: 110 },
      };
    },
  });

  assert.equal(result.model, "gemini-decision-2");
  assert.equal(result.summaryModel, null);
  assert.equal(result.summary, null);
  assert.deepEqual(result.reviewPoints, []);
  assert.equal(result.recommendation, "likely_reject");
  assert.match(result.suggestedRejectionReason, /Tin chưa đạt yêu cầu kiểm duyệt/);
});

test("sanitizeListingForTriage strips all PII fields and filters non-Supabase or cross-origin images", () => {
  const { serviceMod } = createServiceBundle();

  const dirtyListing = {
    ...makeSampleListing(),
    contact_phone: "0912345678",
    contact_zalo_url: "https://zalo.me/0912345678",
    host_name: "Nguyen Van A",
    host_student_id: "2251120001",
    author_id: "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa",
    profiles: { display_name: "Nguyen Van A", email: "2251120001@ut.edu.vn" },
    images: [
      `${SUPABASE_ORIGIN}/storage/v1/object/public/housing-images/room-1.jpg`,
      "https://evil.example.com/ssrf.png",
      "https://otherproject.supabase.co/storage/v1/object/public/housing-images/room-2.jpg",
      `${SUPABASE_ORIGIN}/storage/v1/object/public/housing-images/../secrets.jpg`,
    ],
  };

  const sanitized = serviceMod.sanitizeListingForTriage(
    dirtyListing,
    [{ reason: "Nghi ngờ môi giới" }],
    SUPABASE_ORIGIN,
  );

  assert.doesNotMatch(sanitized.payloadJson, /0912345678/);
  assert.doesNotMatch(sanitized.payloadJson, /Nguyen Van A/);
  assert.doesNotMatch(sanitized.payloadJson, /2251120001/);
  assert.doesNotMatch(sanitized.payloadJson, /ut\.edu\.vn/);
  assert.doesNotMatch(sanitized.payloadJson, /contact_phone|host_name|host_student_id|author_id/);
  assert.deepEqual(sanitized.candidateImageUrls, [
    `${SUPABASE_ORIGIN}/storage/v1/object/public/housing-images/room-1.jpg`,
  ]);
  assert.equal(sanitized.totalImageCount, 4);
  assert.equal(sanitized.preSkippedImageCount, 3);
  assert.equal(sanitized.reportsAnalyzedCount, 1);
});

test("detectImageMime and loadSafeListingImages validate magic bytes, cap at 4 images, and reject redirects or oversized payloads", async () => {
  const { serviceMod } = createServiceBundle();

  const jpegBytes = Uint8Array.from([0xff, 0xd8, 0xff, 0xe0, 0x00, 0x10]);
  const pngBytes = Uint8Array.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0x00]);
  const webpBytes = Uint8Array.from([
    0x52, 0x49, 0x46, 0x46, 0x24, 0x00, 0x00, 0x00, 0x57, 0x45, 0x42, 0x50,
  ]);
  const htmlBytes = new TextEncoder().encode("<html>not an image</html>");

  assert.equal(serviceMod.detectImageMime(jpegBytes), "image/jpeg");
  assert.equal(serviceMod.detectImageMime(pngBytes), "image/png");
  assert.equal(serviceMod.detectImageMime(webpBytes), "image/webp");
  assert.equal(serviceMod.detectImageMime(htmlBytes), null);

  const urls = [
    `${SUPABASE_ORIGIN}/storage/v1/object/public/housing-images/1.jpg`,
    `${SUPABASE_ORIGIN}/storage/v1/object/public/housing-images/2-redirect.jpg`,
    `${SUPABASE_ORIGIN}/storage/v1/object/public/housing-images/3-html.jpg`,
    `${SUPABASE_ORIGIN}/storage/v1/object/public/housing-images/4-huge.jpg`,
    `${SUPABASE_ORIGIN}/storage/v1/object/public/housing-images/5-overflow.jpg`,
  ];

  const fakeFetcher = async (url, init) => {
    assert.equal(init.redirect, "manual");
    if (url.endsWith("1.jpg")) {
      return new Response(pngBytes, { status: 200 });
    }
    if (url.endsWith("2-redirect.jpg")) {
      return {
        ok: false,
        redirected: true,
        status: 302,
        headers: new Headers(),
      };
    }
    if (url.endsWith("3-html.jpg")) {
      return new Response(htmlBytes, { status: 200 });
    }
    if (url.endsWith("4-huge.jpg")) {
      return new Response(new Uint8Array(10), {
        status: 200,
        headers: { "content-length": String(serviceMod.MAX_IMAGE_BYTES + 1) },
      });
    }
    throw new Error("Should not fetch 5th overflow URL");
  };

  const loaded = await serviceMod.loadSafeListingImages(urls, fakeFetcher);
  assert.equal(loaded.images.length, 1);
  assert.equal(loaded.images[0].mime_type, "image/png");
  assert.equal(loaded.skippedCount, 4);
});

test("buildModerationTriageResult supports Decision 2 [0,1] bounds and computes likely_safe / needs_review / likely_reject", () => {
  const { modelMod } = createServiceBundle();

  const safe = modelMod.buildModerationTriageResult({
    listingId: VALID_LISTING_ID,
    model: "gemini-decision-2",
    answers: makeAnswers(),
    analyzedImageCount: 1,
    totalImageCount: 1,
    skippedImageCount: 0,
    reportsAnalyzedCount: 0,
    inputTokens: 90,
    now: new Date("2026-12-18T03:55:00Z"),
  });
  assert.equal(safe.recommendation, "likely_safe");
  assert.equal(safe.suggestedRejectionReason, null);
  assert.equal(safe.flags.every((f) => f.probability >= 0 && f.probability <= 1), true);

  const review = modelMod.buildModerationTriageResult({
    listingId: VALID_LISTING_ID,
    model: "gemini-decision-2",
    answers: makeAnswers({
      insufficient_or_unclear_info: { type: "noul", noul: 0.52, confidence: 0.52 },
      overall_risk: { type: "score", score: 0.85, confidence: 0.72 },
    }),
    analyzedImageCount: 1,
    totalImageCount: 1,
    skippedImageCount: 0,
    reportsAnalyzedCount: 0,
    inputTokens: 90,
  });
  assert.equal(review.recommendation, "needs_review");
  assert.match(review.suggestedRejectionReason, /Thiếu thông tin cơ bản/);

  const reject = modelMod.buildModerationTriageResult({
    listingId: VALID_LISTING_ID,
    model: "gemini-decision-2",
    answers: makeAnswers({
      sensitive_document_exposure: { type: "noul", noul: 0.996, confidence: 0.996 },
      overall_risk: { type: "score", score: 1.9, confidence: 0.92 },
    }),
    analyzedImageCount: 2,
    totalImageCount: 2,
    skippedImageCount: 0,
    reportsAnalyzedCount: 1,
    inputTokens: 210,
  });
  assert.equal(reject.recommendation, "likely_reject");
  assert.equal(reject.riskScore, 95);
  assert.equal(reject.flags[0].id, "sensitive_document_exposure");
  assert.equal(reject.flags[0].severity, "high");
  assert.match(reject.suggestedRejectionReason, /CCCD, thẻ sinh viên/);
});

test("Migration 20261218113000 defines admin-only RLS and cascade delete on housing_moderation_triage", () => {
  const baseSql = fs.readFileSync(
    path.join(__dirname, "../supabase/migrations/20261218113000_housing_moderation_triage.sql"),
    "utf8",
  );
  assert.match(baseSql, /create table if not exists public\.housing_moderation_triage/);
  assert.match(baseSql, /references public\.housing_posts\(id\) on delete cascade/);
  assert.match(baseSql, /enable row level security/);
  assert.match(baseSql, /public\.is_admin\(\)/);
});

test("ModerationTriagePanel renders Gemini Decision 2 tag badge without manual override buttons or Flash-Lite summary", () => {
  const modelMod = loadTs("src/features/moderation-triage/model.ts");

  function renderPanel(panelState, initialResult = null) {
    const mockReact = {
      ...React,
      useState: (init) => [
        panelState ?? (typeof init === "function" ? init() : init),
        () => {},
      ],
      useRef: (val) => ({ current: val }),
      useEffect: () => {},
    };
    const { ModerationTriagePanel } = loadTs(
      "src/features/moderation-triage/components/ModerationTriagePanel.tsx",
      {
        react: mockReact,
        "@/utils/sessionCacheCoordinator": loadTs("src/utils/sessionCacheCoordinator.ts"),
        "../model": modelMod,
      },
    );
    return renderToStaticMarkup(
      React.createElement(ModerationTriagePanel, {
        listingId: VALID_LISTING_ID,
        listingUpdatedAt: "2026-12-18T03:00:00Z",
        listingStatus: "PENDING",
        initialResult,
        onApplyRejectionReason: () => {},
      }),
    );
  }

  const idleHtml = renderPanel({ status: "idle", result: null, errorMessage: null });
  assert.match(idleHtml, /Gắn tag sơ duyệt \(Gemini Decision 2\)/);
  assert.match(idleHtml, /Chạy gắn tag AI/);
  assert.doesNotMatch(idleHtml, /Chỉnh tag kiểm duyệt/);
  assert.doesNotMatch(idleHtml, /Tóm tắt trợ lý/);

  const cachedResult = modelMod.buildModerationTriageResult({
    listingId: VALID_LISTING_ID,
    listingUpdatedAt: "2026-12-18T03:00:00Z",
    model: "gemini-decision-2",
    answers: makeAnswers({
      scam_or_broker: { type: "noul", noul: 0.91, confidence: 0.91 },
      overall_risk: { type: "score", score: 1.7, confidence: 0.88 },
    }),
    analyzedImageCount: 2,
    totalImageCount: 3,
    skippedImageCount: 1,
    reportsAnalyzedCount: 0,
    inputTokens: 180,
    cached: true,
    storage: "supabase",
  });

  const readyHtml = renderPanel(null, cachedResult);
  assert.match(readyHtml, /AI: Rủi ro cao · Cân nhắc từ chối/);
  assert.match(readyHtml, /Đã lưu cache \(Supabase\)/);
  assert.match(readyHtml, /tabular-nums/);
  assert.match(readyHtml, /85\/100/);
  assert.match(readyHtml, /2\/3 \(bỏ qua 1\)/);
  assert.match(readyHtml, /Điền lý do từ chối gợi ý/);
  assert.match(readyHtml, /Quét lại AI/);
  assert.doesNotMatch(readyHtml, /Chỉnh tag kiểm duyệt/);
  assert.doesNotMatch(readyHtml, /Tóm tắt trợ lý/);
});

test("useModerationTriageQueue caps auto background POSTs at 5 per load until runMoreBackgroundTriage is triggered", async () => {
  const { modelMod } = createServiceBundle();
  const originalFetch = global.fetch;

  function createReactHookHarness() {
    const hooks = [];
    let hookIndex = 0;
    let renderScheduled = false;
    let pendingEffects = [];
    let currentFn = null;
    let currentProps = null;
    let currentResult = null;

    function depsChanged(prevDeps, nextDeps) {
      if (!prevDeps || !nextDeps || prevDeps.length !== nextDeps.length) return true;
      for (let i = 0; i < prevDeps.length; i += 1) {
        if (!Object.is(prevDeps[i], nextDeps[i])) return true;
      }
      return false;
    }

    function renderNow() {
      renderScheduled = false;
      hookIndex = 0;
      pendingEffects = [];
      currentResult = currentFn(currentProps);
      const effectsToRun = pendingEffects;
      pendingEffects = [];
      for (const entry of effectsToRun) {
        if (typeof entry.cleanup === "function") {
          entry.cleanup();
        }
        entry.cleanup = entry.effect();
      }
    }

    function scheduleRender() {
      if (renderScheduled || !currentFn) return;
      renderScheduled = true;
      Promise.resolve().then(renderNow);
    }

    const reactMock = {
      useState(initialValue) {
        const idx = hookIndex++;
        if (!(idx in hooks)) {
          hooks[idx] = {
            kind: "state",
            value: typeof initialValue === "function" ? initialValue() : initialValue,
          };
        }
        const slot = hooks[idx];
        const setter = (next) => {
          const computed = typeof next === "function" ? next(slot.value) : next;
          if (!Object.is(slot.value, computed)) {
            slot.value = computed;
            scheduleRender();
          }
        };
        return [slot.value, setter];
      },
      useRef(initialValue) {
        const idx = hookIndex++;
        if (!(idx in hooks)) {
          hooks[idx] = { kind: "ref", box: { current: initialValue } };
        }
        return hooks[idx].box;
      },
      useMemo(factory, deps) {
        const idx = hookIndex++;
        const existing = hooks[idx];
        if (!existing || depsChanged(existing.deps, deps)) {
          hooks[idx] = { kind: "memo", value: factory(), deps };
        }
        return hooks[idx].value;
      },
      useCallback(fn, deps) {
        return reactMock.useMemo(() => fn, deps);
      },
      useEffect(effect, deps) {
        const idx = hookIndex++;
        const existing = hooks[idx];
        if (!existing) {
          const entry = { kind: "effect", deps, effect, cleanup: undefined };
          hooks[idx] = entry;
          pendingEffects.push(entry);
        } else if (depsChanged(existing.deps, deps)) {
          existing.deps = deps;
          existing.effect = effect;
          pendingEffects.push(existing);
        }
      },
    };

    async function flushAsync() {
      for (let i = 0; i < 20; i += 1) {
        await new Promise((resolve) => setTimeout(resolve, 0));
      }
    }

    return {
      reactMock,
      mount(hookFn, props) {
        currentFn = hookFn;
        currentProps = props;
        renderNow();
      },
      rerender(props) {
        currentProps = props;
        renderNow();
      },
      unmount() {
        for (const entry of hooks) {
          if (entry && entry.kind === "effect" && typeof entry.cleanup === "function") {
            entry.cleanup();
          }
        }
        hooks.length = 0;
        hookIndex = 0;
        pendingEffects = [];
        currentFn = null;
        currentProps = null;
        currentResult = null;
      },
      getResult() {
        return currentResult;
      },
      flushAsync,
    };
  }

  const getRequests = [];
  const postListingIds = [];
  const updatedAt = "2026-12-18T03:00:00Z";
  const pendingPosts = Array.from({ length: 8 }, (_, index) => ({
    id: `3f2504e0-4f89-41d3-9a0c-0305e82c330${index + 1}`,
    updated_at: updatedAt,
    status: "PENDING",
  }));

  global.fetch = async (url, init = {}) => {
    const method = (init.method || "GET").toUpperCase();
    if (method === "GET") {
      getRequests.push(String(url));
      return new Response(JSON.stringify({ items: {} }), {
        status: 200,
        headers: { "Content-Type": "application/json" },
      });
    }
    if (method === "POST") {
      const body = JSON.parse(String(init.body || "{}"));
      postListingIds.push(body.listingId);
      const result = modelMod.buildModerationTriageResult({
        listingId: body.listingId,
        listingUpdatedAt: updatedAt,
        model: "gemini-decision-2",
        answers: makeAnswers(),
        analyzedImageCount: 0,
        totalImageCount: 0,
        skippedImageCount: 0,
        reportsAnalyzedCount: 0,
        inputTokens: 42,
        cached: false,
        storage: "memory",
      });
      return new Response(JSON.stringify(result), {
        status: 200,
        headers: { "Content-Type": "application/json" },
      });
    }
    throw new Error(`Unexpected fetch method: ${method}`);
  };

  const coordinatorMod = loadTs("src/utils/sessionCacheCoordinator.ts");
  coordinatorMod.resetSessionCoordinatorForTests();
  coordinatorMod.syncSessionOwner("admin-a", "admin", { initialHydration: true, broadcast: false });

  const harness = createReactHookHarness();
  try {
    const queueMod = loadTs("src/features/moderation-triage/useModerationTriageQueue.ts", {
      react: harness.reactMock,
      "@/utils/sessionCacheCoordinator": coordinatorMod,
      "./model": modelMod,
      "./components/ModerationTriagePanel": {
        mapTriageErrorCode: (code) => code ?? "UNKNOWN",
      },
    });

    // Also verify recordTriageResult ignores mismatched explicit epoch
    const epochA = coordinatorMod.getSessionEpoch();

    assert.equal(queueMod.MAX_AUTO_TRIAGE_PER_LOAD, 5);
    harness.mount(queueMod.useModerationTriageQueue, {
      visiblePosts: pendingPosts,
      pendingPosts,
    });
    await harness.flushAsync();

    assert.equal(getRequests.length, 1);
    assert.deepEqual(
      postListingIds,
      pendingPosts.slice(0, 5).map((p) => p.id),
    );
    assert.equal(harness.getResult().uncachedPendingCount, 3);
    assert.equal(harness.getResult().backgroundRunning, false);

    // Switching visible tab posts (with same pendingPosts) must not trigger another 5-item auto batch.
    harness.rerender({
      visiblePosts: [{ id: "7a112233-4455-4677-8899-aabbccddeeff", updated_at: updatedAt, status: "OPEN" }],
      pendingPosts,
    });
    await harness.flushAsync();
    assert.equal(postListingIds.length, 5);

    // Clicking "Quét thêm" processes the remaining 3 pending listings.
    harness.getResult().runMoreBackgroundTriage();
    await harness.flushAsync();

    assert.deepEqual(
      postListingIds,
      pendingPosts.map((p) => p.id),
    );
    assert.equal(harness.getResult().uncachedPendingCount, 0);
    assert.equal(Object.keys(harness.getResult().triageById).length, 8);

    // Navigating away from /admin/moderation and returning must restore all 8 cached tags immediately
    // with zero duplicate GET or POST requests.
    const getCountBeforeRemount = getRequests.length;
    harness.unmount();
    harness.mount(queueMod.useModerationTriageQueue, {
      visiblePosts: pendingPosts,
      pendingPosts,
    });
    assert.equal(Object.keys(harness.getResult().triageById).length, 8);
    await harness.flushAsync();
    assert.equal(getRequests.length, getCountBeforeRemount);
    assert.equal(postListingIds.length, 8);

    // Switching to Account B clears all Account A client triage entries immediately.
    coordinatorMod.syncSessionOwner("admin-b", "admin", { broadcast: false });
    await harness.flushAsync();
    assert.deepEqual(harness.getResult().triageById, {});

    // Late recordTriageResult passing stale epochA cannot repopulate Account B's triageById.
    harness.getResult().recordTriageResult(
      modelMod.buildModerationTriageResult({
        listingId: pendingPosts[0].id,
        listingUpdatedAt: updatedAt,
        model: "gemini-decision-2",
        answers: makeAnswers(),
        analyzedImageCount: 0,
        totalImageCount: 0,
        skippedImageCount: 0,
        reportsAnalyzedCount: 0,
        inputTokens: 10,
        cached: false,
        storage: "memory",
      }),
      epochA,
    );
    assert.deepEqual(harness.getResult().triageById, {});
  } finally {
    coordinatorMod.resetSessionCoordinatorForTests();
    harness.unmount();
    global.fetch = originalFetch;
  }
});

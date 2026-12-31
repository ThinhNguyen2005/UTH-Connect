import assert from "node:assert/strict";

const encoder = new TextEncoder();
const actorId = "00000000-0000-4000-8000-000000000141";
const secondActorId = "00000000-0000-4000-8000-000000000198";
const requestIds = [
  "00000000-0000-4000-8000-000000000142",
  "00000000-0000-4000-8000-000000000143",
  "00000000-0000-4000-8000-000000000144",
  "00000000-0000-4000-8000-000000000145",
  "00000000-0000-4000-8000-000000000146",
  "00000000-0000-4000-8000-000000000147",
  "00000000-0000-4000-8000-000000000148",
  "00000000-0000-4000-8000-000000000152",
  "00000000-0000-4000-8000-000000000153",
  "00000000-0000-4000-8000-000000000154",
  "00000000-0000-4000-8000-000000000155",
  "00000000-0000-4000-8000-000000000156",
  "00000000-0000-4000-8000-000000000157",
  "00000000-0000-4000-8000-000000000158",
  "00000000-0000-4000-8000-000000000159",
  "00000000-0000-4000-8000-000000000160",
  "00000000-0000-4000-8000-000000000161",
  "00000000-0000-4000-8000-000000000162",
  "00000000-0000-4000-8000-000000000163",
  "00000000-0000-4000-8000-000000000166",
  "00000000-0000-4000-8000-000000000167",
  "00000000-0000-4000-8000-000000000168",
  "00000000-0000-4000-8000-000000000169",
  "00000000-0000-4000-8000-000000000170",
  "00000000-0000-4000-8000-000000000171",
];
const projectUrl = "https://student-assistant.invalid";
const publishableKey = "sb_publishable_local_test_key";
const secretKey = "sb_secret_test";
const aiReservation = "00000000-0000-4000-8000-000000000149";
const room = {
  id: "00000000-0000-4000-8000-000000000150",
  status: "OPEN",
  type: "ROOM_FOR_RENT",
  campus: "CS1_QUANG_TRUNG",
  title: "Phòng thử nghiệm",
  address_label: "Võ Oanh",
  monthly_rent_vnd: 1_800_000,
  available_slots: 2,
  amenities: ["AIR_CONDITIONER"],
  created_at: "2026-12-13T00:00:00Z",
  owner_phone: "0901234567",
};
const fixtureNow = Date.now();
const hourMs = 60 * 60 * 1_000;
const event = {
  id: "00000000-0000-4000-8000-000000000151",
  status: "PUBLISHED",
  title: "Trí tuệ nhân tạo tại UTH",
  location: "Cơ sở 1",
  campus: "Cơ sở 1",
  category: "CAREER",
  start_at: new Date(fixtureNow + 2 * hourMs).toISOString(),
  end_at: new Date(fixtureNow + 4 * hourMs).toISOString(),
  registration_deadline: new Date(fixtureNow + hourMs).toISOString(),
  current_registered: 2,
  max_participants: 20,
};

function b64url(bytes: Uint8Array): string {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/=/g, "").replace(/\+/g, "-").replace(/\//g, "_");
}

function encodeJson(value: unknown): string {
  return b64url(encoder.encode(JSON.stringify(value)));
}

function tokenClaims(token: string): Record<string, unknown> {
  const payload = token.split(".")[1].replace(/-/g, "+").replace(/_/g, "/");
  return JSON.parse(atob(payload.padEnd(Math.ceil(payload.length / 4) * 4, "=")));
}

async function makeSigner(kid: string) {
  const pair = await crypto.subtle.generateKey({ name: "ECDSA", namedCurve: "P-256" }, true, ["sign", "verify"]);
  const publicJwk = await crypto.subtle.exportKey("jwk", pair.publicKey);
  return {
    publicJwk: { ...publicJwk, kid, alg: "ES256", use: "sig" },
    async token(overrides: Record<string, unknown> = {}, signingKey = pair.privateKey) {
      const now = Math.floor(Date.now() / 1000);
      const header = encodeJson({ alg: "ES256", kid, typ: "JWT" });
      const claims = encodeJson({
        iss: `${projectUrl}/auth/v1`,
        aud: "authenticated",
        role: "authenticated",
        sub: actorId,
        session_id: "local-test-session",
        is_anonymous: false,
        iat: now,
        exp: now + 300,
        ...overrides,
      });
      const content = `${header}.${claims}`;
      const signature = await crypto.subtle.sign({ name: "ECDSA", hash: "SHA-256" }, signingKey, encoder.encode(content));
      return `${content}.${b64url(new Uint8Array(signature))}`;
    },
  };
}

function setEnv(values: Record<string, string>) {
  for (const [name, value] of Object.entries(values)) Deno.env.set(name, value);
}

function makeRequest(
  token?: string,
  question = "Tìm phòng trọ",
  requestId = requestIds[0],
  groqConsent?: unknown,
  documentCitations?: boolean,
  aiAnswer?: boolean,
  context?: string,
  clarification?: boolean,
) {
  const body = { question, locale: "vi", requestId, groqConsent, context, ...(groqConsent === true ? { providerConsentVersion: 1, viettelConsent: true } : {}) };
  const url = new URL(`${projectUrl}/functions/v1/student-assistant`);
  if (documentCitations !== undefined) url.searchParams.set("documentCitations", documentCitations ? "1" : "0");
  if (aiAnswer !== undefined) url.searchParams.set("aiAnswer", aiAnswer ? "1" : "0");
  if (clarification) url.searchParams.set("tuitionClarification", "1");
  return new Request(url, {
    method: "POST",
    headers: {
      "content-type": "application/json",
      ...(token ? { authorization: `Bearer ${token}` } : {}),
    },
    body: JSON.stringify(body),
  });
}

Deno.test("student-assistant Edge auth, transport isolation, and operational seams", async () => {
  const signer = await makeSigner("local-key");
  const wrongSigner = await makeSigner("wrong-key");
  const foreignSigner = await makeSigner("foreign-project-key");
  setEnv({
    SUPABASE_URL: projectUrl,
    SUPABASE_PUBLIC_URL: projectUrl,
    SUPABASE_JWKS: JSON.stringify({ keys: [signer.publicJwk, foreignSigner.publicJwk] }),
    SUPABASE_PUBLISHABLE_KEYS: JSON.stringify({ default: publishableKey }),
    SUPABASE_SECRET_KEYS: JSON.stringify({ default: secretKey }),
    ASSISTANT_ALLOWED_USER_ID: actorId,
    ASSISTANT_SECOND_USER_ID: secondActorId,
    ASSISTANT_ENABLED: "true",
    ASSISTANT_CONTEXT_SECRET: "0123456789abcdef0123456789abcdef",
    AI_ENABLED: "false",
  });
  Deno.env.delete("ASSISTANT_PUBLIC_AUTHENTICATED_SEARCH");

  const requests: Array<{ url: string; headers: Headers; body: string }> = [];
  let limiterMode: "allow" | "deny" | "error" = "allow";
  let aiReserveMode: "allow" | "deny" | "error" = "allow";
  let aiUsed = 1;
  let embeddingReady = 0;
  let groqMode: "success" | "error500" | "error429" = "success";
  let ragRows: Array<Record<string, unknown>> = [];
  let tuitionRows: Array<Record<string, unknown>> = [];
  const inactiveUserIds = new Set<string>();
  const authFailureIds = new Set<string>();
  const originalFetch = globalThis.fetch;
  const originalWarn = console.warn;
  const originalLog = console.log;
  const originalError = console.error;
  const warnings: string[] = [];
  const consoleOutput: string[] = [];
  globalThis.fetch = async (input, init) => {
    const request = input instanceof Request ? input : new Request(input, init);
    const url = new URL(request.url);
    const headers = new Headers(request.headers);
    const body = await request.clone().text();
    requests.push({ url: request.url, headers, body });

    if (request.url === "https://api.groq.com/openai/v1/chat/completions") {
      if (groqMode === "error500") return new Response("TC289_PRIVATE_CANARY_PROVIDER_BODY", { status: 500 });
      if (groqMode === "error429") return new Response("{}", { status: 429 });
      if (body.includes('"grounded_answer_synthesis"')) {
        return Response.json({
          choices: [{
            finish_reason: "stop",
            message: {
              content: JSON.stringify({
                decision: "ANSWER",
                answerSummary: "1 tín chỉ tương đương 15 tiết lý thuyết (áp dụng K2021–K2025).",
                citedIds: ["uth-aca-002"],
                followUps: ["Điểm F+ có bắt buộc học lại không?"],
              }),
            },
          }],
        });
      }
      return Response.json({
        choices: [{ finish_reason: "stop", message: { content: JSON.stringify({ keywords: ["trí tuệ nhân tạo"] }) } }],
      });
    }
    if (request.url === "https://viettelai.vn/model-as-a-service/v1/embeddings") {
      return Response.json({
        data: [{ embedding: Array.from({ length: 128 }, (_, i) => (i === 0 ? 0.8 : 0.01)) }],
      });
    }
    if (url.origin !== projectUrl) throw new Error(`Unexpected network target: ${request.url}`);

    if (url.pathname === "/auth/v1/user") {
      const token = headers.get("authorization")?.replace(/^Bearer\s+/i, "") ?? "";
      const claims = tokenClaims(token);
      if (typeof claims.sub === "string" && authFailureIds.has(claims.sub)) throw new Error("local auth lookup failure");
      if (typeof claims.sub !== "string" || inactiveUserIds.has(claims.sub)) return Response.json({ message: "user unavailable" }, { status: 401 });
      return Response.json({ id: claims.sub, is_anonymous: claims.is_anonymous === true, app_metadata: { provider: claims.is_anonymous === true ? "anonymous" : "email" } });
    }

    if (url.pathname.endsWith("/rpc/consume_student_assistant_request")) {
      if (limiterMode === "error") return Response.json({ message: "local failure" }, { status: 500 });
      return Response.json(limiterMode === "allow");
    }
    if (url.pathname.endsWith("/rpc/reserve_student_assistant_ai_quota")) {
      if (aiReserveMode === "error") return Response.json({ message: "local failure" }, { status: 500 });
      if (aiReserveMode === "deny") return new Response("null", { status: 200 });
      return Response.json({ reservation_id: aiReservation, used_after_reserve: aiUsed });
    }
    if (url.pathname.endsWith("/rpc/finish_student_assistant_ai_quota")) return new Response(null, { status: 204 });
    if (url.pathname.endsWith("/rpc/has_uth_regulation_revision_conflict")) return Response.json(false);
    if (url.pathname.endsWith("/rpc/uth_regulation_embedding_readiness")) return Response.json(embeddingReady);
    if (url.pathname.endsWith("/rpc/consume_student_assistant_embedding_quota")) return Response.json(true);
    if (url.pathname.endsWith("/rpc/record_student_assistant_knowledge_gap")) return Response.json(true);
    if (url.pathname.endsWith("/rpc/search_uth_regulation_candidates")) return Response.json(ragRows);
    if (url.pathname === "/rest/v1/rpc/lookup_uth_tuition_rate" || url.pathname === "/rest/v1/rpc/lookup_latest_uth_tuition_rate") return Response.json(tuitionRows);
    if (url.pathname.endsWith("/housing_posts")) return Response.json([room]);
    if (url.pathname.endsWith("/events")) return Response.json([event]);
    throw new Error(`Unexpected Supabase request: ${request.url}`);
  };
  console.warn = (...args: unknown[]) => warnings.push(args.map(String).join(" "));
  console.log = (...args: unknown[]) => consoleOutput.push(args.map(String).join(" "));
  console.error = (...args: unknown[]) => consoleOutput.push(args.map(String).join(" "));

  try {
    const { default: entry, createStudentAssistantEntry } = await import("../functions/student-assistant/index.ts");
    const pilotEnvNames = ["ASSISTANT_ALLOWED_USER_ID", "ASSISTANT_SECOND_USER_ID", "ASSISTANT_ENABLED", "AI_ENABLED"];
    const pilotEnvBefore = pilotEnvNames.map((name) => Deno.env.get(name));
    const freeGroqConfig = {
        verifiedAt: new Date(Date.now() - 60_000).toISOString(),
        expiresAt: new Date(Date.now() + 60_000).toISOString(),
        quotaCap: 100,
        provider: "groq",
        model: "openai/gpt-oss-20b",
        freeOnly: true,
        maxPaidCost: 0,
        autoFailover: false,
        freeOnlyAttested: true,
        noOverageAttested: true,
        privacyApproved: true,
    } as const;
    const pilotEntry = createStudentAssistantEntry({ allowedUserIds: [actorId, secondActorId], pilot: true, freeGroq: freeGroqConfig });
    const publicPilotEntry = createStudentAssistantEntry({
      allowedUserIds: [actorId, secondActorId], pilot: true, publicAuthenticatedSearch: true, freeGroq: freeGroqConfig,
    });
    assert(pilotEnvNames.every((name, index) => Deno.env.get(name) === pilotEnvBefore[index]), "pilot factory does not mutate restricted Edge environment variables");
    assert.throws(() => createStudentAssistantEntry({ allowedUserIds: [actorId, actorId], pilot: true }), "pilot factory rejects duplicate account IDs");

    const unauthenticated = await entry.fetch(makeRequest());
    assert(unauthenticated.status === 401, `TC141 expected 401, received ${unauthenticated.status}`);
    assert(requests.length === 0, "TC141 must reject before network access");

    const expired = await signer.token({ exp: Math.floor(Date.now() / 1000) - 60 });
    const expiredResponse = await entry.fetch(makeRequest(expired));
    assert(expiredResponse.status === 401, `TC142 expected 401, received ${expiredResponse.status}`);
    assert(requests.length === 0, "TC142 must reject before network access");

    const badSignature = await wrongSigner.token();
    const badSignatureResponse = await entry.fetch(makeRequest(badSignature));
    assert(badSignatureResponse.status === 401, `TC143 expected 401, received ${badSignatureResponse.status}`);
    assert(requests.length === 0, "TC143 must reject before network access");

    const wrongIssuer = await foreignSigner.token({ iss: "https://different-project.invalid/auth/v1" });
    const wrongIssuerResponse = await entry.fetch(makeRequest(wrongIssuer));
    assert(wrongIssuerResponse.status === 401, `TC144 expected 401, received ${wrongIssuerResponse.status}`);
    assert(requests.length === 0, "TC144 must reject before network access");

    const configuredKeyWrongIssuer = await signer.token({ iss: "https://different-project.invalid/auth/v1" });
    const configuredKeyWrongIssuerResponse = await entry.fetch(makeRequest(configuredKeyWrongIssuer));
    assert(configuredKeyWrongIssuerResponse.status === 401, `TC144 configured key wrong issuer expected 401, received ${configuredKeyWrongIssuerResponse.status}`);
    assert(requests.length === 0, "TC144 configured key wrong issuer must reject before network access");

    const wrongAudience = await signer.token({ aud: "local-test-audience" });
    const wrongAudienceResponse = await entry.fetch(makeRequest(wrongAudience));
    assert(wrongAudienceResponse.status === 403, `wrong audience expected 403, received ${wrongAudienceResponse.status}`);
    assert(requests.length === 0, "wrong audience must reject before network access");

    const token = await signer.token();
    const assertDeniedBeforeTransport = async (request: Request, label: string, deniedToken = token, target = entry) => {
      const before = requests.length;
      const denied = await target.fetch(request);
      const payload = await denied.json();
      assert(denied.status === 403 && payload.code === "USER_NOT_ALLOWED", `${label} is denied with a generic response`);
      assert(!JSON.stringify(payload).includes(actorId) && !JSON.stringify(payload).includes(deniedToken), `${label} does not echo account identity or token`);
      assert(requests.length === before, `${label} is denied before quota, business, provider, or other transport`);
    };

    const thirdUserId = "00000000-0000-4000-8000-000000000199";
    const thirdUserToken = await signer.token({ sub: thirdUserId });
    await assertDeniedBeforeTransport(makeRequest(thirdUserToken), "a third authenticated account", thirdUserToken);
    Deno.env.set("ASSISTANT_PUBLIC_AUTHENTICATED_SEARCH", "true");
    await assertDeniedBeforeTransport(makeRequest(thirdUserToken, "Tìm phòng trọ", requestIds[20]), "a private pilot stays private despite the public environment flag", thirdUserToken, pilotEntry);
    Deno.env.delete("ASSISTANT_PUBLIC_AUTHENTICATED_SEARCH");

    const publicFlagBefore = Deno.env.get("ASSISTANT_PUBLIC_AUTHENTICATED_SEARCH");
    const primaryIdBefore = Deno.env.get("ASSISTANT_ALLOWED_USER_ID");
    const secondIdBefore = Deno.env.get("ASSISTANT_SECOND_USER_ID");
    Deno.env.set("ASSISTANT_PUBLIC_AUTHENTICATED_SEARCH", "true");
    Deno.env.delete("ASSISTANT_ALLOWED_USER_ID");
    Deno.env.delete("ASSISTANT_SECOND_USER_ID");
    const beforeEnvPublic = requests.length;
    const envPublic = await entry.fetch(makeRequest(thirdUserToken, "Tìm sự kiện về trí tuệ nhân tạo", requestIds[21]));
    const envPublicPayload = await envPublic.json();
    const envPublicCalls = requests.slice(beforeEnvPublic);
    assert(envPublic.status === 200 && envPublicPayload.items[0]?.id === event.id, "tracked environment opt-in permits authenticated search without configured user IDs");
    assert(envPublicCalls.some((item) => item.url.includes("consume_student_assistant_request") && JSON.parse(item.body).p_actor === thirdUserId), "environment public access still applies the actor request limiter");
    assert(envPublicCalls.some((item) => item.url.includes("/events") && item.headers.get("authorization") === `Bearer ${thirdUserToken}`), "environment public access keeps caller JWT for RLS");
    assert(!envPublicCalls.some((item) => item.url.includes("groq.com") || item.url.includes("reserve_student_assistant_ai_quota")), "environment public access without consent stays deterministic");
    Deno.env.set("ASSISTANT_ALLOWED_USER_ID", "invalid-primary-id");
    Deno.env.set("ASSISTANT_SECOND_USER_ID", secondActorId);
    const beforeMalformedPublicIds = requests.length;
    const malformedPublicIds = await entry.fetch(makeRequest(thirdUserToken, "Tìm sự kiện về trí tuệ nhân tạo", requestIds[22]));
    assert(malformedPublicIds.status === 200, "malformed optional allowlist does not disable explicitly public deterministic search");
    assert(!requests.slice(beforeMalformedPublicIds).some((item) => item.url.includes("groq.com") || item.url.includes("reserve_student_assistant_ai_quota")), "malformed allowlist grants no implicit legacy Groq consent");
    if (publicFlagBefore === undefined) Deno.env.delete("ASSISTANT_PUBLIC_AUTHENTICATED_SEARCH");
    else Deno.env.set("ASSISTANT_PUBLIC_AUTHENTICATED_SEARCH", publicFlagBefore);
    if (primaryIdBefore === undefined) Deno.env.delete("ASSISTANT_ALLOWED_USER_ID");
    else Deno.env.set("ASSISTANT_ALLOWED_USER_ID", primaryIdBefore);
    if (secondIdBefore === undefined) Deno.env.delete("ASSISTANT_SECOND_USER_ID");
    else Deno.env.set("ASSISTANT_SECOND_USER_ID", secondIdBefore);
    const anonymousToken = await signer.token({ is_anonymous: true });
    await assertDeniedBeforeTransport(makeRequest(anonymousToken), "an anonymous account", anonymousToken);
    const malformedSubjectToken = await signer.token({ sub: "malformed-user-id" });
    await assertDeniedBeforeTransport(makeRequest(malformedSubjectToken), "a malformed authenticated subject", malformedSubjectToken);
    Deno.env.set("ASSISTANT_SECOND_USER_ID", "not-a-uuid");
    await assertDeniedBeforeTransport(makeRequest(token), "a malformed second-user allowlist");
    Deno.env.set("ASSISTANT_SECOND_USER_ID", secondActorId);
    const allowedUserId = Deno.env.get("ASSISTANT_ALLOWED_USER_ID");
    Deno.env.delete("ASSISTANT_ALLOWED_USER_ID");
    await assertDeniedBeforeTransport(makeRequest(token), "an unset account allowlist");
    Deno.env.set("ASSISTANT_ALLOWED_USER_ID", "not-a-uuid");
    await assertDeniedBeforeTransport(makeRequest(token), "a malformed account allowlist");
    Deno.env.set("ASSISTANT_ALLOWED_USER_ID", allowedUserId!);

    const positive = await entry.fetch(makeRequest(token, "Tìm trọ dưới 1 triệu 9"));
    const positivePayload = await positive.json();
    assert(positive.status === 200, `authenticated request expected 200, received ${positive.status}`);
    assert(positivePayload.items.length === 1 && positivePayload.items[0].id === room.id, "TC302 AI-disabled endpoint returns the deterministic fixture row");
    assert(positivePayload.requestId === requestIds[0], "TC302 preserves the caller request ID");
    assert(!JSON.stringify(positivePayload).includes(secretKey), "response must not expose operational secrets");
    assert(!JSON.stringify(positivePayload).includes(token), "response must not echo the caller JWT");
    const counter = requests.find((item) => item.url.includes("consume_student_assistant_request") && JSON.parse(item.body).p_actor === actorId);
    const business = requests.find((item) => item.url.includes("/housing_posts"));
    assert(counter && business, "authenticated request should use the limiter and the caller-scoped query");
    assert(counter.headers.get("apikey") === secretKey, "only the limiter RPC uses the admin API key");
    assert(counter.headers.get("authorization") === `Bearer ${secretKey}`, "only the limiter RPC uses admin authorization");
    assert(new URL(business.url).searchParams.get("monthly_rent_vnd") === "lt.1900000", "spoken housing budget reaches the read-only API as an exclusive price cap");
    assert(business.headers.get("apikey") === publishableKey, "business query uses publishable API key");
    assert(business.headers.get("authorization") === `Bearer ${token}`, "business query forwards caller JWT for RLS");
    assert(!requests.some((item) => item.url.includes("groq.com")), "AI is off when AI_ENABLED is false");
    assert(requests.filter((item) => item.url.includes("consume_student_assistant_request") && JSON.parse(item.body).p_actor === actorId).length === 1, "TC302 counts the enabled actor request once");
    assert(JSON.parse(counter.body).p_actor === actorId, "TC302 request count is scoped to the authenticated actor");
    assert(!requests.some((item) => item.url.includes("reserve_student_assistant_ai_quota")), "TC302 AI-off path does not reserve provider quota");

    Deno.env.delete("ASSISTANT_DOCUMENT_QA_ENABLED");
    const documentQuestion = "Em muốn nhận giấy xác nhận sinh viên thì đăng ký thế nào?";
    const beforeDocuments = requests.length;
    const offDocuments = await entry.fetch(makeRequest(token, documentQuestion, requestIds[24], true, true));
    assert.equal((await offDocuments.json()).status, "NEEDS_CLARIFICATION", "document Q&A is off by default");
    Deno.env.set("ASSISTANT_DOCUMENT_QA_ENABLED", "true");
    const optedInDocuments = await entry.fetch(makeRequest(token, documentQuestion, requestIds[24], true, true));
    const noApprovedDocuments = await optedInDocuments.json();
    assert.equal(optedInDocuments.status, 200);
    assert.equal(noApprovedDocuments.status, "SOURCE_UNAVAILABLE");
    assert.deepEqual(noApprovedDocuments.citations, []);
    const oldClient = await entry.fetch(makeRequest(token, documentQuestion, requestIds[24]));
    assert.equal((await oldClient.json()).status, "NEEDS_CLARIFICATION", "legacy clients keep the old response contract");
    const publicClient = await publicPilotEntry.fetch(makeRequest(thirdUserToken, documentQuestion, requestIds[24], true, true));
    assert.equal((await publicClient.json()).status, "NEEDS_CLARIFICATION", "public search does not enable the private document pilot");
    const documentCalls = requests.slice(beforeDocuments);
    assert(documentCalls.every(({ url }) =>
      new URL(url).origin === projectUrl && /\/(?:auth\/v1\/user|rpc\/consume_student_assistant_request|rpc\/search_uth_regulation_candidates|rpc\/record_student_assistant_knowledge_gap)$/.test(new URL(url).pathname)),
      "document questions only use auth, request quota, caller-scoped regulation RPC, and sanitized gap logging with zero provider transport");
    const ragRpcCalls = documentCalls.filter(({ url }) => url.includes("/rpc/search_uth_regulation_candidates"));
    assert.equal(ragRpcCalls.length, 1, "only the opted-in authorized caller invokes the regulation RPC");
    assert.equal(ragRpcCalls[0].headers.get("apikey"), publishableKey, "regulation RPC uses publishable API key for RLS");
    assert.equal(ragRpcCalls[0].headers.get("authorization"), `Bearer ${token}`, "regulation RPC forwards caller JWT for SECURITY INVOKER RLS");

    const gapCalls = documentCalls.filter(({ url }) => new URL(url).pathname === "/rest/v1/rpc/record_student_assistant_knowledge_gap");
    assert.equal(gapCalls.length, 1, "only the authorized missing-source request records a knowledge gap");
    assert.deepEqual(JSON.parse(gapCalls[0].body), {
      p_sample_query: "Giấy xác nhận sinh viên",
      p_failure_reason: "SOURCE_UNAVAILABLE",
      p_detected_cohort: "ALL_ACTIVE",
    }, "only categorical classification fields are recorded, never raw question, user ID or token");
    assert.equal(gapCalls[0].headers.get("apikey"), secretKey, "gap logging is admin-scoped");
    assert.equal(gapCalls[0].headers.get("authorization"), `Bearer ${secretKey}`);

    const approvedCreditRow = {
      id: "uth-aca-002",
      procedure_or_topic: "ACADEMIC_REGULATION_PHASE2",
      title: "Quyết định 750/QĐ-ĐHGTVT ban hành Quy định đào tạo trình độ đại học",
      url: "https://daotao.ut.edu.vn/wp-content/uploads/2022/08/750.-QD-dao-tao-trinh-do-dai-hoc.pdf",
      section: "Điều 4, khoản 1",
      excerpt: "Một tín chỉ được tính tương đương 15 tiết học lý thuyết và 35 giờ tự học có hướng dẫn.",
      version: "750/QĐ-ĐHGTVT (2021)",
      verified_at: new Date(Date.now() - 60_000).toISOString(),
      effective_from: "2021-10-01T00:00:00Z",
      review_status: "APPROVED",
      audience: "PUBLIC_STUDENTS",
      source_sha256: "b".repeat(64),
      cohort_scope: "K2021_K2025",
      covered_facets: ["GRADING_CREDITS", "GENERAL"],
    };
    ragRows = [approvedCreditRow];
    const approvedRag = await entry.fetch(makeRequest(token, "1 tín chỉ bằng mấy tiết lý thuyết?", requestIds[24], true, true));
    const approvedRagPayload = await approvedRag.json();
    assert.equal(approvedRag.status, 200);
    assert.equal(approvedRagPayload.status, "EXACT_MATCH");
    assert.equal(approvedRagPayload.citations[0]?.id, "uth-aca-002");
    assert.equal(approvedRagPayload.usedGroq, false);

    Deno.env.delete("ASSISTANT_DOCUMENT_QA_ENABLED");
    Deno.env.delete("ASSISTANT_PUBLIC_DOCUMENT_QA");
    const publicDocPilotEntry = createStudentAssistantEntry({
      allowedUserIds: [actorId, secondActorId],
      pilot: true,
      publicAuthenticatedSearch: true,
      publicDocumentQa: true,
      freeGroq: freeGroqConfig,
    });
    const publicRagRes = await publicDocPilotEntry.fetch(makeRequest(thirdUserToken, "1 tín chỉ bằng mấy tiết lý thuyết?", requestIds[24], true, true));
    const publicRagPayload = await publicRagRes.json();
    assert.equal(publicRagRes.status, 200);
    assert.equal(publicRagPayload.status, "EXACT_MATCH", "publicDocumentQa enables verified regulation Q&A for authenticated public users");
    assert.equal(publicRagPayload.citations[0]?.id, "uth-aca-002");

    Deno.env.set("ASSISTANT_PUBLIC_DOCUMENT_QA", "false");
    const killedPublicRag = await publicDocPilotEntry.fetch(makeRequest(thirdUserToken, "1 tín chỉ bằng mấy tiết lý thuyết?", requestIds[24], true, true));
    assert.equal((await killedPublicRag.json()).status, "NEEDS_CLARIFICATION", "ASSISTANT_PUBLIC_DOCUMENT_QA=false kill-switches public document rollout");
    Deno.env.delete("ASSISTANT_PUBLIC_DOCUMENT_QA");

    ragRows = [];

    const secondToken = await signer.token({ sub: secondActorId });
    const beforeSecondAccount = requests.length;
    const secondAccount = await entry.fetch(makeRequest(secondToken, "Tìm phòng trọ", requestIds[7]));
    const secondAccountPayload = await secondAccount.json();
    const secondAccountCalls = requests.slice(beforeSecondAccount);
    assert(secondAccount.status === 200 && secondAccountPayload.items[0]?.id === room.id, "the distinct second allowed account can use deterministic search");
    assert(secondAccountCalls.some((item) => item.url.includes("consume_student_assistant_request") && JSON.parse(item.body).p_actor === secondActorId), "the second account limiter is scoped to its verified subject");
    assert(secondAccountCalls.some((item) => item.url.includes("/housing_posts") && item.headers.get("authorization") === `Bearer ${secondToken}`), "the second account business query forwards its own JWT for RLS");

    Deno.env.delete("ASSISTANT_SECOND_USER_ID");
    const optionalSecond = await entry.fetch(makeRequest(token, "Tìm phòng trọ", requestIds[8]));
    assert(optionalSecond.status === 200, "a valid primary account remains allowed when the optional second ID is unset");
    Deno.env.set("ASSISTANT_SECOND_USER_ID", secondActorId);

    const beforeDisabled = requests.length;
    Deno.env.set("ASSISTANT_ENABLED", "false");
    const disabled = await entry.fetch(makeRequest(token, "Tìm phòng trọ", requestIds[1]));
    assert(disabled.status === 503, "server flag provides a rollback switch");
    assert(requests.length === beforeDisabled, "disabled endpoint must not consume quota or query tables");
    Deno.env.set("ASSISTANT_ENABLED", "true");

    limiterMode = "deny";
    const businessCallsBeforeLimit = requests.filter((item) => item.url.includes("/housing_posts") || item.url.includes("/events")).length;
    const limited = await entry.fetch(makeRequest(token, "Tìm phòng trọ", requestIds[2]));
    assert(limited.status === 429, "shared request quota denial is 429");
    assert(requests.filter((item) => item.url.includes("/housing_posts") || item.url.includes("/events")).length === businessCallsBeforeLimit, "quota denial does not query business tables");
    limiterMode = "error";
    const limiterFailure = await entry.fetch(makeRequest(token, "Tìm phòng trọ", requestIds[3]));
    assert(limiterFailure.status === 503, "limiter RPC errors fail closed with 503");
    assert(requests.filter((item) => item.url.includes("/housing_posts") || item.url.includes("/events")).length === businessCallsBeforeLimit, "limiter failure does not query business tables");
    limiterMode = "allow";

    Deno.env.set("AI_ENABLED", "true");
    Deno.env.set("AI_PROVIDER", "groq");
    Deno.env.set("AI_MODEL", "openai/gpt-oss-20b");
    Deno.env.set("GROQ_API_KEY", "local-groq-secret-test-key");
    Deno.env.set("AI_FREE_ONLY", "true");
    Deno.env.set("AI_MAX_PAID_COST", "0");
    Deno.env.set("AI_AUTO_FAILOVER", "false");
    Deno.env.set("AI_FREE_ONLY_ATTESTED", "true");
    Deno.env.set("AI_NO_OVERAGE_ATTESTED", "true");
    Deno.env.set("AI_PRIVACY_APPROVED", "true");
    Deno.env.set("AI_ATTESTATION_EXPIRES_AT", new Date(Date.now() + 60_000).toISOString());
    Deno.env.set("AI_FREE_QUOTA_CAP", "100");
    Deno.env.set("AI_FREE_QUOTA_VERIFIED_AT", new Date(Date.now() - 60_000).toISOString());

    const publicFlagForConsent = Deno.env.get("ASSISTANT_PUBLIC_AUTHENTICATED_SEARCH");
    const primaryIdForConsent = Deno.env.get("ASSISTANT_ALLOWED_USER_ID");
    const secondIdForConsent = Deno.env.get("ASSISTANT_SECOND_USER_ID");
    Deno.env.set("ASSISTANT_PUBLIC_AUTHENTICATED_SEARCH", "true");
    Deno.env.set("ASSISTANT_ALLOWED_USER_ID", "invalid-primary-id");
    Deno.env.set("ASSISTANT_SECOND_USER_ID", secondActorId);
    const beforeMalformedLegacyIds = requests.filter((item) => item.url.includes("groq.com") || item.url.includes("reserve_student_assistant_ai_quota")).length;
    const malformedLegacyConsent = await entry.fetch(makeRequest(secondToken, "Tìm sự kiện về trí tuệ nhân tạo", requestIds[24]));
    assert(malformedLegacyConsent.status === 200 && (await malformedLegacyConsent.json()).usedGroq === false, "malformed optional allowlist disables legacy consent but keeps public search");
    assert(requests.filter((item) => item.url.includes("groq.com") || item.url.includes("reserve_student_assistant_ai_quota")).length === beforeMalformedLegacyIds, "malformed allowlist never grants legacy provider access");

    Deno.env.set("ASSISTANT_PUBLIC_AUTHENTICATED_SEARCH", "true");
    Deno.env.delete("ASSISTANT_ALLOWED_USER_ID");
    Deno.env.delete("ASSISTANT_SECOND_USER_ID");
    const beforeEnvPublicGroq = requests.filter((item) => item.url.includes("groq.com")).length;
    const envPublicGroq = await entry.fetch(makeRequest(thirdUserToken, "Tìm sự kiện về trí tuệ nhân tạo", requestIds[23], true));
    const envPublicGroqPayload = await envPublicGroq.json();
    assert(envPublicGroq.status === 200 && envPublicGroqPayload.usedGroq === true, "explicit request consent permits Groq for an active user without allowlist IDs");
    assert(requests.filter((item) => item.url.includes("groq.com")).length === beforeEnvPublicGroq + 1, "public-mode explicit consent uses existing Groq provider gates");
    if (publicFlagForConsent === undefined) Deno.env.delete("ASSISTANT_PUBLIC_AUTHENTICATED_SEARCH");
    else Deno.env.set("ASSISTANT_PUBLIC_AUTHENTICATED_SEARCH", publicFlagForConsent);
    if (primaryIdForConsent === undefined) Deno.env.delete("ASSISTANT_ALLOWED_USER_ID");
    else Deno.env.set("ASSISTANT_ALLOWED_USER_ID", primaryIdForConsent);
    if (secondIdForConsent === undefined) Deno.env.delete("ASSISTANT_SECOND_USER_ID");
    else Deno.env.set("ASSISTANT_SECOND_USER_ID", secondIdForConsent);

    const providerConfigEnvNames = [
      "AI_ENABLED", "AI_PROVIDER", "AI_MODEL", "AI_FREE_ONLY", "AI_MAX_PAID_COST", "AI_AUTO_FAILOVER",
      "AI_FREE_ONLY_ATTESTED", "AI_NO_OVERAGE_ATTESTED", "AI_PRIVACY_APPROVED", "AI_ATTESTATION_EXPIRES_AT",
      "AI_FREE_QUOTA_CAP", "AI_FREE_QUOTA_VERIFIED_AT",
    ];
    const providerConfigEnvBefore = providerConfigEnvNames.map((name) => Deno.env.get(name));
    for (const name of providerConfigEnvNames) Deno.env.delete(name);
    assert(providerConfigEnvNames.every((name) => Deno.env.get(name) === undefined), "pilot provider settings are not sourced from AI_* environment variables");

    const beforeThirdDeterministic = requests.length;
    const beforeThirdReserve = requests.filter((item) => item.url.includes("reserve_student_assistant_ai_quota")).length;
    const thirdDeterministic = await publicPilotEntry.fetch(makeRequest(thirdUserToken, "Tìm sự kiện về trí tuệ nhân tạo", requestIds[14]));
    const thirdDeterministicPayload = await thirdDeterministic.json();
    const thirdDeterministicCalls = requests.slice(beforeThirdDeterministic);
    assert(thirdDeterministic.status === 200 && thirdDeterministicPayload.items[0]?.id === event.id, "public mode permits an active third account to search deterministically");
    assert(thirdDeterministicCalls.some((item) => item.url.endsWith("/auth/v1/user")), "public mode confirms the account remains active with auth.getUser");
    assert(thirdDeterministicCalls.some((item) => item.url.includes("consume_student_assistant_request") && JSON.parse(item.body).p_actor === thirdUserId), "third account request limiter uses verified subject");
    assert(thirdDeterministicCalls.some((item) => item.url.includes("/events") && item.headers.get("authorization") === `Bearer ${thirdUserToken}`), "third account search keeps caller JWT for RLS");
    assert(requests.filter((item) => item.url.includes("reserve_student_assistant_ai_quota")).length === beforeThirdReserve, "third account without consent does not reserve Groq quota");

    const inactiveUserId = "00000000-0000-4000-8000-000000000164";
    const inactiveToken = await signer.token({ sub: inactiveUserId });
    inactiveUserIds.add(inactiveUserId);
    const beforeInactive = requests.length;
    const inactiveResponse = await publicPilotEntry.fetch(makeRequest(inactiveToken, "Tìm phòng trọ", requestIds[17]));
    const inactivePayload = await inactiveResponse.json();
    const inactiveCalls = requests.slice(beforeInactive);
    assert(inactiveResponse.status === 403 && inactivePayload.code === "USER_NOT_ALLOWED", "inactive account fails closed with a generic denial");
    assert(inactiveCalls.some((item) => item.url.endsWith("/auth/v1/user")), "inactive account is checked against the Auth API");
    assert(!inactiveCalls.some((item) => item.url.includes("consume_student_assistant_request") || item.url.includes("/housing_posts") || item.url.includes("/events") || item.url.includes("groq.com")), "inactive account reaches no quota, RLS search, or provider transport");

    const lookupFailureId = "00000000-0000-4000-8000-000000000165";
    const lookupFailureToken = await signer.token({ sub: lookupFailureId });
    authFailureIds.add(lookupFailureId);
    const beforeAuthFailure = requests.length;
    const authFailureResponse = await publicPilotEntry.fetch(makeRequest(lookupFailureToken, "Tìm phòng trọ", requestIds[19]));
    assert(authFailureResponse.status === 403, "Auth API transport errors fail closed");
    assert(!requests.slice(beforeAuthFailure).some((item) => item.url.includes("consume_student_assistant_request") || item.url.includes("/housing_posts") || item.url.includes("/events") || item.url.includes("groq.com")), "Auth API transport error reaches no quota, RLS search, or provider");

    const beforeMalformedConsent = requests.length;
    const malformedConsent = await publicPilotEntry.fetch(makeRequest(thirdUserToken, "Tìm sự kiện về trí tuệ nhân tạo", requestIds[16], "yes"));
    assert(malformedConsent.status === 400, "malformed groqConsent is rejected");
    assert(!requests.slice(beforeMalformedConsent).some((item) => item.url.includes("consume_student_assistant_request") || item.url.includes("reserve_student_assistant_ai_quota") || item.url.includes("groq.com")), "malformed consent reaches no limiter or provider quota");

    const beforeExplicitThird = requests.filter((item) => item.url.includes("groq.com")).length;
    const explicitThird = await publicPilotEntry.fetch(makeRequest(thirdUserToken, "Tìm sự kiện về trí tuệ nhân tạo", requestIds[15], true));
    const explicitThirdPayload = await explicitThird.json();
    assert(explicitThird.status === 200 && explicitThirdPayload.items[0]?.id === event.id && explicitThirdPayload.usedGroq === true, "active third account can use Groq only with request consent");
    assert(requests.filter((item) => item.url.includes("groq.com")).length === beforeExplicitThird + 1, "explicit third-account consent enables one provider request");

    const beforeOptOut = requests.filter((item) => item.url.includes("groq.com")).length;
    const optedOutPilot = await publicPilotEntry.fetch(makeRequest(token, "Tìm sự kiện về trí tuệ nhân tạo", requestIds[18], false));
    assert(optedOutPilot.status === 200 && (await optedOutPilot.json()).usedGroq === false, "explicit false opts a legacy pilot account out");
    assert(requests.filter((item) => item.url.includes("groq.com")).length === beforeOptOut, "explicit false prevents pilot provider traffic");

    const malformedPilot = createStudentAssistantEntry({
      allowedUserIds: [actorId, secondActorId], pilot: true,
      freeGroq: { ...freeGroqConfig, verifiedAt: "not-a-timestamp" },
    });
    const expiredPilot = createStudentAssistantEntry({
      allowedUserIds: [actorId, secondActorId], pilot: true,
      freeGroq: { ...freeGroqConfig, expiresAt: new Date(Date.now() - 1_000).toISOString() },
    });
    for (const [index, pilotRuntime] of [malformedPilot, expiredPilot].entries()) {
      const providerCallsBefore = requests.filter((item) => item.url.includes("groq.com")).length;
      const reservationsBefore = requests.filter((item) => item.url.includes("reserve_student_assistant_ai_quota")).length;
      const unavailable = await pilotRuntime.fetch(makeRequest(token, "Tìm sự kiện về trí tuệ nhân tạo", requestIds[12 + index], true));
      const unavailablePayload = await unavailable.json();
      assert(unavailable.status === 200 && unavailablePayload.items[0]?.id === event.id, "malformed or expired pilot approval falls back without cold-start failure");
      assert(unavailablePayload.usedGroq === false, "invalid or expired pilot config makes no provider-use claim");
      assert(requests.filter((item) => item.url.includes("groq.com")).length === providerCallsBefore, "invalid or expired pilot config sends no provider traffic");
      assert(requests.filter((item) => item.url.includes("reserve_student_assistant_ai_quota")).length === reservationsBefore, "invalid or expired pilot config reserves no provider quota");
    }

    aiReserveMode = "deny";
    const beforePilotProvider = requests.filter((item) => item.url.includes("groq.com")).length;
    const beforePilotReserve = requests.filter((item) => item.url.includes("reserve_student_assistant_ai_quota")).length;
    const pilotQuotaFallback = await pilotEntry.fetch(makeRequest(token, "Tìm sự kiện về trí tuệ nhân tạo", requestIds[9], true));
    const pilotQuotaPayload = await pilotQuotaFallback.json();
    assert(pilotQuotaFallback.status === 200 && pilotQuotaPayload.items[0]?.id === event.id, "pilot quota denial falls back to deterministic search");
    assert(pilotQuotaPayload.usedGroq === false, "quota fallback reports no Groq intent use");
    assert(requests.filter((item) => item.url.includes("reserve_student_assistant_ai_quota")).length === beforePilotReserve + 1, "pilot enabled mode reserves quota before provider traffic");
    assert(requests.filter((item) => item.url.includes("groq.com")).length === beforePilotProvider, "pilot quota denial prevents provider traffic");

    aiReserveMode = "allow";
    aiUsed = 1;
    const enabledPilot = await pilotEntry.fetch(makeRequest(token, "Tìm sự kiện về trí tuệ nhân tạo", requestIds[10], true));
    const enabledPilotPayload = await enabledPilot.json();
    assert(enabledPilot.status === 200 && enabledPilotPayload.items[0]?.id === event.id, "verified free pilot config can use deterministic database results");
    assert(enabledPilotPayload.usedGroq === true, "validated supplemental terms used by search report Groq use");
    assert(requests.filter((item) => item.url.includes("groq.com")).length === beforePilotProvider + 1, "verified free pilot config may issue one approved Groq request");

    // Standing production config + Viettel VAI Embedding 1B + 1-pass Groq synthesis via ?aiAnswer=1.
    // Earlier document scenarios reset the stubbed corpus; this scenario requires approved evidence.
    ragRows = [approvedCreditRow];
    Deno.env.set("VIETTEL_AI_API_KEY", "vai-test-secret-key");
    const standingEntry = createStudentAssistantEntry({
      allowedUserIds: [actorId, secondActorId],
      pilot: true,
      publicAuthenticatedSearch: true,
      publicDocumentQa: true,
      freeGroq: {
        standingAttestation: true,
        quotaCap: 1000,
        provider: "groq",
        model: "openai/gpt-oss-20b",
        freeOnly: true,
        maxPaidCost: 0,
        autoFailover: false,
        freeOnlyAttested: true,
        noOverageAttested: true,
        privacyApproved: true,
      },
    });
    const beforeEmptyVectors = requests.length;
    const noVectors = await standingEntry.fetch(makeRequest(thirdUserToken, "1 tín chỉ bằng mấy tiết lý thuyết?", requestIds[24], true, true, true));
    assert(noVectors.status === 200 && (await noVectors.json()).status === "EXACT_MATCH", "zero vector coverage retains lexical answer");
    const emptyVectorCalls = requests.slice(beforeEmptyVectors);
    assert(emptyVectorCalls.some(item => item.url.includes("uth_regulation_embedding_readiness")), "coverage checked with consent");
    assert(!emptyVectorCalls.some(item => item.url.includes("viettelai.vn") || item.url.includes("consume_student_assistant_embedding_quota")), "zero vectors never consume provider quota or call embedder");
    embeddingReady = 128;
    const beforeStanding = requests.length;
    const standingRes = await standingEntry.fetch(
      makeRequest(thirdUserToken, "1 tín chỉ bằng mấy tiết lý thuyết?", requestIds[24], true, true, true),
    );
    const standingPayload = await standingRes.json();
    const standingCalls = requests.slice(beforeStanding);
    assert(standingRes.status === 200 && standingPayload.status === "EXACT_MATCH", "standing hybrid RAG entry answers regulation query");
    assert(typeof standingPayload.aiSummary === "string" && standingPayload.usedGroq === false, "standing entry emits grounded aiSummary with ?aiAnswer=1");
    assert(Array.isArray(standingPayload.followUps) && standingPayload.followUps.length >= 1, "standing entry emits followUps with ?aiAnswer=1");
    assert(standingCalls.some((item) => item.url.includes("consume_student_assistant_embedding_quota")), "Viettel embedding reserves daily embedding quota via admin RPC");
    assert(standingCalls.some((item) => item.url === "https://viettelai.vn/model-as-a-service/v1/embeddings"), "Viettel embedding endpoint is called once");
    const hybridRpcCall = standingCalls.find((item) => item.url.includes("search_uth_regulation_candidates"));
    assert(hybridRpcCall && hybridRpcCall.body.includes("p_query_embedding"), "scoped hybrid vector RPC parameters are sent");
    const standingReserveCall = standingCalls.find((item) => item.url.includes("reserve_student_assistant_ai_quota"));
    assert(!standingReserveCall, "academic evidence does not reserve Groq quota");
    // Typed tuition lookup uses the public caller JWT, never embeddings or Groq even with consent.
    tuitionRows = [{
      rate_id: "tuition-2627-std-to-k2024", source_id: "src-tuition-2026-2027-260526-01",
      academic_year_start: 2026, cohort_min: null, cohort_max: 2024, program: "STANDARD",
      module_language: "NOT_APPLICABLE", level: "UNDERGRADUATE", amount_vnd: 400000,
      title: "Quyết định ban hành mức thu học phí năm học 2026–2027",
      source_url: "https://daotao.ut.edu.vn/wp-content/uploads/2026/06/QUYET-DINH-BAN-HANH-MUC-THU-HOC-PHI-NH-26-27_official_upload-1.pdf",
      revision: "260526-01/QĐ-UTH-KHTV", source_date: "2026-05-26",
      source_sha256: "adca09089a937cf3e07d41ff1d85873089161c713c5362ad5f3bfcc557e08997",
      source_page: 3, section: "Phụ lục, TT1", verified_at: new Date(Date.now() - 60_000).toISOString(),
    }];
    const beforeTuition = requests.length;
    const tuitionResponse = await standingEntry.fetch(makeRequest(thirdUserToken,
      "Học phí 1 tín chỉ K2023 hệ chuẩn năm học 2026-2027?", requestIds[24], true, true, true));
    const tuitionPayload = await tuitionResponse.json();
    assert.equal(tuitionResponse.status, 200);
    assert.equal(tuitionPayload.status, "EXACT_MATCH");
    assert.match(tuitionPayload.aiSummary, /400\.000 đồng\/tín chỉ/);
    assert.equal(tuitionPayload.usedGroq, false);
    assert.equal(tuitionPayload.citations[0]?.id, tuitionRows[0].rate_id);
    assert.match(tuitionPayload.citations[0]?.section, /tr\. 3/);
    const tuitionCalls = requests.slice(beforeTuition);
    assert.equal(tuitionCalls.length, 3, "auth, request quota, typed tuition lookup only");
    const tuitionRpc = tuitionCalls.find((item) => new URL(item.url).pathname === "/rest/v1/rpc/lookup_uth_tuition_rate");
    assert(tuitionRpc);
    assert.deepEqual(JSON.parse(tuitionRpc.body), {
      p_academic_year_start: 2026, p_cohort: 2023, p_program: "STANDARD",
      p_module_language: "NOT_APPLICABLE", p_level: "UNDERGRADUATE",
    });
    assert.equal(tuitionRpc.headers.get("apikey"), publishableKey);
    assert.equal(tuitionRpc.headers.get("authorization"), `Bearer ${thirdUserToken}`);
    const beforeMissingTuition = requests.length;
    const missingTuition = await standingEntry.fetch(makeRequest(thirdUserToken,
      "1 tín chỉ giá báo nhiêu", requestIds[24], true, true, true));
    const missingTuitionPayload = await missingTuition.json();
    assert.equal(missingTuitionPayload.status, "INSUFFICIENT_EVIDENCE");
    assert.equal(missingTuitionPayload.aiSummary, undefined);
    assert(missingTuitionPayload.followUps.some((value: string) => value.includes("[năm học]")));
    assert.match(missingTuitionPayload.context, /^v2\./);
    assert.equal(missingTuitionPayload.clarificationText, undefined);
    assert.equal(requests.length - beforeMissingTuition, 2, "clarification only calls auth and request quota");
    const beforeLatest = requests.length;
    const slotReply = await standingEntry.fetch(makeRequest(thirdUserToken,
      "K2023 hệ thường", requestIds[24], true, true, true, missingTuitionPayload.context, true));
    const slotPayload = await slotReply.json();
    assert.equal(slotPayload.status, "INSUFFICIENT_EVIDENCE");
    assert.match(slotPayload.clarificationText, /năm học/);
    assert.equal(slotPayload.aiSummary,undefined);
    const latestReply = await standingEntry.fetch(makeRequest(thirdUserToken,
      "Gần nhất là được", requestIds[24], true, true, true, slotPayload.context, true));
    const latestPayload = await latestReply.json();
    assert.equal(latestPayload.status, "EXACT_MATCH");
    assert.match(latestPayload.aiSummary, /400\.000/);
    assert.equal(latestPayload.clarificationText,undefined);
    const latestRpc = requests.slice(beforeLatest).filter(x => x.url.includes("lookup_latest_uth_tuition_rate"));
    assert.equal(latestRpc.length, 1);
    assert.deepEqual(JSON.parse(latestRpc[0].body), {p_cohort:2023,p_program:"STANDARD",p_module_language:"NOT_APPLICABLE",p_level:"UNDERGRADUATE"});
    assert.equal(latestRpc[0].headers.get("authorization"), `Bearer ${thirdUserToken}`);
    assert(!requests.slice(beforeLatest).some(x => x.url.includes("groq.com") || x.url.includes("viettelai.vn") || x.url.includes("search_uth_regulation_candidates")));
    tuitionRows = [];
    const missingYear = await standingEntry.fetch(makeRequest(thirdUserToken,
      "Học phí 1 tín chỉ K2023 hệ chuẩn năm học 2027-2028?", requestIds[24], true, true, true));
    assert.equal((await missingYear.json()).status, "INSUFFICIENT_EVIDENCE");

    Deno.env.delete("VIETTEL_AI_API_KEY");

    Deno.env.set("AI_ENABLED", "false");
    const beforePilotKillProvider = requests.filter((item) => item.url.includes("groq.com")).length;
    const beforePilotKillReserve = requests.filter((item) => item.url.includes("reserve_student_assistant_ai_quota")).length;
    const killedPilot = await pilotEntry.fetch(makeRequest(token, "Tìm sự kiện về trí tuệ nhân tạo", requestIds[11]));
    assert(killedPilot.status === 200, "explicit AI_ENABLED=false leaves pilot deterministic search available");
    assert((await killedPilot.clone().json()).usedGroq === false, "provider kill switch reports no Groq intent use");
    assert(requests.filter((item) => item.url.includes("groq.com")).length === beforePilotKillProvider, "explicit AI_ENABLED=false kills pilot provider traffic");
    assert(requests.filter((item) => item.url.includes("reserve_student_assistant_ai_quota")).length === beforePilotKillReserve, "explicit AI_ENABLED=false skips pilot quota reservation");
    for (const [index, name] of providerConfigEnvNames.entries()) {
      const value = providerConfigEnvBefore[index];
      if (value === undefined) Deno.env.delete(name);
      else Deno.env.set(name, value);
    }

    const beforeInvalidConfig = requests.filter((item) => item.url.includes("groq.com")).length;
    for (const [name, value, tc] of [
      ["AI_PROVIDER", "unknown", "TC305"],
      ["AI_ATTESTATION_EXPIRES_AT", new Date(Date.now() - 60_000).toISOString(), "TC225"],
      ["AI_MAX_PAID_COST", "1", "TC227"],
      ["GROQ_API_KEY", "", "TC306"],
    ]) {
      const original = Deno.env.get(name)!;
      Deno.env.set(name, value);
      const blockedConfig = await entry.fetch(makeRequest(token, "Tìm sự kiện về trí tuệ nhân tạo", requestIds[4], true));
      const blockedPayload = await blockedConfig.json();
      assert(blockedConfig.status === 200 && blockedPayload.items.length === 1 && blockedPayload.items[0].id === event.id, `${tc} invalid AI config falls back to deterministic search`);
      assert(requests.filter((item) => item.url.includes("groq.com")).length === beforeInvalidConfig, `${tc} invalid AI config prevents provider traffic`);
      Deno.env.set(name, original);
    }

    aiReserveMode = "deny";
    const beforeProvider = requests.filter((item) => item.url.includes("groq.com")).length;
    const deniedReservation = await entry.fetch(makeRequest(token, "Tìm sự kiện về trí tuệ nhân tạo", requestIds[4], true));
    assert(deniedReservation.status === 200, "AI quota denial falls back to deterministic search");
    assert(requests.filter((item) => item.url.includes("groq.com")).length === beforeProvider, "AI quota denial prevents provider call");

    aiReserveMode = "error";
    const failedReservation = await entry.fetch(makeRequest(token, "Tìm sự kiện về trí tuệ nhân tạo", requestIds[5], true));
    assert(failedReservation.status === 200, "AI quota RPC failure falls back without failing search");
    assert(requests.filter((item) => item.url.includes("groq.com")).length === beforeProvider, "AI quota RPC failure prevents provider call");

    aiReserveMode = "allow";
    aiUsed = 50;
    groqMode = "success";
    const providerResult = await entry.fetch(makeRequest(token, "Tìm sự kiện về trí tuệ nhân tạo", requestIds[6], true));
    const providerPayload = await providerResult.json();
    assert(providerResult.status === 200 && providerPayload.items.length === 1, "one eligible provider call may supplement the public search");
    assert(providerPayload.items[0].id === event.id, "provider-assisted result remains the deterministic database row");
    assert(providerPayload.usedGroq === true, "successful default Groq supplement reports actual intent use");
    assert(requests.filter((item) => item.url.includes("groq.com")).length === beforeProvider + 1, "eligible query invokes Groq exactly once");
    const providerRequest = requests.find((item) => item.url.includes("groq.com"))!;
    assert(!providerRequest.body.includes(token), "provider request must not contain JWT");
    assert(!providerRequest.body.includes(actorId), "provider request must not contain user identity");
    assert(!providerRequest.body.includes(requestIds[6]), "provider request must not contain request ID");
    assert(!providerRequest.body.includes("session"), "provider request must not contain session context");
    assert(!providerRequest.body.includes(room.owner_phone), "TC285 provider payload must not contain a phone number");
    assert(!providerRequest.body.includes(room.title) && !providerRequest.body.includes(event.title), "TC285 provider payload must not contain result row titles");
    assert(!providerRequest.body.includes(JSON.stringify(room)) && !providerRequest.body.includes(JSON.stringify(event)), "TC285 provider payload must not contain business rows");
    assert(!JSON.stringify(providerPayload).includes("local-groq-secret-test-key"), "response must not contain provider secret");
    assert(![...warnings, ...consoleOutput].join(" ").includes("Tìm sự kiện về trí tuệ nhân tạo"), "TC288 success logs exclude the raw question");
    assert(![...warnings, ...consoleOutput].join(" ").includes("local-groq-secret-test-key"), "TC288 success logs exclude the provider key canary");
    const reserveRequest = requests.find((item) => item.url.includes("reserve_student_assistant_ai_quota"))!;
    const finishRequest = requests.find((item) => item.url.includes("finish_student_assistant_ai_quota"))!;
    assert(reserveRequest.headers.get("apikey") === secretKey && finishRequest.headers.get("apikey") === secretKey, "quota operations use admin credentials");
    assert(business.headers.get("apikey") === publishableKey, "business query remains caller scoped after provider setup");
    assert(warnings.some((line) => line.includes('"threshold_percent":50')), "TC228 logs the 50 percent threshold");
    assert(!warnings.some((line) => line.includes(actorId) || line.includes(requestIds[6])), "quota warnings exclude user and request identifiers");

    for (const [used, threshold] of [[70, 70], [80, 80]] as const) {
      aiUsed = used;
      const before = requests.filter((item) => item.url.includes("groq.com")).length;
      await entry.fetch(makeRequest(token, "Tìm sự kiện về trí tuệ nhân tạo", requestIds[0], true));
      assert(warnings.some((line) => line.includes(`"threshold_percent":${threshold}`)), `TC${threshold === 70 ? "229" : "quota ceiling"} logs ${threshold} percent once`);
      const expectedProviderCalls = threshold < 80 ? before + 1 : before;
      assert(requests.filter((item) => item.url.includes("groq.com")).length === expectedProviderCalls, `${threshold} percent threshold has correct provider behavior`);
      if (threshold === 80) {
        const lastFinish = requests.filter((item) => item.url.includes("finish_student_assistant_ai_quota")).at(-1);
        assert(lastFinish && JSON.parse(lastFinish.body).p_outcome === "exhausted", "TC230 consumes a quota reservation without locking the circuit at its ceiling");
      }
    }

    for (const mode of ["error500", "error429"] as const) {
      groqMode = mode;
      aiUsed = 1;
      const before = requests.filter((item) => item.url.includes("groq.com")).length;
      const response = await entry.fetch(makeRequest(token, "Tìm sự kiện về trí tuệ nhân tạo", requestIds[0], true));
      const payload = await response.json();
      assert(response.status === 200, `${mode} provider response falls back to local search`);
      assert(payload.degraded === true, `${mode} provider response marks the deterministic result degraded`);
      assert(requests.filter((item) => item.url.includes("groq.com")).length === before + 1, `${mode} is attempted once without retry`);
      assert(![...warnings, ...consoleOutput].join(" ").includes("TC289_PRIVATE_CANARY_PROVIDER_BODY"), "TC289 error logs exclude the raw provider response canary");
      assert(![...warnings, ...consoleOutput].join(" ").includes("Tìm sự kiện về trí tuệ nhân tạo"), "TC289 error logs exclude the raw question");
    }

    Deno.env.set("AI_ENABLED", "false");
    const beforeDisabledAiProvider = requests.filter((item) => item.url.includes("groq.com")).length;
    const beforeDisabledAiBusiness = requests.filter((item) => item.url.includes("/housing_posts") || item.url.includes("/events")).length;
    const beforeDisabledAiLimiter = requests.filter((item) => item.url.includes("consume_student_assistant_request")).length;
    const beforeDisabledAiReservations = requests.filter((item) => item.url.includes("reserve_student_assistant_ai_quota")).length;
    const aiDisabled = await entry.fetch(makeRequest(token, "Tìm sự kiện về trí tuệ nhân tạo", requestIds[1], true));
    const aiDisabledPayload = await aiDisabled.json();
    assert(aiDisabled.status === 200 && aiDisabledPayload.items.length === 1, "TC317 AI disabled still returns deterministic search");
    assert(aiDisabledPayload.items[0].id === event.id && aiDisabledPayload.requestId === requestIds[1], "TC317 returns the expected deterministic row and request ID");
    assert(requests.filter((item) => item.url.includes("groq.com")).length === beforeDisabledAiProvider, "TC317 AI disabled sends no provider request");
    assert(requests.filter((item) => item.url.includes("/housing_posts") || item.url.includes("/events")).length === beforeDisabledAiBusiness + 1, "TC317 AI disabled performs only the normal business query");
    const limiterCallsAfterDisabledAi = requests.filter((item) => item.url.includes("consume_student_assistant_request"));
    assert(limiterCallsAfterDisabledAi.length === beforeDisabledAiLimiter + 1, "TC317 counts the authenticated request exactly once");
    assert(JSON.parse(limiterCallsAfterDisabledAi.at(-1)!.body).p_actor === actorId, "TC317 request count remains scoped to the authenticated actor");
    assert(requests.filter((item) => item.url.includes("reserve_student_assistant_ai_quota")).length === beforeDisabledAiReservations, "TC317 does not reserve AI quota after rollback");
  } finally {
    globalThis.fetch = originalFetch;
    console.warn = originalWarn;
    console.log = originalLog;
    console.error = originalError;
  }
});

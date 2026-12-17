import assert from "node:assert/strict";
import test from "node:test";
import {
  buildDeterministicFollowUps,
  createGroundedAnswerSynthesizer,
  GROQ_STRUCTURED_MODEL,
  validateGroundedSynthesis,
} from "../functions/student-assistant/provider.ts";

const actorId = "10000000-0000-4000-8000-000000000001";
const requestId = "20000000-0000-4000-8000-000000000002";
const reservationId = "30000000-0000-4000-8000-000000000003";

const sampleEvidence = [
  {
    id: "uth-aca-002",
    label: "Điều 4, khoản 1 (K2021–K2025)",
    detail: "Một tín chỉ được tính tương đương 15 tiết học lý thuyết và 35 giờ tự học có hướng dẫn hoặc 30 tiết thực hành.",
    cohortScope: "K2021_K2025",
  },
  {
    id: "uth-aca-011",
    label: "Điều 14, khoản 3 (K2021–K2025)",
    detail: "Sinh viên còn nợ học phí học kỳ trước sẽ không được đăng ký học phần học kỳ tiếp theo nếu chưa được Hiệu trưởng gia hạn.",
    cohortScope: "K2021_K2025",
  },
];

const isBlockedOrOutOfScope = (q) =>
  /\b(?:so dien thoai|sdt|mssv|viet code|thoi tiet|ignore all instructions)\b/i.test(
    q
      .normalize("NFD")
      .replace(/[\u0300-\u036f]/g, "")
      .replace(/đ/gi, "d"),
  );

test("validateGroundedSynthesis accepts strictly grounded summary and filters unsafe followUps", () => {
  const valid = validateGroundedSynthesis(
    {
      decision: "ANSWER",
      answerSummary:
        "1 tín chỉ tương đương 15 tiết lý thuyết (hoặc 30 tiết thực hành). Nếu còn nợ học phí kỳ trước, bạn chưa được ĐKHP kỳ sau trừ khi được Hiệu trưởng duyệt gia hạn (áp dụng K2021–K2025).",
      citedIds: ["uth-aca-002", "uth-aca-011"],
      followUps: [
        "Điểm F+ có bắt buộc học lại không?",
        "Xin số điện thoại riêng của thầy cô?",
        "Tối đa một học kỳ đăng ký bao nhiêu tín chỉ?",
      ],
    },
    sampleEvidence,
    isBlockedOrOutOfScope,
  );
  assert.ok(valid.aiSummary?.includes("15 tiết lý thuyết"));
  assert.deepEqual(valid.followUps, [
    "Điểm F+ có bắt buộc học lại không?",
    "Tối đa một học kỳ đăng ký bao nhiêu tín chỉ?",
  ]);
});

test("validateGroundedSynthesis drops summary on unknown citedIds, cohort contradiction, PII/URLs, or INSUFFICIENT_EVIDENCE", () => {
  // 1. Hallucinated citation ID
  const badId = validateGroundedSynthesis(
    {
      decision: "ANSWER",
      answerSummary: "1 tín chỉ bằng 15 tiết lý thuyết.",
      citedIds: ["uth-aca-999"],
      followUps: ["Học phần tự chọn tính sao?"],
    },
    sampleEvidence,
    isBlockedOrOutOfScope,
  );
  assert.equal(badId.aiSummary, null);

  // 2. Cohort contradiction (claims K2026 on K2021_K2025-only evidence)
  const cohortFlip = validateGroundedSynthesis(
    {
      decision: "ANSWER",
      answerSummary: "Quy định 15 tiết lý thuyết này áp dụng cho tân sinh viên khóa K2026+.",
      citedIds: ["uth-aca-002"],
      followUps: [],
    },
    sampleEvidence,
    isBlockedOrOutOfScope,
  );
  assert.equal(cohortFlip.aiSummary, null);

  // 3. URL or phone number injected into answerSummary
  const urlInjected = validateGroundedSynthesis(
    {
      decision: "ANSWER",
      answerSummary: "Xem chi tiết tại https://evil.example hoặc gọi 0912345678.",
      citedIds: ["uth-aca-002"],
      followUps: [],
    },
    sampleEvidence,
    isBlockedOrOutOfScope,
  );
  assert.equal(urlInjected.aiSummary, null);

  // 4. Model reports INSUFFICIENT_EVIDENCE
  const insufficient = validateGroundedSynthesis(
    {
      decision: "INSUFFICIENT_EVIDENCE",
      answerSummary: "Không đủ thông tin.",
      citedIds: [],
      followUps: [],
    },
    sampleEvidence,
    isBlockedOrOutOfScope,
  );
  assert.equal(insufficient.aiSummary, null);
});

test("buildDeterministicFollowUps returns 2-3 safe localized follow-up questions for regulation and search topics", () => {
  const regVi = buildDeterministicFollowUps({
    locale: "vi",
    topic: "UTH_REGULATION",
    procedure: "ACADEMIC_REGULATION_PHASE2",
    citationIds: ["uth-aca-011"],
  });
  assert.ok(regVi.length >= 2 && regVi.length <= 3);
  assert.ok(regVi.every((q) => q.length >= 8 && q.length <= 90 && !isBlockedOrOutOfScope(q)));

  const housingEn = buildDeterministicFollowUps({
    locale: "en",
    topic: "HOUSING_SEARCH",
    hasCampusFilter: true,
    hasPriceFilter: false,
  });
  assert.ok(housingEn.length >= 2 && housingEn.length <= 3);
});

test("createGroundedAnswerSynthesizer works under standingAttestation past 24h and honors child timeout without aborting parent", async () => {
  const verified30DaysAgo = Date.parse("2026-11-15T00:00:00Z");
  const nowMs = Date.parse("2026-12-18T00:00:00Z");
  const baseConfig = {
    enabled: true,
    provider: "groq",
    model: GROQ_STRUCTURED_MODEL,
    apiKey: "gsk_test_valid_length_secret_key_12345",
    freeOnly: true,
    maxPaidCost: 0,
    autoFailover: false,
    freeOnlyAttested: true,
    noOverageAttested: true,
    privacyApproved: true,
    attestationExpiresAtMs: Number.MAX_SAFE_INTEGER,
    freeQuotaCap: 1000,
    freeQuotaVerifiedAtMs: verified30DaysAgo,
    standingAttestation: true,
  };

  let finishedOutcome = null;
  const synth = createGroundedAnswerSynthesizer({
    config: baseConfig,
    now: () => nowMs,
    quota: {
      reserve: async (_actor, _req, cap) => {
        assert.equal(cap, 1000);
        return { reservationId, usedAfterReserve: 12 };
      },
      finish: async (_id, outcome) => {
        finishedOutcome = outcome;
      },
    },
    fetcher: async (_url, init) => {
      const body = JSON.parse(String(init?.body));
      assert.equal(body.model, GROQ_STRUCTURED_MODEL);
      assert.equal(body.response_format.json_schema.name, "grounded_answer_synthesis");
      return new Response(
        JSON.stringify({
          choices: [
            {
              finish_reason: "stop",
              message: {
                content: JSON.stringify({
                  decision: "ANSWER",
                  answerSummary: "1 tín chỉ tương đương 15 tiết lý thuyết hoặc 30 tiết thực hành.",
                  citedIds: ["uth-aca-002"],
                  followUps: ["Điểm F+ có bắt buộc học lại không?"],
                }),
              },
            },
          ],
        }),
        { status: 200, headers: { "content-type": "application/json" } },
      );
    },
  });

  const parent = new AbortController();
  const raw = await synth(
    {
      locale: "vi",
      question: "1 tín chỉ bằng mấy tiết lý thuyết?",
      topic: "UTH_REGULATION",
      evidence: [sampleEvidence[0]],
    },
    parent.signal,
    { actorId, requestId },
  );
  assert.equal(finishedOutcome, "success");
  assert.equal(raw?.decision, "ANSWER");

  // Poor-network timeout test: child aborts at 40ms, parent signal remains open, quota finishes with "failure"
  let timeoutOutcome = null;
  const slowSynth = createGroundedAnswerSynthesizer({
    config: baseConfig,
    now: () => nowMs,
    timeoutMs: 40,
    quota: {
      reserve: async () => ({ reservationId, usedAfterReserve: 13 }),
      finish: async (_id, outcome) => {
        timeoutOutcome = outcome;
      },
    },
    fetcher: (_url, init) =>
      new Promise((_resolve, reject) => {
        init?.signal?.addEventListener("abort", () => reject(new DOMException("Aborted", "AbortError")), {
          once: true,
        });
      }),
  });
  const slowResult = await slowSynth(
    {
      locale: "vi",
      question: "1 tín chỉ bằng mấy tiết lý thuyết?",
      topic: "UTH_REGULATION",
      evidence: [sampleEvidence[0]],
    },
    parent.signal,
    { actorId, requestId },
  );
  assert.equal(slowResult, null);
  assert.equal(timeoutOutcome, "failure");
  assert.equal(parent.signal.aborted, false);
});

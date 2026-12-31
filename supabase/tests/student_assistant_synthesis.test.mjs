import assert from "node:assert/strict";
import test from "node:test";
import {
  buildDeterministicFollowUps,
  createGroundedAnswerSynthesizer,
  GROQ_STRUCTURED_MODEL,
  validateGroundedSynthesis,
} from "../functions/student-assistant/provider.ts";
import { createStudentAssistantHandler } from "../functions/student-assistant/handler.ts";
import { renderSourceUnit, sourceUnitPlan } from "../functions/student-assistant/documents.ts";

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

test("validateGroundedSynthesis rejects academic paraphrases even with valid citations", () => {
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
  assert.equal(valid.aiSummary, null);
  assert.deepEqual(valid.followUps, []);
  const verbatim = validateGroundedSynthesis({
    decision: "ANSWER", answerSummary: sampleEvidence[0].detail,
    citedIds: [sampleEvidence[0].id], followUps: [],
  }, sampleEvidence, isBlockedOrOutOfScope);
  assert.equal(verbatim.aiSummary, sampleEvidence[0].detail);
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

  // 5. Mixed K2021_K2025 + ALL_ACTIVE evidence still rejects ungrounded K2026 / Thông tư 56 claims
  const mixedCohortFlip = validateGroundedSynthesis(
    {
      decision: "ANSWER",
      answerSummary: "Quy định này áp dụng theo Thông tư 56 cho sinh viên năm 2026.",
      citedIds: ["uth-aca-002", "uth-doc-001"],
      followUps: [],
    },
    [
      sampleEvidence[0],
      { id: "uth-doc-001", label: "Mục 1", detail: "Đăng ký trực tuyến giấy xác nhận SV.", cohortScope: "ALL_ACTIVE" },
    ],
    isBlockedOrOutOfScope,
  );
  assert.equal(mixedCohortFlip.aiSummary, null);

  // 6. K2026_PLUS-only evidence rejects single-year K2024 / khóa 2024 claims
  const reverseCohortFlip = validateGroundedSynthesis(
    {
      decision: "ANSWER",
      answerSummary: "Quy định này áp dụng cho sinh viên khóa 2024.",
      citedIds: ["uth-k26-001"],
      followUps: [],
    },
    [{ id: "uth-k26-001", label: "Điều 4 (K2026+)", detail: "Quy định mới từ khóa K2026+.", cohortScope: "K2026_PLUS" }],
    isBlockedOrOutOfScope,
  );
  assert.equal(reverseCohortFlip.aiSummary, null);
});

test("buildDeterministicFollowUps returns 2-3 safe localized follow-up questions for regulation and search topics", async () => {
  const regVi = buildDeterministicFollowUps({
    locale: "vi",
    topic: "UTH_REGULATION",
    procedure: "ACADEMIC_REGULATION_PHASE2",
    citationIds: ["uth-aca-011"],
  });
  assert.deepEqual(regVi, [], "academic chips require active topic and reviewed evidence");
  assert.ok(regVi.every((q) => q.length >= 8 && q.length <= 90 && !isBlockedOrOutOfScope(q)));

  const housingEn = buildDeterministicFollowUps({
    locale: "en",
    topic: "HOUSING_SEARCH",
    hasCampusFilter: true,
    hasPriceFilter: false,
  });
  assert.ok(housingEn.length >= 2 && housingEn.length <= 3);

  // Contract check: EVERY deterministic follow-up chip across vi/en and all topics must resolve cleanly to EXACT_MATCH through handler.ts without prior context!
  const nowMs = Date.parse("2026-12-17T04:00:00Z");
  const contractPassages = [
    {
      id: "uth-aca-002",
      procedure: "ACADEMIC_REGULATION_PHASE2",
      reviewStatus: "APPROVED",
      audience: "PUBLIC_STUDENTS",
      cohortScope: "K2021_K2025",
      coveredFacets: ["GRADING_CREDITS", "GENERAL"],
      title: "Quyết định 750/QĐ-ĐHGTVT",
      section: "Điều 4, khoản 1",
      url: "https://daotao.ut.edu.vn/qd750/",
      excerpt: "Một tín chỉ được tính tương đương 15 tiết học lý thuyết hoặc 30 tiết thực hành.",
      version: "750/QĐ-ĐHGTVT",
      verifiedAt: "2026-12-10T00:00:00Z",
      sourceSha256: "a".repeat(64),
    },
    {
      id: "uth-aca-006",
      procedure: "ACADEMIC_REGULATION_PHASE2",
      reviewStatus: "APPROVED",
      audience: "PUBLIC_STUDENTS",
      cohortScope: "K2021_K2025",
      coveredFacets: ["GRADING_CREDITS", "ELIGIBILITY", "GENERAL"],
      title: "Quyết định 750/QĐ-ĐHGTVT",
      section: "Điều 8, khoản 2",
      url: "https://daotao.ut.edu.vn/qd750/",
      excerpt: "Khối lượng học tập đăng ký tối đa trong một học kỳ chính là 25 tín chỉ.",
      version: "750/QĐ-ĐHGTVT",
      verifiedAt: "2026-12-10T00:00:00Z",
      sourceSha256: "a".repeat(64),
    },
    {
      id: "uth-aca-007",
      procedure: "ACADEMIC_REGULATION_PHASE2",
      reviewStatus: "APPROVED",
      audience: "PUBLIC_STUDENTS",
      cohortScope: "K2021_K2025",
      coveredFacets: ["GRADING_CREDITS", "ELIGIBILITY", "GENERAL"],
      title: "Quyết định 750/QĐ-ĐHGTVT",
      section: "Điều 10, khoản 1",
      url: "https://daotao.ut.edu.vn/qd750/",
      excerpt: "Sinh viên bị điểm F+ hoặc F phải đăng ký học lại; điểm D hoặc D+ được đăng ký học cải thiện.",
      version: "750/QĐ-ĐHGTVT",
      verifiedAt: "2026-12-10T00:00:00Z",
      sourceSha256: "a".repeat(64),
    },
    {
      id: "uth-aca-008",
      procedure: "ACADEMIC_REGULATION_PHASE2",
      reviewStatus: "APPROVED",
      audience: "PUBLIC_STUDENTS",
      cohortScope: "K2021_K2025",
      coveredFacets: ["GRADING_CREDITS", "GENERAL"],
      title: "Quyết định 382/QĐ-ĐHGTVT",
      section: "Điều 13, khoản 2",
      url: "https://daotao.ut.edu.vn/qd382/",
      excerpt: "Điểm học phần từ 4,0 trở lên được xếp loại đạt.",
      version: "382/QĐ-ĐHGTVT",
      verifiedAt: "2026-12-10T00:00:00Z",
      sourceSha256: "a".repeat(64),
    },
    {
      id: "uth-aca-009-d",
      procedure: "ACADEMIC_REGULATION_PHASE2",
      reviewStatus: "APPROVED",
      audience: "PUBLIC_STUDENTS",
      cohortScope: "K2021_K2025",
      coveredFacets: ["GRADING_CREDITS", "GENERAL"],
      title: "Quyết định 382/QĐ-ĐHGTVT",
      section: "Điều 9, khoản 3",
      url: "https://daotao.ut.edu.vn/qd382/",
      excerpt: "Trọng số điểm thi kết thúc học phần chiếm tối thiểu 50 phần trăm.",
      version: "382/QĐ-ĐHGTVT",
      verifiedAt: "2026-12-10T00:00:00Z",
      sourceSha256: "a".repeat(64),
    },
    {
      id: "uth-aca-010",
      procedure: "ACADEMIC_REGULATION_PHASE2",
      reviewStatus: "APPROVED",
      audience: "PUBLIC_STUDENTS",
      cohortScope: "K2021_K2025",
      coveredFacets: ["ELIGIBILITY", "GENERAL"],
      title: "Quyết định 750/QĐ-ĐHGTVT",
      section: "Điều 15, khoản 1",
      url: "https://daotao.ut.edu.vn/qd750/",
      excerpt: "Điều kiện giao khóa luận hoặc đồ án tốt nghiệp quy định theo tích lũy tín chỉ.",
      version: "750/QĐ-ĐHGTVT",
      verifiedAt: "2026-12-10T00:00:00Z",
      sourceSha256: "a".repeat(64),
    },
    {
      id: "uth-aca-011",
      procedure: "TUITION_AND_SCHOLARSHIP",
      reviewStatus: "APPROVED",
      audience: "PUBLIC_STUDENTS",
      cohortScope: "K2021_K2025",
      coveredFacets: ["ELIGIBILITY", "GENERAL"],
      title: "Quyết định 750/QĐ-ĐHGTVT",
      section: "Điều 14, khoản 3",
      url: "https://daotao.ut.edu.vn/qd750/",
      excerpt: "Sinh viên chưa hoàn thành học phí không được đăng ký học phần học kỳ tiếp theo.",
      version: "750/QĐ-ĐHGTVT",
      verifiedAt: "2026-12-10T00:00:00Z",
      sourceSha256: "a".repeat(64),
    },
  ];
  const mockTables = {
    housing_posts: [
      {
        id: "00000000-0000-4000-8000-000000000010",
        status: "OPEN",
        type: "ROOM_FOR_RENT",
        campus: "CS2_THU_DUC",
        title: "Phòng trọ CS2 máy lạnh",
        address_label: "Thủ Đức",
        monthly_rent_vnd: 2_000_000,
        available_slots: 2,
        amenities: ["AIR_CONDITIONER"],
        created_at: "2026-12-13T00:00:00Z",
      },
      {
        id: "00000000-0000-4000-8000-000000000011",
        status: "OPEN",
        type: "LOOKING_FOR_ROOMMATE",
        campus: "CS3_TO_KY",
        title: "Ở ghép gần CS3 Tô Ký",
        address_label: "Tô Ký",
        monthly_rent_vnd: 1_200_000,
        available_slots: 1,
        amenities: ["AIR_CONDITIONER"],
        created_at: "2026-12-13T00:00:00Z",
      },
      {
        id: "00000000-0000-4000-8000-000000000012",
        status: "OPEN",
        type: "ROOM_FOR_RENT",
        campus: "CS3_TO_KY",
        title: "Phòng trọ gần CS3 Tô Ký",
        address_label: "Tô Ký",
        monthly_rent_vnd: 2_200_000,
        available_slots: 2,
        amenities: ["AIR_CONDITIONER"],
        created_at: "2026-12-13T00:00:00Z",
      },
    ],
    events: [
      {
        id: "00000000-0000-4000-8000-000000000020",
        status: "PUBLISHED",
        title: "Workshop CLB Kỹ năng",
        category: "CLUB",
        campus: "CS1_QUANG_TRUNG",
        location: "Hội trường A",
        start_at: "2026-12-20T03:00:00Z",
        end_at: "2026-12-20T05:00:00Z",
        registration_deadline: "2026-12-19T05:00:00Z",
        max_participants: 50,
        current_registered: 10,
        created_at: "2026-12-13T00:00:00Z",
      },
    ],
    book_listings: [
      {
        id: "00000000-0000-4000-8000-000000000030",
        status: "AVAILABLE",
        title: "Giáo trình Giải tích",
        subject: "Giải tích",
        condition: "GOOD",
        deal_type: "EXCHANGE",
        price_vnd: null,
        created_at: "2026-12-13T00:00:00Z",
      },
      {
        id: "00000000-0000-4000-8000-000000000031",
        status: "AVAILABLE",
        title: "Giáo trình Vật lý",
        subject: "Vật lý",
        condition: "GOOD",
        deal_type: "SALE",
        price_vnd: 80_000,
        created_at: "2026-12-13T00:00:00Z",
      },
    ],
  };
  const supabase = {
    from(table) {
      const q = {
        select: () => q,
        eq: () => q,
        in: () => q,
        gt: () => q,
        gte: () => q,
        lt: () => q,
        lte: () => q,
        order: () => q,
        range: () => q,
        abortSignal: async () => ({ data: mockTables[table] ?? [], error: null }),
      };
      return q;
    },
  };
  const handler = createStudentAssistantHandler({
    enabled: true,
    now: () => nowMs,
    consumeRequest: async () => "allowed",
    documents: { load: () => contractPassages },
  });

  const matrix = [
    { locale: "vi", topic: "UTH_REGULATION", procedure: "STUDENT_CERTIFICATE_REGISTRATION" },
    { locale: "en", topic: "UTH_REGULATION", procedure: "STUDENT_CERTIFICATE_REGISTRATION" },
    { locale: "vi", topic: "UTH_REGULATION", citationIds: ["uth-aca-011"] },
    { locale: "en", topic: "UTH_REGULATION", citationIds: ["uth-aca-011"] },
    { locale: "vi", topic: "UTH_REGULATION", citationIds: ["uth-aca-007"] },
    { locale: "en", topic: "UTH_REGULATION", citationIds: ["uth-aca-007"] },
    { locale: "vi", topic: "UTH_REGULATION" },
    { locale: "en", topic: "UTH_REGULATION" },
    { locale: "vi", topic: "HOUSING_SEARCH", hasPriceFilter: true, hasCampusFilter: true },
    { locale: "vi", topic: "HOUSING_SEARCH", hasPriceFilter: false, hasCampusFilter: false },
    { locale: "en", topic: "HOUSING_SEARCH", hasPriceFilter: true, hasCampusFilter: true },
    { locale: "en", topic: "HOUSING_SEARCH", hasPriceFilter: false, hasCampusFilter: false },
    { locale: "vi", topic: "EVENT_SEARCH" },
    { locale: "en", topic: "EVENT_SEARCH" },
    { locale: "vi", topic: "BOOK_SEARCH" },
    { locale: "en", topic: "BOOK_SEARCH" },
  ];
  for (const cfg of matrix) {
    for (const chip of buildDeterministicFollowUps(cfg)) {
      const res = await handler(
        new Request("https://local.test/student-assistant?documentCitations=1&smartClarify=1&aiAnswer=1", {
          method: "POST",
          headers: { "content-type": "application/json" },
          body: JSON.stringify({ question: chip, locale: cfg.locale, requestId }),
        }),
        {
          jwtClaims: { sub: actorId, session_id: "s1", role: "authenticated", aud: "authenticated", is_anonymous: false },
          supabase,
        },
      );
      const body = await res.json();
      if (cfg.topic === "UTH_REGULATION") {
        assert.equal(body.status, "EXACT_MATCH", `Follow-up chip failed (${cfg.locale}/${cfg.topic}): "${chip}" -> ${body.status}/${body.messageCode}`);
      } else {
        assert.ok(
          body.status === "EXACT_MATCH" || (body.status === "ALTERNATIVES" && body.items[0]?.matchType === "EXACT_MATCH"),
          `Follow-up chip failed (${cfg.locale}/${cfg.topic}): "${chip}" -> ${body.status}/${body.messageCode} (top=${body.items[0]?.matchType}, diffs=${JSON.stringify(body.items[0]?.differences)})`,
        );
      }
    }
  }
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
      // Simulate a successful response beyond the old 1.8 second budget.
      await new Promise((resolve) => setTimeout(resolve, 1900));
      assert.equal(init?.signal?.aborted, false);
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


test("model cannot invert the warning cap or add a money claim absent from evidence", () => {
  const cap = {
    ...sampleEvidence[0],
    detail: "Sinh viên học yếu và bị cảnh báo học tập đăng ký trong mỗi học kỳ chính không vượt quá 14 tín chỉ.",
  };
  for (const answerSummary of [
    "Sinh viên không bị cảnh báo học tập cũng chỉ được đăng ký tối đa 14 tín chỉ trong mỗi học kỳ chính.",
    "Mọi sinh viên được đăng ký tối đa 14 tín chỉ mỗi học kỳ chính, kể cả không bị cảnh báo học tập.",
    "Sinh viên bị cảnh báo học tập được đăng ký tối thiểu 14 tín chỉ mỗi học kỳ chính.",
  ]) {
    assert.equal(validateGroundedSynthesis(
      { decision: "ANSWER", citedIds: [cap.id], followUps: [], answerSummary }, [cap], () => false,
    ).aiSummary, null);
  }
  for (const amount of ["500 nghìn", "1 triệu", "500k", "500000VND", "500.000đ"]) {
    assert.equal(validateGroundedSynthesis(
      { decision: "ANSWER", citedIds: [sampleEvidence[0].id], followUps: [],
        answerSummary: `Mức giá được tính là ${amount}.` }, [sampleEvidence[0]], () => false,
    ).aiSummary, null, amount);
  }
});

test("academic polarity, obligation, percentage, GPA and date cannot be inferred from citation IDs", () => {
  const examples = [
    ["Sinh viên chưa hoàn thành việc đóng học phí trong học kỳ sẽ bị tạm ngừng đăng ký học phần.", "Sinh viên chưa đóng học phí vẫn được đăng ký học phần bình thường."],
    ["Sinh viên có học phần bắt buộc bị điểm F+, F phải đăng ký học lại học phần đó.", "Sinh viên bị điểm F không cần đăng ký học lại học phần bắt buộc."],
    ["Một tín chỉ tương đương 15 tiết lý thuyết.", "Một tín chỉ không tương đương 15 tiết lý thuyết."],
    ["Điểm quá trình có trọng số không vượt quá 70% điểm học phần.", "Điểm quá trình có trọng số tối đa 95% điểm học phần."],
    ["Điểm trung bình chung tích lũy từ 2.00 trở lên.", "Điểm trung bình chung tích lũy từ 9.00 trở lên."],
    ["Nộp hồ sơ trước ngày 20/12/2026.", "Nộp hồ sơ từ ngày 20/12/2026."],
  ];
  for (const [detail, answerSummary] of examples) {
    const evidence = [{ id: "evidence", label: "Quy định", detail, cohortScope: "ALL_ACTIVE" }];
    const raw = { decision: "ANSWER", citedIds: ["evidence"], followUps: [], answerSummary };
    assert.equal(validateGroundedSynthesis(raw, evidence, () => false).aiSummary, null, answerSummary);
    assert.equal(validateGroundedSynthesis({ ...raw, answerSummary: detail }, evidence, () => false).aiSummary, detail);
  }
});

test("academic claim plan accepts only ordered full source spans, no new prose, scope, numeric or negation changes",()=>{
  const evidence=[
    {id:"verified-a",label:"synthetic clause A",detail:"Sinh viên được đăng ký tối đa 14 tín chỉ.",cohortScope:"K2021_K2025"},
    {id:"verified-b",label:"synthetic clause B",detail:"Không được áp dụng cho trường hợp khác.",cohortScope:"K2021_K2025"},
  ];
  const exact=evidence[1].detail+" "+evidence[0].detail;
  const plan={decision:"ANSWER",answerSummary:exact,citedIds:["verified-b","verified-a"],followUps:[]};
  assert.equal(validateGroundedSynthesis(plan,evidence,()=>false).aiSummary,exact);
  for(const changed of [
    {...plan,answerSummary:exact.replace("14","20")},
    {...plan,answerSummary:exact.replace("Không được","Được")},
    {...plan,answerSummary:"K2026+: "+exact},
    {...plan,answerSummary:evidence[0].detail+" "+evidence[1].detail},
    {...plan,citedIds:["verified-a","verified-a"],answerSummary:evidence[0].detail+" "+evidence[0].detail},
    {...plan,citedIds:["unverified-id","verified-a"]},
    {...plan,answerSummary:"Sinh viên được đăng ký tối đa 14 tín chỉ, không có điều kiện nào khác."},
  ])assert.equal(validateGroundedSynthesis(changed,evidence,()=>false).aiSummary,null);
  assert.equal(validateGroundedSynthesis(plan,[evidence[0],{...evidence[1],cohortScope:"K2026_PLUS"}],()=>false).aiSummary,null);
});

test("long verified evidence units offer a bounded whole-sentence plan and preserve source cards",()=>{
  const base={section:"Điều 10, khoản 1 • Áp dụng khóa K2021–K2025",version:"fixture • K2021–K2025",url:"https://daotao.ut.edu.vn/test.pdf",title:"FIXTURE",verifiedAt:"2026-12-31T00:00:00Z"};
  const detailA="Sinh viên gửi đơn phúc khảo trong 05 ngày làm việc.";
  const detailB="Khoa phân công giảng viên khác chấm bài phúc khảo.";
  const extra=" Các bộ phận phối hợp lưu trữ hồ sơ và thực hiện công tác thống kê theo kế hoạch chung của Trường về việc quản lý tài liệu, hồ sơ, văn bản, biểu mẫu, dữ liệu và kết quả tổng hợp từng học kỳ.";
  const citations=[{...base,id:"a",excerpt:detailA+extra},{...base,id:"b",excerpt:detailB+extra}];
  const question="Hạn nộp đơn phúc khảo bao nhiêu ngày và ai chấm phúc khảo?";
  const plan=sourceUnitPlan(citations,question);
  assert.deepEqual(plan.map(c=>c.detail),[detailA,detailB]);
  const approved={decision:"ANSWER",answerSummary:detailA+" "+detailB,citedIds:["a","b"],followUps:[]};
  assert.equal(validateGroundedSynthesis(approved,plan,()=>false).aiSummary,approved.answerSummary);
  assert.equal(validateGroundedSynthesis({...approved,answerSummary:approved.answerSummary.replace("05","15")},plan,()=>false).aiSummary,null);
  const visible=renderSourceUnit(citations,"vi",approved.citedIds,question,plan);
  assert.ok(visible.length<=360);
  assert.ok(visible.includes(detailA)&&visible.includes(detailB));
  assert.match(visible,/Xem đầy đủ các điều kiện/);
  const conditionCitations=[{...citations[0],excerpt:detailA+" Tuy nhiên"+extra},citations[1]];
  assert.deepEqual(sourceUnitPlan(conditionCitations,question),[],"do not detach a rule from its following qualification");
});


test("source-only current-cohort marker remains explicit when the plus is at a word boundary",()=>{
  for(const placement of [
    {section:"Điều 18 (K2026+)",version:"2026",title:"Quy định"},
    {section:"Điều 18",version:"2026 • K2026+",title:"Quy định"},
    {section:"Điều 18",version:"2026",title:"Quy định K2026+"},
  ]){
    const c={...placement,id:"current",url:"https://daotao.ut.edu.vn/test.pdf",excerpt:"Sinh viên được nghỉ học theo quy định.",verifiedAt:"2026-12-31T00:00:00Z"};
    assert.equal(sourceUnitPlan([c])[0].cohortScope,"K2026_PLUS");
    assert.match(renderSourceUnit([c],"vi"),/K2026\+.*Điều 27/);
  }
});

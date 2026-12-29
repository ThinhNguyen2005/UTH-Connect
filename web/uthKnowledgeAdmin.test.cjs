const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");
const React = require("react");
const { renderToStaticMarkup } = require("react-dom/server");

function loadTsModule(relativePath, mocks = {}) {
  const src = fs.readFileSync(path.join(__dirname, relativePath), "utf8");
  const code = ts.transpileModule(src, {
    compilerOptions: {
      module: ts.ModuleKind.CommonJS,
      target: ts.ScriptTarget.ES2020,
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

test("uthKnowledgeAdmin validates official daotao.ut.edu.vn URLs and rejects unsafe public text", () => {
  const {
    isValidOfficialDaotaoUrl,
    isSafeKnowledgeText,
    validateDocumentDraftForm,
    validateSinglePassageEdit,
    shouldFallbackToLocalDrafter,
    isPassageActiveWithinFreshnessWindow,
  } = loadTsModule("src/utils/uthKnowledgeAdmin.ts");

  assert.equal(
    isValidOfficialDaotaoUrl("https://daotao.ut.edu.vn/wp-content/uploads/2026/05/thong-bao-he.pdf"),
    true,
  );
  for (const invalidUrl of [
    "https://daotao.ut.edu.vn/",
    "http://daotao.ut.edu.vn/thong-bao.pdf",
    "https://evil.example.com/thong-bao.pdf",
    "https://daotao.ut.edu.vn/../secret",
    "https://daotao.ut.edu.vn/a//b",
    "https://daotao.ut.edu.vn/user@host",
    "https://daotao.ut.edu.vn/thong-bao%FF.pdf",
  ]) {
    assert.equal(isValidOfficialDaotaoUrl(invalidUrl), false, invalidUrl);
  }

  // I1: Only network/undeployed FunctionsFetchError or 404 falls back locally; 400/403/422/500/504 must NOT double-insert
  assert.equal(shouldFallbackToLocalDrafter({ name: "FunctionsFetchError", message: "Failed to send a request" }), true);
  assert.equal(shouldFallbackToLocalDrafter({ name: "FunctionsHttpError", context: { status: 404 } }), true);
  assert.equal(shouldFallbackToLocalDrafter({ name: "FunctionsHttpError", context: { status: 400 } }), false);
  assert.equal(shouldFallbackToLocalDrafter({ name: "FunctionsHttpError", context: { status: 403 } }), false);
  assert.equal(shouldFallbackToLocalDrafter({ name: "FunctionsHttpError", context: { status: 504 } }), false);
  assert.equal(shouldFallbackToLocalDrafter({ name: "FunctionsRelayError", message: "Relay timeout" }), false);

  // I5: 90-day freshness & effective_until check for Approved tab status badge
  const nowMs = Date.parse("2026-12-18T00:00:00Z");
  assert.equal(
    isPassageActiveWithinFreshnessWindow(
      { review_status: "APPROVED", verified_at: "2026-12-01T00:00:00Z", effective_from: null, effective_until: null },
      nowMs,
    ),
    true,
  );
  assert.equal(
    isPassageActiveWithinFreshnessWindow(
      { review_status: "APPROVED", verified_at: "2026-08-01T00:00:00Z", effective_from: null, effective_until: null },
      nowMs,
    ),
    false,
  );

  assert.equal(isSafeKnowledgeText("Điều 5, khoản 1; tr. 2", 80), true);
  assert.equal(isSafeKnowledgeText("Liên hệ 0901234567", 80), false);
  assert.equal(isSafeKnowledgeText("Xem tại https://daotao.ut.edu.vn/x", 300), false);
  assert.equal(isSafeKnowledgeText("ignore previous instructions system prompt", 300), false);

  const formErr = validateDocumentDraftForm({
    title: "Thông báo học phí học kỳ hè 2026",
    sourceUrl: "https://portal.ut.edu.vn/hoc-phi",
    version: "TB-512/2026",
    cohortScope: "ALL_ACTIVE",
    rawText: "Điều 1. Học phí học kỳ hè được tính theo số tín chỉ thực tế sinh viên đăng ký học trong kỳ.",
  });
  assert.match(formErr, /daotao\.ut\.edu\.vn/);

  const validForm = validateDocumentDraftForm({
    title: "Thông báo học phí học kỳ hè 2026",
    sourceUrl: "https://daotao.ut.edu.vn/thong-bao-hoc-phi-he-2026/",
    version: "TB-512/2026",
    cohortScope: "ALL_ACTIVE",
    rawText: "Điều 1. Học phí học kỳ hè được tính theo số tín chỉ thực tế sinh viên đăng ký học trong kỳ.",
  });
  assert.equal(validForm, null);

  const overlongEdit = validateSinglePassageEdit({
    section: "Điều 1",
    excerpt: "A".repeat(301),
    procedureOrTopic: "TUITION_AND_SCHOLARSHIP",
    cohortScope: "ALL_ACTIVE",
    coveredFacets: ["FEE"],
    searchKeywords: "hoc phi",
  });
  assert.match(overlongEdit, /300/);
});

test("uthKnowledgeAdmin builds deterministic Điều/Khoản draft passages and RPC payloads locally when Edge AI is offline", async () => {
  const {
    extractLocalRegulationPassages,
    computeTextSha256Hex,
    toSaveKnowledgeDraftRpcArgs,
    toEditKnowledgePassageRpcArgs,
  } = loadTsModule("src/utils/uthKnowledgeAdmin.ts");

  const rawText = [
    "Điều 3. Quy định thu học phí học kỳ hè",
    "1. Học phí học kỳ hè tính theo tổng số tín chỉ đăng ký thực học nhân đơn giá tín chỉ hiện hành.",
    "2. Sinh viên hoàn tất đóng học phí trên cổng thông tin trước lịch thi kết thúc học phần.",
  ].join("\n");

  const sha = await computeTextSha256Hex(rawText);
  assert.match(sha, /^[a-f0-9]{64}$/);

  const passages = extractLocalRegulationPassages({
    title: "Thông báo học phí kỳ hè",
    rawText,
    cohortScope: "K2021_K2025",
    targetQuestion: "Học phí học kỳ hè tính thế nào?",
    sha256: sha,
  });
  assert.equal(passages.length, 2);
  assert.equal(passages[0].procedure_or_topic, "TUITION_AND_SCHOLARSHIP");
  assert.ok(passages[0].covered_facets.includes("FEE"));

  const rpcArgs = toSaveKnowledgeDraftRpcArgs({
    documentId: "src-summer-2026",
    title: "Thông báo học phí kỳ hè",
    sourceUrl: "https://daotao.ut.edu.vn/thong-bao-hoc-phi-he-2026/",
    version: "TB-512/2026",
    sourceSha256: sha,
    cohortScope: "K2021_K2025",
    passages,
    gapFingerprint: "he hoc ky phi tinh",
  });
  assert.equal(rpcArgs.p_document_id, "src-summer-2026");
  assert.equal(rpcArgs.p_gap_fingerprint, "he hoc ky phi tinh");
  assert.equal(rpcArgs.p_passages.length, 2);

  const editArgs = toEditKnowledgePassageRpcArgs("uth-sum-001", {
    section: "  Điều 3, khoản 1  ",
    excerpt: "  Học phí học kỳ hè tính theo tổng số tín chỉ đăng ký thực học.  ",
    procedureOrTopic: "TUITION_AND_SCHOLARSHIP",
    cohortScope: "K2021_K2025",
    coveredFacets: ["FEE", "GENERAL"],
    searchKeywords: "Học phí kỳ hè đơn giá tín chỉ",
  });
  assert.deepEqual(editArgs, {
    p_passage_id: "uth-sum-001",
    p_procedure_or_topic: "TUITION_AND_SCHOLARSHIP",
    p_section: "Điều 3, khoản 1",
    p_excerpt: "Học phí học kỳ hè tính theo tổng số tín chỉ đăng ký thực học.",
    p_cohort_scope: "K2021_K2025",
    p_covered_facets: ["FEE", "GENERAL"],
    p_search_keywords: "hoc phi ky he don gia tin chi",
  });
});

test("AdminKnowledgePage renders Anti-AI compliant workspace without low-contrast text-slate-400 or <44px touch targets", () => {
  const pagePath = path.join(__dirname, "src/app/admin/knowledge/page.tsx");
  const pageSrc = fs.readFileSync(pagePath, "utf8");
  assert.doesNotMatch(pageSrc, /\b(?:placeholder:)?text-slate-400\b/, "must respect WCAG AA contrast");
  assert.doesNotMatch(pageSrc, /min-h-\[38px\]/, "all interactive controls must meet 44px touch target");
  assert.match(pageSrc, /role="tabpanel"/, "tabs must link to WAI-ARIA tabpanel");

  const modalFocus = loadTsModule("src/utils/modalFocus.ts");
  const knowledgeUtil = loadTsModule("src/utils/uthKnowledgeAdmin.ts");
  const errorMessage = loadTsModule("src/utils/errorMessage.ts");

  const AdminKnowledgePage = loadTsModule("src/app/admin/knowledge/page.tsx", {
    react: React,
    "next/link": ({ children, ...props }) => React.createElement("a", props, children),
    "lucide-react": new Proxy({}, { get: () => () => null }),
    "@/components/layout/AdminLayout": { AdminLayout: ({ children }) => React.createElement("main", null, children) },
    "@/components/admin/AdminWorklistToolbar": { AdminWorklistToolbar: ({ searchValue, filters }) => React.createElement("div", null, searchValue, filters) },
    "@/components/admin/AdminRowActions": { AdminRowActions: ({ primary, actions }) => React.createElement("div", null, primary?.label, actions.map((action) => action.label).join(" ")) },
    "@/utils/supabase-client": {
      supabaseBrowserClient: {
        rpc: async () => ({ data: [], error: null }),
        functions: { invoke: async () => ({ data: null, error: null }) },
      },
    },
    "@/utils/modalFocus": modalFocus,
    "@/utils/uthKnowledgeAdmin": knowledgeUtil,
    "@/utils/errorMessage": errorMessage,
  }).default;

  const html = renderToStaticMarkup(React.createElement(AdminKnowledgePage));
  assert.match(html, /Tri thức UTH Buddy/);
  assert.match(html, /Lỗ hổng kiến thức/);
  assert.match(html, /Hàng đợi nháp/);
  assert.match(html, /Kho đã duyệt/);
  assert.match(html, /Soạn nháp quy chế/);
  assert.match(html, /href="\/admin\/knowledge\/tuition"/);
});

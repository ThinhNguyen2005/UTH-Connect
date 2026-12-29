const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");
const React = require("react");
const { renderToStaticMarkup } = require("react-dom/server");

function loadTsModule(relativePath, mocks = {}) {
  const src = fs.readFileSync(path.join(__dirname, relativePath), "utf8");
  const code = ts.transpileModule(src, { compilerOptions: {
    module: ts.ModuleKind.CommonJS,
    target: ts.ScriptTarget.ES2020,
    jsx: ts.JsxEmit.React,
    esModuleInterop: true,
  }}).outputText;
  const mod = { exports: {} };
  new Function("require", "module", "exports", code)(
    (id) => Object.hasOwn(mocks, id) ? mocks[id] : require(id),
    mod,
    mod.exports,
  );
  return mod.exports;
}

const knowledge = loadTsModule("src/utils/uthKnowledgeAdmin.ts");
const tuition = loadTsModule("src/utils/uthTuitionAdmin.ts", { "./uthKnowledgeAdmin": knowledge });
const fixture = JSON.parse(fs.readFileSync(path.join(__dirname, "../supabase/seeds/uth_tuition_2026_2027_draft.json"), "utf8"));
const parse = (draft) => tuition.parseTuitionDraft(JSON.stringify(draft), "2026-12-29");

test("Admin preview accepts the verified tuition artifact, explicitly draft-only, with exact dimensions and 10 rates", () => {
  const parsed = parse(fixture);
  assert.deepEqual(parsed, fixture);
  assert.equal(parsed.rates.length, 10);
  assert.deepEqual(parsed.rates.filter((r) => r.program === "ENGLISH").map((r) => r.module_language), ["VI", "EN", "VI", "EN"]);
  assert.deepEqual(tuition.toTuitionImportRpcArgs(parsed), { p_source: fixture.source, p_rates: fixture.rates });
  assert.deepEqual(tuition.toTuitionReviewRpcArgs(parsed.source.id, "APPROVED"), {
    p_source_id: parsed.source.id, p_review_status: "APPROVED",
  });
  assert.deepEqual(tuition.toTuitionReviewRpcArgs(parsed.source.id, "WITHDRAWN"), {
    p_source_id: parsed.source.id, p_review_status: "WITHDRAWN",
  });
});

test("Admin preview rejects invalid JSON, future/invalid dates, unknown fields, unsafe URL and malformed SHA", () => {
  assert.throws(() => tuition.parseTuitionDraft("not JSON"), /JSON/);
  assert.throws(() => tuition.parseTuitionDraft(" ".repeat(tuition.MAX_TUITION_JSON_LENGTH + 1)), /131\.072/);
  for (const sourcePatch of [
    { id: "UPPERCASE" },
    { source_url: "https://fake.example/data" },
    { source_url: fixture.source.source_url + "#page=3" },
    { source_url: "https://daotao.ut.edu.vn/../secret" },
    { source_sha256: "wrong" },
    { title: "<script>bad()</script>" },
    { title: " Tên văn bản " },
    { source_url: " " + fixture.source.source_url },
    { source_date: "2026-02-30" },
    { source_date: "2027-01-01" },
    { review_status: "APPROVED" },
  ]) {
    assert.throws(() => parse({ ...fixture, source: { ...fixture.source, ...sourcePatch } }), JSON.stringify(sourcePatch));
  }
  assert.throws(() => parse({ ...fixture, status: "APPROVED" }), /source và rates/);
  assert.throws(() => parse({ ...fixture, rates: [] }), /100/);
});

test("Admin preview rejects ambiguous cohorts, mixed language/program, price estimates and draft-status injection", () => {
  for (const ratePatch of [
    { amount_vnd: "400000" },
    { amount_vnd: 1.25 },
    { amount_vnd: 0 },
    { amount_vnd: 100000001 },
    { section: "x".repeat(65) },
    { academic_year_start: 2100 },
    { cohort_max: 2027 },
    { cohort_min: null, cohort_max: null },
    { cohort_min: 2025, cohort_max: 2024 },
    { module_language: "VI" },
    { program: "ENGLISH", module_language: "NOT_APPLICABLE" },
    { level: "POSTGRADUATE" },
    { source_page: 0 },
    { section: "https://evil.invalid" },
    { review_status: "APPROVED" },
  ]) {
    assert.throws(() => parse({ source: fixture.source, rates: [{ ...fixture.rates[0], ...ratePatch }] }), JSON.stringify(ratePatch));
  }
});

test("Admin preview rejects duplicate IDs and same-dimension overlaps including open endpoints; separate language is valid", () => {
  const a = fixture.rates[0];
  assert.throws(() => parse({ ...fixture, rates: [a, a] }), /trùng/);
  assert.throws(() => parse({ ...fixture, rates: [a, { ...a, id: "overlap", cohort_min: 2023 }] }), /chồng lấn/);
  assert.throws(() => parse({ ...fixture, rates: [a, { ...a, id: "overlap", cohort_min: 2024, cohort_max: null }] }), /chồng lấn/);
  assert.doesNotThrow(() => parse({ ...fixture, rates: fixture.rates.filter((r) => r.program === "ENGLISH") }));
});

test("Admin groups reviewed sources with status intact, displays inclusive range and separates source metadata", () => {
  const { id: sourceId, ...meta } = fixture.source;
  const rows = fixture.rates.map(({ id, ...rate }) => ({
    ...meta, ...rate, source_id: sourceId, rate_id: id,
    review_status: "DRAFT", source_rate_count: fixture.rates.length, imported_at: "2026-12-29T00:00:00Z", reviewed_at: null,
  }));
  const group = tuition.groupTuitionRates(rows)[0];
  assert.deepEqual(group.source, fixture.source);
  assert.deepEqual(group.rates, fixture.rates);
  assert.equal(group.reviewStatus, "DRAFT");
  assert.equal(tuition.formatTuitionCohort(group.rates[0]), "≤ K2024");
  assert.equal(tuition.formatTuitionCohort(group.rates[1]), "K2025");
  assert.equal(tuition.formatTuitionCohort(group.rates[4]), "K2024–K2025");
  assert.equal(tuition.formatTuitionCohort({ cohort_min: 2025, cohort_max: null, academic_year_start: 2026 }), "K2025–K2026");
  const groups = tuition.groupTuitionRates([...rows, { ...rows[0], source_id: "second", rate_id: "second-rate", source_rate_count: 1, review_status: "APPROVED" }]);
  assert.equal(groups.length, 2);
  assert.equal(groups[1].reviewStatus, "APPROVED");
  assert.throws(() => tuition.groupTuitionRates(rows.slice(0, -1)), /không đầy đủ/);
  assert.throws(() => tuition.groupTuitionRates([...rows, rows[0]]), /không đầy đủ/);
  assert.throws(() => tuition.groupTuitionRates(rows.map((r, i) => i === 0 ? { ...r, review_status: "WITHDRAWN" } : r)), /không đầy đủ/);
});

test("Admin workspace renders an accessible JSON entry point without auto-import or auto-review on initial render", () => {
  const calls = [];
  const Page = loadTsModule("src/app/admin/knowledge/tuition/page.tsx", {
    react: React,
    "next/link": ({ children, ...props }) => React.createElement("a", props, children),
    "lucide-react": new Proxy({}, { get: () => () => null }),
    "@/components/layout/AdminLayout": { AdminLayout: ({ children }) => React.createElement("main", null, children) },
    "@/utils/supabase-client": { supabaseBrowserClient: { rpc: (...args) => { calls.push(args); return { data: [], error: null }; } } },
    "@/utils/uthKnowledgeAdmin": knowledge,
    "@/utils/uthTuitionAdmin": tuition,
    "@/utils/supabasePaged": loadTsModule("src/utils/supabasePaged.ts"),
    "@/utils/errorMessage": loadTsModule("src/utils/errorMessage.ts"),
  }).default;
  const html = renderToStaticMarkup(React.createElement(Page));
  assert.match(html, /Biểu học phí theo tín chỉ/);
  assert.match(html, /type="file"/);
  assert.match(html, /Nội dung JSON/);
  assert.match(html, /Kiểm tra dữ liệu và xem trước/);
  assert.match(html, /Đối chiếu và duyệt nguồn/);
  assert.doesNotMatch(html, /Duyệt và công bố/);
  assert.doesNotMatch(html, /Lưu bản nháp<\/button>/);
  assert.deepEqual(calls, []);
  const source = fs.readFileSync(path.join(__dirname, "src/app/admin/knowledge/tuition/page.tsx"), "utf8");
  assert.doesNotMatch(source, /\b(?:placeholder:)?text-slate-400\b/);
  assert.match(source, /disabled=\{busy \|\| !checked\}/);
  assert.match(source, /if \(!reviewIntent \|\| !reviewChecked/);
});

function find(node, predicate) {
  if (Array.isArray(node)) {
    for (const child of node) {
      const result = find(child, predicate);
      if (result) return result;
    }
  } else if (node && typeof node === "object" && node.props) {
    if (predicate(node)) return node;
    return find(node.props.children, predicate);
  }
  return null;
}

test("Admin page event path imports only after preview, then requires explicit source review and handles conflicts without publishing", async () => {
  const states = [], refs = [], effects = [], calls = [];
  let stateCursor = 0, refCursor = 0, effectCursor = 0;
  let rows = [], failReview = false, incompleteList = false;
  const hookMock = {
    ...React,
    useState(initial) {
      const i = stateCursor++;
      if (!(i in states)) states[i] = initial;
      return [states[i], value => { states[i] = typeof value === "function" ? value(states[i]) : value; }];
    },
    useRef(initial) {
      const i = refCursor++;
      return refs[i] ?? (refs[i] = { current: initial });
    },
    useEffect(effect) {
      const i = effectCursor++;
      if (!(i in effects)) effects[i] = effect;
    },
    useCallback(fn) { return fn; },
  };
  const Page = loadTsModule("src/app/admin/knowledge/tuition/page.tsx", {
    react: hookMock,
    "next/link": () => null,
    "lucide-react": new Proxy({}, { get: () => () => null }),
    "@/components/layout/AdminLayout": { AdminLayout: () => null },
    "@/utils/supabase-client": { supabaseBrowserClient: {
      rpc(name, args) {
        calls.push({ name, args });
        if (name === "admin_list_uth_tuition_rates") {
          const builder = { order() { return builder; }, async range(from, to) {
            // Synthetic row cap: return at most 3 rows per request, requiring paging.
            const visible = incompleteList ? rows.slice(0, -1) : rows;
            return { data: structuredClone(visible.slice(from, Math.min(to + 1, from + 3))), error: null };
          }};
          return builder;
        }
        if (name === "admin_import_uth_tuition_draft") {
          assert.deepEqual(args, { p_source: fixture.source, p_rates: fixture.rates });
          const { id: sourceId, ...meta } = args.p_source;
          rows = args.p_rates.map(({ id, ...rate }) => ({
            ...rate, ...meta, source_id: sourceId, rate_id: id, review_status: "DRAFT", source_rate_count: args.p_rates.length,
            imported_at: "2026-12-29T00:00:00Z", reviewed_at: null,
          }));
        } else if (name === "admin_review_uth_tuition_source") {
          assert.equal(args.p_source_id, fixture.source.id);
          if (failReview) return { data: null, error: { message: "OVERLAPPING_PUBLISHED_TUITION_RATES" } };
          rows.forEach(r => { r.review_status = args.p_review_status; r.reviewed_at = "2026-12-29T00:00:00Z"; });
        } else assert.fail("Unexpected RPC " + name);
        return { data: [{ source_id: fixture.source.id, review_status: rows[0].review_status, rate_count: rows.length }], error: null };
      },
    } },
    "@/utils/uthKnowledgeAdmin": knowledge,
    "@/utils/uthTuitionAdmin": tuition,
    "@/utils/supabasePaged": loadTsModule("src/utils/supabasePaged.ts"),
    "@/utils/errorMessage": loadTsModule("src/utils/errorMessage.ts"),
  }).default;

  const render = () => { stateCursor = refCursor = effectCursor = 0; return Page(); };
  const settle = () => new Promise(resolve => setImmediate(resolve));
  const button = (tree, label) => find(tree, n => n.type === "button" && n.props.children === label);
  const card = () => find(render(), n => n.type.name === "SourceCard");
  const callCount = name => calls.filter(c => c.name === name).length;
  render();
  effects[0]();
  await settle();
  assert.equal(calls.length, 1);

  // The actual component's file input reads only into the browser before preview.
  find(render(), n => n.type === "input" && n.props.type === "file").props.onChange({
    target: { files: [{ name: "verified.json", size: JSON.stringify(fixture).length, text: async () => JSON.stringify(fixture) }] },
  });
  await settle();
  assert.equal(calls.length, 1);
  assert.equal(find(render(), n => n.type === "textarea").props.value, JSON.stringify(fixture));
  find(render(), n => n.type === "form").props.onSubmit({ preventDefault() {} });
  assert.ok(button(render(), "Lưu bản nháp"));
  assert.equal(calls.length, 1);

  const save = button(render(), "Lưu bản nháp").props.onClick;
  save();
  save();
  await settle();
  assert.equal(callCount("admin_import_uth_tuition_draft"), 1);
  assert.equal(callCount("admin_review_uth_tuition_source"), 0);
  assert.equal(card().props.group.reviewStatus, "DRAFT");
  assert.equal(card().props.group.rates.length, 10);

  const refresh = () => find(render(), n => n.type === "button" && Array.isArray(n.props.children) && n.props.children.includes(" Làm mới"));
  // A server-side cap/race that produces a partial source must hide review actions.
  incompleteList = true;
  refresh().props.onClick();
  await settle();
  assert.equal(card(), null);
  assert.ok(find(render(), n => n.props.role === "alert"));
  incompleteList = false;
  refresh().props.onClick();
  await settle();
  assert.equal(card().props.group.rates.length, 10);

  button(card().type(card().props), "Duyệt nguồn").props.onClick();
  assert.equal(button(card().type(card().props), "Duyệt và công bố").props.disabled, true);
  card().props.onConfirm();
  await settle();
  assert.equal(callCount("admin_review_uth_tuition_source"), 0);

  failReview = true;
  card().props.onCheck(true);
  card().props.onConfirm();
  await settle();
  assert.equal(callCount("admin_review_uth_tuition_source"), 1);
  assert.equal(card().props.group.reviewStatus, "DRAFT");
  assert.equal(card().props.checked, false);
  assert.match(find(render(), n => n.props.role === "alert").props.children, /chồng lấn/);

  failReview = false;
  card().props.onCheck(true);
  card().props.onConfirm();
  await settle();
  assert.equal(callCount("admin_review_uth_tuition_source"), 2);
  assert.equal(card().props.group.reviewStatus, "APPROVED");
  assert.equal(button(card().type(card().props), "Duyệt nguồn"), null);

  button(card().type(card().props), "Thu hồi nguồn").props.onClick();
  assert.equal(button(card().type(card().props), "Xác nhận thu hồi").props.disabled, true);
  card().props.onCheck(true);
  card().props.onConfirm();
  await settle();
  assert.equal(callCount("admin_review_uth_tuition_source"), 3);
  assert.equal(card().props.group.reviewStatus, "WITHDRAWN");
  assert.equal(button(card().type(card().props), "Thu hồi nguồn"), null);
});

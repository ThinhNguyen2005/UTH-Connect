import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import { resolve } from "node:path";
import test from "node:test";
import { pathToFileURL } from "node:url";
import { mapRpcRowToReviewedPassage } from "../functions/student-assistant/documents.ts";
import { issueContext } from "../functions/student-assistant/context.ts";
import { createStudentAssistantHandler } from "../functions/student-assistant/handler.ts";
import { parseIntent } from "../functions/student-assistant/search.ts";

if (!process.env.PGLITE_ROOT) {
  throw new Error("Set PGLITE_ROOT to the extracted @electric-sql/pglite package directory");
}

const [{ PGlite }, { pg_trgm }, { vector }] = await Promise.all([
  import(pathToFileURL(resolve(process.env.PGLITE_ROOT, "dist/index.js")).href),
  import(pathToFileURL(resolve(process.env.PGLITE_ROOT, "dist/contrib/pg_trgm.js")).href),
  import(pathToFileURL(resolve(process.env.PGLITE_ROOT, "dist/vector/index.js")).href),
]);

const db = new PGlite({ extensions: { pg_trgm, vector } });
const actorId = "10000000-0000-4000-8000-000000000099";
const nowMs = Date.parse("2026-12-30T14:30:00Z");

await db.exec(`
  create role anon;
  create role authenticated;
  create role service_role bypassrls;
  create schema auth;
  create or replace function auth.uid() returns uuid
    language sql stable
    as $$ select nullif(pg_catalog.current_setting('request.jwt.claim.sub', true), '')::uuid $$;
  create or replace function auth.jwt() returns jsonb
    language sql stable
    as $$ select coalesce(nullif(pg_catalog.current_setting('request.jwt.claims', true), ''), '{}')::jsonb $$;
  grant usage on schema public, auth to anon, authenticated, service_role;
  grant execute on function auth.uid(), auth.jwt() to anon, authenticated, service_role;
`);

const schemaMigration = await readFile(
  "supabase/migrations/20261217193000_student_assistant_restricted_rag.sql",
  "utf8",
);
const corpusMigration = await readFile(
  "supabase/migrations/20261217213000_student_assistant_rag_corpus_seed.sql",
  "utf8",
);
const hybridVectorMigration = await readFile(
  "supabase/migrations/20261218020000_student_assistant_hybrid_vector_rag.sql",
  "utf8",
);
await db.exec(schemaMigration);
await db.exec(corpusMigration);
await db.exec(hybridVectorMigration);
await db.exec(await readFile("supabase/migrations/20261229174000_uth_regulation_revision_guard.sql", "utf8"));

const newMigration = await readFile("supabase/migrations/20261230133418_uth_regulation_2026_verified.sql", "utf8");
const previousRows = (await db.query("select id, review_status, excerpt from public.uth_document_passages order by id")).rows;
await db.exec(newMigration);

test.after(() => db.close());

async function asStudent(fn) {
  const claims = JSON.stringify({
    sub: actorId,
    role: "authenticated",
    aud: "authenticated",
    is_anonymous: false,
  });
  await db.query("select pg_catalog.set_config('request.jwt.claim.sub', $1, false)", [actorId]);
  await db.query("select pg_catalog.set_config('request.jwt.claims', $1, false)", [claims]);
  await db.exec("set role authenticated");
  try {
    return await fn();
  } finally {
    await db.exec("reset role");
  }
}

const contextSecret = "test-student-assistant-context-secret-32b";
const sessionId = "20000000-0000-4000-8000-000000000099";

const handler = createStudentAssistantHandler({
  enabled: true,
  contextSecret,
  now: () => nowMs,
  consumeRequest: async () => "allowed",
  documents: {
    load: () => [],
    checkRevisionConflict: async (ids) => asStudent(async () => {
      const { rows } = await db.query("select public.has_uth_regulation_revision_conflict($1::text[]) as conflict", [ids]);
      return rows[0].conflict;
    }),
    lookup2026: async (ids) => asStudent(async () => {
      const { rows } = await db.query("select * from public.lookup_uth_regulation_2026_passages($1::text[])", [ids]);
      return rows.map(mapRpcRowToReviewedPassage);
    }),
    query: async (q) =>
      asStudent(async () => {
        const { rows } = await db.query(
          "select * from public.search_uth_regulation_passages($1, 5)",
          [q],
        );
        return rows.map(mapRpcRowToReviewedPassage);
      }),
  },
});

function rejectBusinessTableQuery() {
  throw new Error("business search tables must not be queried for regulation questions");
}

const noTableSupabase = { from: rejectBusinessTableQuery };

async function ask(question, extraBody = {}) {
  const req = new Request(
    "https://local.test/functions/v1/student-assistant?documentCitations=1&smartClarify=1&aiAnswer=1",
    {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({
        question,
        locale: "vi",
        requestId: "00000000-0000-4000-8000-000000000901",
        ...extraBody,
      }),
    },
  );
  const res = await handler(req, {
    jwtClaims: {
      sub: actorId,
      session_id: sessionId,
      role: "authenticated",
      aud: "authenticated",
      is_anonymous: false,
    },
    supabase: noTableSupabase,
  });
  return res.json();
}


const SOURCE = "https://daotao.ut.edu.vn/wp-content/uploads/2026/12/2026.09.18-Quy-che-dao-tao-trinh-do-dai-hoc-UTH.pdf";
test("migration is additive and preserves prior corpus, including withdrawn and DRAFT rows", async () => {
  await db.exec(newMigration);
  assert.deepEqual((await db.query("select id, review_status, excerpt from public.uth_document_passages where id not like 'uth-reg26-%' order by id")).rows, previousRows);
  assert.equal((await db.query("select count(*)::int n from public.uth_document_passages where document_id = 'src-uth-qd260918-06'")).rows[0].n, 43);
  const source = (await db.query("select source_url, source_sha256, cohort_scope from public.uth_approved_documents where id='src-uth-qd260918-06'")).rows[0];
  assert.equal(source.source_url, SOURCE);
  assert.equal(source.source_sha256, "102f99bc1018e849a337aeb136987aceb55f21b9c98c0a0d3249e46272aa79e2");
  assert.equal(source.cohort_scope, "ALL_ACTIVE");
  // New source must not displace old regulation lexical or hybrid candidates.
  const lexical = await asStudent(async () => (await db.query("select id from public.search_uth_regulation_passages('K2023 đăng ký tối đa bao nhiêu tín chỉ', 5)")).rows);
  assert.ok(lexical.length && lexical.every((row) => !row.id.startsWith("uth-reg26-")));
});
const cases = [
  ["K2026 bị cảnh báo học tập mức 2 được đăng ký tối đa bao nhiêu tín chỉ?", ["max-credit-warning","mhk"], /từ mức 2 trở lên/],
  ["K26 đăng ký được nhiều nhất bao nhiêu tín chỉ học kỳ chính?", ["max-credits","max-credit-good","max-credit-warning"], /3\/2/],
  ["K2026 tối thiểu được đăng ký bao nhiêu tín chỉ?", ["min-credits","min-exceptions","mhk"], /2\/3/],
  ["K2026 kỳ phụ được đăng ký tối đa bao nhiêu tín chỉ?", ["summer-credit"], /do Phòng Đào tạo công bố/],
  ["K2026 học cải thiện điểm thấp hơn thì lấy điểm nào?", ["improve"], /giữ điểm cao nhất/],
  ["K2026 học lại môn rớt thì lấy điểm nào?", ["retake","grade-fail"], /Điểm học lại thay thế/],
  ["K2026 đăng ký học phần ở đâu?", ["registration"], /Cổng thông tin sinh viên/],
  ["K2026 sinh viên năm nhất có tự đăng ký học phần không?", ["first-year","adjust-assigned"], /không phải đăng ký/],
  ["K2026 điều kiện đăng ký học phần là gì?", ["registration-eligibility"], /tiến độ học ngoại ngữ/],
  ["K2026 mức cảnh báo học tập liên tiếp được xóa khi nào?", ["warning-reset"], /chuỗi cảnh báo liên tiếp trước đó được xóa/],
  ["K2026 khi nào bị cảnh báo học tập?", ["warning-criteria-ab","warning-gpa-cum","warning-unregistered"], /24/],
  ["K2026 bảo lưu vì lý do cá nhân tối đa mấy học kỳ?", ["leave-personal-condition","leave-personal-duration","leave-count"], /02 học kỳ chính/],
  ["Quy chế mới áp dụng cho khóa nào?", ["transition-scope","transition-old","transition-favorable"], /được xem xét áp dụng/],
  ["K2023 quy chế mới có áp dụng không?", ["transition-scope","transition-old","transition-favorable"], /750\/QĐ-ĐHGTVT/],
  ["K2026 đã thông báo tuyển sinh trước 07 tháng 7 năm 2026 có thuộc quy chế cũ không?", ["transition-old","transition-exceptions","transition-joint-recognized"], /07 tháng 7 năm 2026/],
  ["K2026 đóng học phí rồi bao lâu mở khóa đăng ký học phần?", ["tuition-lock","tuition-unlock"], /01 ngày làm việc/],
  ["K2026 điểm F là bao nhiêu?", ["grade-fail"], /dưới 4,00/],
  ["K2026 điều kiện xét tốt nghiệp là gì?", ["graduation-eligibility-ab","graduation-eligibility-cd"], /chuẩn đầu ra/],
];
for (const [q, ids, pattern] of cases) {
  test(q, async () => {
    const a = await ask(q);
    assert.equal(a.status, "EXACT_MATCH", JSON.stringify(a));
    assert.deepEqual(a.citations.map(c => c.id), ids.map(id => "uth-reg26-" + id));
    assert.ok(a.citations.every(c => c.url === SOURCE && c.section.includes("PDF tr.")));
    assert.match(a.aiSummary, pattern);
    assert.ok(a.aiSummary.length <= 360);
    assert.equal(a.usedGroq, false);
  });
}
test("old cohorts retain prior source, no-cohort ambiguous query abstains, unsupported K26 query abstains", async () => {
  const old = await ask("K2023 bị cảnh báo học tập được đăng ký tối đa bao nhiêu tín chỉ?");
  assert.equal(old.status,"EXACT_MATCH");
  assert.ok(old.citations.some(c => c.id === "uth-aca-006-b" && c.excerpt.includes("14 tín chỉ")));
  assert.ok(old.citations.every(c => !c.id.startsWith("uth-reg26-")));
  for (const q of ["Cảnh báo học tập được đăng ký tối đa bao nhiêu tín chỉ?", "K2026 một tín chỉ lý thuyết bao nhiêu tiết?"]) {
    const a=await ask(q);assert.notEqual(a.status,"EXACT_MATCH");assert.deepEqual(a.citations,[]);
  }
});
test("lookup respects RLS, source withdrawal, and partial groups fail closed", async () => {
  await db.exec("set role anon");
  await assert.rejects(db.query("select * from public.lookup_uth_regulation_2026_passages(array['uth-reg26-mhk'])"));
  await db.exec("reset role");
  await db.exec("update public.uth_document_passages set review_status='WITHDRAWN' where id='uth-reg26-mhk'");
  try {
    const a=await ask("K2026 bị cảnh báo học tập mức 2 được đăng ký tối đa bao nhiêu tín chỉ?");
    assert.equal(a.status,"INSUFFICIENT_EVIDENCE");assert.deepEqual(a.citations,[]);
    await db.exec(newMigration);
    assert.equal((await db.query("select review_status from public.uth_document_passages where id='uth-reg26-mhk'")).rows[0].review_status,"WITHDRAWN");
  } finally { await db.exec("update public.uth_document_passages set review_status='APPROVED' where id='uth-reg26-mhk'"); }
  await db.exec("update public.uth_approved_documents set review_status='WITHDRAWN' where id='src-uth-qd260918-06'");
  try {
    const a=await ask("K2026 đăng ký học phần ở đâu?");
    assert.equal(a.status,"INSUFFICIENT_EVIDENCE");assert.deepEqual(a.citations,[]);
  } finally {await db.exec("update public.uth_approved_documents set review_status='APPROVED' where id='src-uth-qd260918-06'");}
});

test("an approved excerpt edited without a new verified policy version fails closed", async () => {
  const original=(await db.query("select excerpt from public.uth_document_passages where id='uth-reg26-mhk'")).rows[0].excerpt;
  await db.query("update public.uth_document_passages set excerpt=$1 where id='uth-reg26-mhk'", ["Mhk là 99 tín chỉ."]);
  try {
    const a=await ask("K2026 bị cảnh báo học tập mức 2 được đăng ký tối đa bao nhiêu tín chỉ?");
    assert.equal(a.status,"INSUFFICIENT_EVIDENCE");assert.deepEqual(a.citations,[]);
  } finally { await db.query("update public.uth_document_passages set excerpt=$1 where id='uth-reg26-mhk'", [original]); }
});

test("warning thresholds are distinct from warning registration caps, and compound policy questions do not truncate evidence", async () => {
  const warning = await ask("K2026 nợ bao nhiêu tín chỉ thì bị cảnh báo học tập?");
  assert.equal(warning.status, "EXACT_MATCH");
  assert.deepEqual(warning.citations.map(c => c.id), ["uth-reg26-warning-criteria-ab", "uth-reg26-warning-gpa-cum", "uth-reg26-warning-unregistered"]);
  const levelOne = await ask("K2026 cảnh báo học tập mức 1 được đăng ký tối đa bao nhiêu tín chỉ?");
  assert.equal(levelOne.status, "EXACT_MATCH");
  assert.deepEqual(levelOne.citations.map(c => c.id), ["uth-reg26-max-credits", "uth-reg26-max-credit-good", "uth-reg26-max-credit-warning"]);
  for (const q of [
    "K2026 đăng ký tối đa và tối thiểu bao nhiêu tín chỉ?",
    "K2026 đăng ký học phần ở đâu và tối đa bao nhiêu tín chỉ?",
  ]) {
    const compound = await ask(q);
    assert.equal(compound.status, "INSUFFICIENT_EVIDENCE");
    assert.deepEqual(compound.citations, []);
  }
});

test("cohort-only regulation follow-up reuses verified topic, with new source and old source kept distinct", async () => {
  const old = await ask("K2023 bị cảnh báo học tập được đăng ký tối đa bao nhiêu tín chỉ?");
  assert.equal(old.status, "EXACT_MATCH");
  assert.ok(typeof old.context === "string" && old.citations.some(c => c.id === "uth-aca-006-b"));
  const newer = await ask("Còn K26?", { context: old.context });
  assert.equal(newer.status, "EXACT_MATCH", JSON.stringify(newer));
  assert.deepEqual(newer.citations.map(c => c.id), ["uth-reg26-max-credit-warning", "uth-reg26-mhk"]);
  assert.ok(!newer.aiSummary.includes("14 tín chỉ"));
  assert.ok(typeof newer.context === "string");
  const back = await ask("Còn K23?", { context: newer.context });
  assert.equal(back.status, "EXACT_MATCH", JSON.stringify(back));
  assert.ok(back.citations.some(c => c.id === "uth-aca-006-b"));
  assert.ok(back.citations.every(c => !c.id.startsWith("uth-reg26-")));
});

test("2026 direct groups also fail closed on an overlapping reviewed revision", async () => {
  await db.exec(`
    insert into public.uth_approved_documents
      (id,title,source_url,version,source_sha256,review_status,audience,cohort_scope,verified_at)
    values ('synthetic-revision-2026','Quy chế đào tạo sửa đổi thử nghiệm',
      'https://daotao.ut.edu.vn/synthetic-revision-fixture.pdf','fixture-only',
      repeat('a',64),'APPROVED','PUBLIC_STUDENTS','K2026_PLUS',now());
    insert into public.uth_document_passages
      (id,document_id,procedure_or_topic,section,excerpt,sort_order,cohort_scope,review_status)
    values ('synthetic-revision-2026-row','synthetic-revision-2026','ACADEMIC_REGULATION_PHASE2',
      'Điều 9 khoản 6 điểm b, PDF tr.14',
      'Sinh viên đang bị cảnh báo học tập từ mức 2 trở lên chỉ được đăng ký tối đa bằng 99 tín chỉ và phải ưu tiên đăng ký các học phần chưa đạt;',
      1,'K2026_PLUS','APPROVED');
  `);
  try {
    const a = await ask("K2026 bị cảnh báo học tập mức 2 được đăng ký tối đa bao nhiêu tín chỉ?");
    assert.equal(a.status, "INSUFFICIENT_EVIDENCE");
    assert.deepEqual(a.citations, []);
  } finally {
    await db.exec("delete from public.uth_approved_documents where id='synthetic-revision-2026'");
  }
});

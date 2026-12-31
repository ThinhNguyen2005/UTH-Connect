import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import { resolve } from "node:path";
import test from "node:test";
import { pathToFileURL } from "node:url";
import { mapRpcRowToReviewedPassage } from "../functions/student-assistant/documents.ts";
import { issueContext, issueTuitionContext, verifyAssistantContext } from "../functions/student-assistant/context.ts";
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
await db.exec(await readFile("supabase/migrations/20261231120500_uth_regulation_embedding_readiness.sql", "utf8"));
await db.exec(await readFile("supabase/migrations/20261231153000_uth_regulation_scoped_candidates.sql", "utf8"));
await db.exec(await readFile("supabase/migrations/20261231170000_uth_regulation_evidence_unit_lookup.sql", "utf8"));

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

let plannerCalls = 0;
let plannerRelation="REGISTRATION_PROCEDURE";
const handlerOptions = {
  planAcademicIntent: async (question) => { plannerCalls++; return {relation:plannerRelation,evidence:question}; },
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
    lookupEvidenceUnit: async(ids)=>asStudent(async()=>{
      const {rows}=await db.query("select * from public.lookup_uth_regulation_evidence_unit($1::text[])",[ids]);
      return rows.map(mapRpcRowToReviewedPassage);
    }),
    lookup2026: async (ids) => asStudent(async () => {
      const { rows } = await db.query("select * from public.lookup_uth_regulation_2026_passages($1::text[])", [ids]);
      return rows.map(mapRpcRowToReviewedPassage);
    }),
    query: async (q, _signal, _embed, constraints) =>
      asStudent(async () => {
        const { rows } = await db.query(
          "select * from public.search_uth_regulation_candidates($1, 12, null, null, $2, $3::text[])",
          [q, constraints?.scope ?? null, constraints?.facets ?? []],
        );
        return rows.map(mapRpcRowToReviewedPassage);
      }),
  },
};
const handler=createStudentAssistantHandler(handlerOptions);

let businessQueries = [];
function rejectBusinessTableQuery(table) {
  businessQueries.push(table);
  throw new Error("business search tables must not be queried for regulation questions");
}

const noTableSupabase = { from: rejectBusinessTableQuery };

async function ask(question, extraBody = {}, academicClarification = false, academicAnswer=false, handlerOverride=handler) {
  const req = new Request(
    "https://local.test/functions/v1/student-assistant?documentCitations=1&smartClarify=1&aiAnswer=1" +
      (academicClarification?"&academicClarification=1":"")+(academicAnswer?"&academicAnswer=1":""),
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
  const res = await handlerOverride(req, {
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

test("payment obligation paraphrase routes to both reviewed regulations only where rule agrees", async()=>{
  for(const q of ["Không đóng tiền học có đăng kí môn mới được không","chua nop hp co dk mon moi dc ko"]){
    const a=await ask(q);
    assert.equal(a.status,"EXACT_MATCH",JSON.stringify(a));
    assert.deepEqual(a.citations.map(c=>c.id),["uth-aca-011","uth-aca-011-b","uth-reg26-tuition-lock"]);
    assert.match(a.aiSummary,/tạm ngừng đăng ký học tập kỳ kế tiếp/);
    assert.doesNotMatch(a.aiSummary,/01 ngày|1 ngày/);
    assert.equal(a.usedGroq,false);
  }
  const old=await ask("K2023 không đóng tiền học có đăng kí môn mới được không");
  assert.equal(old.status,"EXACT_MATCH",JSON.stringify(old));
  assert.ok(old.citations.every(c=>c.id.startsWith("uth-aca-011")));
  const newer=await ask("K2026 không đóng tiền học có đăng kí môn mới được không");
  assert.equal(newer.status,"EXACT_MATCH",JSON.stringify(newer));
  assert.deepEqual(newer.citations.map(c=>c.id),["uth-reg26-tuition-lock","uth-reg26-tuition-unlock"]);
  const timing=await ask("Nộp học phí rồi bao lâu mở khóa đăng ký học phần?");
  assert.equal(timing.status,"INSUFFICIENT_EVIDENCE");
  assert.equal(timing.aiSummary,undefined);
});

test("shared tuition restriction signs an unspecified cohort context, then resolves each cohort independently", async()=>{
  const common=await ask("Không đóng tiền học có đăng kí môn mới được không");
  assert.equal(common.status,"EXACT_MATCH");
  assert.ok(common.context);
  assert.equal(common.followUps.length,2);
  assert.equal(common.followUps[0],"Mình khóa 2023");
  assert.equal(common.followUps[1],"Mình khóa 2026");
  for(const [q,prefix] of [["K2023","uth-aca-011"],["K2026","uth-reg26-tuition-"]]){
    const a=await ask(q,{context:common.context});
    assert.equal(a.status,"EXACT_MATCH",JSON.stringify(a));
    assert.ok(a.citations.every(c=>c.id.startsWith(prefix)),JSON.stringify(a.citations));
  }
});

test("advisory semantic planner is consent-gated and routes through actual SQL evidence, not model facts", async()=>{
  const question="K2026 môn mới chọn trên trang nào?";
  const prior=plannerCalls;
  const noConsent=await ask(question,{providerConsentVersion:1,groqConsent:false});
  assert.equal(noConsent.status,"NEEDS_CLARIFICATION");
  assert.equal(plannerCalls,prior);
  const planned=await ask(question,{providerConsentVersion:1,groqConsent:true});
  assert.equal(planned.status,"EXACT_MATCH",JSON.stringify(planned));
  assert.equal(plannerCalls,prior+1);
  assert.deepEqual(planned.citations.map(c=>c.id),["uth-reg26-registration"]);
  assert.match(planned.aiSummary,/Cổng thông tin sinh viên/);
  const alternate=await ask("K2026 môn mới chọn ở hệ thống nào?",{providerConsentVersion:1,groqConsent:true});
  assert.equal(alternate.status,"EXACT_MATCH",JSON.stringify(alternate));
  assert.deepEqual(alternate.citations.map(c=>c.id),["uth-reg26-registration"]);
  // An explicit legacy scope cannot use K2026 evidence.
  const old=await ask("K2023 môn mới chọn trên trang nào?",{providerConsentVersion:1,groqConsent:true});
  // The revised pipeline now validates the complete, fingerprint-bound
  // legacy portal clause independently against the question's course,
  // registration and location facets. A mere lexical hit still cannot pass.
  assert.equal(old.status,"EXACT_MATCH",JSON.stringify(old));
  assert.deepEqual(old.citations.map(c=>c.id),["uth-aca-005"]);
  assert.match(old.aiSummary,/K2021–K2025.*trang thông tin sinh viên/);
  assert.ok(!old.citations.some(c=>c.id.startsWith("uth-reg26-")));
  assert.equal(plannerCalls,prior+3);
  const exact=await ask("K2026 không đóng tiền học có đăng kí môn mới được không",{providerConsentVersion:1,groqConsent:true});
  assert.equal(exact.status,"EXACT_MATCH");
  assert.equal(plannerCalls,prior+3,"known supported relation needs no model");
});

test("signed payment relation supports cohort and payment edits without changing topic or leaking a rule",async()=>{
  const common=await ask("Không đóng tiền học có đăng kí môn mới được không");
  assert.equal(common.status,"EXACT_MATCH"); assert.ok(common.context);
  const debt=await ask("còn nợ",{context:common.context});
  assert.equal(debt.status,"EXACT_MATCH",JSON.stringify(debt));
  assert.deepEqual(debt.citations.map(c=>c.id),["uth-aca-011","uth-aca-011-b","uth-reg26-tuition-lock"]);
  const unresolved=await ask("đóng rồi thì sao",{context:common.context});
  assert.equal(unresolved.status,"INSUFFICIENT_EVIDENCE",JSON.stringify(unresolved));
  assert.equal(unresolved.aiSummary,undefined);
  assert.ok(unresolved.context,JSON.stringify(unresolved));
  const old=await ask("K23",{context:common.context});
  assert.equal(old.status,"EXACT_MATCH",JSON.stringify(old));
  const paidOld=await ask("đóng rồi thì sao",{context:old.context});
  assert.equal(paidOld.status,"EXACT_MATCH",JSON.stringify(paidOld));
  assert.match(paidOld.aiSummary,/hủy bỏ/);
  assert.match(paidOld.aiSummary,/không nêu thời gian/);
  assert.ok(paidOld.citations.every(c=>c.id.startsWith("uth-aca-011")));
  const newer=await ask("Khóa 2026",{context:unresolved.context});
  assert.equal(newer.status,"EXACT_MATCH",JSON.stringify(newer));
  assert.deepEqual(newer.citations.map(c=>c.id),["uth-reg26-tuition-lock","uth-reg26-tuition-unlock"]);
  assert.match(newer.aiSummary,/01 ngày làm việc/);
  const beforeSwitch=businessQueries.length;
  const changed=await ask("Tìm phòng trọ",{context:common.context});
  assert.ok(businessQueries.slice(beforeSwitch).includes("housing_posts"));
  assert.equal(changed.messageCode,"SEARCH_UNAVAILABLE","fixture deliberately rejects business table; no regulation answer should leak");
  assert.deepEqual(changed.citations,[]);
});

test("signed tuition cohort bridges only an explicit payment eligibility switch; assessment keeps document route",async()=>{
  let typedReads=0;
  const typedEnabled=createStudentAssistantHandler({...handlerOptions,tuition:async()=>{typedReads++;throw new Error("unexpected amount lookup");}});
  const signed=await issueTuitionContext({academicYearStart:2026,cohort:2025,program:"STANDARD",credits:3},
    actorId,sessionId,contextSecret,nowMs);
  assert.ok(signed);
  const pay=await ask("Chưa đóng học phí có đăng ký học phần được không?",{context:signed},true,true,typedEnabled);
  assert.equal(pay.status,"EXACT_MATCH",JSON.stringify(pay));
  assert.deepEqual(pay.citations.map(c=>c.id),["uth-aca-011","uth-aca-011-b"]);
  assert.ok(pay.context);
  const bridged=await verifyAssistantContext(pay.context,actorId,sessionId,contextSecret,nowMs);
  assert.equal(bridged?.kind,"REGULATION");
  assert.equal(bridged.regulation.cohortScope,"K2021_K2025");
  assert.equal(bridged.tuition,undefined);
  const paid=await ask("Đóng rồi thì sao?",{context:pay.context},true,true,typedEnabled);
  assert.equal(paid.status,"EXACT_MATCH",JSON.stringify(paid));
  assert.ok(paid.citations.every(c=>c.id.startsWith("uth-aca-011")));
  const replacement=await ask("K2026 chưa đóng học phí có đăng ký học phần được không?",{context:signed},true,true,typedEnabled);
  assert.equal(replacement.status,"EXACT_MATCH",JSON.stringify(replacement));
  assert.deepEqual(replacement.citations.map(c=>c.id),["uth-reg26-tuition-lock","uth-reg26-tuition-unlock"]);
  const unknown=await ask("K2020 chưa đóng học phí có đăng ký học phần được không?",{context:signed},true,true,typedEnabled);
  assert.equal(unknown.status,"INSUFFICIENT_EVIDENCE",JSON.stringify(unknown));
  assert.deepEqual(unknown.citations,[],"unsupported explicit cohort must not reuse K2025 or a common rule");
  const exam=await ask("K2023 hệ chuẩn điểm thi kết thúc học phần 3 tín chiếm bao nhiêu phần trăm?",{context:signed},true,true,typedEnabled);
  assert.equal(exam.status,"EXACT_MATCH",JSON.stringify(exam));
  assert.deepEqual(exam.citations.map(c=>c.id),["uth-aca-009-d"]);
  const unrelated=await ask("Tìm phòng trọ",{context:signed},true,true,typedEnabled);
  assert.deepEqual(unrelated.citations,[]);
  assert.ok(businessQueries.includes("housing_posts"));
  assert.equal(typedReads,0);
});

test("general academic ontology routes conversational enrollment, grade, graduation and exam terminology to reviewed source groups",async()=>{
  const variants=[
    ["K2026 vào trang nào chọn môn mới?","uth-reg26-registration"],
    ["K2026 học nâng điểm rồi điểm thấp hơn thì lấy điểm nào?","uth-reg26-improve"],
    ["K2026 điều kiện ra trường là gì?","uth-reg26-graduation-eligibility-ab"],
    ["K2023 điểm final chiếm ít nhất bao nhiêu phần trăm?","uth-aca-009-d"],
  ];
  for (const [query,id] of variants){
    const result=await ask(query);
    assert.equal(result.status,"EXACT_MATCH",JSON.stringify(result));
    assert.ok(result.citations.some(c=>c.id===id),JSON.stringify(result.citations));
    assert.equal(result.usedGroq,false);
  }
});

test("shared candidate RPC scopes approved legacy and current evidence before top-k", async () => {
  const query="đăng ký học phần trực tuyến cổng thông tin";
  const scoped = (scope, facets=[]) => asStudent(async () => (await db.query(
    "select id, cohort_scope, covered_facets from public.search_uth_regulation_candidates($1,12,null,null,$2,$3::text[])",
    [query,scope,facets])).rows);
  const old=await scoped("K2021_K2025",["WHERE_HOW"]);
  const modern=await scoped("K2026_PLUS",["WHERE_HOW"]);
  assert.ok(old.length && old.every(r=>r.cohort_scope!=="K2026_PLUS" && r.covered_facets.includes("WHERE_HOW")));
  assert.ok(modern.some(r=>r.id==="uth-reg26-registration"));
  assert.ok(modern.every(r=>r.cohort_scope!=="K2021_K2025"));
  const both=await scoped(null,["WHERE_HOW"]);
  assert.ok(both.some(r=>r.cohort_scope==="K2021_K2025"));
  assert.ok(both.some(r=>r.cohort_scope==="K2026_PLUS"));
  assert.equal((await scoped("BOGUS")).length,0);
  await db.exec("update public.uth_document_passages set review_status='WITHDRAWN' where id='uth-reg26-registration'");
  try {assert.ok(!(await scoped("K2026_PLUS")).some(r=>r.id==="uth-reg26-registration"));}
  finally {await db.exec("update public.uth_document_passages set review_status='APPROVED' where id='uth-reg26-registration'");}
});

test("shared discovery can resolve complete versioned current clause without direct policy selector; fails closed on unsupported extra qualifier",async()=>{
  const res=await ask("K2026 quy định thời gian đào tạo không vượt quá?");
  assert.equal(res.status,"EXACT_MATCH",JSON.stringify(res));
  assert.deepEqual(res.citations.map(c=>c.id),["uth-reg26-duration-max"]);
  const absent=await ask("K2026 quy định thời gian đào tạo không vượt quá nếu chuyển trường?");
  assert.notEqual(absent.status,"EXACT_MATCH");
  assert.equal(absent.citations.length,0);
  const unknown=await ask("Quy định thời gian đào tạo không vượt quá?");
  assert.notEqual(unknown.status,"EXACT_MATCH");
  assert.equal(unknown.citations.length,0);
});

test("shared candidate function is invoker-only and does not remove old RPC grants",async()=>{
  const grants=(await db.query(`select
    has_function_privilege('authenticated','public.search_uth_regulation_candidates(text,integer,extensions.vector,text,text,text[])','EXECUTE') as student,
    has_function_privilege('anon','public.search_uth_regulation_candidates(text,integer,extensions.vector,text,text,text[])','EXECUTE') as anon,
    has_function_privilege('service_role','public.search_uth_regulation_candidates(text,integer,extensions.vector,text,text,text[])','EXECUTE') as service
  `)).rows[0];
  assert.deepEqual(grants,{student:true,anon:false,service:false});
  await db.query("select set_config('request.jwt.claim.sub',$1,false)",[actorId]);
  await db.query("select set_config('request.jwt.claims',$1,false)",[JSON.stringify({sub:actorId,role:"authenticated",is_anonymous:true})]);
  await db.exec("set role authenticated");
  try{
    assert.equal((await db.query("select id from public.search_uth_regulation_candidates('đăng ký học phần',12,null,null,null,null)")).rows.length,0);
  }finally{await db.exec("reset role");}
  assert.equal(await asStudent(async()=> (await db.query("select id from public.search_uth_regulation_candidates('đăng ký học phần',12,null,null,null,array['INVALID'])")).rows.length),0);
  assert.equal(await asStudent(async()=> (await db.query("select id from public.search_uth_regulation_candidates('K2026',12,null,null,'K2026_PLUS',null)")).rows.length),0);
});

test("shared discovery fails closed on changed current passage and readiness includes both source revisions",async()=>{
  const q="K2026 quy định thời gian đào tạo không vượt quá?";
  const original=(await db.query("select excerpt from public.uth_document_passages where id='uth-reg26-duration-max'")).rows[0].excerpt;
  await db.query("update public.uth_document_passages set excerpt=$1 where id='uth-reg26-duration-max'",[original.replace("hai lần (02 lần)","ba lần (03 lần)")]);
  try{assert.notEqual((await ask(q)).status,"EXACT_MATCH");}
  finally{await db.query("update public.uth_document_passages set excerpt=$1 where id='uth-reg26-duration-max'",[original]);}
  const ready=()=>asStudent(async()=> (await db.query("select public.uth_regulation_embedding_readiness('test-model') as dims")).rows[0].dims);
  assert.equal(await ready(),0);
  // Synthetic vectors are a coverage control only, not semantic evaluation.
  await db.exec("update public.uth_document_passages set embedding='[1,0]',embedding_model='test-model',embedded_at=now() where review_status='APPROVED' and document_id <> 'src-uth-qd260918-06'");
  try{
    assert.equal(await ready(),0);
    await db.exec("update public.uth_document_passages set embedding='[1,0]',embedding_model='test-model',embedded_at=now() where review_status='APPROVED' and document_id='src-uth-qd260918-06'");
    assert.equal(await ready(),2);
  }finally{await db.exec("update public.uth_document_passages set embedding=null,embedding_model=null,embedded_at=null where embedding_model='test-model'");}
});

function assertSourceExtractiveAnswer(response) {
  assert.ok(typeof response.aiSummary==="string" && response.aiSummary.length<=360);
  const spans=[...response.aiSummary.matchAll(/“([^”]+)”/g)].map(m=>m[1]);
  assert.ok(spans.length>0,"display contains an approved span");
  for(const span of spans)assert.ok(response.citations.some(c=>c.excerpt===span||
    c.excerpt.split(/(?<=[.!?])\s+(?=\p{Lu})/u).includes(span)),"all factual text is source-bound");
  if(!response.citations.every(c=>spans.includes(c.excerpt)))assert.match(response.aiSummary,/Xem (?:đầy đủ|thêm) nguồn|Xem đầy đủ các điều kiện/);
  let remaining=response.aiSummary;
  for(const span of spans)remaining=remaining.replace(`“${span}”`,"");
  assert.match(remaining,/^(?:Theo quy định khóa K2021–K2025: |Theo quy định khóa K2026\+ \(trừ diện chuyển tiếp Điều 27\): |Theo các nguồn UTH đã xác minh: |Quy định liên quan: |K2021–K2025: |K2026\+ \(trừ Điều 27\): | )+(?:Xem đầy đủ các điều kiện ở nguồn đính kèm\.|Xem thêm nguồn\.)?$/);

}
test("approved legacy leave source units answer complementary aspects without false section conflict", async()=>{
  // Exact approved public passages from QĐ750 Điều31 tr26, source revision
  // as observed in read-only approved/public corpus; no real student records.
  const records=[
    ["personal","Điều 31, khoản 1, tr.26","Vì lý do cá nhân khác nhưng đã phải học và có kết quả xếp loại học tập của học kỳ đầu tiên của khóa học và không thuộc các trường hợp bị xem xét buộc thôi học hoặc xem xét kỷ luật.",["GENERAL","ELIGIBILITY"],"bảo lưu nghỉ học tạm thời lý do cá nhân điều kiện học kỳ đầu"],
    ["duration","Điều 31, khoản 1, tr.26","Thời gian nghỉ học tạm thời vì nhu cầu cá nhân tối đa không quá 01 năm học/ đợt xin nghỉ và được tính vào thời gian tối đa để tích lũy khối lượng tín chỉ cần phải tích lũy của chương trình đào tạo được quy định tại khoản 5 Điều 2 của Quy định này.",["GENERAL","DEADLINE_DURATION"],"bảo lưu nghỉ học tạm thời tối đa bao lâu một năm thời gian"],
    ["docs","Điều 31, khoản 2, tr.26","viết đơn để xin được nghỉ học tạm thời (theo mẫu của Trường) gửi Hiệu trưởng thông qua phòng Đào tạo và kèm theo các loại giấy tờ sau: bảng kết quả học tập, giấy xác nhận việc hoàn thành các nghĩa vụ với Trường, các giấy tờ hợp lệ khác chứng minh lý do nghỉ học.",["GENERAL","REQUIRED_DOCS"],"bảo lưu nghỉ học tạm thời hồ sơ đơn giấy tờ phòng đào tạo"],
    ["cancel-courses","Điều 31, sau khoản 2, tr.26","Sau khi có quyết định cho phép nghỉ học tạm thời của Trường, sinh viên phải liên hệ phòng Đào tạo để làm thủ tục hủy các học phần đã đăng ký học nhưng chưa hoàn thành trong học kỳ xin nghỉ.",["GENERAL","WHERE_HOW"],"bảo lưu hủy học phần đã đăng ký nghỉ học"],
  ];
  for(const [i,r] of records.entries()) await db.query(`insert into public.uth_document_passages(id,document_id,procedure_or_topic,section,excerpt,sort_order,cohort_scope,covered_facets,search_keywords,review_status) values ($1,'src-001-qd750','ACADEMIC_REGULATION_PHASE2',$2,$3,$4,'K2021_K2025',$5,$6,'APPROVED')`,["uth-draft-20261229-leave-"+r[0],r[1],r[2],3900+i,r[3],r[4]]);
  try {
    for(const [query,id,summary] of [
      ["K2024 bảo lưu vì lý do cá nhân được bao lâu?", "duration",/01 năm học/],
      ["K2024 điều kiện xin nghỉ học tạm thời vì lý do cá nhân?", "personal",/học kỳ đầu tiên/],
      ["K2023 hồ sơ cần chuẩn bị để bảo lưu?", "docs",/bảng kết quả học tập/],
      ["K2023 nghỉ học tạm thời có phải hủy môn đã đăng ký không?", "cancel-courses",/hủy các học phần/],
    ]){
      const res=await ask(query);
      assert.equal(res.status,"EXACT_MATCH",query+" "+JSON.stringify(res));
      assert.deepEqual(res.citations.map(c=>c.id),["uth-draft-20261229-leave-"+id]);
      assert.match(res.citations.map(c=>c.excerpt).join(" "),summary);
      assertSourceExtractiveAnswer(res);
      assert.match(res.aiSummary,/K2021–K2025/);
      assert.equal(res.sourceUnit,undefined,"internal unit marker not leaked onto wire");
    }
    const linked=await ask("K2024 điều kiện và thời gian bảo lưu vì lý do cá nhân?");
    assert.equal(linked.status,"EXACT_MATCH",JSON.stringify(linked));
    assert.deepEqual(new Set(linked.citations.map(c=>c.id)),new Set(["uth-draft-20261229-leave-personal","uth-draft-20261229-leave-duration"]));
    const all=await ask("K2024 bảo lưu vì lý do cá nhân cần đáp ứng điều kiện gì, tối đa bao lâu và cần hồ sơ gì?",{},true,true);
    assert.equal(all.status,"EXACT_MATCH",JSON.stringify(all));
    assert.deepEqual(new Set(all.citations.map(c=>c.id)),new Set(["uth-draft-20261229-leave-personal","uth-draft-20261229-leave-duration","uth-draft-20261229-leave-docs"]));
    assert.ok(all.context);
    const destination=await ask("Nộp ở đâu?",{context:all.context},true,true);
    assert.equal(destination.status,"EXACT_MATCH",JSON.stringify(destination));
    assert.deepEqual(destination.citations.map(c=>c.id),["uth-draft-20261229-leave-docs"]);
    const durationEdit=await ask("Còn thời gian tối đa?",{context:destination.context},true,true);
    assert.equal(durationEdit.status,"EXACT_MATCH",JSON.stringify(durationEdit));
    assert.deepEqual(durationEdit.citations.map(c=>c.id),["uth-draft-20261229-leave-duration"]);
    const unsupportedNew=await ask("K2026 xin nghỉ học tạm thời cần hồ sơ gì và nộp ở đâu?",{},true,true);
    assert.notEqual(unsupportedNew.status,"EXACT_MATCH");
    assert.deepEqual(unsupportedNew.citations,[]);
    const first=await ask("K2026 bảo lưu vì lý do cá nhân tối đa mấy học kỳ?");
    assert.ok(first.context);
    const switched=await ask("K2023",{context:first.context});
    assert.equal(switched.status,"EXACT_MATCH",JSON.stringify(switched));
    assert.ok(switched.citations.some(c=>c.id==="uth-draft-20261229-leave-duration"));
    const unknown=await ask("Bảo lưu được bao lâu?");
    assert.notEqual(unknown.status,"EXACT_MATCH");assert.equal(unknown.citations.length,0);
    const current=await ask("K2026 bảo lưu vì lý do cá nhân tối đa mấy học kỳ?");
    assert.equal(current.status,"EXACT_MATCH");assert.ok(current.citations.every(c=>c.id.startsWith("uth-reg26-")));
    const unsupported=await ask("K2024 bệnh nặng bảo lưu tối đa bao lâu?");
    assert.notEqual(unsupported.status,"EXACT_MATCH");
    await db.exec("update public.uth_document_passages set excerpt=replace(excerpt,'01 năm học','02 năm học') where id='uth-draft-20261229-leave-duration'");
    assert.notEqual((await ask("K2024 bảo lưu được bao lâu?")).status,"EXACT_MATCH");
  }finally {
    await db.exec("delete from public.uth_document_passages where id like 'uth-draft-20261229-leave-%'");
  }
});

test("routed but insufficient academic evidence gets one scoped consented semantic plan, not an unrelated model answer",async()=>{
  const question="K2026 quy định công bố kết quả ghi danh trước ngày bắt đầu học kỳ bao lâu?";
  const before=plannerCalls;
  const deterministic=await ask(question);
  assert.notEqual(deterministic.status,"EXACT_MATCH");
  assert.equal(plannerCalls,before);
  plannerRelation="REGISTRATION_RESULT";
  try {
    const qualified=await ask(question,{providerConsentVersion:1,groqConsent:true});
    assert.equal(qualified.status,"EXACT_MATCH",JSON.stringify(qualified));
    assert.deepEqual(qualified.citations.map(c=>c.id),["uth-reg26-registration-result"]);
    assert.equal(plannerCalls,before+1);
    assert.equal(qualified.usedGroq,true);
    plannerRelation="GRADUATION_ELIGIBILITY";
    const unrelated=await ask(question,{providerConsentVersion:1,groqConsent:true});
    assert.notEqual(unrelated.status,"EXACT_MATCH");
    assert.equal(unrelated.citations.length,0);
    assert.equal(unrelated.usedGroq,false);
    assert.equal(plannerCalls,before+2);
  }finally{plannerRelation="REGISTRATION_PROCEDURE";}
});

test("version-bound reviewed legacy groups preserve complete warning, zero-assessment and thesis exception clauses",async()=>{
  for(const [question,ids,pattern] of [
    ["K2023 cảnh báo học tập đăng ký tối đa bao nhiêu tín chỉ kỳ chính?",["uth-aca-006-b","uth-aca-006"],/14 tín chỉ.*20 tín chỉ/],
    ["K2024 thi cuối môn bị 0 dù điểm quá trình cao thì có qua môn không?",["uth-aca-009-e"],/3,9 theo thang điểm 10.*không đạt/],
    ["K2023 đồ án bảo vệ online có thể hơn 50% trọng số không?",["uth-aca-009","uth-aca-009-b","uth-aca-009-c"],/ít nhất 3 thành viên/],
  ]){
    const response=await ask(question);
    assert.equal(response.status,"EXACT_MATCH",JSON.stringify(response));
    assert.deepEqual(response.citations.map(c=>c.id),ids);
    assert.match(response.citations.map(c=>c.excerpt).join(" "),pattern);
    assertSourceExtractiveAnswer(response);
    assert.match(response.aiSummary,/K2021–K2025/);
  }
  const wrongScope=await ask("K2026 thi cuối môn bị 0 dù điểm quá trình cao thì có qua môn không?");
  assert.ok(!wrongScope.citations.some(c=>c.id==="uth-aca-009-e"));
  const unsupportedLeave=await ask("K2026 bảo lưu vì bệnh nặng tối đa bao lâu?");
  assert.notEqual(unsupportedLeave.status,"EXACT_MATCH");assert.equal(unsupportedLeave.citations.length,0);
  await db.exec("update public.uth_document_passages set review_status='WITHDRAWN' where id='uth-aca-006'");
  try{
    assert.notEqual((await ask("K2023 cảnh báo học tập đăng ký tối đa bao nhiêu tín chỉ kỳ chính?")).status,"EXACT_MATCH");
  }finally{await db.exec("update public.uth_document_passages set review_status='APPROVED' where id='uth-aca-006'");}
});

test("academic concept shorthand supports credit bounds, condition course and registration-result aspects without LLM",async()=>{
  for(const [question,ids] of [
    ["K2026 đăng ký tối đa bao nhiêu tín một kỳ chính?",["uth-reg26-max-credits","uth-reg26-max-credit-good","uth-reg26-max-credit-warning"]],
    ["K2026 kỳ chính phải đăng ký ít nhất bao nhiêu tín?",["uth-reg26-min-credits","uth-reg26-min-exceptions","uth-reg26-mhk"]],
    ["K2026 kỳ hè tối đa được đăng ký bao nhiêu tín?",["uth-reg26-summer-credit"]],
    ["K2026 môn điều kiện đạt P bao nhiêu điểm, rớt dưới mấy?",["uth-reg26-grade-pass-condition","uth-reg26-grade-fail"]],
    ["K2026 bao lâu trước học kỳ mới biết kết quả đăng ký?",["uth-reg26-registration-result"]],
    ["K2026 xin bảo lưu có tính vào thời gian đào tạo không?",["uth-reg26-leave-count"]],
  ]){
    const res=await ask(question);
    assert.equal(res.status,"EXACT_MATCH",question+" "+JSON.stringify(res));
    assert.deepEqual(res.citations.map(c=>c.id),ids,question);
    assert.equal(res.usedGroq,false);
  }
  const news=await ask("Có bao nhiêu tin nhắn mới?");
  assert.equal(news.citations.length,0);
});

test("complementary approved appeal types and reviewer clauses remain one version-bound answer",async()=>{
  const rows=[
    ["uth-draft-20261229-appeal-types","Điều 12, khoản 9a, tr.4","Phúc khảo bài thi kết thúc học phần chỉ áp dụng đối với hình thức thi trắc nghiệm, tự luận trên giấy; bài luận; bài tập lớn; báo cáo;","phúc khảo thi trắc nghiệm tự luận trên giấy"],
    ["uth-draft-20261229-appeal-reviewer","Điều 12, khoản 9d, tr.4","Khoa/viện/bộ môn phân công giảng viên không phải là giảng viên đã chấm bài của sinh viên lần đầu phối hợp với Phòng Thanh tra và Quản lý chất lượng thực hiện công tác chấm phúc khảo theo quy trình;","phúc khảo giảng viên khác chấm lại"],
  ];
  for(const [i,r] of rows.entries()) await db.query(`insert into public.uth_document_passages(id,document_id,procedure_or_topic,section,excerpt,sort_order,cohort_scope,covered_facets,search_keywords,review_status) values ($1,'src-002-qd382','ACADEMIC_REGULATION_PHASE2',$2,$3,$4,'K2021_K2025',array['GENERAL'], $5,'APPROVED')`,[r[0],r[1],r[2],3950+i,r[3]]);
  try{
    const res=await ask("K2023 thi trắc nghiệm giấy phúc khảo được không, ai chấm?");
    assert.equal(res.status,"EXACT_MATCH",JSON.stringify(res));
    assert.deepEqual(res.citations.map(c=>c.id),rows.map(r=>r[0]));
    assert.match(res.citations.map(c=>c.excerpt).join(" "),/không phải là giảng viên đã chấm bài của sinh viên lần đầu/);
    assertSourceExtractiveAnswer(res);
    await db.exec("update public.uth_document_passages set review_status='WITHDRAWN' where id='uth-draft-20261229-appeal-reviewer'");
    assert.notEqual((await ask("K2023 thi trắc nghiệm giấy phúc khảo được không, ai chấm?")).status,"EXACT_MATCH");
  }finally{await db.exec("delete from public.uth_document_passages where id in ('uth-draft-20261229-appeal-types','uth-draft-20261229-appeal-reviewer')");}
});

test("approved-source families resolve reentry, assessment and scope without rank-lost companions",async()=>{
  // Exact public approved source snapshot rows, separate fixture; no actual
  // student data. The real database engine executes bounded evidence lookup.
  const fixtures=[
  {
    "id": "uth-draft-20261229-absent-assessment",
    "document_id": "src-002-qd382",
    "procedure_or_topic": "ACADEMIC_REGULATION_PHASE2",
    "section": "Điều 12, khoản 4a, tr.3",
    "excerpt": "Sinh viên vắng mặt trong buổi đánh giá không có lý do chính đáng phải nhận điểm 0. Sinh viên vắng mặt có lý do chính đáng được dự thi, kiểm tra, đánh giá ở một đợt khác và được tính điểm lần đầu;",
    "cohort_scope": "K2021_K2025",
    "covered_facets": [
      "GENERAL",
      "GRADING_CREDITS"
    ],
    "search_keywords": "vắng kiểm tra thi có lý do chính đáng điểm không",
    "sort_order": 2208
  },
  {
    "id": "uth-draft-20261229-component-count",
    "document_id": "src-002-qd382",
    "procedure_or_topic": "ACADEMIC_REGULATION_PHASE2",
    "section": "Điều 12, khoản 2, tr.3",
    "excerpt": "Đối với mỗi học phần, sinh viên được đánh giá qua tối thiểu hai điểm thành phần, đối với các học phần có khối lượng nhỏ hơn 02 tín chỉ có thể chỉ có một điểm đánh giá.",
    "cohort_scope": "K2021_K2025",
    "covered_facets": [
      "GENERAL",
      "GRADING_CREDITS"
    ],
    "search_keywords": "điểm thành phần học phần số lượng tín chỉ",
    "sort_order": 2207
  },
  {
    "id": "uth-draft-20261229-lab-grade",
    "document_id": "src-002-qd382",
    "procedure_or_topic": "ACADEMIC_REGULATION_PHASE2",
    "section": "Điều 12, khoản 5, tr.4",
    "excerpt": "Đối với các học phần thí nghiệm, thực hành: Sinh viên phải tham dự đầy đủ các bài thí nghiệm, thực hành. Điểm trung bình cộng của điểm các bài thực hành trong học kỳ được làm tròn đến một chữ số thập phân là điểm học phần.",
    "cohort_scope": "K2021_K2025",
    "covered_facets": [
      "GENERAL",
      "GRADING_CREDITS"
    ],
    "search_keywords": "thực hành thí nghiệm cách tính điểm làm tròn",
    "sort_order": 2211
  },
  {
    "id": "uth-draft-20261229-leave-duration",
    "document_id": "src-001-qd750",
    "procedure_or_topic": "ACADEMIC_REGULATION_PHASE2",
    "section": "Điều 31, khoản 1, tr.26",
    "excerpt": "Thời gian nghỉ học tạm thời vì nhu cầu cá nhân tối đa không quá 01 năm học/ đợt xin nghỉ và được tính vào thời gian tối đa để tích lũy khối lượng tín chỉ cần phải tích lũy của chương trình đào tạo được quy định tại khoản 5 Điều 2 của Quy định này.",
    "cohort_scope": "K2021_K2025",
    "covered_facets": [
      "GENERAL",
      "DEADLINE_DURATION"
    ],
    "search_keywords": "bảo lưu nghỉ học tạm thời tối đa bao lâu một năm thời gian",
    "sort_order": 2201
  },
  {
    "id": "uth-draft-20261229-reassessment-limit",
    "document_id": "src-002-qd382",
    "procedure_or_topic": "ACADEMIC_REGULATION_PHASE2",
    "section": "Điều 12, khoản 4b, tr.3",
    "excerpt": "Sinh viên được phép tham gia đánh giá lại một (1) lần để cải thiện điểm thành phần của học phần từ không đạt thành đạt; trong trường hợp này, điểm học phần sau khi thi lại, đánh giá lại chỉ được giới hạn ở mức điểm tối đa 6,9 theo thang điểm 10;",
    "cohort_scope": "K2021_K2025",
    "covered_facets": [
      "GENERAL",
      "GRADING_CREDITS"
    ],
    "search_keywords": "thi lại đánh giá lại điểm thành phần tối đa 6,9",
    "sort_order": 2209
  },
  {
    "id": "uth-draft-20261229-reassessment-time",
    "document_id": "src-002-qd382",
    "procedure_or_topic": "ACADEMIC_REGULATION_PHASE2",
    "section": "Điều 12, khoản 4c, tr.3",
    "excerpt": "Thời gian tổ chức đánh giá lại một (01) điểm thành phần trong một học phần do giảng viên thực hiện trong thời gian tối đa 02 tuần kể từ ngày kết thúc giảng dạy học phần.",
    "cohort_scope": "K2021_K2025",
    "covered_facets": [
      "GENERAL",
      "DEADLINE_DURATION"
    ],
    "search_keywords": "đánh giá lại điểm thành phần thời gian hai tuần",
    "sort_order": 2210
  },
  {
    "id": "uth-draft-20261229-return",
    "document_id": "src-001-qd750",
    "procedure_or_topic": "ACADEMIC_REGULATION_PHASE2",
    "section": "Điều 31, khoản 4, tr.26",
    "excerpt": "Sinh viên nghỉ học tạm thời muốn trở lại học tiếp tại trường phải viết đơn xin nhập học lại (theo mẫu của Trường) kèm Quyết định nghỉ học tạm thời gửi Hiệu trưởng thông qua phòng Đào tạo ít nhất 05 tuần trước khi bắt đầu học kỳ chính mới.",
    "cohort_scope": "K2021_K2025",
    "covered_facets": [
      "GENERAL",
      "DEADLINE_DURATION"
    ],
    "search_keywords": "nhập học lại bảo lưu năm tuần trước học kỳ",
    "sort_order": 2204
  },
  {
    "id": "uth-draft-20261229-return-overdue",
    "document_id": "src-001-qd750",
    "procedure_or_topic": "ACADEMIC_REGULATION_PHASE2",
    "section": "Điều 31, khoản 5, tr.27",
    "excerpt": "Quá thời gian được phép cho nghỉ học tạm thời được ghi trong Quyết định nghỉ học tạm thời của Hiệu trưởng mà sinh viên không làm đơn xin nhập học lại mà không có lý do chính đáng thì sẽ bị xử lý buộc thôi học.",
    "cohort_scope": "K2021_K2025",
    "covered_facets": [
      "GENERAL",
      "ELIGIBILITY"
    ],
    "search_keywords": "quá hạn bảo lưu không nhập học lại buộc thôi học",
    "sort_order": 2205
  },
  {
    "id": "uth-draft-20261229-withdraw-return",
    "document_id": "src-001-qd750",
    "procedure_or_topic": "ACADEMIC_REGULATION_PHASE2",
    "section": "Điều 32, khoản 2, tr.27",
    "excerpt": "Sinh viên xin thôi học vì lý do cá nhân muốn quay trở lại học phải dự tuyển đầu vào như những thí sinh khác.",
    "cohort_scope": "K2021_K2025",
    "covered_facets": [
      "GENERAL",
      "ELIGIBILITY"
    ],
    "search_keywords": "xin thôi học tự nguyện nhập học lại tuyển sinh",
    "sort_order": 2206
  }
];
  for(const r of fixtures) await db.query(`insert into public.uth_document_passages(id,document_id,procedure_or_topic,section,excerpt,sort_order,cohort_scope,covered_facets,search_keywords,review_status)
  values($1,$2,$3,$4,$5,$6,$7,$8,$9,'APPROVED')`,[r.id,r.document_id,r.procedure_or_topic,r.section,r.excerpt,r.sort_order,r.cohort_scope,r.covered_facets,r.search_keywords]);
  try{
    for(const [q,ids,summary] of [
      ["K2023 hết bảo lưu muốn nhập học lại, phải nộp đơn trước bao nhiêu tuần?",["uth-draft-20261229-return"],/05 tuần/],
      ["K2024 quá thời hạn bảo lưu không nộp đơn nhập học lại thì bị xử lý ra sao?",["uth-draft-20261229-return-overdue"],/không có lý do chính đáng.*buộc thôi học/],
      ["K2025 đã thôi học vì lý do cá nhân muốn quay lại học có được không?",["uth-draft-20261229-withdraw-return"],/dự tuyển đầu vào/],
      ["K2024 vắng thi cuối kỳ có lý do chính đáng có được thi bù không?",["uth-draft-20261229-absent-assessment"],/có lý do chính đáng.*đợt khác/],
      ["K2023 thi lại điểm thành phần được mấy lần, tổ chức sau bao lâu?",["uth-draft-20261229-reassessment-limit","uth-draft-20261229-reassessment-time"],/6,9.*02 tuần/],
      ["K2024 điểm thực hành được tính như thế nào?",["uth-draft-20261229-lab-grade"],/trung bình cộng/],
      ["K2023 mỗi học phần có mấy điểm thành phần?",["uth-draft-20261229-component-count"],/tối thiểu hai/],
      ["Bảo lưu vì lý do cá nhân có tính vào thời gian đào tạo tối đa không?",["uth-draft-20261229-leave-duration","uth-reg26-leave-count"],/được tính vào thời gian tối đa.*được tính vào thời gian đào tạo tối đa/],
    ]){
      const res=await ask(q);
      assert.equal(res.status,"EXACT_MATCH",q+" "+JSON.stringify(res));
      assert.deepEqual(res.citations.map(c=>c.id),ids,q);
      assert.match(res.citations.map(c=>c.excerpt).join(" "),summary);
      assertSourceExtractiveAnswer(res);
    }
    const linkedReturn=await ask("K2023 sau khi tạm nghỉ học muốn quay lại trường nộp trước mấy tuần, hết hạn không nộp đơn thì sao?");
    assert.equal(linkedReturn.status,"EXACT_MATCH",JSON.stringify(linkedReturn));
    assert.deepEqual(linkedReturn.citations.map(c=>c.id),["uth-draft-20261229-return","uth-draft-20261229-return-overdue"]);
    assertSourceExtractiveAnswer(linkedReturn);
    assert.ok(linkedReturn.context);
    const returnDocs=await ask("Cần chuẩn bị gì?",{context:linkedReturn.context},true,true);
    assert.equal(returnDocs.status,"EXACT_MATCH",JSON.stringify(returnDocs));
    assert.deepEqual(returnDocs.citations.map(c=>c.id),["uth-draft-20261229-return"]);
    const returnDeadline=await ask("Còn hạn nộp?",{context:returnDocs.context},true,true);
    assert.equal(returnDeadline.status,"EXACT_MATCH",JSON.stringify(returnDeadline));
    assert.deepEqual(returnDeadline.citations.map(c=>c.id),["uth-draft-20261229-return"]);
    const no2026=await ask("K2026",{context:returnDeadline.context},true,true);
    assert.notEqual(no2026.status,"EXACT_MATCH");
    assert.deepEqual(no2026.citations,[]);
    const currentInterval=await ask("K2026 giữa hai lần tạm nghỉ học phải học lại bao lâu, thời gian nghỉ có tính vào thời gian đào tạo không?");
    assert.equal(currentInterval.status,"EXACT_MATCH",JSON.stringify(currentInterval));
    assert.deepEqual(currentInterval.citations.map(c=>c.id),["uth-reg26-leave-personal-condition","uth-reg26-leave-personal-duration","uth-reg26-leave-count"]);
    assert.ok(!currentInterval.citations.some(c=>c.id==="uth-reg26-retake"));
    const resumed=await ask("K2023 đi học lại sau khi bảo lưu cần làm gì?");
    assert.equal(resumed.status,"EXACT_MATCH",JSON.stringify(resumed));
    assert.deepEqual(resumed.citations.map(c=>c.id),["uth-draft-20261229-return"]);
    const interrupted=await ask("K2026 tạm dừng việc học vì lý do cá nhân tối đa bao lâu?");
    assert.equal(interrupted.status,"EXACT_MATCH",JSON.stringify(interrupted));
    assert.ok(interrupted.citations.some(c=>c.id==="uth-reg26-leave-personal-duration"));
    for(const q of [
      "K2026 hết bảo lưu muốn nhập học lại phải nộp đơn trước bao nhiêu tuần?",
      "K2026 hết thời hạn nghỉ học tạm thời không làm thủ tục trở lại có bị buộc thôi học không?",
      "K2023 đợt điều chỉnh đăng ký học phần có thể hủy môn không?",
      "K2023 thi lại có phải học lại cả môn không?",
      "K2023 đăng ký tối đa 20 tín chỉ và học phí một tín chỉ bao nhiêu?",
    ]){
      const res=await ask(q);assert.notEqual(res.status,"EXACT_MATCH",q);assert.equal(res.citations.length,0,q);
    }
    // A retrieved time clause is insufficient when the companion is revoked.
    await db.exec("update public.uth_document_passages set review_status='WITHDRAWN' where id='uth-draft-20261229-reassessment-limit'");
    const missing=await ask("K2023 thi lại điểm thành phần được mấy lần, tổ chức sau bao lâu?");
    assert.notEqual(missing.status,"EXACT_MATCH");assert.equal(missing.citations.length,0);
  }finally{await db.query("delete from public.uth_document_passages where id=any($1::text[])",[fixtures.map(r=>r.id)]);}
});

test("one explicit scope is preserved across independent clauses without inventing a cohort year",async()=>{
  const old=await ask("K2025 1 tín chỉ lý thuyết có bao nhiêu tiết, nợ học phí thì có đăng ký học phần kỳ tới được không?");
  assert.equal(old.status,"EXACT_MATCH",JSON.stringify(old));
  assert.ok(old.citations.some(c=>c.id==="uth-aca-002"));
  assert.ok(old.citations.some(c=>c.id==="uth-aca-011"));
  assert.ok(old.citations.every(c=>/K2021–K2025/.test(c.section+" "+c.version)));
  const cross=await ask("K2026 bảo lưu vì lý do cá nhân tối đa bao lâu, thời gian đào tạo tối đa bao lâu?");
  assert.notEqual(cross.status,"EXACT_MATCH","do not silently drop an independently requested linked group above the wire cap");
});
test("exact evidence expansion is scoped to approved caller-visible IDs and rejects oversized and duplicate requests",async()=>{
  const allowed=(await asStudent(async()=> (await db.query("select id from public.lookup_uth_regulation_evidence_unit(array['uth-aca-005','uth-aca-005-b'])")).rows)).map(r=>r.id);
  assert.deepEqual(allowed,["uth-aca-005","uth-aca-005-b"]);
  for(const ids of [["uth-aca-005","uth-aca-005"],["uth-aca-005","uth-aca-005-b","uth-aca-006","uth-aca-006-b"],["bad id"]]){
    const rows=await asStudent(async()=> (await db.query("select id from public.lookup_uth_regulation_evidence_unit($1::text[])",[ids])).rows);
    assert.equal(rows.length,0);
  }
  const grants=(await db.query(`select has_function_privilege('authenticated','public.lookup_uth_regulation_evidence_unit(text[])','EXECUTE') student,has_function_privilege('anon','public.lookup_uth_regulation_evidence_unit(text[])','EXECUTE') anon,has_function_privilege('service_role','public.lookup_uth_regulation_evidence_unit(text[])','EXECUTE') service`)).rows[0];
  assert.deepEqual(grants,{student:true,anon:false,service:false});
  await db.exec("update public.uth_document_passages set review_status='WITHDRAWN' where id='uth-aca-005-b'");
  try{
    const rows=await asStudent(async()=> (await db.query("select id from public.lookup_uth_regulation_evidence_unit(array['uth-aca-005','uth-aca-005-b'])")).rows);
    assert.deepEqual(rows.map(r=>r.id),["uth-aca-005"]);
  }finally{await db.exec("update public.uth_document_passages set review_status='APPROVED' where id='uth-aca-005-b'");}
});


test("new academic clarification capability preserves a verified unresolved topic without publishing evidence",async()=>{
  const question="Đăng ký học phần tối đa bao nhiêu tín chỉ học kỳ chính?";
  const legacy=await ask(question);
  assert.equal(legacy.status,"INSUFFICIENT_EVIDENCE");
  assert.equal(legacy.clarificationText,undefined,"old clients never receive the new envelope");
  const pending=await ask(question,{},true);
  assert.equal(pending.status,"INSUFFICIENT_EVIDENCE");
  assert.match(pending.clarificationText,/khóa/);
  assert.deepEqual(pending.citations,[]);
  assert.equal(pending.aiSummary,undefined);
  assert.ok(pending.context,"relevant approved evidence anchors the unresolved topic");
  const refined=await ask("K2026",{context:pending.context},true);
  assert.equal(refined.status,"EXACT_MATCH",JSON.stringify(refined));
  assert.ok(refined.citations.some(c=>c.id==="uth-reg26-max-credits"));
  assert.ok(refined.citations.every(c=>c.id.startsWith("uth-reg26-")));
  assert.equal(refined.clarificationText,undefined);
  // Expired or tampered token cannot pick a cohort or disclose evidence.
  const invalid=await ask("K2026",{context:pending.context+"x"},true);
  assert.equal(invalid.messageCode,"CONTEXT_EXPIRED");
  assert.deepEqual(invalid.citations,[]);
  const unsupported=await ask("K2026 bảo lưu vì bệnh nặng tối đa bao lâu?",{},true);
  assert.notEqual(unsupported.status,"EXACT_MATCH");
  assert.match(unsupported.clarificationText,/nghỉ học tạm thời/);
  assert.ok((unsupported.followUps??[]).every(p=>!/học phí|điểm học phần|học cải thiện/.test(p)));
});

test("signed credit load refinement presents the restricted claim instead of the ordinary cap",async()=>{
  for(const expanded of [false,true]){
    const initial=await ask("K2023 đăng ký tối đa bao nhiêu tín chỉ mỗi học kỳ chính?",{},true,expanded);
    assert.equal(initial.status,"EXACT_MATCH");
    assert.ok(initial.context);
    const warning=await ask("Còn bị cảnh báo học tập thì sao?",{context:initial.context},true,expanded);
    assert.equal(warning.status,"EXACT_MATCH",JSON.stringify(warning));
    assert.ok(warning.context);
    assert.ok(warning.citations.some(c=>c.id==="uth-aca-006-b"));
    assert.match(warning.aiSummary,/cảnh báo học tập.*14 tín chỉ/i);
    const first=warning.aiSummary.indexOf("14 tín chỉ"),ordinary=warning.aiSummary.indexOf("20 tín chỉ");
    assert.ok(ordinary<0||first<ordinary,warning.aiSummary);
    assert.ok(warning.aiSummary.length<=(expanded?1000:360));
    if(expanded)assert.ok(warning.aiSummary.includes("Quy định liên quan"),warning.aiSummary);
    const current=await ask("Còn K2026?",{context:warning.context},true,expanded);
    assert.equal(current.status,"EXACT_MATCH",JSON.stringify(current));
    assert.deepEqual(current.citations.map(c=>c.id),["uth-reg26-max-credit-warning","uth-reg26-mhk"]);
    assert.ok(!current.aiSummary.includes("14 tín chỉ"));
    const level=await ask("Mức 2 thì sao?",{context:current.context},true,expanded);
    assert.equal(level.status,"EXACT_MATCH",JSON.stringify(level));
    assert.deepEqual(level.citations.map(c=>c.id),["uth-reg26-max-credit-warning","uth-reg26-mhk"]);
    assert.match(level.aiSummary,/mức 2.*Mhk/i);
    const switchTopic=await ask("K2026 khi nào bị cảnh báo học tập?",{context:level.context},true,expanded);
    assert.equal(switchTopic.status,"EXACT_MATCH");
    assert.ok(switchTopic.citations.some(c=>c.id==="uth-reg26-warning-criteria-ab"));
    assert.ok(!switchTopic.citations.some(c=>c.id==="uth-reg26-max-credit-warning"));
    const negative=await ask("Còn không bị cảnh báo học tập thì sao?",{context:warning.context},true,expanded);
    assert.notEqual(negative.status,"EXACT_MATCH");
    assert.deepEqual(negative.citations,[]);
  }
});

test("expanded academic evidence is capability-gated and preserves all linked conditions",async()=>{
  const query="K2023 đồ án bảo vệ online có thể hơn 50% trọng số không?";
  const legacy=await ask(query,{},true,false);
  const expanded=await ask(query,{},true,true);
  assert.equal(legacy.status,"EXACT_MATCH");
  assert.equal(expanded.status,"EXACT_MATCH");
  assert.ok(legacy.aiSummary.length<=360);
  assert.ok(expanded.aiSummary.length>360&&expanded.aiSummary.length<=1000,expanded.aiSummary);
  assert.deepEqual(expanded.citations.map(c=>c.id),legacy.citations.map(c=>c.id));
  for(const citation of expanded.citations)assert.ok(expanded.aiSummary.includes(citation.excerpt));
});

test("unsupported restrictive standing cannot substitute a general cap",async()=>{
  const original=await ask("K2023 đăng ký tối đa bao nhiêu tín chỉ mỗi kỳ chính?",{},true,true);
  assert.ok(original.context);
  const unsupported=await ask("Còn học lực khá thì sao?",{context:original.context},true,true);
  // The reviewed legacy text establishes a rule for trung bình trở lên,
  // not a separately stated exception/cap for học lực khá. Do not claim
  // the latter merely by reusing the ordinary cap.
  assert.equal(unsupported.status,"INSUFFICIENT_EVIDENCE",JSON.stringify(unsupported));
  assert.deepEqual(unsupported.citations,[]);
  assert.equal(unsupported.aiSummary,undefined);
});

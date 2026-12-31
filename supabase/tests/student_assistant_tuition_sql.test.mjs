import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import { resolve } from "node:path";
import test from "node:test";
import { pathToFileURL } from "node:url";
import { createStudentAssistantHandler } from "../functions/student-assistant/handler.ts";
import { issueRegulationContext } from "../functions/student-assistant/context.ts";

if (!process.env.PGLITE_ROOT) {
  throw new Error("Set PGLITE_ROOT to the extracted @electric-sql/pglite package directory");
}
const [{ PGlite }, { pg_trgm }] = await Promise.all([
  import(pathToFileURL(resolve(process.env.PGLITE_ROOT, "dist/index.js")).href),
  import(pathToFileURL(resolve(process.env.PGLITE_ROOT, "dist/contrib/pg_trgm.js")).href),
]);
const db = new PGlite({ extensions: { pg_trgm } });
const adminId = "10000000-0000-4000-8000-000000000001";
const organizerId = "10000000-0000-4000-8000-000000000002";
const studentId = "10000000-0000-4000-8000-000000000003";
await db.exec(`
  create role anon;
  create role authenticated;
  create role service_role bypassrls;
  create schema auth;
  create table auth.users (id uuid primary key);
  insert into auth.users values ('${adminId}'), ('${organizerId}'), ('${studentId}');
  create table public.profiles (id uuid primary key references auth.users(id), role text not null);
  insert into public.profiles values ('${adminId}','admin'), ('${organizerId}','organizer'), ('${studentId}','student');
  create function auth.uid() returns uuid language sql stable
    as $$ select nullif(pg_catalog.current_setting('request.jwt.claim.sub',true),'')::uuid $$;
  create function auth.jwt() returns jsonb language sql stable
    as $$ select coalesce(nullif(pg_catalog.current_setting('request.jwt.claims',true),''),'{}')::jsonb $$;
  create function public.is_admin() returns boolean language sql stable security definer set search_path = ''
    as $$ select exists(select 1 from public.profiles p where p.id = (select auth.uid()) and p.role = 'admin') $$;
  grant usage on schema public,auth to anon,authenticated,service_role;
  grant execute on function auth.uid(),auth.jwt() to anon,authenticated,service_role;
  grant execute on function public.is_admin() to authenticated,service_role;
`);
for (const file of [
  "supabase/migrations/20261217193000_student_assistant_restricted_rag.sql",
  "supabase/migrations/20261229025411_uth_verified_tuition_rates.sql",
  "supabase/migrations/20261229124019_uth_latest_verified_tuition_rate.sql",
]) await db.exec(await readFile(file,"utf8"));
const seed = JSON.parse(await readFile("supabase/seeds/uth_tuition_2026_2027_draft.json","utf8"));
const sourceId = seed.source.id;
async function asRole(role, sub, fn, isAnonymous = false) {
  await db.query("select set_config('request.jwt.claim.sub',$1,false),set_config('request.jwt.claims',$2,false)", [
    sub ?? "", JSON.stringify({ sub, role, is_anonymous: isAnonymous }),
  ]);
  await db.exec(`set role ${role}`);
  try { return await fn(); }
  finally { await db.exec("reset role"); }
}
const admin = (fn) => asRole("authenticated",adminId,fn);
const student = (fn) => asRole("authenticated",studentId,fn);
const organizer = (fn) => asRole("authenticated",organizerId,fn);
const anonymous = (fn) => asRole("authenticated",adminId,fn,true);
const anon = (fn) => asRole("anon",null,fn);
const service = (fn) => asRole("service_role",null,fn);
const impersonation = (fn) => asRole("authenticated",null,fn);
const importDraft = (data = seed, runAs = admin) => runAs(() => db.query(
  "select * from public.admin_import_uth_tuition_draft($1::jsonb,$2::jsonb)",
  [JSON.stringify(data.source), JSON.stringify(data.rates)],
));
const review = (id = sourceId, status = "APPROVED", runAs = admin) => runAs(() => db.query(
  "select * from public.admin_review_uth_tuition_source($1,$2)", [id,status],
));
const lookup = (year,cohort,program,language,level="UNDERGRADUATE",runAs=student) => runAs(() => db.query(
  "select * from public.lookup_uth_tuition_rate($1,$2,$3,$4,$5)",[year,cohort,program,language,level],
));
const latest = (cohort,program,language,level="UNDERGRADUATE",runAs=student) => runAs(() => db.query(
  "select * from public.lookup_latest_uth_tuition_rate($1,$2,$3,$4)",[cohort,program,language,level],
));
const list = (runAs=admin) => runAs(() => db.query("select * from public.admin_list_uth_tuition_rates()"));
const changeSource = (suffix, rates, source={}) => ({
  source:{...seed.source,id:`src-synthetic-${suffix}`,revision:`TEST-${suffix}`,...source},
  rates:rates.map((r,i)=>({...r,id:`tuition-synthetic-${suffix}-${i}`})),
});

test.beforeEach(async () => {
  await db.exec("delete from public.uth_tuition_rates; delete from public.uth_tuition_sources;");
});
test.after(() => db.close());

test("draft imports ten rows without exposing them through any student or service lookup", async () => {
  const result = await importDraft();
  assert.deepEqual(result.rows,[{source_id:sourceId,review_status:"DRAFT",rate_count:10}]);
  assert.equal((await list()).rows.length,10);
  assert.ok((await list()).rows.every(r=>r.review_status==="DRAFT"&&r.reviewed_at===null&&r.source_rate_count===10));
  for (const role of [student, organizer, anonymous, impersonation]) {
    assert.equal((await role(()=>db.query("select id from public.uth_tuition_rates"))).rows.length,0);
    assert.equal((await role(()=>db.query("select id from public.uth_tuition_sources"))).rows.length,0);
  }
  for (const role of [student, admin, service, anonymous, impersonation]) {
    assert.equal((await lookup(2026,2023,"STANDARD","NOT_APPLICABLE","UNDERGRADUATE",role)).rows.length,0);
  }
  assert.equal((await db.query("select count(*)::int AS count from public.uth_document_passages")).rows[0].count,0);
});

test("all admin RPCs reject students, organizers, anonymous users, unauthenticated and service direct callers", async () => {
  for (const role of [student,organizer,anonymous,anon,service,impersonation]) {
    await assert.rejects(()=>importDraft(seed,role));
    await assert.rejects(()=>review(sourceId,"APPROVED",role));
    await assert.rejects(()=>list(role));
  }
  await importDraft();
  await assert.rejects(()=>student(()=>db.exec(`update public.uth_tuition_sources set review_status='APPROVED'`)));
  await assert.rejects(()=>admin(()=>db.exec(`update public.uth_tuition_rates set amount_vnd=1`)));
  await assert.rejects(()=>service(()=>db.exec(`update public.uth_tuition_sources set review_status='APPROVED'`)));
  await assert.rejects(()=>admin(()=>db.exec("update public.uth_tuition_mutation_guard set generation=0")));
  await assert.rejects(()=>service(()=>db.exec("delete from public.uth_tuition_mutation_guard")));
  await assert.rejects(()=>anon(()=>db.query("select id from public.uth_tuition_sources")));
  await assert.rejects(()=>lookup(2026,2023,"STANDARD","NOT_APPLICABLE","UNDERGRADUATE",anon));
});

test("explicit approval exposes exact official rates, provenance, and nullable cohort bounds", async () => {
  await importDraft();
  const approval=await review();
  assert.deepEqual(approval.rows,[{source_id:sourceId,review_status:"APPROVED",rate_count:10}]);
  const cases = [
    [2000,"STANDARD","NOT_APPLICABLE",400000],
    [2023,"STANDARD","NOT_APPLICABLE",400000],
    [2024,"STANDARD","NOT_APPLICABLE",400000],
    [2025,"STANDARD","NOT_APPLICABLE",450000],
    [2026,"STANDARD","NOT_APPLICABLE",515000],
    [2022,"ADVANCED","NOT_APPLICABLE",850000],
    [2023,"ADVANCED","NOT_APPLICABLE",850000],
    [2024,"ADVANCED","NOT_APPLICABLE",980000],
    [2025,"ADVANCED","NOT_APPLICABLE",980000],
    [2026,"ADVANCED","NOT_APPLICABLE",1120000],
    [2023,"ENGLISH","VI",850000],
    [2023,"ENGLISH","EN",1330000],
    [2024,"ENGLISH","VI",980000],
    [2025,"ENGLISH","EN",1500000],
    [2026,"ENGLISH","VI",980000],
    [2026,"ENGLISH","EN",1500000],
  ];
  for (const [cohort,program,language,amount] of cases) {
    const {rows}=await lookup(2026,cohort,program,language);
    assert.equal(rows.length,1);
    assert.equal(rows[0].amount_vnd,amount);
    assert.equal(rows[0].source_sha256,seed.source.source_sha256);
    assert.equal(rows[0].source_url,seed.source.source_url);
    assert.equal(rows[0].source_page,3);
    assert.ok(rows[0].verified_at);
  }
  assert.equal((await lookup(2026,2023,"STANDARD","NOT_APPLICABLE")).rows[0].cohort_min,null);
  assert.equal((await student(()=>db.query("select id from public.uth_tuition_rates"))).rows.length,10);
  assert.equal((await anonymous(()=>db.query("select id from public.uth_tuition_rates"))).rows.length,0);
  await assert.rejects(()=>student(()=>db.query("select reviewed_by from public.uth_tuition_sources")));
  await assert.rejects(()=>student(()=>db.query("select imported_by from public.uth_tuition_sources")));
});

test("no inference across years, program, level, English module language, or uncovered cohorts", async () => {
  await importDraft(); await review();
  for (const args of [
    [2027,2026,"STANDARD","NOT_APPLICABLE","UNDERGRADUATE"],
    [2025,2025,"STANDARD","NOT_APPLICABLE","UNDERGRADUATE"],
    [2026,2027,"STANDARD","NOT_APPLICABLE","UNDERGRADUATE"],
    [2026,null,"STANDARD","NOT_APPLICABLE","UNDERGRADUATE"],
    [2026,2026,null,"NOT_APPLICABLE","UNDERGRADUATE"],
    [2026,2026,"ENGLISH",null,"UNDERGRADUATE"],
    [2026,2026,"ENGLISH","NOT_APPLICABLE","UNDERGRADUATE"],
    [2026,2022,"ENGLISH","VI","UNDERGRADUATE"],
    [2026,2025,"STANDARD","EN","UNDERGRADUATE"],
    [2026,2025,"STANDARD","NOT_APPLICABLE","MASTERS"],
    [2026,2025,"ADVANCED","NOT_APPLICABLE",null],
  ]) assert.equal((await lookup(...args)).rows.length,0,JSON.stringify(args));
});

test("exact import is idempotent even reordered and won't mutate approved price or evidence",async()=>{
  await importDraft();
  const reversed={source:seed.source,rates:[...seed.rates].reverse()};
  assert.equal((await importDraft(reversed)).rows[0].rate_count,10);
  await review();
  const observed=(await lookup(2026,2025,"STANDARD","NOT_APPLICABLE")).rows[0];
  assert.equal((await importDraft(reversed)).rows[0].review_status,"APPROVED");
  const changed=structuredClone(seed); changed.rates[1].amount_vnd=1;
  await assert.rejects(()=>importDraft(changed), /TUITION_SOURCE_IMMUTABLE/);
  changed.source=structuredClone(seed.source); changed.source.source_sha256="b".repeat(64);
  await assert.rejects(()=>importDraft(changed), /TUITION_SOURCE_IMMUTABLE/);
  assert.deepEqual((await lookup(2026,2025,"STANDARD","NOT_APPLICABLE")).rows[0],observed);
  assert.equal((await list()).rows.length,10);
});

test("invalid and overlapping payloads roll back all source and row writes",async()=>{
  const mutations = [
    d=>d.source.review_status="APPROVED",
    d=>d.source.source_url="https://daotao.ut.edu.vn.evil.test/file.pdf",
    d=>d.source.source_url=seed.source.source_url+"#page=3",
    d=>d.source.source_sha256="bad",
    d=>d.source.source_date="2099-01-01",
    d=>d.rates[0].amount_vnd=-1,
    d=>d.rates[0].amount_vnd=100000001,
    d=>d.rates[0].amount_vnd="400000",
    d=>d.rates[0].amount_vnd=400000.5,
    d=>d.rates[0].academic_year_start=2023,
    d=>d.rates[0].cohort_max=null,
    d=>delete d.rates[0].cohort_min,
    d=>d.rates[1].cohort_min=2026,
    d=>d.rates[0].module_language="EN",
    d=>d.rates[0].level="MASTERS",
    d=>d.rates[0].source_page=0,
    d=>d.rates[0].section="<script>",
    d=>d.rates[0].section="a".repeat(65),
    d=>d.rates[0].review_status="APPROVED",
    d=>d.rates.push({...d.rates[0]}),
    d=>d.rates.push({...d.rates[0],id:"crossed-range",cohort_min:2023,cohort_max:2025}),
  ];
  for(const mutation of mutations){
    const data=structuredClone(seed); mutation(data);
    await assert.rejects(()=>importDraft(data));
    assert.equal((await db.query("select count(*)::int AS count from public.uth_tuition_sources")).rows[0].count,0);
    assert.equal((await list()).rows.length,0);
  }
});

test("overlapping source approvals fail; withdrawal hides entire source before corrected publication",async()=>{
  await importDraft(); await review();
  const conflict=changeSource("conflict",[{
    ...seed.rates[0],cohort_min:2024,cohort_max:2024,amount_vnd:410000,
  }]);
  await importDraft(conflict);
  await assert.rejects(()=>review(conflict.source.id),/OVERLAPPING_PUBLISHED_TUITION_RATES/);
  assert.equal((await lookup(2026,2024,"STANDARD","NOT_APPLICABLE")).rows[0].amount_vnd,400000);
  assert.equal((await list()).rows.find(r=>r.source_id===conflict.source.id).review_status,"DRAFT");
  assert.equal((await list()).rows.find(r=>r.source_id===conflict.source.id).source_rate_count,1);
  await review(sourceId,"WITHDRAWN");
  assert.equal((await lookup(2026,2024,"STANDARD","NOT_APPLICABLE")).rows.length,0);
  assert.equal((await lookup(2026,2024,"STANDARD","NOT_APPLICABLE","UNDERGRADUATE",service)).rows.length,0);
  await assert.rejects(()=>review(sourceId,"APPROVED"),/TUITION_SOURCE_WITHDRAWN/);
  await review(conflict.source.id);
  assert.equal((await lookup(2026,2024,"STANDARD","NOT_APPLICABLE")).rows[0].amount_vnd,410000);
});

test("separate academic years and program/language dimensions do not falsely overlap",async()=>{
  await importDraft(); await review();
  const newRates=changeSource("separate",[
    {...seed.rates[0],academic_year_start:2027,cohort_min:2024,cohort_max:2024},
    {...seed.rates[6],cohort_min:2022,cohort_max:2022},
  ]);
  await importDraft(newRates); await review(newRates.source.id);
  assert.equal((await lookup(2027,2024,"STANDARD","NOT_APPLICABLE")).rows[0].amount_vnd,400000);
  assert.equal((await lookup(2026,2022,"ENGLISH","VI")).rows[0].amount_vnd,850000);
  assert.equal((await lookup(2026,2022,"ENGLISH","EN")).rows.length,0);
});

test("withdrawn erroneous draft can be replaced using new row IDs and identical source bytes",async()=>{
  await importDraft(); await review(sourceId,"WITHDRAWN");
  const fixed=changeSource("fixed",seed.rates,{revision:seed.source.revision});
  await importDraft(fixed); await review(fixed.source.id);
  assert.equal((await lookup(2026,2024,"STANDARD","NOT_APPLICABLE")).rows[0].source_id,fixed.source.id);
});

test("actual handler renders all ten approved fee rows with official citations and never leaks drafts", async () => {
  await importDraft();
  let dbReads = 0;
  const handler = createStudentAssistantHandler({
    enabled: true, consumeRequest: () => "allowed",
    contextSecret:"isolated-tuition-context-secret-32-bytes",
    documents: { query: () => { throw new Error("Unexpected generic RAG"); } },
    synthesizeAnswer: () => { throw new Error("Unexpected model"); },
    tuition: async key => {
      dbReads++;
      const result = await student(() => db.query(
        "select coalesce(jsonb_agg(to_jsonb(r)), '[]'::jsonb) as rows from public.lookup_uth_tuition_rate($1,$2,$3,$4,$5) r",
        [key.academicYearStart,key.cohort,key.program,key.moduleLanguage,key.level],
      ));
      return result.rows[0].rows;
    },
  });
  const query = async (question,context) => {
    const req = new Request("https://mock/student-assistant?regulationHints=1&tuitionClarification=1", {
      method: "POST", headers: { "content-type": "application/json" },
      body: JSON.stringify({ requestId: "10000000-0000-4000-8000-000000000004", question, locale:"vi",
        documentCitations: true, aiAnswer:true, providerConsentVersion:1,groqConsent:true,...(context?{context}:{}) }),
    });
    const resp = await handler(req, { jwtClaims:{ sub:studentId,session_id:"isolated-tuition-session",role:"authenticated",aud:"authenticated",is_anonymous:false },
      supabase:{ from: () => { throw new Error("Unexpected search table"); } } });
    return resp.json();
  };
  const question = "Học phí 1 tín chỉ K2023 hệ chuẩn 2026-2027?";
  assert.equal((await query(question)).status, "INSUFFICIENT_EVIDENCE");
  await review();
  for (const rate of seed.rates) {
    const cohort = rate.cohort_max ?? rate.cohort_min;
    const program = rate.program === "STANDARD" ? "hệ chuẩn" : rate.program === "ADVANCED" ? "chất lượng cao" : "hệ tiếng Anh";
    const language = rate.module_language === "NOT_APPLICABLE" ? "" : rate.module_language === "VI" ? " môn tiếng Việt" : " môn tiếng Anh";
    const payload = await query(`Học phí 1 tín chỉ K${cohort} ${program}${language} năm học 2026-2027?`);
    assert.equal(payload.status, "EXACT_MATCH", JSON.stringify(payload));
    assert.match(payload.aiSummary, new RegExp(String(new Intl.NumberFormat("vi-VN").format(rate.amount_vnd)).replaceAll(".", "\\.")));
    assert.equal(payload.citations[0].id, rate.id);
    assert.equal(payload.citations[0].url, seed.source.source_url);
    assert.match(payload.citations[0].section, /tr\. 3/);
    assert.equal(payload.usedGroq, false);
  }
  for(const [q,amount] of [
    ["K23 hệ chuẩn năm học 26-27 đăng ký 3 tín chỉ hết bao nhiêu?", "1.200.000"],
    ["K23 hệ chuẩn 26-27, đăng kí 3tc phải đóng bao nhiêu?", "1.200.000"],
    ["HP K23 hệ chuẩn 26-27 3 tín bao nhiu?", "1.200.000"],
    ["Chi phí mỗi tín K23 hệ chuẩn 26-27?", "400.000"],
    ["Mức thu tín chỉ K23 hệ chuẩn 26-27?", "400.000"],
  ]){
    const payload=await query(q);
    assert.equal(payload.status,"EXACT_MATCH",JSON.stringify(payload));
    assert.ok(payload.aiSummary.includes(amount));
    assert.equal(payload.citations[0].url,seed.source.source_url);
    assert.equal(payload.usedGroq,false);
  }
  // A valid previous regulation token must not bind a new explicitly
  // monetary question to the old source/operation. The new token is tuition.
  const priorReg=await issueRegulationContext({
    procedure:"ACADEMIC_REGULATION_PHASE2",cohortScope:"K2021_K2025",
    anchorQuery:"K2023 được đăng ký tối đa bao nhiêu tín chỉ?",citationIds:["uth-aca-006"],
  },studentId,"isolated-tuition-session","isolated-tuition-context-secret-32-bytes",Date.now());
  assert.ok(priorReg);
  const switched=await query("HP K23 hệ chuẩn 26-27 3 tín bao nhiu?",priorReg);
  assert.equal(switched.status,"EXACT_MATCH",JSON.stringify(switched));
  assert.match(switched.aiSummary,/1\.200\.000/);
  assert.ok(switched.context);
  const previous=await query("Mức thu tín chỉ K23 hệ chuẩn 26-27?");
  assert.ok(previous.context);
  const edited=await query("Tính cho 4",previous.context);
  assert.equal(edited.status,"EXACT_MATCH",JSON.stringify(edited));
  assert.match(edited.aiSummary,/1\.600\.000/);
  const beforeAdversarial=dbReads;
  for(const q of [
    "K23 hệ chuẩn 26-27 chi phí bao nhiêu?",
    "Học phí khóa 23 tín chỉ hệ chuẩn 26-27",
    "Học phí 3 tín chỉ K23 hệ chuẩn 26-27 học kỳ 3?",
    "K23 hệ chuẩn 26-27 đăng ký 3 tín chỉ phải đóng bao nhiêu tiền và học kỳ 3",
    "Học phí 3 tín chỉ K23 hệ chuẩn 26-27 giảm 50%",
    "Học phí 3 tín chỉ K23 hệ chuẩn 26-27 mỗi tín chỉ?",
  ]){
    const payload=await query(q);
    assert.equal(payload.status,"INSUFFICIENT_EVIDENCE",JSON.stringify(payload));
    assert.deepEqual(payload.citations,[]);
    assert.equal(payload.aiSummary,undefined);
  }
  assert.equal(dbReads,beforeAdversarial);
  const beforeMissing = dbReads;
  assert.equal((await query("1 tín chỉ giá báo nhiêu")).status, "INSUFFICIENT_EVIDENCE");
  assert.equal(dbReads, beforeMissing);
  await review(sourceId,"WITHDRAWN");
  assert.equal((await query(question)).status, "INSUFFICIENT_EVIDENCE");
});

test("latest published year is explicit data, not calendar inference or a different programme",async()=>{
  await importDraft();
  for (const role of [student,admin,service,anonymous,impersonation]) {
    assert.equal((await latest(2024,"STANDARD","NOT_APPLICABLE","UNDERGRADUATE",role)).rows.length,0);
  }
  await assert.rejects(()=>latest(2024,"STANDARD","NOT_APPLICABLE","UNDERGRADUATE",anon));
  await review();
  assert.deepEqual((await latest(2024,"STANDARD","NOT_APPLICABLE")).rows,
    (await lookup(2026,2024,"STANDARD","NOT_APPLICABLE")).rows);
  const older=changeSource("older",[{
    ...seed.rates[0],academic_year_start:2025,cohort_min:2024,cohort_max:2024,amount_vnd:380000,
  }]);
  await importDraft(older); await review(older.source.id);
  const newer=changeSource("newer",[{
    ...seed.rates[0],academic_year_start:2027,cohort_min:2024,cohort_max:2024,amount_vnd:490000,
  }]);
  await importDraft(newer);
  assert.equal((await latest(2024,"STANDARD","NOT_APPLICABLE")).rows[0].academic_year_start,2026);
  await review(newer.source.id);
  assert.equal((await latest(2024,"STANDARD","NOT_APPLICABLE")).rows[0].academic_year_start,2027);
  assert.equal((await latest(2024,"STANDARD","NOT_APPLICABLE")).rows[0].amount_vnd,490000);
  assert.equal((await latest(2024,"STANDARD","NOT_APPLICABLE")).rows[0].source_id,newer.source.id);
  assert.equal((await lookup(2026,2024,"STANDARD","NOT_APPLICABLE")).rows[0].amount_vnd,400000);
  assert.equal((await lookup(2025,2024,"STANDARD","NOT_APPLICABLE")).rows[0].amount_vnd,380000);
  assert.equal((await latest(2025,"STANDARD","NOT_APPLICABLE")).rows[0].academic_year_start,2026);
  assert.equal((await latest(2024,"ADVANCED","NOT_APPLICABLE")).rows[0].amount_vnd,980000);
  assert.equal((await latest(2024,"ENGLISH","EN")).rows[0].amount_vnd,1500000);
  assert.equal((await latest(2024,"ENGLISH","VI")).rows[0].amount_vnd,980000);
  for (const args of [
    [2028,"STANDARD","NOT_APPLICABLE","UNDERGRADUATE"],
    [2024,"ENGLISH","NOT_APPLICABLE","UNDERGRADUATE"],
    [2024,"STANDARD","VI","UNDERGRADUATE"],
    [2024,"STANDARD","NOT_APPLICABLE","MASTERS"],
    [null,"STANDARD","NOT_APPLICABLE","UNDERGRADUATE"],
    [2024,null,"NOT_APPLICABLE","UNDERGRADUATE"],
    [2024,"STANDARD",null,"UNDERGRADUATE"],
  ]) assert.equal((await latest(...args)).rows.length,0);
  for (const role of [anonymous,impersonation]) {
    assert.equal((await latest(2024,"STANDARD","NOT_APPLICABLE","UNDERGRADUATE",role)).rows.length,0);
  }
  await review(newer.source.id,"WITHDRAWN");
  assert.equal((await latest(2024,"STANDARD","NOT_APPLICABLE")).rows[0].academic_year_start,2026);
  assert.equal((await latest(2024,"STANDARD","NOT_APPLICABLE","UNDERGRADUATE",service)).rows[0].academic_year_start,2026);
});

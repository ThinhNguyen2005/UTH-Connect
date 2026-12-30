import assert from "node:assert/strict";
import test from "node:test";
import { readFile } from "node:fs/promises";
import { pathToFileURL } from "node:url";
import { resolve } from "node:path";

if (!process.env.PGLITE_ROOT) throw new Error("Set PGLITE_ROOT to the extracted PGlite package");
const [{ PGlite }, { pg_trgm }] = await Promise.all([
  import(pathToFileURL(resolve(process.env.PGLITE_ROOT, "dist/index.js")).href),
  import(pathToFileURL(resolve(process.env.PGLITE_ROOT, "dist/contrib/pg_trgm.js")).href),
]);
const db = new PGlite({ extensions: { pg_trgm } });
test.after(() => db.close());

await db.exec(`
  create role anon;
  create role authenticated;
  create role service_role bypassrls;
  create schema auth;
  create function auth.uid() returns uuid language sql stable
    as $$ select nullif(current_setting('request.jwt.claim.sub', true), '')::uuid $$;
  create function auth.jwt() returns jsonb language sql stable
    as $$ select coalesce(nullif(current_setting('request.jwt.claims', true), ''), '{}')::jsonb $$;
  grant usage on schema public, auth to anon, authenticated, service_role;
  grant execute on function auth.uid(), auth.jwt() to anon, authenticated, service_role;
`);
for (const name of ["20261217193000_student_assistant_restricted_rag.sql", "20261229174000_uth_regulation_revision_guard.sql"]) {
  await db.exec(await readFile("supabase/migrations/" + name, "utf8"));
}

const actor = "10000000-0000-4000-8000-000000000099";
async function call(ids, role = "authenticated", anonymous = false) {
  await db.query("select set_config('request.jwt.claim.sub', $1, false)", [actor]);
  await db.query("select set_config('request.jwt.claims', $1, false)", [JSON.stringify({ sub: actor, is_anonymous: anonymous, role })]);
  await db.exec("set role " + role);
  try {
    const { rows } = await db.query("select public.has_uth_regulation_revision_conflict($1::text[]) as conflict", [ids]);
    return rows[0].conflict;
  } finally { await db.exec("reset role"); }
}

async function insertSource(id, title, cohort, detail, status = "APPROVED", section = "Điều 14, khoản 3; tr. 9") {
  await db.query(`insert into public.uth_approved_documents
    (id,title,source_url,version,source_sha256,review_status,audience,cohort_scope,verified_at)
    values ($1,$2,$3,'v1',repeat('a',64),$4,'PUBLIC_STUDENTS',$5,now()-interval '1 day')`,
    [id, title, "https://daotao.ut.edu.vn/" + id + ".pdf", status, cohort]);
  await db.query(`insert into public.uth_document_passages
    (id,document_id,procedure_or_topic,section,excerpt,review_status,cohort_scope)
    values ($1,$2,'TUITION_AND_SCHOLARSHIP',$3,$4,$5,'ALL_ACTIVE')`,
    [id+"-passage", id, section, detail, status]);
}

test("real SQL guard checks active overlapping revisions beyond retrieved IDs while ignoring unrelated and withdrawn rows", async () => {
  await insertSource("base", "Quy định đào tạo", "K2021_K2025",
    "Sinh viên chưa hoàn thành việc đóng học phí trong học kỳ sẽ bị tạm ngừng đăng ký học phần.",
    "APPROVED", "Điều 14, khoản 3 (ý 1 - tạm ngừng); tr. 12");
  assert.equal(await call(["base-passage"]), false);
  await insertSource("other-cohort", "Quy định đào tạo", "K2026_PLUS",
    "Sinh viên chưa hoàn thành việc đóng học phí vẫn được đăng ký học phần.");
  assert.equal(await call(["base-passage"]), false);
  await insertSource("unrelated", "Quy định hỗ trợ", "ALL_ACTIVE", "Đóng góp hoạt động tình nguyện cộng đồng mùa xuân.");
  assert.equal(await call(["base-passage"]), false);
  await insertSource("revision", "Sửa đổi, bổ sung Quy định đào tạo", "ALL_ACTIVE",
    "Sinh viên chưa hoàn thành việc đóng học phí vẫn được đăng ký học phần.");
  assert.equal(await call(["base-passage"]), true);
  await db.exec("update public.uth_document_passages set review_status='WITHDRAWN' where id='revision-passage'");
  assert.equal(await call(["base-passage"]), false);
  await db.exec("update public.uth_document_passages set review_status='WITHDRAWN' where id='base-passage'");
  assert.equal(await call(["base-passage"]), true, "source withdrawn between search and publication");
});

test("guard RPC is bounded, authenticated and does not reveal hidden passage existence", async () => {
  assert.equal(await call([]), true);
  assert.equal(await call(["unknown"]), true);
  assert.equal(await call(Array(6).fill("unknown")), true);
  assert.equal(await call(["base-passage"], "authenticated", true), true);
  await assert.rejects(() => call(["base-passage"], "anon"), /permission denied/i);
});

test("existing reviewed corpus does not gain unintended conflict blocks", async () => {
  await db.exec(await readFile("supabase/migrations/20261217213000_student_assistant_rag_corpus_seed.sql", "utf8"));
  await db.exec("update public.uth_approved_documents set verified_at=now()-interval '1 day' where id like 'src-%'");
  const { rows } = await db.query("select id from public.uth_document_passages where review_status='APPROVED' and id like 'uth-%' order by id");
  assert.equal(rows.length, 36);
  for (const row of rows) assert.equal(await call([row.id]), false, row.id);
});

test("approved corpus tuition debt answer through handler backed by actual local Postgres search and revision RPC", async () => {
  const { createStudentAssistantHandler } = await import("../functions/student-assistant/handler.ts");
  const { mapRpcRowToReviewedPassage } = await import("../functions/student-assistant/documents.ts");
  const handler = createStudentAssistantHandler({
    enabled: true,
    now: Date.now,
    consumeRequest: async () => "allowed",
    synthesizeAnswer: async () => assert.fail("academic answer must not call Groq"),
    documents: {
      query: async (q) => {
        await db.exec("set role authenticated");
        try {
          const { rows } = await db.query("select * from public.search_uth_regulation_passages($1,5)", [q]);
          return rows.map(mapRpcRowToReviewedPassage);
        } finally { await db.exec("reset role"); }
      },
      checkRevisionConflict: (ids) => call(ids),
    },
  });
  // Earlier role check intentionally used anonymous claims; reset before retrieval.
  await call(["uth-aca-011"]);
  const response = await handler(new Request("https://local.test/student-assistant?documentCitations=1&aiAnswer=1", {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({
      question: "Sinh viên K2023 chưa hoàn thành việc đóng học phí có được đăng ký học phần học kỳ kế tiếp không?",
      locale: "vi",
      requestId: "30000000-0000-4000-8000-000000000099",
      groqConsent: true,
      providerConsentVersion: 1,
    }),
  }), {
    jwtClaims: { sub: actor, role: "authenticated", aud: "authenticated", is_anonymous: false },
    supabase: { from: () => assert.fail("no business-table query expected") },
  });
  const body = await response.json();
  assert.equal(response.status, 200, JSON.stringify(body));
  assert.equal(body.status, "EXACT_MATCH", JSON.stringify(body));
  assert.match(body.aiSummary, /K2021–K2025.*tạm ngừng đăng ký học phần/);
  assert.ok(body.citations.some((c) => c.id === "uth-aca-011"));
  assert.equal(body.usedGroq, false);
});

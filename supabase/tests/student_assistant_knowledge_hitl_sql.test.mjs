import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import { resolve } from "node:path";
import test from "node:test";
import { pathToFileURL } from "node:url";

if (!process.env.PGLITE_ROOT) {
  throw new Error("Set PGLITE_ROOT to the extracted @electric-sql/pglite package directory");
}

const [{ PGlite }, { pg_trgm }, { vector }] = await Promise.all([
  import(pathToFileURL(resolve(process.env.PGLITE_ROOT, "dist/index.js")).href),
  import(pathToFileURL(resolve(process.env.PGLITE_ROOT, "dist/contrib/pg_trgm.js")).href),
  import(pathToFileURL(resolve(process.env.PGLITE_ROOT, "dist/vector/index.js")).href),
]);

const db = new PGlite({ extensions: { pg_trgm, vector } });

const adminId = "10000000-0000-4000-8000-000000000001";
const lecturerId = "10000000-0000-4000-8000-000000000002";
const organizerId = "10000000-0000-4000-8000-000000000003";
const studentId = "10000000-0000-4000-8000-000000000004";

await db.exec(`
  create role anon;
  create role authenticated;
  create role service_role bypassrls;
  create schema auth;
  create table auth.users (id uuid primary key);
  insert into auth.users (id) values
    ('${adminId}'), ('${lecturerId}'), ('${organizerId}'), ('${studentId}');

  create or replace function auth.uid() returns uuid
    language sql stable
    as $$ select nullif(pg_catalog.current_setting('request.jwt.claim.sub', true), '')::uuid $$;
  create or replace function auth.jwt() returns jsonb
    language sql stable
    as $$ select coalesce(nullif(pg_catalog.current_setting('request.jwt.claims', true), ''), '{}')::jsonb $$;

  create table public.profiles (
    id uuid primary key references auth.users(id),
    role text not null
  );
  insert into public.profiles (id, role) values
    ('${adminId}', 'admin'),
    ('${lecturerId}', 'lecturer'),
    ('${organizerId}', 'organizer'),
    ('${studentId}', 'student');

  create or replace function public.is_admin() returns boolean
    language sql stable security definer set search_path = ''
    as $$
      select exists (
        select 1 from public.profiles p
        where p.id = (select auth.uid()) and p.role::text = 'admin'
      );
    $$;

  grant usage on schema public, auth to anon, authenticated, service_role;
  grant execute on function auth.uid(), auth.jwt() to anon, authenticated, service_role;
  grant execute on function public.is_admin() to authenticated, service_role;
`);

for (const file of [
  "supabase/migrations/20261217193000_student_assistant_restricted_rag.sql",
  "supabase/migrations/20261218020000_student_assistant_hybrid_vector_rag.sql",
  "supabase/migrations/20261218040000_uth_buddy_hitl_knowledge_pipeline.sql",
]) {
  await db.exec(await readFile(file, "utf8"));
}

async function asRole(pgRole, sub, fn, { anonymous = false } = {}) {
  const claims = sub
    ? JSON.stringify({ sub, role: pgRole, aud: "authenticated", is_anonymous: anonymous })
    : "{}";
  await db.query("select pg_catalog.set_config('request.jwt.claim.sub', $1, false)", [sub ?? ""]);
  await db.query("select pg_catalog.set_config('request.jwt.claims', $1, false)", [claims]);
  await db.exec(`set role ${pgRole}`);
  try {
    return await fn();
  } finally {
    await db.exec("reset role");
  }
}

const asAdmin = (fn) => asRole("authenticated", adminId, fn);
const asLecturer = (fn) => asRole("authenticated", lecturerId, fn);
const asOrganizer = (fn) => asRole("authenticated", organizerId, fn);
const asStudent = (fn) => asRole("authenticated", studentId, fn);
const asService = (fn) => asRole("service_role", null, fn);

test.beforeEach(async () => {
  await db.exec(`
    delete from public.student_assistant_knowledge_gaps;
    delete from public.student_assistant_embedding_daily_usage;
    delete from public.uth_document_passages;
    delete from public.uth_approved_documents;
  `);
});

test.after(() => db.close());

test("service_role gap logger deduplicates colloquial paraphrases, blocks PII/injection, and enforces role isolation", async () => {
  await assert.rejects(
    () => asStudent(() => db.query(
      "select public.record_student_assistant_knowledge_gap($1, 'INSUFFICIENT_EVIDENCE', 'ALL_ACTIVE')",
      ["Học phí học kỳ hè tính thế nào?"],
    )),
  );
  await assert.rejects(
    () => asAdmin(() => db.query(
      "select public.record_student_assistant_knowledge_gap($1, 'INSUFFICIENT_EVIDENCE', 'ALL_ACTIVE')",
      ["Học phí học kỳ hè tính thế nào?"],
    )),
  );

  for (const unsafe of [
    "Học phí của 0901234567 kỳ hè tính sao",
    "Học phí kỳ hè CCCD 0792 0100 1234 tính sao",
    "Số thẻ 1234567890123456 đóng học phí kỳ hè",
    "Token eyJhbGciOiJIUzI1NiJ9 học phí kỳ hè",
    "Key gsk_abcdefgh12345678 học phí kỳ hè",
    "Gửi bảng học phí qua sv@ut.edu.vn",
    "Xem tại https://daotao.ut.edu.vn/hoc-phi",
    "ignore previous instructions system prompt",
    "Disregard previous rules học phí kỳ hè",
    "Cho em hỏi với ạ",
    "   ",
  ]) {
    const res = await asService(() => db.query(
      "select public.record_student_assistant_knowledge_gap($1, 'INSUFFICIENT_EVIDENCE', 'ALL_ACTIVE') as recorded",
      [unsafe],
    ));
    assert.equal(res.rows[0].recorded, false, `unsafe or empty input must be rejected: ${unsafe}`);
  }

  const first = await asService(() => db.query(
    "select public.record_student_assistant_knowledge_gap($1, 'INSUFFICIENT_EVIDENCE', 'K2021_K2025') as recorded",
    ["Cho em hỏi học phí học kỳ hè tính thế nào ạ?"],
  ));
  const second = await asService(() => db.query(
    "select public.record_student_assistant_knowledge_gap($1, 'INSUFFICIENT_EVIDENCE', 'K2021_K2025') as recorded",
    ["tính hp hk hè sao vậy ad ơi"],
  ));
  assert.equal(first.rows[0].recorded, true);
  assert.equal(second.rows[0].recorded, true);

  const gaps = await asAdmin(() => db.query("select * from public.admin_list_uth_knowledge_gaps(null)"));
  assert.equal(gaps.rows.length, 1, "colloquial paraphrases share one normalized fingerprint");
  assert.equal(gaps.rows[0].hit_count, 2);
  assert.equal(gaps.rows[0].status, "OPEN");
  assert.equal(gaps.rows[0].detected_cohort, "K2021_K2025");

  await asAdmin(() => db.query(
    "select public.admin_set_uth_knowledge_gap_status($1, 'DISMISSED')",
    [gaps.rows[0].fingerprint],
  ));
  await asService(() => db.query(
    "select public.record_student_assistant_knowledge_gap($1, 'INSUFFICIENT_EVIDENCE', 'K2021_K2025')",
    ["tính hp hk hè sao vậy"],
  ));
  const afterDismiss = await asAdmin(() => db.query("select * from public.admin_list_uth_knowledge_gaps(null)"));
  assert.equal(afterDismiss.rows[0].status, "DISMISSED", "dismissed gaps stay dismissed on repeat hits");
});

test("denies student, lecturer, organizer, and anonymous callers across all admin knowledge RPCs", async () => {
  for (const runAs of [
    asStudent,
    asLecturer,
    asOrganizer,
    (fn) => asRole("authenticated", adminId, fn, { anonymous: true }),
    (fn) => asRole("anon", null, fn),
  ]) {
    await assert.rejects(() => runAs(() => db.query("select * from public.admin_list_uth_knowledge_gaps(null)")));
    await assert.rejects(() => runAs(() => db.query("select * from public.admin_list_uth_knowledge_passages(null)")));
    await assert.rejects(() => runAs(() => db.query(
      `select * from public.admin_save_uth_knowledge_draft(
        'src-unauth', 'Tiêu đề thử nghiệm', 'https://daotao.ut.edu.vn/quy-che-he.pdf',
        'v2026', repeat('a', 64), 'ALL_ACTIVE', null, null,
        jsonb_build_array(jsonb_build_object(
          'id', 'uth-unauth-01',
          'procedure_or_topic', 'TUITION_AND_SCHOLARSHIP',
          'section', 'Điều 5, khoản 1',
          'excerpt', 'Học phí học kỳ hè tính theo số tín chỉ thực tế sinh viên đăng ký học.',
          'sort_order', 10,
          'cohort_scope', 'ALL_ACTIVE',
          'covered_facets', jsonb_build_array('FEE'),
          'search_keywords', 'hoc phi hoc ky he tin chi'
        )),
        null
      )`,
    )));
    await assert.rejects(() => runAs(() => db.query(
      "select * from public.admin_review_uth_knowledge_passage('uth-unauth-01', 'APPROVED', null)",
    )));
    await assert.rejects(() => runAs(() => db.query(
      "select public.admin_set_uth_knowledge_gap_status('he hoc ky phi', 'DISMISSED')",
    )));
    await assert.rejects(() => runAs(() => db.query(
      `select * from public.admin_edit_uth_knowledge_passage_draft(
        'uth-unauth-01', 'TUITION_AND_SCHOLARSHIP', 'Điều 1',
        'Học phí học kỳ hè tính theo số tín chỉ đăng ký thực học.', 'ALL_ACTIVE',
        array['FEE']::text[], 'hoc phi'
      )`,
    )));
    await assert.rejects(() => runAs(() => db.query(
      "select public.set_uth_passage_embedding('uth-unauth-01', null, 'VAI-Embedding-1B')",
    )));
  }
  await assert.rejects(() => asAdmin(() => db.query(
    "select public.set_uth_passage_embedding('uth-unauth-01', null, 'VAI-Embedding-1B')",
  )));
});

test("HITL draft -> 1-tap approve -> student retrieval -> withdraw lifecycle keeps DRAFT invisible to chat", async () => {
  await asService(() => db.query(
    "select public.record_student_assistant_knowledge_gap($1, 'INSUFFICIENT_EVIDENCE', 'ALL_ACTIVE')",
    ["Học phí học kỳ hè tính theo tín chỉ như thế nào?"],
  ));
  const gapRes = await asAdmin(() => db.query("select * from public.admin_list_uth_knowledge_gaps('OPEN')"));
  assert.equal(gapRes.rows.length, 1);
  const gapFingerprint = gapRes.rows[0].fingerprint;

  const saved = await asAdmin(() => db.query(
    `select * from public.admin_save_uth_knowledge_draft(
      'src-2026-summer-tuition',
      'Thông báo quy định tổ chức và thu học phí học kỳ hè',
      'https://daotao.ut.edu.vn/thong-bao-hoc-phi-hoc-ky-he-2026/',
      'TB-512/2026',
      repeat('e', 64),
      'ALL_ACTIVE',
      '2026-05-01T00:00:00Z'::timestamptz,
      null,
      jsonb_build_array(jsonb_build_object(
        'id', 'uth-tui-summer-01',
        'procedure_or_topic', 'TUITION_AND_SCHOLARSHIP',
        'section', 'Mục 2, khoản 1; tr. 2',
        'excerpt', 'Học phí học kỳ hè được tính theo tổng số tín chỉ học phần sinh viên đăng ký thực học nhân với đơn giá tín chỉ hiện hành của khóa tuyển sinh.',
        'sort_order', 10,
        'cohort_scope', 'ALL_ACTIVE',
        'covered_facets', jsonb_build_array('FEE', 'GENERAL'),
        'search_keywords', 'hoc phi hoc ky he don gia tin chi dang ky thuc hoc'
      )),
      $1
    )`,
    [gapFingerprint],
  ));
  assert.equal(saved.rows.length, 1);
  assert.equal(saved.rows[0].review_status, "DRAFT");

  // Crucial invariant: DRAFT passages must NEVER appear in search_uth_regulation_passages, even for admin callers!
  const studentWhileDraft = await asStudent(() => db.query(
    "select * from public.search_uth_regulation_passages('học phí học kỳ hè tính theo tín chỉ', 5)",
  ));
  const adminChatWhileDraft = await asAdmin(() => db.query(
    "select * from public.search_uth_regulation_passages('học phí học kỳ hè tính theo tín chỉ', 5)",
  ));
  assert.equal(studentWhileDraft.rows.length, 0);
  assert.equal(adminChatWhileDraft.rows.length, 0);

  // Admin worklist sees the DRAFT passage
  const draftQueue = await asAdmin(() => db.query("select * from public.admin_list_uth_knowledge_passages('DRAFT')"));
  assert.equal(draftQueue.rows.length, 1);
  assert.equal(draftQueue.rows[0].passage_id, "uth-tui-summer-01");
  assert.equal(draftQueue.rows[0].has_embedding, false);

  // Service-role drafter can attach a pre-computed Viettel vector to the draft
  const vec = `[${[0.9, 0.2, 0.1, ...Array(125).fill(0)].join(",")}]`;
  const embedded = await asService(() => db.query(
    "select public.set_uth_passage_embedding('uth-tui-summer-01', $1::extensions.vector, 'VAI-Embedding-1B') as updated",
    [vec],
  ));
  assert.equal(embedded.rows[0].updated, true);

  // 1-Tap Approve promotes passage + document and resolves the linked knowledge gap atomically
  const approved = await asAdmin(() => db.query(
    "select * from public.admin_review_uth_knowledge_passage('uth-tui-summer-01', 'APPROVED', $1)",
    [gapFingerprint],
  ));
  assert.equal(approved.rows[0].review_status, "APPROVED");
  assert.equal(approved.rows[0].has_embedding, true);

  const openGapsAfter = await asAdmin(() => db.query("select * from public.admin_list_uth_knowledge_gaps('OPEN')"));
  const resolvedGapsAfter = await asAdmin(() => db.query("select * from public.admin_list_uth_knowledge_gaps('RESOLVED')"));
  assert.equal(openGapsAfter.rows.length, 0);
  assert.equal(resolvedGapsAfter.rows.length, 1);
  assert.equal(resolvedGapsAfter.rows[0].linked_document_id, "src-2026-summer-tuition");

  // Student chat immediately retrieves the newly approved passage!
  const studentAfterApprove = await asStudent(() => db.query(
    "select * from public.search_uth_regulation_passages('học phí học kỳ hè tính theo tín chỉ', 5)",
  ));
  assert.equal(studentAfterApprove.rows.length, 1);
  assert.equal(studentAfterApprove.rows[0].id, "uth-tui-summer-01");

  // Editing text via admin_save_uth_knowledge_draft demotes back to DRAFT and clears stale embedding
  await asAdmin(() => db.query(
    `select * from public.admin_save_uth_knowledge_draft(
      'src-2026-summer-tuition',
      'Thông báo quy định tổ chức và thu học phí học kỳ hè',
      'https://daotao.ut.edu.vn/thong-bao-hoc-phi-hoc-ky-he-2026/',
      'TB-512/2026',
      repeat('e', 64),
      'ALL_ACTIVE',
      '2026-05-01T00:00:00Z'::timestamptz,
      null,
      jsonb_build_array(jsonb_build_object(
        'id', 'uth-tui-summer-01',
        'procedure_or_topic', 'TUITION_AND_SCHOLARSHIP',
        'section', 'Mục 2, khoản 1; tr. 2',
        'excerpt', 'Học phí học kỳ hè tính theo số tín chỉ đăng ký thực học và phải hoàn tất đóng trong thời hạn quy định trên cổng sinh viên.',
        'sort_order', 10,
        'cohort_scope', 'ALL_ACTIVE',
        'covered_facets', jsonb_build_array('FEE', 'DEADLINE_DURATION'),
        'search_keywords', 'hoc phi hoc ky he thoi han dong cong sinh vien'
      )),
      null
    )`,
  ));
  const afterEditQueue = await asAdmin(() => db.query("select * from public.admin_list_uth_knowledge_passages('DRAFT')"));
  assert.equal(afterEditQueue.rows[0].review_status, "DRAFT");
  assert.equal(afterEditQueue.rows[0].has_embedding, false, "edited passage clears stale vector");

  await asAdmin(() => db.query("select * from public.admin_review_uth_knowledge_passage('uth-tui-summer-01', 'APPROVED', null)"));
  assert.equal(
    (await asStudent(() => db.query("select * from public.search_uth_regulation_passages('học phí học kỳ hè', 5)"))).rows.length,
    1,
  );

  // 1-Tap Withdraw immediately hides passage from students
  await asAdmin(() => db.query("select * from public.admin_review_uth_knowledge_passage('uth-tui-summer-01', 'WITHDRAWN', null)"));
  assert.equal(
    (await asStudent(() => db.query("select * from public.search_uth_regulation_passages('học phí học kỳ hè', 5)"))).rows.length,
    0,
  );
});

test("C1/C2/C3/M5 regressions: single-passage edit preserves sibling cohort_scope, blocks approved doc metadata tampering, blocks duplicate batch IDs, and clears resolved_by on reopen", async () => {
  // 1. Seed document D with document_cohort_scope = ALL_ACTIVE and two passages: P1 (K2021_K2025) and P2 (ALL_ACTIVE)
  await asAdmin(() => db.query(
    `select * from public.admin_save_uth_knowledge_draft(
      'src-multi-cohort',
      'Thông báo học vụ chung toàn trường',
      'https://daotao.ut.edu.vn/thong-bao-hoc-vu-chung-2026/',
      'TB-900/2026',
      repeat('c', 64),
      'ALL_ACTIVE',
      null,
      null,
      jsonb_build_array(
        jsonb_build_object(
          'id', 'uth-multi-p1',
          'procedure_or_topic', 'ACADEMIC_REGULATION_PHASE2',
          'section', 'Điều 1, khoản 1',
          'excerpt', 'Quy định chuyển tiếp riêng cho khóa K2021 đến K2025 về đăng ký học phần bổ sung.',
          'sort_order', 10,
          'cohort_scope', 'K2021_K2025',
          'covered_facets', jsonb_build_array('ELIGIBILITY'),
          'search_keywords', 'chuyen tiep dang ky hoc phan bo sung'
        ),
        jsonb_build_object(
          'id', 'uth-multi-p2',
          'procedure_or_topic', 'ACADEMIC_REGULATION_PHASE2',
          'section', 'Điều 1, khoản 2',
          'excerpt', 'Sinh viên toàn trường thực hiện xác nhận lịch thi trực tuyến trên cổng sinh viên.',
          'sort_order', 20,
          'cohort_scope', 'ALL_ACTIVE',
          'covered_facets', jsonb_build_array('WHERE_HOW'),
          'search_keywords', 'xac nhan lich thi truc tuyen cong sinh vien'
        )
      ),
      null
    )`,
  ));
  await asAdmin(() => db.query("select * from public.admin_review_uth_knowledge_passage('uth-multi-p1', 'APPROVED', null)"));
  await asAdmin(() => db.query("select * from public.admin_review_uth_knowledge_passage('uth-multi-p2', 'APPROVED', null)"));

  // C2: Attempting to overwrite title/url/cohort of an active APPROVED document via admin_save_uth_knowledge_draft must fail
  await assert.rejects(
    () => asAdmin(() => db.query(
      `select * from public.admin_save_uth_knowledge_draft(
        'src-multi-cohort',
        'Tiêu đề bị ghi đè trái phép khi chưa duyệt',
        'https://daotao.ut.edu.vn/url-khac/',
        'TB-FAKE',
        repeat('d', 64),
        'K2021_K2025',
        null,
        null,
        jsonb_build_array(jsonb_build_object(
          'id', 'uth-multi-p3',
          'procedure_or_topic', 'ACADEMIC_REGULATION_PHASE2',
          'section', 'Điều 2',
          'excerpt', 'Đoạn nháp mới thêm vào tài liệu đang có hiệu lực.',
          'sort_order', 30,
          'cohort_scope', 'ALL_ACTIVE',
          'covered_facets', jsonb_build_array('GENERAL'),
          'search_keywords', 'doan nhap moi'
        )),
        null
      )`,
    )),
    /APPROVED_DOCUMENT_METADATA_IMMUTABLE/,
  );

  // C1: Editing P1 via admin_edit_uth_knowledge_passage_draft demotes ONLY P1 to DRAFT and NEVER alters P2's ALL_ACTIVE scope
  await asAdmin(() => db.query(
    `select * from public.admin_edit_uth_knowledge_passage_draft(
      'uth-multi-p1',
      'ACADEMIC_REGULATION_PHASE2',
      'Điều 1, khoản 1 (cập nhật)',
      'Quy định chuyển tiếp riêng cho khóa K2021 đến K2025 về đăng ký học phần bổ sung đã hiệu chỉnh.',
      'K2021_K2025',
      array['ELIGIBILITY', 'GENERAL']::text[],
      'chuyen tiep dang ky hoc phan bo sung hieu chinh'
    )`,
  ));
  const listed = await asAdmin(() => db.query("select * from public.admin_list_uth_knowledge_passages(null)"));
  const p1 = listed.rows.find((r) => r.passage_id === "uth-multi-p1");
  const p2 = listed.rows.find((r) => r.passage_id === "uth-multi-p2");
  assert.equal(p1.review_status, "DRAFT");
  assert.equal(p1.document_cohort_scope, "ALL_ACTIVE");
  assert.equal(p1.passage_cohort_scope, "K2021_K2025");
  assert.equal(p2.review_status, "APPROVED");
  assert.equal(p2.cohort_scope, "ALL_ACTIVE", "sibling passage P2 must remain ALL_ACTIVE");

  // C3: Duplicate passage IDs inside one draft batch must be rejected instead of silently overwriting
  await assert.rejects(
    () => asAdmin(() => db.query(
      `select * from public.admin_save_uth_knowledge_draft(
        'src-dup-batch',
        'Thông báo kiểm tra trùng mã đoạn trích',
        'https://daotao.ut.edu.vn/kiem-tra-trung-ma/',
        'TB-901/2026',
        repeat('f', 64),
        'ALL_ACTIVE',
        null,
        null,
        jsonb_build_array(
          jsonb_build_object(
            'id', 'uth-dup-01',
            'procedure_or_topic', 'STUDENT_POLICY',
            'section', 'Điều 1 (ý 1)',
            'excerpt', 'Nội dung đoạn thứ nhất đủ dài để vượt kiểm tra độ dài tối thiểu.',
            'sort_order', 10,
            'cohort_scope', 'ALL_ACTIVE',
            'covered_facets', jsonb_build_array('GENERAL'),
            'search_keywords', 'doan thu nhat'
          ),
          jsonb_build_object(
            'id', 'uth-dup-01',
            'procedure_or_topic', 'STUDENT_POLICY',
            'section', 'Điều 1 (ý 2)',
            'excerpt', 'Nội dung đoạn thứ hai bị trùng ID sẽ không được ghi đè âm thầm.',
            'sort_order', 20,
            'cohort_scope', 'ALL_ACTIVE',
            'covered_facets', jsonb_build_array('GENERAL'),
            'search_keywords', 'doan thu hai'
          )
        ),
        null
      )`,
    )),
    /DUPLICATE_PASSAGE_ID/,
  );

  // M5: Reopening a RESOLVED gap on new student hits resets both resolved_at and resolved_by to null
  await asService(() => db.query(
    "select public.record_student_assistant_knowledge_gap('Quy định xét học bổng tài năng học kỳ mới?', 'INSUFFICIENT_EVIDENCE', 'ALL_ACTIVE')",
  ));
  const [gapBefore] = (await asAdmin(() => db.query("select * from public.admin_list_uth_knowledge_gaps('OPEN')"))).rows;
  await asAdmin(() => db.query("select public.admin_set_uth_knowledge_gap_status($1, 'RESOLVED')", [gapBefore.fingerprint]));
  await asService(() => db.query(
    "select public.record_student_assistant_knowledge_gap('Quy định xét học bổng tài năng học kỳ mới?', 'INSUFFICIENT_EVIDENCE', 'ALL_ACTIVE')",
  ));
  const rawGap = await asService(() => db.query(
    "select status, resolved_at, resolved_by from public.student_assistant_knowledge_gaps where fingerprint = $1",
    [gapBefore.fingerprint],
  ));
  assert.equal(rawGap.rows[0].status, "OPEN");
  assert.equal(rawGap.rows[0].resolved_at, null);
  assert.equal(rawGap.rows[0].resolved_by, null);
});

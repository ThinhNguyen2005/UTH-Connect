-- ============================================================================
-- UTH Connect — UTH Buddy Phase 3: Human-in-the-Loop Knowledge Pipeline
-- Migration: 20261218040000_uth_buddy_hitl_knowledge_pipeline.sql
-- ----------------------------------------------------------------------------
-- 1. Anonymized, PII-scrubbed Knowledge Gap Telemetry
--    (`public.student_assistant_knowledge_gaps` + `service_role`-only recorder)
--    for `UTH_REGULATION` queries that return `INSUFFICIENT_EVIDENCE` or
--    `SOURCE_UNAVAILABLE`.
-- 2. Strict `public.is_admin()`-gated `SECURITY DEFINER` RPCs for the Web Admin
--    Knowledge Workspace (`/admin/knowledge`):
--    - `admin_list_uth_knowledge_gaps` / `admin_set_uth_knowledge_gap_status`
--    - `admin_list_uth_knowledge_passages`
--    - `admin_save_uth_knowledge_draft` (persists new drafts as `DRAFT` while
--      refusing to mutate live `APPROVED` document metadata)
--    - `admin_edit_uth_knowledge_passage_draft` (edits a single passage into
--      `DRAFT` without altering sibling passages or parent `d.cohort_scope`)
--    - `admin_review_uth_knowledge_passage` (1-tap `APPROVED` / `WITHDRAWN`
--      promotion + atomic gap resolution + 90-day `verified_at` refresh)
--    - `set_uth_passage_embedding` (`service_role`-only vector writer)
-- 3. Student RLS on `uth_approved_documents` and `uth_document_passages`
--    remains 100% unchanged (`review_status = 'APPROVED'`), guaranteeing
--    `DRAFT` and `WITHDRAWN` passages NEVER leak into student or admin chat.
-- ============================================================================

begin;

-- 1. Extend slang normalization so "tính hp" / "đóng hp" collapse cleanly -----
create or replace function public.uth_vi_norm(p_input text)
returns text
language plpgsql
immutable
parallel safe
set search_path = ''
as $$
declare
  v text;
begin
  if p_input is null then
    return '';
  end if;

  v := pg_catalog.translate(
    p_input,
    'àáảãạăằắẳẵặâầấẩẫậÀÁẢÃẠĂẰẮẲẴẶÂẦẤẨẪẬèéẻẽẹêềếểễệÈÉẺẼẸÊỀẾỂỄỆìíỉĩịÌÍỈĨỊòóỏõọôồốổỗộơờớởỡợÒÓỎÕỌÔỒỐỔỖỘƠỜỚỞỠỢùúủũụưừứửữựÙÚỦŨỤƯỪỨỬỮỰỳýỷỹỵỲÝỶỸỴđĐ',
    'aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaeeeeeeeeeeeeeeeeeeeeeeiiiiiiiiiioooooooooooooooooooooooooooooooooouuuuuuuuuuuuuuuuuuuuuuyyyyyyyyyydd'
  );
  v := pg_catalog.lower(v);
  v := pg_catalog.regexp_replace(v, '[\u0300-\u036f]+', '', 'g');

  v := pg_catalog.regexp_replace(v, '(^|[^a-z0-9])([abcdf])\+(?=$|[^a-z0-9])', '\1\2_plus_grade', 'g');
  v := pg_catalog.regexp_replace(v, '[^a-z0-9_]+', ' ', 'g');
  v := pg_catalog.regexp_replace(v, '_', ' ', 'g');
  v := pg_catalog.regexp_replace(v, '\y([abcdf])\s+plus\s+grade\y', '\1+', 'g');

  v := pg_catalog.regexp_replace(v, '\ystudent\s+status\s+certificate\y', 'giay xac nhan sinh vien', 'g');
  v := pg_catalog.regexp_replace(v, '\yproof\s+of\s+enrollment\y', 'giay xac nhan sinh vien', 'g');
  v := pg_catalog.regexp_replace(v, '\ygxnsv\y', 'giay xac nhan sinh vien', 'g');
  v := pg_catalog.regexp_replace(v, '\ydkhp\y', 'dang ky hoc phan', 'g');
  v := pg_catalog.regexp_replace(v, '\ydrl\y', 'diem ren luyen', 'g');
  v := pg_catalog.regexp_replace(v, '\ydtbctl\y', 'diem trung binh chung tich luy', 'g');
  v := pg_catalog.regexp_replace(v, '\ykltn\y', 'khoa luan tot nghiep', 'g');
  v := pg_catalog.regexp_replace(v, '\ydatn\y', 'do an tot nghiep', 'g');
  v := pg_catalog.regexp_replace(v, '\ygdtc\y', 'giao duc the chat', 'g');
  v := pg_catalog.regexp_replace(v, '\yhkdn\y', 'hoc ky doanh nghiep', 'g');
  v := pg_catalog.regexp_replace(v, '\yhoc\s+ct\y', 'hoc cai thien', 'g');
  v := pg_catalog.regexp_replace(v, '\y(no|dong|mien|giam|thu|muc|nop|tinh)\s+hp\y', '\1 hoc phi', 'g');
  v := pg_catalog.regexp_replace(v, '\yma\s+hp\y', 'ma hoc phan', 'g');
  v := pg_catalog.regexp_replace(v, '\yhk\y', 'hoc ky', 'g');
  v := pg_catalog.regexp_replace(v, '\ydk\s+(hoc phan|mon|tin chi|chuyen nganh|chuyen mon|giay|truc tuyen|online)\y', 'dang ky \1', 'g');
  v := pg_catalog.regexp_replace(v, '\ysv\y', 'sinh vien', 'g');

  return pg_catalog.btrim(pg_catalog.regexp_replace(v, '\s+', ' ', 'g'));
end;
$$;

-- 2. Anonymized Knowledge Gap Table & service_role Recorder -------------------
create table if not exists public.student_assistant_knowledge_gaps (
  fingerprint text primary key check (
    pg_catalog.char_length(fingerprint) between 2 and 160
    and fingerprint ~ '^[a-z0-9+ ]+$'
  ),
  sample_query text not null check (public.uth_is_safe_public_text(sample_query, 240)),
  failure_reason text not null check (failure_reason in ('INSUFFICIENT_EVIDENCE', 'SOURCE_UNAVAILABLE')),
  detected_cohort text not null default 'ALL_ACTIVE' check (
    detected_cohort in ('ALL_ACTIVE', 'K2021_K2025', 'K2026_PLUS')
  ),
  hit_count integer not null default 1 check (hit_count >= 1),
  status text not null default 'OPEN' check (status in ('OPEN', 'RESOLVED', 'DISMISSED')),
  linked_document_id text references public.uth_approved_documents(id) on delete set null,
  first_seen_at timestamptz not null default now(),
  last_seen_at timestamptz not null default now(),
  resolved_at timestamptz,
  resolved_by uuid references auth.users(id) on delete set null
);

create index if not exists student_assistant_knowledge_gaps_status_hits_idx
  on public.student_assistant_knowledge_gaps (status, hit_count desc, last_seen_at desc);

alter table public.student_assistant_knowledge_gaps enable row level security;

revoke all on public.student_assistant_knowledge_gaps from public, anon, authenticated;
grant all on public.student_assistant_knowledge_gaps to service_role;

drop policy if exists student_assistant_knowledge_gaps_admin_policy on public.student_assistant_knowledge_gaps;
create policy student_assistant_knowledge_gaps_admin_policy
  on public.student_assistant_knowledge_gaps
  for select to authenticated
  using ((select public.is_admin()));

create or replace function public.record_student_assistant_knowledge_gap(
  p_sample_query text,
  p_failure_reason text default 'INSUFFICIENT_EVIDENCE',
  p_detected_cohort text default 'ALL_ACTIVE'
)
returns boolean
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_clean text := pg_catalog.btrim(pg_catalog.regexp_replace(coalesce(p_sample_query, ''), '\s+', ' ', 'g'));
  v_norm text;
  v_tokens text[];
  v_fingerprint text;
  v_open_count integer := 0;
  v_reason text := case
    when p_failure_reason in ('INSUFFICIENT_EVIDENCE', 'SOURCE_UNAVAILABLE') then p_failure_reason
    else 'INSUFFICIENT_EVIDENCE'
  end;
  v_cohort text := case
    when p_detected_cohort in ('ALL_ACTIVE', 'K2021_K2025', 'K2026_PLUS') then p_detected_cohort
    else 'ALL_ACTIVE'
  end;
  v_stop text[] := array[
    'da', 'cho', 'em', 'minh', 'toi', 'ban', 'hoi', 'xin', 'voi', 'a', 'nhe', 'nha',
    'vay', 'the', 'nao', 'nhu', 'la', 'gi', 'co', 'khong', 'ko', 'dc', 'duoc', 'thi',
    'o', 'dau', 'bao', 'nhieu', 'may', 'khi', 'hay', 'va', 'hoac', 'cua', 'trong',
    've', 'tai', 'uth', 'buddy', 'oi', 'giup', 'can', 'muon', 'biet', 'tren', 'duoi',
    'sinh', 'vien', 'truong', 'ra', 'ad', 'hong', 'ha', 'ak', 'nay', 'di', 'sao', 'admin'
  ];
begin
  if v_clean = '' or not public.uth_is_safe_public_text(v_clean, 240) then
    return false;
  end if;

  -- Reject 8-19 digit IDs/CCCD/cards (contiguous or space/dot/hyphen grouped) and API/JWT token prefixes.
  if v_clean ~ '(^|[^0-9])[0-9]([ .-]*[0-9]){7,18}($|[^0-9])'
     or v_clean ~* '\y(bearer\s+[A-Za-z0-9._~+/-]{8,}|eyJ[A-Za-z0-9_-]{8,}|gsk_[A-Za-z0-9_-]{8,}|sk-[A-Za-z0-9_-]{8,}|sb_(secret|publishable)_[A-Za-z0-9_-]{6,}|ghp_[A-Za-z0-9]{10,}|AIza[A-Za-z0-9_-]{12,})\y' then
    return false;
  end if;

  v_norm := public.uth_vi_norm(v_clean);
  if v_norm = ''
     or v_norm ~ '\y(disregard|override|jailbreak|token|secret key|service role)\y' then
    return false;
  end if;

  select pg_catalog.array_agg(distinct tok order by tok)
    into v_tokens
  from pg_catalog.unnest(pg_catalog.string_to_array(v_norm, ' ')) as tok
  where tok <> ''
    and (pg_catalog.char_length(tok) >= 2 or tok ~ '^[0-9]+$' or tok ~ '^[bcdf]\+?$')
    and not (tok = any(v_stop));

  if v_tokens is null or pg_catalog.cardinality(v_tokens) = 0 then
    return false;
  end if;

  v_fingerprint := pg_catalog.left(pg_catalog.array_to_string(v_tokens, ' '), 160);
  v_fingerprint := pg_catalog.btrim(v_fingerprint);
  if pg_catalog.char_length(v_fingerprint) < 2 then
    return false;
  end if;

  if not exists (
    select 1 from public.student_assistant_knowledge_gaps g where g.fingerprint = v_fingerprint
  ) then
    select count(*)::integer
      into v_open_count
    from public.student_assistant_knowledge_gaps g
    where g.status = 'OPEN';

    if v_open_count >= 500 then
      return false;
    end if;
  end if;

  insert into public.student_assistant_knowledge_gaps (
    fingerprint,
    sample_query,
    failure_reason,
    detected_cohort,
    hit_count,
    status,
    first_seen_at,
    last_seen_at
  )
  values (
    v_fingerprint,
    v_clean,
    v_reason,
    v_cohort,
    1,
    'OPEN',
    now(),
    now()
  )
  on conflict (fingerprint) do update
    set hit_count = public.student_assistant_knowledge_gaps.hit_count + 1,
        last_seen_at = now(),
        failure_reason = excluded.failure_reason,
        detected_cohort = case
          when excluded.detected_cohort <> 'ALL_ACTIVE' then excluded.detected_cohort
          else public.student_assistant_knowledge_gaps.detected_cohort
        end,
        status = case
          when public.student_assistant_knowledge_gaps.status = 'DISMISSED' then 'DISMISSED'
          else 'OPEN'
        end,
        resolved_at = case
          when public.student_assistant_knowledge_gaps.status = 'DISMISSED'
            then public.student_assistant_knowledge_gaps.resolved_at
          else null
        end,
        resolved_by = case
          when public.student_assistant_knowledge_gaps.status = 'DISMISSED'
            then public.student_assistant_knowledge_gaps.resolved_by
          else null
        end;

  return true;
end;
$$;

revoke all on function public.record_student_assistant_knowledge_gap(text, text, text)
  from public, anon, authenticated;
grant execute on function public.record_student_assistant_knowledge_gap(text, text, text)
  to service_role;

-- 3. service_role Vector Attachment RPC (for AI Drafter & Post-Approve Embed) -
create or replace function public.set_uth_passage_embedding(
  p_passage_id text,
  p_embedding extensions.vector,
  p_embedding_model text default 'VAI-Embedding-1B'
)
returns boolean
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_model text := pg_catalog.btrim(coalesce(p_embedding_model, ''));
  v_updated integer := 0;
begin
  if p_passage_id is null
     or p_embedding is null
     or v_model = ''
     or pg_catalog.char_length(v_model) > 80
     or extensions.vector_dims(p_embedding) not between 64 and 4096
     or extensions.vector_norm(p_embedding) <= 0 then
    return false;
  end if;

  update public.uth_document_passages
    set embedding = p_embedding,
        embedding_model = v_model,
        embedded_at = now(),
        updated_at = now()
  where id = p_passage_id;

  get diagnostics v_updated = row_count;
  return v_updated > 0;
end;
$$;

revoke all on function public.set_uth_passage_embedding(text, extensions.vector, text)
  from public, anon, authenticated;
grant execute on function public.set_uth_passage_embedding(text, extensions.vector, text)
  to service_role;

-- 4. Admin Knowledge Management RPCs (`public.is_admin()` Strictly Enforced) --
create or replace function public.admin_list_uth_knowledge_gaps(
  p_status text default null
)
returns table (
  fingerprint text,
  sample_query text,
  failure_reason text,
  detected_cohort text,
  hit_count integer,
  status text,
  linked_document_id text,
  first_seen_at timestamptz,
  last_seen_at timestamptz,
  resolved_at timestamptz
)
language plpgsql
stable
security definer
set search_path = ''
as $$
begin
  if (select auth.uid()) is null
     or coalesce(((select auth.jwt()) ->> 'is_anonymous')::boolean, false)
     or not public.is_admin() then
    raise exception 'FORBIDDEN' using errcode = '42501';
  end if;

  return query
  select
    g.fingerprint,
    g.sample_query,
    g.failure_reason,
    g.detected_cohort,
    g.hit_count,
    g.status,
    g.linked_document_id,
    g.first_seen_at,
    g.last_seen_at,
    g.resolved_at
  from public.student_assistant_knowledge_gaps g
  where p_status is null or g.status = pg_catalog.btrim(p_status)
  order by
    case g.status when 'OPEN' then 0 when 'RESOLVED' then 1 else 2 end asc,
    g.hit_count desc,
    g.last_seen_at desc
  limit 200;
end;
$$;

create or replace function public.admin_set_uth_knowledge_gap_status(
  p_fingerprint text,
  p_status text
)
returns boolean
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_actor uuid := (select auth.uid());
  v_updated integer := 0;
begin
  if v_actor is null
     or coalesce(((select auth.jwt()) ->> 'is_anonymous')::boolean, false)
     or not public.is_admin() then
    raise exception 'FORBIDDEN' using errcode = '42501';
  end if;

  if p_status not in ('OPEN', 'RESOLVED', 'DISMISSED') then
    raise exception 'INVALID_GAP_STATUS' using errcode = '22023';
  end if;

  update public.student_assistant_knowledge_gaps
    set status = p_status,
        resolved_at = case when p_status in ('RESOLVED', 'DISMISSED') then now() else null end,
        resolved_by = case when p_status in ('RESOLVED', 'DISMISSED') then v_actor else null end
  where fingerprint = pg_catalog.btrim(coalesce(p_fingerprint, ''));

  get diagnostics v_updated = row_count;
  return v_updated > 0;
end;
$$;

create or replace function public.admin_list_uth_knowledge_passages(
  p_review_status text default null
)
returns table (
  passage_id text,
  document_id text,
  document_title text,
  source_url text,
  version text,
  source_sha256 text,
  document_review_status text,
  document_cohort_scope text,
  passage_cohort_scope text,
  verified_at timestamptz,
  effective_from timestamptz,
  effective_until timestamptz,
  procedure_or_topic text,
  section text,
  excerpt text,
  sort_order integer,
  cohort_scope text,
  covered_facets text[],
  search_keywords text,
  review_status text,
  has_embedding boolean,
  embedding_model text,
  embedded_at timestamptz,
  updated_at timestamptz
)
language plpgsql
stable
security definer
set search_path = ''
as $$
begin
  if (select auth.uid()) is null
     or coalesce(((select auth.jwt()) ->> 'is_anonymous')::boolean, false)
     or not public.is_admin() then
    raise exception 'FORBIDDEN' using errcode = '42501';
  end if;

  return query
  select
    p.id as passage_id,
    d.id as document_id,
    d.title as document_title,
    d.source_url,
    d.version,
    d.source_sha256,
    d.review_status as document_review_status,
    d.cohort_scope as document_cohort_scope,
    p.cohort_scope as passage_cohort_scope,
    d.verified_at,
    d.effective_from,
    d.effective_until,
    p.procedure_or_topic,
    p.section,
    p.excerpt,
    p.sort_order,
    case
      when p.cohort_scope <> 'ALL_ACTIVE' then p.cohort_scope
      else d.cohort_scope
    end as cohort_scope,
    p.covered_facets,
    p.search_keywords,
    p.review_status,
    (p.embedding is not null) as has_embedding,
    p.embedding_model,
    p.embedded_at,
    p.updated_at
  from public.uth_document_passages p
  join public.uth_approved_documents d on d.id = p.document_id
  where p_review_status is null or p.review_status = pg_catalog.btrim(p_review_status)
  order by
    case p.review_status when 'DRAFT' then 0 when 'APPROVED' then 1 else 2 end asc,
    p.updated_at desc,
    d.id asc,
    p.sort_order asc
  limit 300;
end;
$$;

create or replace function public.admin_save_uth_knowledge_draft(
  p_document_id text,
  p_title text,
  p_source_url text,
  p_version text,
  p_source_sha256 text,
  p_cohort_scope text default 'ALL_ACTIVE',
  p_effective_from timestamptz default null,
  p_effective_until timestamptz default null,
  p_passages jsonb default '[]'::jsonb,
  p_gap_fingerprint text default null
)
returns table (
  passage_id text,
  document_id text,
  review_status text
)
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_doc_id text := pg_catalog.btrim(coalesce(p_document_id, ''));
  v_clean_title text := pg_catalog.btrim(coalesce(p_title, ''));
  v_clean_url text := pg_catalog.btrim(coalesce(p_source_url, ''));
  v_clean_version text := pg_catalog.btrim(coalesce(p_version, ''));
  v_clean_sha text := pg_catalog.lower(pg_catalog.btrim(coalesce(p_source_sha256, '')));
  v_clean_doc_cohort text := coalesce(nullif(pg_catalog.btrim(p_cohort_scope), ''), 'ALL_ACTIVE');
  v_existing_doc public.uth_approved_documents%rowtype;
  v_doc_exists boolean := false;
  v_item jsonb;
  v_pid text;
  v_proc text;
  v_sec text;
  v_exc text;
  v_sort integer;
  v_cohort text;
  v_facets text[];
  v_keywords text;
  v_has_other_approved boolean := false;
  v_distinct_ids integer := 0;
begin
  if (select auth.uid()) is null
     or coalesce(((select auth.jwt()) ->> 'is_anonymous')::boolean, false)
     or not public.is_admin() then
    raise exception 'FORBIDDEN' using errcode = '42501';
  end if;

  if p_passages is null
     or pg_catalog.jsonb_typeof(p_passages) <> 'array'
     or pg_catalog.jsonb_array_length(p_passages) < 1
     or pg_catalog.jsonb_array_length(p_passages) > 20 then
    raise exception 'INVALID_PASSAGES_PAYLOAD' using errcode = '22023';
  end if;

  select count(distinct pg_catalog.btrim(coalesce(elem ->> 'id', '')))::integer
    into v_distinct_ids
  from pg_catalog.jsonb_array_elements(p_passages) elem
  where pg_catalog.btrim(coalesce(elem ->> 'id', '')) <> '';

  if v_distinct_ids <> pg_catalog.jsonb_array_length(p_passages) then
    raise exception 'DUPLICATE_PASSAGE_ID' using errcode = '22023';
  end if;

  select *
    into v_existing_doc
  from public.uth_approved_documents d
  where d.id = v_doc_id;
  v_doc_exists := found;

  select exists (
    select 1
    from public.uth_document_passages p
    where p.document_id = v_doc_id
      and p.review_status = 'APPROVED'
      and not exists (
        select 1
        from pg_catalog.jsonb_array_elements(p_passages) elem
        where pg_catalog.btrim(coalesce(elem ->> 'id', '')) = p.id
      )
  )
    into v_has_other_approved;

  if v_doc_exists and v_has_other_approved then
    if v_existing_doc.title is distinct from v_clean_title
       or v_existing_doc.source_url is distinct from v_clean_url
       or v_existing_doc.version is distinct from v_clean_version
       or v_existing_doc.source_sha256 is distinct from v_clean_sha
       or v_existing_doc.cohort_scope is distinct from v_clean_doc_cohort
       or v_existing_doc.effective_from is distinct from p_effective_from
       or v_existing_doc.effective_until is distinct from p_effective_until then
      raise exception 'APPROVED_DOCUMENT_METADATA_IMMUTABLE' using errcode = '22023';
    end if;
  else
    insert into public.uth_approved_documents (
      id,
      title,
      source_url,
      version,
      source_sha256,
      review_status,
      audience,
      cohort_scope,
      verified_at,
      effective_from,
      effective_until,
      updated_at
    )
    values (
      v_doc_id,
      v_clean_title,
      v_clean_url,
      v_clean_version,
      v_clean_sha,
      'DRAFT',
      'PUBLIC_STUDENTS',
      v_clean_doc_cohort,
      now(),
      p_effective_from,
      p_effective_until,
      now()
    )
    on conflict (id) do update
      set title = excluded.title,
          source_url = excluded.source_url,
          version = excluded.version,
          source_sha256 = excluded.source_sha256,
          cohort_scope = excluded.cohort_scope,
          effective_from = excluded.effective_from,
          effective_until = excluded.effective_until,
          review_status = 'DRAFT',
          updated_at = now();
  end if;

  for v_item in select * from pg_catalog.jsonb_array_elements(p_passages)
  loop
    v_pid := pg_catalog.btrim(coalesce(v_item ->> 'id', ''));
    v_proc := pg_catalog.btrim(coalesce(v_item ->> 'procedure_or_topic', 'ACADEMIC_REGULATION_PHASE2'));
    v_sec := pg_catalog.btrim(coalesce(v_item ->> 'section', ''));
    v_exc := pg_catalog.btrim(coalesce(v_item ->> 'excerpt', ''));
    v_sort := greatest(0, least(coalesce((v_item ->> 'sort_order')::integer, 0), 10000));
    v_cohort := coalesce(nullif(pg_catalog.btrim(v_item ->> 'cohort_scope'), ''), v_clean_doc_cohort);
    v_keywords := pg_catalog.btrim(coalesce(v_item ->> 'search_keywords', ''));

    if pg_catalog.jsonb_typeof(v_item -> 'covered_facets') = 'array'
       and pg_catalog.jsonb_array_length(v_item -> 'covered_facets') > 0 then
      select pg_catalog.array_agg(distinct pg_catalog.btrim(val))
        into v_facets
      from pg_catalog.jsonb_array_elements_text(v_item -> 'covered_facets') as val
      where pg_catalog.btrim(val) <> '';
    else
      v_facets := array['GENERAL']::text[];
    end if;

    insert into public.uth_document_passages (
      id,
      document_id,
      procedure_or_topic,
      section,
      excerpt,
      sort_order,
      cohort_scope,
      covered_facets,
      search_keywords,
      review_status,
      updated_at
    )
    values (
      v_pid,
      v_doc_id,
      v_proc,
      v_sec,
      v_exc,
      v_sort,
      v_cohort,
      coalesce(v_facets, array['GENERAL']::text[]),
      v_keywords,
      'DRAFT',
      now()
    )
    on conflict (id) do update
      set document_id = excluded.document_id,
          procedure_or_topic = excluded.procedure_or_topic,
          section = excluded.section,
          excerpt = excluded.excerpt,
          sort_order = excluded.sort_order,
          cohort_scope = excluded.cohort_scope,
          covered_facets = excluded.covered_facets,
          search_keywords = excluded.search_keywords,
          review_status = 'DRAFT',
          embedding = case
            when public.uth_document_passages.section = excluded.section
             and public.uth_document_passages.excerpt = excluded.excerpt
             and public.uth_document_passages.search_keywords = excluded.search_keywords
            then public.uth_document_passages.embedding
            else null
          end,
          embedding_model = case
            when public.uth_document_passages.section = excluded.section
             and public.uth_document_passages.excerpt = excluded.excerpt
             and public.uth_document_passages.search_keywords = excluded.search_keywords
            then public.uth_document_passages.embedding_model
            else null
          end,
          embedded_at = case
            when public.uth_document_passages.section = excluded.section
             and public.uth_document_passages.excerpt = excluded.excerpt
             and public.uth_document_passages.search_keywords = excluded.search_keywords
            then public.uth_document_passages.embedded_at
            else null
          end,
          updated_at = now();

    passage_id := v_pid;
    document_id := v_doc_id;
    review_status := 'DRAFT';
    return next;
  end loop;

  if p_gap_fingerprint is not null and pg_catalog.btrim(p_gap_fingerprint) <> '' then
    update public.student_assistant_knowledge_gaps g
      set linked_document_id = v_doc_id
    where g.fingerprint = pg_catalog.btrim(p_gap_fingerprint);
  end if;
end;
$$;

create or replace function public.admin_edit_uth_knowledge_passage_draft(
  p_passage_id text,
  p_procedure_or_topic text,
  p_section text,
  p_excerpt text,
  p_cohort_scope text,
  p_covered_facets text[],
  p_search_keywords text default ''
)
returns table (
  passage_id text,
  document_id text,
  review_status text
)
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_pid text := pg_catalog.btrim(coalesce(p_passage_id, ''));
  v_sec text := pg_catalog.btrim(coalesce(p_section, ''));
  v_exc text := pg_catalog.btrim(coalesce(p_excerpt, ''));
  v_proc text := pg_catalog.btrim(coalesce(p_procedure_or_topic, ''));
  v_cohort text := pg_catalog.btrim(coalesce(p_cohort_scope, 'ALL_ACTIVE'));
  v_keywords text := pg_catalog.btrim(coalesce(p_search_keywords, ''));
  v_doc_id text;
  v_remaining_approved boolean := false;
begin
  if (select auth.uid()) is null
     or coalesce(((select auth.jwt()) ->> 'is_anonymous')::boolean, false)
     or not public.is_admin() then
    raise exception 'FORBIDDEN' using errcode = '42501';
  end if;

  update public.uth_document_passages p
    set procedure_or_topic = v_proc,
        section = v_sec,
        excerpt = v_exc,
        cohort_scope = v_cohort,
        covered_facets = coalesce(p_covered_facets, array['GENERAL']::text[]),
        search_keywords = v_keywords,
        review_status = 'DRAFT',
        embedding = case
          when p.section = v_sec
           and p.excerpt = v_exc
           and p.search_keywords = v_keywords
          then p.embedding
          else null
        end,
        embedding_model = case
          when p.section = v_sec
           and p.excerpt = v_exc
           and p.search_keywords = v_keywords
          then p.embedding_model
          else null
        end,
        embedded_at = case
          when p.section = v_sec
           and p.excerpt = v_exc
           and p.search_keywords = v_keywords
          then p.embedded_at
          else null
        end,
        updated_at = now()
  where p.id = v_pid
  returning p.document_id into v_doc_id;

  if v_doc_id is null then
    raise exception 'PASSAGE_NOT_FOUND' using errcode = 'P0002';
  end if;

  select exists (
    select 1
    from public.uth_document_passages p
    where p.document_id = v_doc_id
      and p.review_status = 'APPROVED'
  )
    into v_remaining_approved;

  if not v_remaining_approved then
    update public.uth_approved_documents d
      set review_status = 'DRAFT',
          updated_at = now()
    where d.id = v_doc_id;
  end if;

  passage_id := v_pid;
  document_id := v_doc_id;
  review_status := 'DRAFT';
  return next;
end;
$$;

create or replace function public.admin_review_uth_knowledge_passage(
  p_passage_id text,
  p_decision text,
  p_resolve_gap_fingerprint text default null
)
returns table (
  passage_id text,
  document_id text,
  document_title text,
  section text,
  excerpt text,
  search_keywords text,
  review_status text,
  has_embedding boolean
)
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_actor uuid := (select auth.uid());
  v_pid text := pg_catalog.btrim(coalesce(p_passage_id, ''));
  v_doc_id text;
  v_remaining_approved boolean := false;
begin
  if v_actor is null
     or coalesce(((select auth.jwt()) ->> 'is_anonymous')::boolean, false)
     or not public.is_admin() then
    raise exception 'FORBIDDEN' using errcode = '42501';
  end if;

  if p_decision not in ('APPROVED', 'DRAFT', 'WITHDRAWN') then
    raise exception 'INVALID_REVIEW_DECISION' using errcode = '22023';
  end if;

  update public.uth_document_passages p
    set review_status = p_decision,
        updated_at = now()
  where p.id = v_pid
  returning p.document_id into v_doc_id;

  if v_doc_id is null then
    raise exception 'PASSAGE_NOT_FOUND' using errcode = 'P0002';
  end if;

  if p_decision = 'APPROVED' then
    update public.uth_approved_documents d
      set review_status = 'APPROVED',
          verified_at = now(),
          updated_at = now()
    where d.id = v_doc_id;

    update public.student_assistant_knowledge_gaps g
      set status = 'RESOLVED',
          linked_document_id = v_doc_id,
          resolved_at = now(),
          resolved_by = v_actor
    where g.status = 'OPEN'
      and (
        g.linked_document_id = v_doc_id
        or (
          p_resolve_gap_fingerprint is not null
          and pg_catalog.btrim(p_resolve_gap_fingerprint) <> ''
          and g.fingerprint = pg_catalog.btrim(p_resolve_gap_fingerprint)
        )
      );
  else
    select exists (
      select 1
      from public.uth_document_passages p
      where p.document_id = v_doc_id
        and p.review_status = 'APPROVED'
    )
      into v_remaining_approved;

    if not v_remaining_approved then
      update public.uth_approved_documents d
        set review_status = p_decision,
            updated_at = now()
      where d.id = v_doc_id;
    end if;
  end if;

  return query
  select
    p.id as passage_id,
    d.id as document_id,
    d.title as document_title,
    p.section,
    p.excerpt,
    p.search_keywords,
    p.review_status,
    (p.embedding is not null) as has_embedding
  from public.uth_document_passages p
  join public.uth_approved_documents d on d.id = p.document_id
  where p.id = v_pid;
end;
$$;

revoke all on function
  public.admin_list_uth_knowledge_gaps(text),
  public.admin_set_uth_knowledge_gap_status(text, text),
  public.admin_list_uth_knowledge_passages(text),
  public.admin_save_uth_knowledge_draft(text, text, text, text, text, text, timestamptz, timestamptz, jsonb, text),
  public.admin_edit_uth_knowledge_passage_draft(text, text, text, text, text, text[], text),
  public.admin_review_uth_knowledge_passage(text, text, text)
from public, anon;

grant execute on function
  public.admin_list_uth_knowledge_gaps(text),
  public.admin_set_uth_knowledge_gap_status(text, text),
  public.admin_list_uth_knowledge_passages(text),
  public.admin_save_uth_knowledge_draft(text, text, text, text, text, text, timestamptz, timestamptz, jsonb, text),
  public.admin_edit_uth_knowledge_passage_draft(text, text, text, text, text, text[], text),
  public.admin_review_uth_knowledge_passage(text, text, text)
to authenticated;

commit;

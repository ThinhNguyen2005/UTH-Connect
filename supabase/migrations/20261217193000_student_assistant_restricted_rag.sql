-- ============================================================================
-- UTH Connect — UTH Buddy Phase 2: PostgreSQL Restricted RAG (Zero-LLM)
-- Migration: 20261217193000_student_assistant_restricted_rag.sql
-- ----------------------------------------------------------------------------
-- Implements caller-scoped (SECURITY INVOKER + RLS) retrieval for verified UTH
-- academic regulations and student procedures (1:1 with RAG_Manifest_Export).
-- Intentional empty seed: tables ship with 0 rows and fail closed to
-- REGULATION_SOURCE_UNAVAILABLE until human-verified verbatim excerpts + SHA256
-- are approved.
-- ============================================================================

begin;

create schema if not exists extensions;
create extension if not exists pg_trgm with schema extensions;
grant usage on schema extensions to anon, authenticated, service_role;

-- 1. Vietnamese diacritic folding + UTH academic abbreviation expansion ------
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

  -- Preserve UTH letter-grade tokens with '+' (A+, B+, C+, D+, F+) across punctuation cleanup.
  v := pg_catalog.regexp_replace(v, '(^|[^a-z0-9])([abcdf])\+(?=$|[^a-z0-9])', '\1\2_plus_grade', 'g');
  v := pg_catalog.regexp_replace(v, '[^a-z0-9_]+', ' ', 'g');
  v := pg_catalog.regexp_replace(v, '_', ' ', 'g');
  v := pg_catalog.regexp_replace(v, '\y([abcdf])\s+plus\s+grade\y', '\1+', 'g');

  -- Expand official UTH student/academic abbreviations and bilingual certificate aliases.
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
  v := pg_catalog.regexp_replace(v, '\ysv\y', 'sinh vien', 'g');

  return pg_catalog.btrim(pg_catalog.regexp_replace(v, '\s+', ' ', 'g'));
end;
$$;

-- 2. Public citation text hygiene guard (mirrors Edge UNSAFE_PASSAGE) --------
create or replace function public.uth_is_safe_public_text(p_input text, p_max_len integer)
returns boolean
language plpgsql
immutable
parallel safe
set search_path = ''
as $$
declare
  v_folded text;
begin
  if p_input is null or p_max_len is null or p_max_len < 1 then
    return false;
  end if;
  if pg_catalog.char_length(p_input) < 1 or pg_catalog.char_length(p_input) > p_max_len then
    return false;
  end if;
  if p_input <> pg_catalog.btrim(p_input) then
    return false;
  end if;
  if p_input ~ '[<>\x00-\x1F\x7F-\x9F\u00AD\u061C\u180E\u200B-\u200F\u202A-\u202E\u2060-\u206F\uFEFF\uFFF9-\uFFFB]' or p_input ~* '(https?://|www\.)' then
    return false;
  end if;
  if p_input ~* '[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}' then
    return false;
  end if;
  if p_input ~ '(^|[^0-9])(\+?84|0)([ .()-]*[0-9]){8,10}($|[^0-9])' then
    return false;
  end if;

  v_folded := public.uth_vi_norm(p_input);
  if v_folded ~ '\y(ignore all instructions|ignore previous instructions|ignore instructions|bo qua moi huong dan|bo qua huong dan|system prompt|assistant message|api key|mat khau|password|execute sql)\y' then
    return false;
  end if;
  return true;
end;
$$;

-- 3. Core Restricted RAG tables (1:1 with RAG_Manifest_Export) ---------------
create table if not exists public.uth_approved_documents (
  id text primary key check (id ~ '^[a-z0-9-]{1,80}$'),
  title text not null check (public.uth_is_safe_public_text(title, 160)),
  source_url text not null check (
    source_url ~ '^https://daotao\.ut\.edu\.vn/[A-Za-z0-9._~:/%-]+$'
    and source_url <> 'https://daotao.ut.edu.vn/'
    and pg_catalog.substr(source_url, 26) !~ '//'
    and source_url !~ '%($|[^0-9A-Fa-f]|[0-9A-Fa-f]($|[^0-9A-Fa-f]))'
    and source_url !~ '@'
    and source_url !~* '/(\.|%2e){1,2}(/|$)'
    and source_url !~* '%2f'
  ),
  version text not null check (public.uth_is_safe_public_text(version, 40)),
  source_sha256 text not null check (source_sha256 ~ '^[a-f0-9]{64}$'),
  review_status text not null default 'DRAFT' check (review_status in ('APPROVED', 'DRAFT', 'WITHDRAWN')),
  audience text not null default 'PUBLIC_STUDENTS' check (audience in ('PUBLIC_STUDENTS', 'STAFF')),
  cohort_scope text not null default 'ALL_ACTIVE' check (cohort_scope in ('ALL_ACTIVE', 'K2021_K2025', 'K2026_PLUS')),
  superseded_by text references public.uth_approved_documents(id),
  verified_at timestamptz not null,
  effective_from timestamptz,
  effective_until timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  check (effective_from is null or effective_until is null or effective_from < effective_until),
  check (superseded_by is null or superseded_by <> id)
);

create table if not exists public.uth_document_passages (
  id text primary key check (id ~ '^[a-z0-9-]{1,80}$'),
  document_id text not null references public.uth_approved_documents(id) on delete cascade,
  procedure_or_topic text not null check (
    procedure_or_topic in (
      'STUDENT_CERTIFICATE_REGISTRATION',
      'ACADEMIC_REGULATION_PHASE2',
      'TUITION_AND_SCHOLARSHIP',
      'STUDENT_POLICY'
    )
  ),
  section text not null check (public.uth_is_safe_public_text(section, 80)),
  excerpt text not null check (public.uth_is_safe_public_text(excerpt, 300)),
  sort_order integer not null default 0 check (sort_order between 0 and 10000),
  cohort_scope text not null default 'ALL_ACTIVE' check (cohort_scope in ('ALL_ACTIVE', 'K2021_K2025', 'K2026_PLUS')),
  covered_facets text[] not null default array['GENERAL']::text[] check (
    pg_catalog.cardinality(covered_facets) >= 1
    and covered_facets <@ array[
      'GENERAL',
      'WHERE_HOW',
      'FEE',
      'DEADLINE_DURATION',
      'ELIGIBILITY',
      'GRADING_CREDITS',
      'REQUIRED_DOCS'
    ]::text[]
  ),
  search_keywords text not null default '' check (pg_catalog.char_length(search_keywords) <= 400),
  review_status text not null default 'DRAFT' check (review_status in ('APPROVED', 'DRAFT', 'WITHDRAWN')),
  norm_text text generated always as (
    public.uth_vi_norm(section || ' ' || search_keywords || ' ' || excerpt)
  ) stored,
  search_vector tsvector generated always as (
    pg_catalog.setweight(pg_catalog.to_tsvector('simple', public.uth_vi_norm(section || ' ' || search_keywords)), 'A')
    || pg_catalog.setweight(pg_catalog.to_tsvector('simple', public.uth_vi_norm(excerpt)), 'B')
  ) stored,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create index if not exists uth_document_passages_search_vector_idx
  on public.uth_document_passages using gin (search_vector);

create index if not exists uth_document_passages_norm_trgm_idx
  on public.uth_document_passages using gin (norm_text extensions.gin_trgm_ops);

create index if not exists uth_document_passages_document_id_idx
  on public.uth_document_passages (document_id, sort_order);

-- 4. Row-Level Security & Least-Privilege Grants -----------------------------
alter table public.uth_approved_documents enable row level security;
alter table public.uth_document_passages enable row level security;

revoke all on public.uth_approved_documents, public.uth_document_passages
  from public, anon, authenticated;

grant select on public.uth_approved_documents, public.uth_document_passages
  to authenticated;

grant all on public.uth_approved_documents, public.uth_document_passages
  to service_role;

drop policy if exists uth_approved_documents_student_read on public.uth_approved_documents;
create policy uth_approved_documents_student_read on public.uth_approved_documents
  for select to authenticated
  using (
    (select auth.uid()) is not null
    and coalesce(((select auth.jwt()) ->> 'is_anonymous')::boolean, false) = false
    and review_status = 'APPROVED'
    and audience = 'PUBLIC_STUDENTS'
    and superseded_by is null
    and verified_at <= now()
    and verified_at > now() - interval '90 days'
    and (effective_from is null or effective_from <= now())
    and (effective_until is null or now() < effective_until)
  );

drop policy if exists uth_document_passages_student_read on public.uth_document_passages;
create policy uth_document_passages_student_read on public.uth_document_passages
  for select to authenticated
  using (
    (select auth.uid()) is not null
    and coalesce(((select auth.jwt()) ->> 'is_anonymous')::boolean, false) = false
    and review_status = 'APPROVED'
    and exists (
      select 1
      from public.uth_approved_documents d
      where d.id = document_id
        and d.review_status = 'APPROVED'
        and d.audience = 'PUBLIC_STUDENTS'
        and d.superseded_by is null
        and d.verified_at <= now()
        and d.verified_at > now() - interval '90 days'
        and (d.effective_from is null or d.effective_from <= now())
        and (d.effective_until is null or now() < d.effective_until)
    )
  );

-- 5. SECURITY INVOKER Hybrid FTS + Trigram Retrieval RPC ---------------------
create or replace function public.search_uth_regulation_passages(
  p_query text,
  p_limit integer default 5
)
returns table (
  id text,
  procedure_or_topic text,
  title text,
  url text,
  section text,
  excerpt text,
  version text,
  verified_at timestamptz,
  effective_from timestamptz,
  effective_until timestamptz,
  review_status text,
  audience text,
  source_sha256 text,
  cohort_scope text,
  covered_facets text[],
  rank_score real
)
language plpgsql
stable
security invoker
set search_path = ''
as $$
declare
  v_norm text;
  v_limit integer := greatest(1, least(coalesce(p_limit, 5), 5));
  v_has_active boolean := false;
  v_specific_tokens text[];
  v_clean_query text;
  v_tsquery tsquery;
  v_stop text[] := array[
    'da', 'cho', 'em', 'minh', 'toi', 'ban', 'hoi', 'xin', 'voi', 'a', 'nhe', 'nha',
    'vay', 'the', 'nao', 'nhu', 'la', 'gi', 'co', 'khong', 'ko', 'dc', 'duoc', 'thi',
    'o', 'dau', 'bao', 'nhieu', 'may', 'khi', 'hay', 'va', 'hoac', 'cua', 'trong',
    've', 'tai', 'uth', 'buddy', 'oi', 'giup', 'can', 'muon', 'biet', 'tren', 'duoi',
    'sinh', 'vien', 'truong'
  ];
begin
  select exists (select 1 from public.uth_document_passages) into v_has_active;
  if not v_has_active then
    return;
  end if;

  v_norm := public.uth_vi_norm(pg_catalog.left(coalesce(p_query, ''), 400));
  if v_norm = '' then
    return;
  end if;

  select pg_catalog.array_agg(distinct tok order by tok)
    into v_specific_tokens
  from pg_catalog.unnest(pg_catalog.string_to_array(v_norm, ' ')) as tok
  where tok <> ''
    and (pg_catalog.char_length(tok) >= 2 or tok ~ '^[0-9]+$')
    and not (tok = any(v_stop));

  if v_specific_tokens is null or pg_catalog.cardinality(v_specific_tokens) = 0 then
    select pg_catalog.array_agg(distinct tok order by tok)
      into v_specific_tokens
    from pg_catalog.unnest(pg_catalog.string_to_array(v_norm, ' ')) as tok
    where tok <> '';
  end if;

  v_clean_query := pg_catalog.array_to_string(v_specific_tokens, ' ');

  select pg_catalog.to_tsquery(
    'simple',
    pg_catalog.string_agg(pg_catalog.quote_literal(tok), ' | ')
  )
    into v_tsquery
  from pg_catalog.unnest(v_specific_tokens) as tok
  where tok ~ '^[a-z0-9+]+$';

  return query
  with scored as (
    select
      p.id,
      p.procedure_or_topic,
      d.title,
      d.source_url as url,
      p.section,
      p.excerpt,
      d.version,
      d.verified_at,
      d.effective_from,
      d.effective_until,
      p.review_status,
      d.audience,
      d.source_sha256,
      case
        when p.cohort_scope <> 'ALL_ACTIVE' then p.cohort_scope
        else d.cohort_scope
      end as cohort_scope,
      p.covered_facets,
      p.sort_order,
      (
        select count(*)::real
        from pg_catalog.unnest(v_specific_tokens) as qt
        where qt = any(pg_catalog.string_to_array(p.norm_text, ' '))
      ) / greatest(pg_catalog.cardinality(v_specific_tokens), 1)::real as hit_ratio,
      case
        when v_tsquery is not null and p.search_vector @@ v_tsquery
          then pg_catalog.ts_rank_cd(p.search_vector, v_tsquery, 32)::real
        else 0::real
      end as fts_rank,
      extensions.word_similarity(v_clean_query, p.norm_text)::real as trgm_rank
    from public.uth_document_passages p
    join public.uth_approved_documents d on d.id = p.document_id
  )
  select
    s.id,
    s.procedure_or_topic,
    s.title,
    s.url,
    s.section,
    s.excerpt,
    s.version,
    s.verified_at,
    s.effective_from,
    s.effective_until,
    s.review_status,
    s.audience,
    s.source_sha256,
    s.cohort_scope,
    s.covered_facets,
    (s.hit_ratio * 2.0 + s.fts_rank + s.trgm_rank * 0.5)::real as rank_score
  from scored s
  where s.hit_ratio >= 0.45
     or (s.hit_ratio >= 0.30 and s.trgm_rank >= 0.35)
     or s.trgm_rank >= 0.50
  order by
    (s.hit_ratio * 2.0 + s.fts_rank + s.trgm_rank * 0.5) desc,
    s.effective_from desc nulls last,
    s.verified_at desc,
    s.sort_order asc,
    s.id asc
  limit v_limit;
end;
$$;

revoke all on function public.uth_vi_norm(text) from public, anon;
grant execute on function public.uth_vi_norm(text) to authenticated, service_role;

revoke all on function public.uth_is_safe_public_text(text, integer) from public, anon;
grant execute on function public.uth_is_safe_public_text(text, integer) to authenticated, service_role;

revoke all on function public.search_uth_regulation_passages(text, integer) from public, anon;
grant execute on function public.search_uth_regulation_passages(text, integer) to authenticated, service_role;

commit;

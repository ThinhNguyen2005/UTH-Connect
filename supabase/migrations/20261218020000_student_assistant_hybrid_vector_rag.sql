-- ============================================================================
-- UTH Connect — UTH Buddy Phase 2.5: Hybrid Vector + Lexical RRF RAG & Quota
-- Migration: 20261218020000_student_assistant_hybrid_vector_rag.sql
-- ----------------------------------------------------------------------------
-- Adds pgvector semantic retrieval (Viettel VAI Embedding 1B compatible) fused
-- with existing Vietnamese FTS + trigram lexical scoring via RRF inside the
-- caller-scoped (SECURITY INVOKER + RLS) RPC search_uth_regulation_passages,
-- plus an atomic daily embedding quota guard for paid credit protection.
-- ============================================================================

begin;

create schema if not exists extensions;
create extension if not exists vector with schema extensions;
grant usage on schema extensions to anon, authenticated, service_role;

-- 1. Add dimension-flexible vector metadata to uth_document_passages ---------
alter table public.uth_document_passages
  add column if not exists embedding extensions.vector,
  add column if not exists embedding_model text check (
    embedding_model is null or pg_catalog.char_length(embedding_model) between 1 and 80
  ),
  add column if not exists embedded_at timestamptz;

-- 2. Daily atomic embedding quota counter (service_role only) ----------------
create table if not exists public.student_assistant_embedding_daily_usage (
  usage_date date primary key,
  used_count integer not null default 0 check (used_count >= 0),
  updated_at timestamptz not null default now()
);

alter table public.student_assistant_embedding_daily_usage enable row level security;

revoke all on public.student_assistant_embedding_daily_usage
  from public, anon, authenticated;

grant all on public.student_assistant_embedding_daily_usage
  to service_role;

create or replace function public.consume_student_assistant_embedding_quota(
  p_cap integer default 2000
)
returns boolean
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_cap integer := greatest(0, coalesce(p_cap, 2000));
  v_today date := (now() at time zone 'UTC')::date;
  v_used integer;
begin
  if v_cap = 0 then
    return false;
  end if;

  insert into public.student_assistant_embedding_daily_usage (usage_date, used_count, updated_at)
  values (v_today, 1, now())
  on conflict (usage_date) do update
    set used_count = public.student_assistant_embedding_daily_usage.used_count + 1,
        updated_at = now()
    where public.student_assistant_embedding_daily_usage.used_count < v_cap
  returning used_count into v_used;

  return v_used is not null;
end;
$$;

revoke all on function public.consume_student_assistant_embedding_quota(integer)
  from public, anon, authenticated;
grant execute on function public.consume_student_assistant_embedding_quota(integer)
  to service_role;

-- 3. SECURITY INVOKER Hybrid Lexical + Vector RRF Retrieval RPC --------------
-- Disjoint 4-arg hybrid implementation + 2-arg lexical wrapper prevents any
-- PostgreSQL / PostgREST overload ambiguity with legacy 1..2 arg callers.
create or replace function public.search_uth_regulation_passages(
  p_query text,
  p_limit integer,
  p_query_embedding extensions.vector,
  p_embedding_model text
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
  v_query_dims integer := case
    when p_query_embedding is not null then extensions.vector_dims(p_query_embedding)
    else null
  end;
  v_query_norm real := case
    when p_query_embedding is not null then extensions.vector_norm(p_query_embedding)::real
    else 0::real
  end;
  v_stop text[] := array[
    'da', 'cho', 'em', 'minh', 'toi', 'ban', 'hoi', 'xin', 'voi', 'a', 'nhe', 'nha',
    'vay', 'the', 'nao', 'nhu', 'la', 'gi', 'co', 'khong', 'ko', 'dc', 'duoc', 'thi',
    'o', 'dau', 'bao', 'nhieu', 'may', 'khi', 'hay', 'va', 'hoac', 'cua', 'trong',
    've', 'tai', 'uth', 'buddy', 'oi', 'giup', 'can', 'muon', 'biet', 'tren', 'duoi',
    'sinh', 'vien', 'truong', 'ra', 'ad', 'hong', 'ha', 'ak', 'nay', 'di'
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
    and (pg_catalog.char_length(tok) >= 2 or tok ~ '^[0-9]+$' or tok ~ '^[bcdf]$')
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
  with base_scored as (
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
      extensions.word_similarity(v_clean_query, p.norm_text)::real as trgm_rank,
      case
        when v_query_dims is not null
          and v_query_norm > 0::real
          and p.embedding is not null
          and (p_embedding_model is null or p.embedding_model = p_embedding_model)
          and extensions.vector_dims(p.embedding) = v_query_dims
          and extensions.vector_norm(p.embedding) > 0::real
          then greatest(
            0::real,
            (1.0 - (p.embedding operator(extensions.<=>) p_query_embedding))::real
          )
        else 0::real
      end as sem_sim
    from public.uth_document_passages p
    join public.uth_approved_documents d on d.id = p.document_id
  ),
  qualified as (
    select
      b.*,
      (b.hit_ratio * 2.0 + b.fts_rank + b.trgm_rank * 0.5)::real as lex_score,
      (
        b.hit_ratio >= 0.45
        or (b.hit_ratio >= 0.30 and b.trgm_rank >= 0.35)
        or b.trgm_rank >= 0.50
      ) as lex_pass,
      (b.sem_sim >= 0.58) as sem_pass
    from base_scored b
  ),
  ranked as (
    select
      q.*,
      pg_catalog.row_number() over (
        order by q.lex_score desc, q.effective_from desc nulls last, q.sort_order asc, q.id asc
      ) as lex_ord,
      pg_catalog.row_number() over (
        order by q.sem_sim desc, q.effective_from desc nulls last, q.sort_order asc, q.id asc
      ) as sem_ord
    from qualified q
    where q.lex_pass or q.sem_pass
  )
  select
    r.id,
    r.procedure_or_topic,
    r.title,
    r.url,
    r.section,
    r.excerpt,
    r.version,
    r.verified_at,
    r.effective_from,
    r.effective_until,
    r.review_status,
    r.audience,
    r.source_sha256,
    r.cohort_scope,
    r.covered_facets,
    case
      when v_query_dims is null then r.lex_score
      else (
        (case when r.lex_pass then r.lex_score else 0::real end)
        + (case when r.sem_pass then r.sem_sim * 1.8 else 0::real end)
        + (case when r.lex_pass then (15.0 / (60.0 + r.lex_ord))::real else 0::real end)
        + (case when r.sem_pass then (15.0 / (60.0 + r.sem_ord))::real else 0::real end)
      )::real
    end as rank_score
  from ranked r
  order by
    rank_score desc,
    r.effective_from desc nulls last,
    r.verified_at desc,
    r.sort_order asc,
    r.id asc
  limit v_limit;
end;
$$;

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
language sql
stable
security invoker
set search_path = ''
as $$
  select *
  from public.search_uth_regulation_passages(
    p_query,
    p_limit,
    null::extensions.vector,
    null::text
  );
$$;

revoke all on function public.search_uth_regulation_passages(text, integer, extensions.vector, text)
  from public, anon;
grant execute on function public.search_uth_regulation_passages(text, integer, extensions.vector, text)
  to authenticated, service_role;

revoke all on function public.search_uth_regulation_passages(text, integer)
  from public, anon;
grant execute on function public.search_uth_regulation_passages(text, integer)
  to authenticated, service_role;

commit;

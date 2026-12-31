begin;

-- New bounded discovery contract. The existing RPC remains compatible with
-- deployed Edge versions, whose answer gate cannot safely expose newer rows.
-- Retrieval includes both approved policy revisions, scope/facets before top-k,
-- no cohort identifiers as ranking evidence, and balanced unknown-cohort recall.
create or replace function public.search_uth_regulation_candidates(
  p_query text,
  p_limit integer,
  p_query_embedding extensions.vector,
  p_embedding_model text,
  p_scope text,
  p_facets text[]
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
  v_limit integer := greatest(1, least(coalesce(p_limit, 12), 12));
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
    'sinh', 'vien', 'truong', 'ra', 'ad', 'hong', 'ha', 'ak', 'nay', 'di', 'khoa', 'tuyen', 'nam', 'quy', 'dinh', 'che'
  ];
begin
  if (select auth.uid()) is null
    or coalesce(((select auth.jwt())->>'is_anonymous')::boolean,false)
    or (p_scope is not null and p_scope not in ('ALL_ACTIVE','K2021_K2025','K2026_PLUS'))
    or (p_facets is not null and not p_facets <@ array['GENERAL','WHERE_HOW','FEE','DEADLINE_DURATION','ELIGIBILITY','GRADING_CREDITS','REQUIRED_DOCS']::text[])
    then return; end if;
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
    and not (tok = any(v_stop))
    and tok !~ '^(k[0-9]{2,4}|20[0-9]{2})$';

  if v_specific_tokens is null or pg_catalog.cardinality(v_specific_tokens) = 0 then
    return;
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
          and p_embedding_model is not null and p.embedding_model = p_embedding_model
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
    where p.review_status = 'APPROVED' and d.review_status = 'APPROVED'
      and d.audience = 'PUBLIC_STUDENTS' and d.superseded_by is null
      and d.verified_at <= now() and d.verified_at > now() - interval '90 days'
      and (d.effective_from is null or d.effective_from <= now())
      and (d.effective_until is null or now() < d.effective_until)
      and (p_scope is null or
        (case when p.cohort_scope <> 'ALL_ACTIVE' then p.cohort_scope else d.cohort_scope end)
        in (p_scope, 'ALL_ACTIVE'))
      and (p_facets is null or p.covered_facets @> p_facets)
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
  ), scored as (
    select r.*,
      case
        when v_query_dims is null then r.lex_score
        else ((case when r.lex_pass then r.lex_score else 0::real end)
          + (case when r.sem_pass then r.sem_sim * 1.8 else 0::real end)
          + (case when r.lex_pass then (15.0 / (60.0 + r.lex_ord))::real else 0::real end)
          + (case when r.sem_pass then (15.0 / (60.0 + r.sem_ord))::real else 0::real end))::real
      end as score
    from ranked r
  ), balanced as (
    select s.*, row_number() over (partition by s.cohort_scope order by s.score desc,s.sort_order,s.id) as scope_rank
    from scored s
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
    r.score as rank_score
  from balanced r
  order by
    case when p_scope is null then r.scope_rank else 0 end,
    rank_score desc,
    r.effective_from desc nulls last,
    r.verified_at desc,
    r.sort_order asc,
    r.id asc
  limit v_limit;
end;
$$;


revoke all on function public.search_uth_regulation_candidates(text,integer,extensions.vector,text,text,text[]) from public, anon, authenticated, service_role;
grant execute on function public.search_uth_regulation_candidates(text,integer,extensions.vector,text,text,text[]) to authenticated;

-- Readiness must measure the corpus actually available to the scoped search.


-- Only report readiness of the RLS-visible corpus actually searched by
-- search_uth_regulation_candidates. Never return vector data or private metadata.
create or replace function public.uth_regulation_embedding_readiness(p_model text)
returns integer
language sql stable security invoker set search_path = ''
as $$
  with visible as materialized (
    select p.embedding, p.embedding_model, p.embedded_at
    from public.uth_document_passages p
    join public.uth_approved_documents d on d.id = p.document_id
    where p.review_status = 'APPROVED' and d.review_status = 'APPROVED'
      and d.audience = 'PUBLIC_STUDENTS' and d.superseded_by is null
      and d.verified_at <= now() and d.verified_at > now() - interval '90 days'
      and (d.effective_from is null or d.effective_from <= now())
      and (d.effective_until is null or now() < d.effective_until)
  ), ready as (
    select extensions.vector_dims(embedding) as dims
    from visible
    where embedding is not null and embedded_at is not null
      and embedded_at <= now() and embedding_model = p_model
      and extensions.vector_norm(embedding) > 0
  )
  select case when (select auth.uid()) is not null
    and not coalesce(((select auth.jwt())->>'is_anonymous')::boolean,false)
    and p_model is not null and pg_catalog.char_length(p_model) between 1 and 80
    and (select count(*) from visible) > 0
    and (select count(*) from visible) = (select count(*) from ready)
    and (select count(distinct dims) from ready) = 1
  then coalesce((select min(dims) from ready),0) else 0 end;
$$;
revoke all on function public.uth_regulation_embedding_readiness(text) from public, anon, authenticated, service_role;
grant execute on function public.uth_regulation_embedding_readiness(text) to authenticated;

commit;

begin;

-- Discovery and evidence expansion have separate contracts. A ranked clause
-- may identify a reviewed policy unit; its verified companions must not be
-- lost at the rank cutoff. This bounded read only returns caller-visible
-- approved public excerpts, not a fact/answer or an administrative endpoint.
create or replace function public.lookup_uth_regulation_evidence_unit(p_ids text[])
returns table (
  id text, procedure_or_topic text, title text, url text, section text,
  excerpt text, version text, verified_at timestamptz, effective_from timestamptz,
  effective_until timestamptz, review_status text, audience text,
  source_sha256 text, cohort_scope text, covered_facets text[]
)
language sql
stable
security invoker
set search_path = ''
as $$
  select p.id, p.procedure_or_topic, d.title, d.source_url, p.section, p.excerpt,
    d.version, d.verified_at, d.effective_from, d.effective_until,
    p.review_status, d.audience, d.source_sha256,
    case when p.cohort_scope <> 'ALL_ACTIVE' then p.cohort_scope
      else d.cohort_scope end, p.covered_facets
  from public.uth_document_passages p
  join public.uth_approved_documents d on d.id = p.document_id
  where (select auth.uid()) is not null
    and not coalesce(((select auth.jwt())->>'is_anonymous')::boolean,false)
    and pg_catalog.cardinality(p_ids) between 1 and 3
    and (select count(distinct u.id) from pg_catalog.unnest(p_ids) as u(id)) = pg_catalog.cardinality(p_ids)
    and not exists (select 1 from pg_catalog.unnest(p_ids) as u(id) where u.id is null or u.id !~ '^[a-z0-9-]{1,80}$')
    and p.id = any(p_ids)
    and p.review_status = 'APPROVED' and d.review_status = 'APPROVED'
    and d.audience = 'PUBLIC_STUDENTS' and d.superseded_by is null
    and d.verified_at <= now() and d.verified_at > now() - interval '90 days'
    and (d.effective_from is null or d.effective_from <= now())
    and (d.effective_until is null or now() < d.effective_until)
  order by pg_catalog.array_position(p_ids, p.id);
$$;

revoke all on function public.lookup_uth_regulation_evidence_unit(text[]) from public, anon, authenticated, service_role;
grant execute on function public.lookup_uth_regulation_evidence_unit(text[]) to authenticated;
commit;

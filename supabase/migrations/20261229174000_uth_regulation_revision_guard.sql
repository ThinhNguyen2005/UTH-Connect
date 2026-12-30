begin;

-- A separate bounded invoker RPC preserves the deployed search RPC contract.
-- It returns only a boolean, checking the complete currently visible corpus
-- for unresolved overlapping amendments, even outside the search top-k.
-- Explicit review withdrawal/superseded_by remains the source of truth.
create or replace function public.has_uth_regulation_revision_conflict(p_passage_ids text[])
returns boolean
language sql
stable
security invoker
set search_path = ''
as $$
  with valid_request as (
    select coalesce(
      (select auth.uid()) is not null
      and coalesce(((select auth.jwt()) ->> 'is_anonymous')::boolean, false) = false
      and pg_catalog.cardinality(p_passage_ids) between 1 and 5
      and not exists (
        select 1 from pg_catalog.unnest(p_passage_ids) as candidate(id)
        where candidate.id is null or candidate.id !~ '^[a-z0-9-]{1,80}$'
      ), false
    ) as allowed
  ), corpus as materialized (
    select p.id, p.procedure_or_topic, p.excerpt, d.source_url,
      case when p.cohort_scope <> 'ALL_ACTIVE' then p.cohort_scope else d.cohort_scope end as cohort,
      public.uth_vi_norm(d.title) as title,
      (pg_catalog.regexp_match(
        public.uth_vi_norm(pg_catalog.regexp_replace(pg_catalog.split_part(p.section, ';', 1), '\([^)]*\)', '', 'g')),
        '\y(dieu [0-9]+ khoan [0-9]+(?: diem [a-z](?: [a-z])?)?)\y'
      ))[1] as locator,
      array(
        select distinct token from pg_catalog.unnest(pg_catalog.string_to_array(public.uth_vi_norm(p.excerpt), ' ')) as terms(token)
        where pg_catalog.char_length(token) >= 3
          and token <> all(array['sinh','vien','hoc','quy','dinh','cac','trong','cua','duoc','cho','mot','theo','nay'])
      ) as tokens
    from public.uth_document_passages p
    join public.uth_approved_documents d on d.id = p.document_id
    where (select allowed from valid_request)
      and p.review_status = 'APPROVED' and d.review_status = 'APPROVED'
      and d.audience = 'PUBLIC_STUDENTS' and d.superseded_by is null
      and d.verified_at <= now() and d.verified_at > now() - interval '90 days'
      and (d.effective_from is null or d.effective_from <= now())
      and (d.effective_until is null or now() < d.effective_until)
  ), chosen as (
    select * from corpus where id = any(p_passage_ids)
  )
  select not (select allowed from valid_request)
    or (select count(*) from chosen) <> coalesce(pg_catalog.cardinality(p_passage_ids), 0)
    or exists (
      select 1
      from chosen a
      join corpus b on b.procedure_or_topic = a.procedure_or_topic
        and b.locator = a.locator and b.source_url <> a.source_url
        and b.excerpt <> a.excerpt
        and (a.cohort = b.cohort or a.cohort = 'ALL_ACTIVE' or b.cohort = 'ALL_ACTIVE')
      cross join lateral (
        select count(*) as shared from pg_catalog.unnest(a.tokens) as t(token)
        where t.token = any(b.tokens)
      ) as overlap
      where (
        (a.title ~ '\yquy dinh dao tao\y' and b.title ~ '\yquy dinh dao tao\y'
          and (a.title ~ '\y(sua doi|bo sung)\y' or b.title ~ '\y(sua doi|bo sung)\y'))
        or (overlap.shared >= 2 and overlap.shared >= 0.3 * least(pg_catalog.cardinality(a.tokens), pg_catalog.cardinality(b.tokens)))
      )
    );
$$;

revoke all on function public.has_uth_regulation_revision_conflict(text[]) from public, anon, authenticated, service_role;
grant execute on function public.has_uth_regulation_revision_conflict(text[]) to authenticated;

comment on function public.has_uth_regulation_revision_conflict(text[]) is
  'Fail-closed guard for missing, withdrawn or potentially conflicting visible legal passages. No public data mutation; no private rows returned.';

commit;

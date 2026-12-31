begin;

-- Only report readiness of the RLS-visible corpus actually searched by
-- search_uth_regulation_passages. Never return vector data or private metadata.
create or replace function public.uth_regulation_embedding_readiness(p_model text)
returns integer
language sql stable security invoker set search_path = ''
as $$
  with visible as materialized (
    select p.embedding, p.embedding_model, p.embedded_at
    from public.uth_document_passages p
    join public.uth_approved_documents d on d.id = p.document_id
    where d.id <> 'src-uth-qd260918-06'
      and p.review_status = 'APPROVED' and d.review_status = 'APPROVED'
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

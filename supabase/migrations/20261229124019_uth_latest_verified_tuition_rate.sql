-- Latest published exact-match tuition rate. The selected year is a recorded
-- academic year, not inferred from today's date. Explicit requests for a year
-- continue using lookup_uth_tuition_rate unchanged.
begin;

create function public.lookup_latest_uth_tuition_rate(
  p_cohort integer, p_program text, p_module_language text, p_level text
)
returns table (
  rate_id text, source_id text, academic_year_start integer,
  cohort_min integer, cohort_max integer, program text, module_language text,
  level text, amount_vnd integer, title text, source_url text, revision text,
  source_date date, source_sha256 text, source_page integer, section text,
  verified_at timestamptz
)
language sql stable security invoker set search_path = ''
as $$
  with matched as (
    select r.id, r.source_id, r.academic_year_start, r.cohort_min, r.cohort_max,
      r.program, r.module_language, r.level, r.amount_vnd, s.title, s.source_url,
      s.revision, s.source_date, s.source_sha256, r.source_page, r.section, s.reviewed_at
    from public.uth_tuition_rates r
    join public.uth_tuition_sources s on s.id = r.source_id
    where p_cohort between 2000 and r.academic_year_start
      and r.program = p_program and r.module_language = p_module_language and r.level = p_level
      and (r.cohort_min is null or r.cohort_min <= p_cohort)
      and (r.cohort_max is null or r.cohort_max >= p_cohort)
      and s.review_status = 'APPROVED' and s.source_date <= current_date
      and s.reviewed_at is not null and s.reviewed_at <= now()
  )
  select m.* from matched m
  where m.academic_year_start = (select max(n.academic_year_start) from matched n);
$$;

revoke all on function public.lookup_latest_uth_tuition_rate(integer,text,text,text)
  from public,anon,authenticated,service_role;
grant execute on function public.lookup_latest_uth_tuition_rate(integer,text,text,text)
  to authenticated,service_role;

commit;

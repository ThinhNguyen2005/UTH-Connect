-- Typed UTH tuition data: separate from generic RAG passages. No data is seeded.
begin;

create table public.uth_tuition_sources (
  id text primary key check (id ~ '^[a-z0-9][a-z0-9-]{0,79}$'),
  title text not null check (public.uth_is_safe_public_text(title, 160)),
  source_url text not null check (
    char_length(source_url) <= 512
    and source_url ~ '^https://daotao\.ut\.edu\.vn/[A-Za-z0-9._~:/%-]+$'
    and pg_catalog.substr(source_url, 26) !~ '//'
    and source_url !~ '%($|[^0-9A-Fa-f]|[0-9A-Fa-f]($|[^0-9A-Fa-f]))'
    and source_url !~ '@'
    and source_url !~* '/(\.|%2e){1,2}(/|$)'
    and source_url !~* '%2f'
  ),
  revision text not null check (public.uth_is_safe_public_text(revision, 40)),
  source_date date not null,
  source_sha256 text not null check (source_sha256 ~ '^[a-f0-9]{64}$'),
  review_status text not null default 'DRAFT' check (review_status in ('DRAFT','APPROVED','WITHDRAWN')),
  imported_at timestamptz not null default now(),
  imported_by uuid references auth.users(id) on delete set null,
  reviewed_at timestamptz,
  reviewed_by uuid references auth.users(id) on delete set null,
  check ((review_status = 'DRAFT') = (reviewed_at is null)),
  check (reviewed_at is null or reviewed_at >= imported_at)
);

-- A withdrawn batch can be corrected using new stable IDs, even if the document
-- bytes are unchanged. Live duplicate source imports remain prohibited.
create unique index uth_tuition_sources_active_revision_idx
  on public.uth_tuition_sources(source_url, revision, source_sha256)
  where review_status <> 'WITHDRAWN';

create table public.uth_tuition_rates (
  id text primary key check (id ~ '^[a-z0-9][a-z0-9-]{0,79}$'),
  source_id text not null references public.uth_tuition_sources(id) on delete restrict,
  academic_year_start integer not null check (academic_year_start between 2000 and 2099),
  cohort_min integer check (cohort_min between 2000 and 2099 and cohort_min <= academic_year_start),
  cohort_max integer check (cohort_max between 2000 and 2099 and cohort_max <= academic_year_start),
  program text not null check (program in ('STANDARD','ADVANCED','ENGLISH')),
  module_language text not null check (
    (program in ('STANDARD','ADVANCED') and module_language = 'NOT_APPLICABLE')
    or (program = 'ENGLISH' and module_language in ('VI','EN'))
  ),
  level text not null check (level = 'UNDERGRADUATE'),
  amount_vnd integer not null check (amount_vnd between 1 and 100000000),
  source_page integer not null check (source_page between 1 and 10000),
  section text not null check (public.uth_is_safe_public_text(section, 64)),
  check (cohort_min is not null or cohort_max is not null),
  check (cohort_min is null or cohort_max is null or cohort_min <= cohort_max)
);
create index uth_tuition_rates_source_idx on public.uth_tuition_rates(source_id);
create index uth_tuition_rates_dimensions_idx
  on public.uth_tuition_rates(academic_year_start, level, program, module_language);

-- A singleton row serializes import/review transactions. An overlapping
-- REPEATABLE READ/SERIALIZABLE writer also gets a serialization failure
-- instead of using an older snapshot after a table/advisory lock.
create table public.uth_tuition_mutation_guard (
  singleton boolean primary key check (singleton),
  generation bigint not null default 0
);
insert into public.uth_tuition_mutation_guard(singleton) values (true);
alter table public.uth_tuition_mutation_guard enable row level security;
revoke all on public.uth_tuition_mutation_guard from public, anon, authenticated, service_role;

alter table public.uth_tuition_sources enable row level security;
alter table public.uth_tuition_rates enable row level security;
revoke all on public.uth_tuition_sources, public.uth_tuition_rates from public, anon, authenticated, service_role;
-- Reviewer/importer UUIDs are intentionally not granted to student-side callers.
grant select (id,title,source_url,revision,source_date,source_sha256,review_status,imported_at,reviewed_at)
  on public.uth_tuition_sources to authenticated, service_role;
grant select on public.uth_tuition_rates to authenticated, service_role;

create policy uth_tuition_sources_student_read on public.uth_tuition_sources
  for select to authenticated
  using (
    (select auth.uid()) is not null
    and coalesce((select auth.jwt()) ->> 'is_anonymous', 'false') = 'false'
    and review_status = 'APPROVED'
    and source_date <= current_date
    and reviewed_at is not null and reviewed_at <= now()
  );
create policy uth_tuition_rates_student_read on public.uth_tuition_rates
  for select to authenticated
  using (exists (select 1 from public.uth_tuition_sources s where s.id = source_id));

-- The lookup operates under the caller's RLS and only accepts full dimensions.
-- Explicit APPROVED scope also applies to service_role (which bypasses RLS).
create function public.lookup_uth_tuition_rate(
  p_academic_year_start integer, p_cohort integer, p_program text,
  p_module_language text, p_level text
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
  select r.id, r.source_id, r.academic_year_start, r.cohort_min, r.cohort_max,
    r.program, r.module_language, r.level, r.amount_vnd, s.title, s.source_url,
    s.revision, s.source_date, s.source_sha256, r.source_page, r.section, s.reviewed_at
  from public.uth_tuition_rates r
  join public.uth_tuition_sources s on s.id = r.source_id
  where p_academic_year_start between 2000 and 2099
    and p_cohort between 2000 and p_academic_year_start
    and r.academic_year_start = p_academic_year_start
    and r.program = p_program and r.module_language = p_module_language and r.level = p_level
    and (r.cohort_min is null or r.cohort_min <= p_cohort)
    and (r.cohort_max is null or r.cohort_max >= p_cohort)
    and s.review_status = 'APPROVED' and s.source_date <= current_date
    and s.reviewed_at is not null and s.reviewed_at <= now();
$$;

-- Admin import is append-only, exact reimport idempotent; versioned correction
-- requires a separate source, explicit approval and withdrawal of old revision.
-- The singleton guard serializes writes that may affect approved range uniqueness.
create function public.admin_import_uth_tuition_draft(p_source jsonb, p_rates jsonb)
returns table (source_id text, review_status text, rate_count integer)
language plpgsql security definer set search_path = ''
as $$
declare
  v_source_id text;
  v_item jsonb;
  v_existing public.uth_tuition_sources%rowtype;
  v_canonical_source jsonb;
  v_persisted_rates jsonb;
  v_input_rates jsonb;
begin
  if (select auth.uid()) is null
     or coalesce((select auth.jwt()) ->> 'is_anonymous', 'false') <> 'false'
     or not coalesce(public.is_admin(), false) then
    raise exception 'FORBIDDEN' using errcode = '42501';
  end if;

  if pg_catalog.jsonb_typeof(p_source) is distinct from 'object'
     or pg_catalog.jsonb_typeof(p_rates) is distinct from 'array' then
    raise exception 'INVALID_TUITION_PAYLOAD' using errcode = '22023';
  end if;
  if pg_catalog.jsonb_array_length(p_rates) not between 1 and 100
     or p_source - array['id','title','source_url','revision','source_date','source_sha256'] <> '{}'::jsonb
     or exists (
       select 1 from pg_catalog.unnest(array['id','title','source_url','revision','source_date','source_sha256']) k
       where pg_catalog.jsonb_typeof(p_source -> k) is distinct from 'string'
     ) then
    raise exception 'INVALID_TUITION_SOURCE' using errcode = '22023';
  end if;
  if (p_source ->> 'source_date') !~ '^[0-9]{4}-[0-9]{2}-[0-9]{2}$'
     or (p_source ->> 'source_date')::date > current_date then
    raise exception 'INVALID_TUITION_SOURCE_DATE' using errcode = '22023';
  end if;
  v_source_id := p_source ->> 'id';

  for v_item in select value from pg_catalog.jsonb_array_elements(p_rates)
  loop
    if pg_catalog.jsonb_typeof(v_item) is distinct from 'object' then
      raise exception 'INVALID_TUITION_RATE' using errcode = '22023';
    end if;
    if v_item - array['id','academic_year_start','cohort_min','cohort_max','program','module_language','level','amount_vnd','source_page','section'] <> '{}'::jsonb
       or exists (
         select 1 from pg_catalog.unnest(array['id','program','module_language','level','section']) k
         where pg_catalog.jsonb_typeof(v_item -> k) is distinct from 'string'
       )
       or exists (
         select 1 from pg_catalog.unnest(array['academic_year_start','amount_vnd','source_page']) k
         where pg_catalog.jsonb_typeof(v_item -> k) is distinct from 'number'
           or (v_item ->> k) !~ '^[0-9]+$'
       )
       or exists (
         select 1 from pg_catalog.unnest(array['cohort_min','cohort_max']) k
         where pg_catalog.jsonb_typeof(v_item -> k) is distinct from 'null'
           and (pg_catalog.jsonb_typeof(v_item -> k) is distinct from 'number' or (v_item ->> k) !~ '^[0-9]+$')
       ) then
      raise exception 'INVALID_TUITION_RATE' using errcode = '22023';
    end if;
  end loop;
  if (select count(distinct item ->> 'id') from pg_catalog.jsonb_array_elements(p_rates) item)
     <> pg_catalog.jsonb_array_length(p_rates) then
    raise exception 'DUPLICATE_TUITION_RATE_ID' using errcode = '22023';
  end if;

  update public.uth_tuition_mutation_guard set generation = generation + 1 where singleton;
  if not found then
    raise exception 'TUITION_MUTATION_GUARD_MISSING';
  end if;
  select s.* into v_existing from public.uth_tuition_sources s where s.id = v_source_id;
  if found then
    v_canonical_source := pg_catalog.jsonb_build_object(
      'id', v_existing.id, 'title', v_existing.title, 'source_url', v_existing.source_url,
      'revision', v_existing.revision, 'source_date', v_existing.source_date,
      'source_sha256', v_existing.source_sha256
    );
    select pg_catalog.jsonb_agg(pg_catalog.to_jsonb(r) - 'source_id' order by r.id)
      into v_persisted_rates from public.uth_tuition_rates r where r.source_id = v_source_id;
    select pg_catalog.jsonb_agg(item order by item ->> 'id')
      into v_input_rates from pg_catalog.jsonb_array_elements(p_rates) item;
    if p_source is distinct from v_canonical_source or v_input_rates is distinct from v_persisted_rates then
      raise exception 'TUITION_SOURCE_IMMUTABLE' using errcode = '22023';
    end if;
    return query select v_source_id, v_existing.review_status, pg_catalog.jsonb_array_length(p_rates);
    return;
  end if;

  insert into public.uth_tuition_sources(id,title,source_url,revision,source_date,source_sha256,imported_by)
    values (v_source_id,p_source ->> 'title',p_source ->> 'source_url',p_source ->> 'revision',
      (p_source ->> 'source_date')::date,p_source ->> 'source_sha256', (select auth.uid()));
  insert into public.uth_tuition_rates(id,source_id,academic_year_start,cohort_min,cohort_max,program,module_language,level,amount_vnd,source_page,section)
    select r.id,v_source_id,r.academic_year_start,r.cohort_min,r.cohort_max,r.program,r.module_language,r.level,r.amount_vnd,r.source_page,r.section
    from pg_catalog.jsonb_to_recordset(p_rates) as r(
      id text,academic_year_start integer,cohort_min integer,cohort_max integer,
      program text,module_language text,level text,amount_vnd integer,source_page integer,section text
    );

  if exists (
    select 1 from public.uth_tuition_rates a
    join public.uth_tuition_rates b on b.source_id = a.source_id and b.id > a.id
      and b.academic_year_start = a.academic_year_start and b.level = a.level
      and b.program = a.program and b.module_language = a.module_language
      and pg_catalog.int4range(a.cohort_min,a.cohort_max,'[]') && pg_catalog.int4range(b.cohort_min,b.cohort_max,'[]')
    where a.source_id = v_source_id
  ) then
    raise exception 'OVERLAPPING_TUITION_RATES' using errcode = '22023';
  end if;

  return query select v_source_id, 'DRAFT'::text, pg_catalog.jsonb_array_length(p_rates);
end;
$$;

create function public.admin_list_uth_tuition_rates()
returns table (
  rate_id text, source_id text, academic_year_start integer,
  cohort_min integer, cohort_max integer, program text, module_language text,
  level text, amount_vnd integer, title text, source_url text, revision text,
  source_date date, source_sha256 text, source_page integer, section text,
  review_status text, imported_at timestamptz, reviewed_at timestamptz,
  source_rate_count integer
)
language plpgsql stable security definer set search_path = ''
as $$
begin
  if (select auth.uid()) is null
     or coalesce((select auth.jwt()) ->> 'is_anonymous', 'false') <> 'false'
     or not coalesce(public.is_admin(), false) then
    raise exception 'FORBIDDEN' using errcode = '42501';
  end if;
  return query
    select r.id, r.source_id, r.academic_year_start, r.cohort_min, r.cohort_max,
      r.program, r.module_language, r.level, r.amount_vnd, s.title, s.source_url,
      s.revision, s.source_date, s.source_sha256, r.source_page, r.section,
      s.review_status, s.imported_at, s.reviewed_at,
      (count(*) over (partition by s.id))::integer
    from public.uth_tuition_rates r join public.uth_tuition_sources s on s.id = r.source_id
    order by s.imported_at desc, s.id, r.academic_year_start, r.program, r.module_language, r.cohort_min nulls first, r.id;
end;
$$;

create function public.admin_review_uth_tuition_source(p_source_id text,p_review_status text)
returns table (source_id text,review_status text,rate_count integer)
language plpgsql security definer set search_path = ''
as $$
declare
  v_source public.uth_tuition_sources%rowtype;
  v_count integer;
begin
  if (select auth.uid()) is null
     or coalesce((select auth.jwt()) ->> 'is_anonymous', 'false') <> 'false'
     or not coalesce(public.is_admin(), false) then
    raise exception 'FORBIDDEN' using errcode = '42501';
  end if;
  if p_review_status is null or p_review_status not in ('APPROVED','WITHDRAWN') then
    raise exception 'INVALID_TUITION_REVIEW_STATUS' using errcode = '22023';
  end if;
  update public.uth_tuition_mutation_guard set generation = generation + 1 where singleton;
  if not found then
    raise exception 'TUITION_MUTATION_GUARD_MISSING';
  end if;
  select s.* into v_source from public.uth_tuition_sources s where s.id = p_source_id;
  if not found then
    raise exception 'TUITION_SOURCE_NOT_FOUND' using errcode = '22023';
  end if;
  select count(*)::integer into v_count from public.uth_tuition_rates r where r.source_id = p_source_id;
  if v_source.review_status = p_review_status then
    return query select p_source_id, p_review_status, v_count;
    return;
  end if;
  if v_source.review_status = 'WITHDRAWN' then
    raise exception 'TUITION_SOURCE_WITHDRAWN' using errcode = '22023';
  end if;
  if p_review_status = 'APPROVED' then
    if v_count = 0 or v_source.source_date > current_date then
      raise exception 'INVALID_TUITION_SOURCE' using errcode = '22023';
    end if;
    if exists (
      select 1 from public.uth_tuition_rates a
      join public.uth_tuition_rates b on b.source_id <> a.source_id
        and b.academic_year_start = a.academic_year_start and b.level = a.level
        and b.program = a.program and b.module_language = a.module_language
        and pg_catalog.int4range(a.cohort_min,a.cohort_max,'[]') && pg_catalog.int4range(b.cohort_min,b.cohort_max,'[]')
      join public.uth_tuition_sources s on s.id = b.source_id and s.review_status = 'APPROVED'
      where a.source_id = p_source_id
    ) then
      raise exception 'OVERLAPPING_PUBLISHED_TUITION_RATES' using errcode = '22023';
    end if;
  end if;
  update public.uth_tuition_sources s
    set review_status = p_review_status, reviewed_at = now(), reviewed_by = (select auth.uid())
    where s.id = p_source_id;
  return query select p_source_id, p_review_status, v_count;
end;
$$;

revoke all on function public.lookup_uth_tuition_rate(integer,integer,text,text,text) from public,anon,authenticated,service_role;
grant execute on function public.lookup_uth_tuition_rate(integer,integer,text,text,text) to authenticated,service_role;
revoke all on function
  public.admin_import_uth_tuition_draft(jsonb,jsonb),
  public.admin_list_uth_tuition_rates(),
  public.admin_review_uth_tuition_source(text,text)
  from public,anon,authenticated,service_role;
grant execute on function
  public.admin_import_uth_tuition_draft(jsonb,jsonb),
  public.admin_list_uth_tuition_rates(),
  public.admin_review_uth_tuition_source(text,text)
  to authenticated;

commit;

-- ============================================================================
-- UTH Connect — Admin Housing Moderation Triage Cache (Gemini Dual-Model)
-- Migration: 20261218113000_housing_moderation_triage.sql
-- ----------------------------------------------------------------------------
-- Stores cached AI triage evaluations (Gemini Decision 2 + Gemini 3.5 Flash-Lite)
-- in an admin-only table separate from housing_posts so student queries never
-- read moderation scores and housing_posts update triggers remain untouched.
-- ============================================================================

begin;

create table if not exists public.housing_moderation_triage (
    listing_id uuid primary key references public.housing_posts(id) on delete cascade,
    listing_updated_at timestamptz not null,
    decision_model text not null,
    summary_model text,
    recommendation text not null check (recommendation in ('likely_safe', 'needs_review', 'likely_reject')),
    risk_score integer not null check (risk_score >= 0 and risk_score <= 100),
    risk_confidence double precision not null check (risk_confidence >= 0 and risk_confidence <= 1),
    flags jsonb not null default '[]'::jsonb,
    summary_text text,
    review_points jsonb not null default '[]'::jsonb,
    suggested_rejection_reason text,
    analyzed_image_count integer not null default 0 check (analyzed_image_count >= 0),
    total_image_count integer not null default 0 check (total_image_count >= 0),
    skipped_image_count integer not null default 0 check (skipped_image_count >= 0),
    reports_analyzed_count integer not null default 0 check (reports_analyzed_count >= 0),
    decision_input_tokens integer,
    summary_input_tokens integer,
    summary_output_tokens integer,
    evaluated_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create index if not exists idx_housing_moderation_triage_recommendation
    on public.housing_moderation_triage (recommendation, evaluated_at desc);

alter table public.housing_moderation_triage enable row level security;

drop policy if exists housing_moderation_triage_admin_all on public.housing_moderation_triage;
create policy housing_moderation_triage_admin_all
    on public.housing_moderation_triage
    for all
    to authenticated
    using ((select public.is_admin()))
    with check ((select public.is_admin()));

commit;

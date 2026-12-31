# Isolated Buddy provider acceptance — manual only

The deterministic pull-request job remains credential-free. The additional
`semantic-gate` and `semantic` jobs in **Buddy regulation local acceptance**
are opt-in, never run on PR/push, and never deploy or connect to production.
The real external-call acceptance is **not verified until an authorized
manual run passes**. A passing deterministic workflow is not equivalent.

## Owner prerequisites (outside this change)

1. Review the exact candidate commit, including all workflow/scripts and Edge
   code. The dispatch ref must be an owner-controlled same-repository branch
   and the full reviewed SHA must match GitHub's dispatch SHA. The existing
   workflow file must exist on default branch for GitHub to accept a manual
   dispatch; if unavailable, STOP and obtain approval for a separate
   infrastructure-only change. Do not merge untested product code merely to
   make the workflow available.
2. Create GitHub Environment **buddy-isolated-qa** with required independent
   reviewer, prevent self-review, restrict deployment branches to the reviewed
   owner-controlled ref (do not allow arbitrary branches/forks), and disable
   bypass. Environment protections are settings, not enforced by YAML alone.
   Create the environment-only variable `BUDDY_QA_ENV_READY=owner-protected-v1`
   after verifying those safeguards. Never set that variable or the dedicated
   secret as a repository-wide/organization-wide fallback. If environment
   protections are unavailable, do not run.
3. The owner must create a dedicated QA Groq Free-plan project/key (not a
   hosted or production key, no paid plan/overage/auto-upgrade, no shared
   traffic for the QA model). Use **openai/gpt-oss-20b** only. Open the account's
   exact Limits/Usage/Billing settings and confirm plan, no payable usage,
   no overage, at least 10 requests remaining that day and sufficient token
   quota. Groq's [official rate limits](https://console.groq.com/docs/rate-limits)
   list a public baseline of 100 RPD for the model at research time
   (2026-12-31), but explicitly say limits can vary by organization; this
   does not verify this owner's actual quota or billing. [Model documentation](https://console.groq.com/docs/model/openai/gpt-oss-20b)
   identifies the exact structured-output model. [Billing policies](https://console.groq.com/docs/billing-faqs)
   distinguish Free from metered Developer-plan billing. Abort if any
   charge could occur. Review provider privacy conditions and approve sending
   **only fixed public academic questions**, no real students or private
   account/course information. No live provider key has been read or tested.
4. Save key only as environment secret `BUDDY_QA_GROQ_API_KEY`. The workflow
   refuses missing/malformed key, stale attestation, non-owner dispatch,
   workflow rerun, fork, wrong ref/SHA, or missing environment marker. The
   bootstrap is clean local Auth/Edge/PostgreSQL, ES256 real local login,
   historical migration compatibility same as deterministic smoke. The
   actual provider key is injected only into private ephemeral Edge env file
   after all preceding gates; not exported to the Node probe, printed,
   uploaded, or used outside isolated runner. Upstream adapter still applies
   the existing cap/consent/endpoint/quota/privacy checks.

## Dispatch (owner only; do not run now)

From an already reviewed candidate, the owner should run this command
manually with actual values (do not substitute example values or invent
attestation). Do not rerun a failed workflow: recheck quota and dispatch anew.

```sh
gh workflow run buddy-regulation-local.yml --repo ThinhNguyen2005/UTH-Connect \
  --ref '<reviewed-owner-branch>' \
  -f run_semantic=true \
  -f reviewed_ref='refs/heads/<reviewed-owner-branch>' \
  -f reviewed_sha='<full-reviewed-commit-sha>' \
  -f verified_at='<actual-UTC-verification-timestamp>' \
  -f free_requests_remaining='<actual-integer-at-least-10>' \
  -f attestation='FREE_ONLY_NO_OVERAGE_PRIVACY_APPROVED'
```

Approve protected environment only after independent exact commit review.
The semantic job waits for both owner gate and deterministic local smoke.
No production database, production secret, or deploy credentials are needed.

### Acceptance

- Real local synthetic Auth account, verified official corpus (43 approved
  2026 rows), empty local provider counter; no real users.
- No consent and legacy true without version => no adapter/zero reservation;
  typed deterministic question => grounded known result without model.
- Two distinct K26 portal paraphrases => exact official registration citation
  and natural-language portal answer. K23 paraphrase => explicit abstention
  if old source cannot prove the relation (never leak K26 citation or invented
  claim). Each requires actual provider successful reservation;
  `usedGroq=true` for a verified answer only, false on abstention. The routed
  academic-result recovery adds a no-consent abstention control and one scoped
  provider-backed exact result citation. An additional opted-in claim-plan control requires the real adapter to select both complete verified grade-improvement excerpts, with exact unchanged text and IDs; the no-consent control proves zero calls. No arbitrary free-form paraphrase accepted. Zero embedding consumption. Fail fast on unexpected
  response/quota outcome. The model must select a relation from actual text,
  never provide answer facts or alter cohort.
- Exactly four real semantic planner reservations plus one complete evidence-claim plan reservation (five total); categorical
  `student_assistant_structured_intent` ACADEMIC sent=true/valid=true/SUCCESS
  metrics match. Driver reads local logs only, prints bounded counts/statuses,
  never actual raw questions/model payloads, JWTs, keys, or outputs. Cap 10,
  adapter existing 80% conservative ceiling (max 7 sends), no automatic
  retries/failover. No model calls can be made by negative controls.
- No provider call, workflow dispatch, or production changes have occurred
  during preparation. A transport timeout, invalid model schema output,
  missing metric or wrong source is FAIL, not inferential PASS.

## Separate embedding acceptance plan — BLOCKED pending owner authorization

The existing Viettel adapter uses
`https://viettelai.vn/model-as-a-service/v1/embeddings` /
`VAI-Embedding-1B`. No verified account-specific free quota, no-overage or
privacy acceptance has been supplied for that provider. Do not copy Groq
attestation or reuse Groq key. No embedding workflow is executable here.

After separate explicit approval and account-specific verification (provider
dashboard, exact endpoint/model, free allowance and token limit, no billing
or overage, privacy for the approved public excerpts), provision a separate
protected environment and dedicated Viettel-only QA key; Groq disabled.
Inventory and pin the complete approved fixture corpus first (both policy revisions). The seeded fixture has 36 legacy + 43 current excerpts before additional approved source imports: 79 passages, at most **84 adapter calls** including five query calls. Do not proceed unless exact inventory, actual remaining free quota and the runtime 80% guard allow that total without overage; no retries or auto-failover. If inventory differs, obtain a new bounded budget before calling. Run exact reviewed SHA against
same clean local stack, no real student data.

1. Verify all RLS-visible approved current rows from both legacy and QĐ260918-06, source hashes/revisions and freshness; exclude drafts/withdrawn. The scoped RPC readiness includes both revisions.
   Verify readiness=0 before indexing, then consent-on query should make
   **zero** external calls and stay lexical.
2. Use exact candidate `createViettelQueryEmbedder` adapter with local
   `consume_student_assistant_embedding_quota` and service-role-only
   `set_uth_passage_embedding` RPC. Only send public approved excerpt text
   from the pinned approved rows; no personal data, question history, JWT, row
   metadata, or draft/withdrawn data. Use only disposable local admin key.
   Write valid actual vectors under exact returned model; reject null,
   nonfinite, all-zero, dimension mismatch. Do not print vectors/raw
   response. On any failure STOP; 79 calls max (seeded fixture), no retry.
3. Verify readiness remains 0 for partial/missing/wrong-model vectors; after
   successful complete real vector backfill it reports one common positive dimension.
   Do not claim quality from synthetic vectors or readiness alone.
4. Choose five pre-reviewed ambiguous legacy academic query probes with
   explicit `providerConsentVersion:1,viettelConsent:true,groqConsent:false`;
   capture strict approved-source hits and citations against corresponding
   lexical baseline (no provider). For each, require exactly one quota
   increment plus candidate's categorical hybrid retrieval metric, compare
   correct source ID/top-k and answer relevance, and ensure unsupported
   question abstains rather than hallucinating. Typed 2026 deterministic
   cases, no consent/legacy, RLS denial, revoked passage and readiness=0
   control must consume zero query quota. Fail if any >5 calls or >84 total (seeded fixture).
5. Report lexical vs hybrid coverage and errors separately, evidence/latency,
   quota delta, and final coverage. Destroy disposable vectors/key files;
   no production import, no model swap or fallback. If actual embedding
   provider fails, report exact categorical outcome and retain lexical mode.

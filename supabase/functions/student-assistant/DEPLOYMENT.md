# Student Assistant Edge deployment

The function verifies user JWTs at the gateway (`verify_jwt = true`) and checks the active Auth user before applying the per-user request limit or querying business tables. Business queries continue to use the caller JWT and RLS.

To enable deterministic search for all active authenticated accounts, set both `ASSISTANT_ENABLED=true` and `ASSISTANT_PUBLIC_AUTHENTICATED_SEARCH=true` in the Edge Function secrets. The public mode is off when either value is missing or false. Without it, access remains private to a valid `ASSISTANT_ALLOWED_USER_ID` and an optional distinct, valid `ASSISTANT_SECOND_USER_ID`; malformed IDs deny private access.

Groq remains off unless its existing server checks pass. Configure `AI_ENABLED=true`, `AI_PROVIDER=groq`, `AI_MODEL=openai/gpt-oss-20b`, and `GROQ_API_KEY`; set `AI_FREE_ONLY=true`, `AI_MAX_PAID_COST=0`, `AI_AUTO_FAILOVER=false`, `AI_FREE_ONLY_ATTESTED=true`, `AI_NO_OVERAGE_ATTESTED=true`, and `AI_PRIVACY_APPROVED=true`; and provide current `AI_ATTESTATION_EXPIRES_AT`, `AI_FREE_QUOTA_CAP`, and `AI_FREE_QUOTA_VERIFIED_AT` values. Quota reservation remains required. Active users must send `groqConsent: true` with each request to use Groq. Explicit `false` always opts out; absent consent only retains the legacy behavior for one or two valid configured IDs.

Keep `GROQ_API_KEY` and Supabase key material in Edge secrets. Roll back provider use with `AI_ENABLED=false`; disable the endpoint with `ASSISTANT_ENABLED=false`. No client-side flag can override these server checks.

## Document Q&A & PostgreSQL Restricted RAG (Phase 2)

This backend slice serves human-reviewed UTH student procedures and academic
regulations (`STUDENT_CERTIFICATE_REGISTRATION`, `ACADEMIC_REGULATION_PHASE2`,
`TUITION_AND_SCHOLARSHIP`, `STUDENT_POLICY`) through PostgreSQL Restricted RAG
(`public.uth_approved_documents`, `public.uth_document_passages`, and the
`SECURITY INVOKER` RPC `public.search_uth_regulation_passages`). It returns up to
three verbatim excerpts and canonical citations in the top-level `citations`
array, with **zero LLM calls** on document text (`TC287`).

It uses the normal Student Assistant authentication and rate limit. Set
`ASSISTANT_DOCUMENT_QA_ENABLED=true` to enable retrieval for the configured
allowlist; additionally set `ASSISTANT_PUBLIC_DOCUMENT_QA=true` (alongside
`ASSISTANT_PUBLIC_AUTHENTICATED_SEARCH=true`) when rolling out approved
regulation Q&A to all active authenticated students. Clients must opt in via
`?documentCitations=1` (used by Android alongside `&smartClarify=1`) or
`documentCitations: true` in the request body (`documentCitations: false`
explicitly opts out).

PostgreSQL RLS and the Edge validator both enforce `review_status = 'APPROVED'`,
`audience = 'PUBLIC_STUDENTS'`, `superseded_by IS NULL`, `verified_at` within 90
days, active `effective_from..effective_until`, canonical HTTPS URLs on
`daotao.ut.edu.vn`, and 64-hex `source_sha256`. Flipping a row to `WITHDRAWN`
revokes it immediately (`TC315`) without redeploying the Edge Function. The
migration ships with zero seeded rows so unverified topics fail closed with
`REGULATION_SOURCE_UNAVAILABLE` until human-verified verbatim excerpts are
imported from `RAG_Manifest_Export`.

Before publishing citations, the Edge handler enforces:
- **Facet Guard (`TC212`):** fee, processing-time/deadline, or loan/military
  dossier questions return `REGULATION_INSUFFICIENT_EVIDENCE` unless matching
  passages explicitly declare `FEE`, `DEADLINE_DURATION`, or `REQUIRED_DOCS` in
  `covered_facets`.
- **Cohort Guard (`TC211`, Điều 27 Thông tư 56/2026/TT-BGDĐT):** `K2026+`
  questions never receive `K2021_K2025`-only passages, and cohort-ambiguous
  queries with conflicting `K2021_K2025` vs `K2026_PLUS` excerpts return
  `REGULATION_INSUFFICIENT_EVIDENCE`.

For staging intake, fetch the official public page from the allowlisted
`daotao.ut.edu.vn` host in a review session. Record its canonical HTTPS URL,
title, relevant heading, exact short excerpt, audience, SHA-256 of the captured
source, verification timestamp, published version, and effective dates
when known. Compare the excerpt to the original and review the manifest change
before marking it approved. The handler filters drafts, withdrawn versions,
non-public audiences, expired effective periods, and approvals 90 days old or
older. When eligible extracts conflict, it returns insufficient evidence.
Queries about unsupported details also return insufficient evidence. Missing,
unavailable, or unverified sources yield `REGULATION_SOURCE_UNAVAILABLE`.

The optional selector is exercised only with test doubles. Its closed JSON
schema contains exactly `citationId` and `excerpt`. The handler accepts an exact
match to the retrieved excerpt and constructs the response from its own
reviewed record. Altered text, unknown IDs, malformed results, and selector
failure or timeout fall back to the verified excerpt when one is available.
Only the excerpt and its ID enter the selector. The live Edge entry uses
deterministic retrieval and never wires a document model. A future model
integration must use the existing consent, privacy, quota and circuit gates
before any provider request. Source intake and outbound web access are outside
the request path.

Run the synthetic HTTP checks locally:

```sh
node --test supabase/tests/student_assistant_documents.test.mjs
```

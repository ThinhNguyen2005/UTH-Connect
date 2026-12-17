# Student Assistant Edge deployment

The function verifies user JWTs at the gateway (`verify_jwt = true`) and checks the active Auth user before applying the per-user request limit or querying business tables. Business queries continue to use the caller JWT and RLS.

To enable deterministic search for all active authenticated accounts, set both `ASSISTANT_ENABLED=true` and `ASSISTANT_PUBLIC_AUTHENTICATED_SEARCH=true` in the Edge Function secrets. The public mode is off when either value is missing or false. Without it, access remains private to a valid `ASSISTANT_ALLOWED_USER_ID` and an optional distinct, valid `ASSISTANT_SECOND_USER_ID`; malformed IDs deny private access.

Groq remains off unless its existing server checks pass. Configure `AI_ENABLED=true`, `AI_PROVIDER=groq`, `AI_MODEL=openai/gpt-oss-20b`, and `GROQ_API_KEY`; set `AI_FREE_ONLY=true`, `AI_MAX_PAID_COST=0`, `AI_AUTO_FAILOVER=false`, `AI_FREE_ONLY_ATTESTED=true`, `AI_NO_OVERAGE_ATTESTED=true`, and `AI_PRIVACY_APPROVED=true`; and provide current `AI_ATTESTATION_EXPIRES_AT`, `AI_FREE_QUOTA_CAP`, and `AI_FREE_QUOTA_VERIFIED_AT` values. Quota reservation remains required. Active users must send `groqConsent: true` with each request to use Groq. Explicit `false` always opts out; absent consent only retains the legacy behavior for one or two valid configured IDs.

Keep `GROQ_API_KEY` and Supabase key material in Edge secrets. Roll back provider use with `AI_ENABLED=false`; disable the endpoint with `ASSISTANT_ENABLED=false`. No client-side flag can override these server checks.

## Document Q&A pilot

This backend slice covers one procedure: where or how a student requests a
student status certificate. It returns a reviewed excerpt as the answer and
up to three citations in the existing top-level `citations` array. It uses the normal
Student Assistant authentication and rate limit. A caller must be in the
configured allowlist, the operator must set `ASSISTANT_DOCUMENT_QA_ENABLED=true`,
and the client must accept citations. Android sends `?documentCitations=1`
to keep the request body compatible with earlier Edge releases. HTTP callers
can also send `documentCitations: true` in the request body. An explicit
`documentCitations: false` overrides the query parameter. Android displays the
verbatim excerpt, section, published version when present, review date,
effective date when present, and a link on the approved UTH host.

The Edge handler uses a checked-in, read-only manifest for this single
procedure. There are no published entries in this MVP. The candidate pages at
[the UTH Department of Academic Affairs](https://daotao.ut.edu.vn/huong-dan-dang-ky-nhan-cac-giay-to-sinh-vien/)
were indexed but returned HTTP 403 when retrieved directly in the development
environment. Test records are explicitly synthetic and live in the test file.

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

# Student Assistant Edge deployment

The function verifies user JWTs at the gateway (`verify_jwt = true`) and checks the active Auth user before applying the per-user request limit or querying business tables. Business queries continue to use the caller JWT and RLS.

To enable deterministic search for all active authenticated accounts, set both `ASSISTANT_ENABLED=true` and `ASSISTANT_PUBLIC_AUTHENTICATED_SEARCH=true` in the Edge Function secrets. The public mode is off when either value is missing or false. Without it, access remains private to a valid `ASSISTANT_ALLOWED_USER_ID` and an optional distinct, valid `ASSISTANT_SECOND_USER_ID`; malformed IDs deny private access.

Groq remains off unless its existing server checks pass. Configure `AI_ENABLED=true`, `AI_PROVIDER=groq`, `AI_MODEL=openai/gpt-oss-20b`, and `GROQ_API_KEY`; set `AI_FREE_ONLY=true`, `AI_MAX_PAID_COST=0`, `AI_AUTO_FAILOVER=false`, `AI_FREE_ONLY_ATTESTED=true`, `AI_NO_OVERAGE_ATTESTED=true`, and `AI_PRIVACY_APPROVED=true`; and provide current `AI_ATTESTATION_EXPIRES_AT`, `AI_FREE_QUOTA_CAP`, and `AI_FREE_QUOTA_VERIFIED_AT` values. Quota reservation remains required. Active users must send `groqConsent: true` with each request to use Groq. Explicit `false` always opts out; absent consent only retains the legacy behavior for one or two valid configured IDs.

Keep `GROQ_API_KEY` and Supabase key material in Edge secrets. Roll back provider use with `AI_ENABLED=false`; disable the endpoint with `ASSISTANT_ENABLED=false`. No client-side flag can override these server checks.

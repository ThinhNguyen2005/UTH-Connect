# Buddy release hardening (PR #244)

Baseline remote b53faa89e3bc8d822d60d36750c0a4d08d82f965; local equivalent tree 696bbbe815b031c8a67df8f32976465c46aa0143. No production writes, migration application, merge or release authorized in this phase.

- WP1 privacy: versioned explicit provider choices; feature availability separate from permission; legacy clients deterministic only; distinct embeddings consent; no raw question telemetry. Verify old client, opt-out, opt-in, revocation/account isolation.
- WP2 conversation: scoped typed correction/negation/clear and conservative ambiguous follow-up; distinguish latest verified price from current year; no inferred scope. Holdout includes exact reported failures and unrelated-domain controls.
- WP3 academic grounding: immutable approved source excerpts for untyped academic claims, deterministic typed arithmetic/fees, ambiguity on cross-source conflict. Never trust model citation ID alone.
- WP4 Android/Web: request identity and account generation, exact retry, reset, multi-topic, old client wire compatibility, accessible controls/status.
- WP5 integration: source-level checks, test matrix, build/CI, isolated real acceptance runbook. Record actual execution vs fixture and blockers. No deployment until explicit approval and actual gate evidence.

Coordinate source ownership; one integrated candidate, no lint bypass. Maintain checkpoint and record failures instead of judging from CI alone.

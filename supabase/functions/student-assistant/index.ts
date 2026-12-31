import { fromSupabaseUrl, withSupabase } from "npm:@supabase/server@1";
import { createStudentAssistantHandler } from "./handler.ts";
import { mapRpcRowToReviewedPassage } from "./documents.ts";
import {
  createGroundedAnswerSynthesizer,
  createGroundedIntentExtractor,
  createAcademicIntentPlanner,
  createKeywordSupplementer,
  GROQ_STRUCTURED_MODEL,
  readProviderConfig,
  type ProviderQuotaStore,
} from "./provider.ts";
import { REVIEWED_DOCUMENT_PASSAGES } from "./reviewed-documents.ts";
import { createViettelQueryEmbedder, readViettelEmbeddingConfig } from "./viettel.ts";

const supabaseUrl = (() => {
  const value = Deno.env.get("SUPABASE_PUBLIC_URL") || Deno.env.get("SUPABASE_URL");
  if (!value) throw new Error("SUPABASE_URL_REQUIRED");
  return value;
})();
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;

function notAllowed(): Response {
  return new Response(JSON.stringify({ code: "USER_NOT_ALLOWED" }), {
    status: 403,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" },
  });
}

export interface PilotRuntimeConfig {
  readonly allowedUserIds: readonly [string, string];
  readonly pilot: true;
  readonly publicAuthenticatedSearch?: true;
  readonly publicDocumentQa?: true;
  readonly freeGroq?: {
    readonly verifiedAt?: string;
    readonly expiresAt?: string;
    readonly standingAttestation?: true;
    readonly quotaCap: number;
    readonly provider: "groq";
    readonly model: "openai/gpt-oss-20b";
    readonly freeOnly: true;
    readonly maxPaidCost: 0;
    readonly autoFailover: false;
    readonly freeOnlyAttested: true;
    readonly noOverageAttested: true;
    readonly privacyApproved: true;
  };
}

const MAX_PILOT_ATTESTATION_MS = 30 * 24 * 60 * 60 * 1000;
const MAX_PILOT_QUOTA_VERIFICATION_AGE_MS = 24 * 60 * 60 * 1000;
const MAX_PILOT_QUOTA_CAP = 10_000;

function validPilotFreeGroqConfig(config: PilotRuntimeConfig["freeGroq"], now: number): boolean {
  if (!config || !Number.isSafeInteger(config.quotaCap) || config.quotaCap < 1 || config.quotaCap > MAX_PILOT_QUOTA_CAP
    || config.provider !== "groq" || config.model !== GROQ_STRUCTURED_MODEL
    || config.freeOnly !== true || config.maxPaidCost !== 0 || config.autoFailover !== false
    || config.freeOnlyAttested !== true || config.noOverageAttested !== true || config.privacyApproved !== true) return false;
  if (config.standingAttestation === true) return true;
  const verifiedAt = config.verifiedAt ? Date.parse(config.verifiedAt) : Number.NaN;
  const expiresAt = config.expiresAt ? Date.parse(config.expiresAt) : Number.NaN;
  return Number.isFinite(verifiedAt) && verifiedAt <= now && now - verifiedAt <= MAX_PILOT_QUOTA_VERIFICATION_AGE_MS
    && Number.isFinite(expiresAt) && expiresAt > now && expiresAt <= now + MAX_PILOT_ATTESTATION_MS;
}

export function createStudentAssistantEntry(pilot?: PilotRuntimeConfig) {
  if (pilot && (!pilot.allowedUserIds.every((id) => UUID.test(id))
    || pilot.allowedUserIds[0].toLowerCase() === pilot.allowedUserIds[1].toLowerCase())) {
    throw new Error("STUDENT_ASSISTANT_PILOT_ALLOWLIST_INVALID");
  }

  return {
  fetch: withSupabase({ auth: "user", issuer: fromSupabaseUrl(supabaseUrl) }, async (request, context) => {
    const firstUserId = pilot?.allowedUserIds[0] ?? Deno.env.get("ASSISTANT_ALLOWED_USER_ID");
    const secondUserId = pilot?.allowedUserIds[1] ?? Deno.env.get("ASSISTANT_SECOND_USER_ID");
    const assistantEnabled = pilot ? Deno.env.get("ASSISTANT_ENABLED") !== "false" : Deno.env.get("ASSISTANT_ENABLED") === "true";
    const publicSearchEnabled = pilot
      ? pilot.publicAuthenticatedSearch === true
      : assistantEnabled && Deno.env.get("ASSISTANT_PUBLIC_AUTHENTICATED_SEARCH") === "true";
    const configuredUserIds = [firstUserId, secondUserId];
    const validUserIds = [...new Set(configuredUserIds.filter((id): id is string => typeof id === "string" && UUID.test(id)).map((id) => id.toLowerCase()))];
    const privateAllowlistInvalid = !firstUserId || !UUID.test(firstUserId)
      || secondUserId !== undefined && (!UUID.test(secondUserId) || secondUserId.toLowerCase() === firstUserId.toLowerCase());
    const subject = context.jwtClaims?.sub;
    const audience = context.jwtClaims?.aud;
    if (!UUID.test(subject ?? "") || typeof subject !== "string"
      || context.jwtClaims?.role !== "authenticated"
      || !(audience === "authenticated" || Array.isArray(audience) && audience.includes("authenticated"))
      || context.jwtClaims?.is_anonymous === true) return notAllowed();
    const approvedUser = validUserIds.includes(subject.toLowerCase());
    if ((!publicSearchEnabled && privateAllowlistInvalid) || (!approvedUser && !publicSearchEnabled)) return notAllowed();
    if (!assistantEnabled) {
      return createStudentAssistantHandler({ enabled: false })(request, context);
    }

    try {
      const { data: authData, error: authError } = await context.supabase.auth.getUser();
      const activeUser = authData.user as (typeof authData.user & { is_anonymous?: unknown }) | null;
      if (authError || !activeUser || typeof activeUser.id !== "string" || activeUser.id.toLowerCase() !== subject.toLowerCase()
        || activeUser.is_anonymous === true || activeUser.app_metadata?.provider === "anonymous") return notAllowed();
    } catch {
      return notAllowed();
    }

    const envProviderConfig = readProviderConfig((key) => Deno.env.get(key));
    const resolvedPilotCap = pilot?.freeGroq
      ? Number.isSafeInteger(envProviderConfig.freeQuotaCap) && envProviderConfig.freeQuotaCap > 0 && envProviderConfig.freeQuotaCap <= MAX_PILOT_QUOTA_CAP
        ? envProviderConfig.freeQuotaCap
        : pilot.freeGroq.quotaCap
      : envProviderConfig.freeQuotaCap;
    const providerConfig = pilot
      ? pilot.freeGroq
        ? {
          ...envProviderConfig,
          enabled: Deno.env.get("AI_ENABLED") !== "false" && validPilotFreeGroqConfig(pilot.freeGroq, Date.now()),
          provider: pilot.freeGroq.provider,
          model: pilot.freeGroq.model,
          freeOnly: pilot.freeGroq.freeOnly,
          maxPaidCost: pilot.freeGroq.maxPaidCost,
          autoFailover: pilot.freeGroq.autoFailover,
          freeOnlyAttested: pilot.freeGroq.freeOnlyAttested,
          noOverageAttested: pilot.freeGroq.noOverageAttested,
          privacyApproved: pilot.freeGroq.privacyApproved,
          attestationExpiresAtMs: pilot.freeGroq.standingAttestation === true
            ? Number.MAX_SAFE_INTEGER
            : Date.parse(pilot.freeGroq.expiresAt ?? ""),
          freeQuotaCap: resolvedPilotCap,
          freeQuotaVerifiedAtMs: pilot.freeGroq.standingAttestation === true
            ? Date.now()
            : Date.parse(pilot.freeGroq.verifiedAt ?? ""),
          standingAttestation: pilot.freeGroq.standingAttestation === true,
        }
        : { ...envProviderConfig, enabled: false }
      : envProviderConfig;
    const quotaStore: ProviderQuotaStore = {
      reserve: async (actorId, requestId, cap) => {
        const { data, error } = await context.supabaseAdmin.rpc("reserve_student_assistant_ai_quota", {
          p_actor: actorId,
          p_request_id: requestId,
          p_cap: cap,
        });
        if (error || !data || typeof data !== "object" || Array.isArray(data)) throw new Error("AI_QUOTA_UNAVAILABLE");
        const reservation = data as Record<string, unknown>;
        const reservationId = reservation.reservation_id;
        const used = reservation.used_after_reserve;
        if (typeof reservationId !== "string" || !Number.isSafeInteger(used) || (used as number) < 1) return null;
        for (const threshold of [50, 70, 80]) {
          if ((used as number) === Math.ceil(cap * threshold / 100)) {
            console.warn(JSON.stringify({ event: "student_assistant_quota_threshold", threshold_percent: threshold, used: used as number, cap }));
          }
        }
        if ((used as number) >= Math.floor(cap * 0.8)) {
          const { error: finishError } = await context.supabaseAdmin.rpc("finish_student_assistant_ai_quota", {
            p_reservation_id: reservationId,
            p_outcome: "exhausted",
          });
          if (finishError) throw new Error("AI_QUOTA_FINISH_FAILED");
          return null;
        }
        return { reservationId, usedAfterReserve: used as number };
      },
      finish: async (reservationId, outcome) => {
        const { error } = await context.supabaseAdmin.rpc("finish_student_assistant_ai_quota", {
          p_reservation_id: reservationId,
          p_outcome: outcome,
        });
        if (error) throw new Error("AI_QUOTA_FINISH_FAILED");
      },
    };
    const documentQaEnabled = pilot?.publicDocumentQa === true
      ? Deno.env.get("ASSISTANT_DOCUMENT_QA_ENABLED") !== "false"
      : Deno.env.get("ASSISTANT_DOCUMENT_QA_ENABLED") === "true";
    const publicDocumentQaEnabled = pilot?.publicDocumentQa === true
      ? Deno.env.get("ASSISTANT_PUBLIC_DOCUMENT_QA") !== "false"
      : Deno.env.get("ASSISTANT_PUBLIC_DOCUMENT_QA") === "true";
    const documentQaAllowed = (approvedUser && !privateAllowlistInvalid)
      || (publicSearchEnabled && publicDocumentQaEnabled);
    const viettelConfig = readViettelEmbeddingConfig((key) => Deno.env.get(key));
    const embedQuery = createViettelQueryEmbedder({
      config: viettelConfig,
      consumeQuota: async (cap) => {
        const { data, error } = await context.supabaseAdmin.rpc("consume_student_assistant_embedding_quota", {
          p_cap: cap,
        });
        return !error && data === true;
      },
    });
    const handleAssistant = createStudentAssistantHandler({
      enabled: pilot ? Deno.env.get("ASSISTANT_ENABLED") !== "false" : Deno.env.get("ASSISTANT_ENABLED") === "true",
      contextSecret: Deno.env.get("ASSISTANT_CONTEXT_SECRET"),
      ...(documentQaAllowed && documentQaEnabled
        ? {
          latestTuition: async (key, signal) => {
            const { data, error } = await context.supabase.rpc("lookup_latest_uth_tuition_rate", {
              p_cohort: key.cohort, p_program: key.program, p_module_language: key.moduleLanguage, p_level: key.level,
            }).abortSignal(signal);
            if (error) throw new Error("TUITION_RPC_UNAVAILABLE");
            return data;
          },
          tuition: async (key, signal) => {
            const { data, error } = await context.supabase.rpc("lookup_uth_tuition_rate", {
              p_academic_year_start: key.academicYearStart,
              p_cohort: key.cohort,
              p_program: key.program,
              p_module_language: key.moduleLanguage,
              p_level: key.level,
            }).abortSignal(signal);
            if (error) throw new Error("TUITION_RPC_UNAVAILABLE");
            return data;
          },
          documents: {
            load: () => REVIEWED_DOCUMENT_PASSAGES,
            lookupEvidenceUnit: async (ids, signal) => {
              const {data,error}=await context.supabase.rpc("lookup_uth_regulation_evidence_unit",{p_ids:[...ids]}).abortSignal(signal);
              if(error)throw new Error("REGULATION_EVIDENCE_UNIT_UNAVAILABLE");
              return Array.isArray(data)?data.map(mapRpcRowToReviewedPassage):[];
            },
            lookup2026: async (ids, signal) => {
              const { data, error } = await context.supabase.rpc("lookup_uth_regulation_2026_passages", {
                p_ids: [...ids],
              }).abortSignal(signal);
              if (error) throw new Error("REGULATION_2026_RPC_UNAVAILABLE");
              return Array.isArray(data) ? data.map(mapRpcRowToReviewedPassage) : [];
            },
            checkRevisionConflict: async (ids, signal) => {
              const { data, error } = await context.supabase.rpc("has_uth_regulation_revision_conflict", {p_passage_ids: ids}).abortSignal(signal);
              if (error || typeof data !== "boolean") throw new Error("DOCUMENT_REVISION_CHECK_UNAVAILABLE");
              return data;
            },
            query: async (q, signal, allowExternalEmbedding, constraints) => {
              const started = performance.now();
              // No provider call if the actively searched approved corpus lacks
              // complete compatible embeddings. A readiness error stays lexical.
              let dimensions = 0;
              if (viettelConfig.enabled && allowExternalEmbedding === true) {
                try {
                  const readiness = await context.supabase.rpc("uth_regulation_embedding_readiness", {
                    p_model: viettelConfig.model,
                  }).abortSignal(signal);
                  if (!readiness.error && Number.isInteger(readiness.data) && readiness.data >= 128 && readiness.data <= 4096) {
                    dimensions = readiness.data;
                  }
                } catch { /* lexical fallback */ }
              }
              const embedded = dimensions > 0 ? await embedQuery(q, signal) : null;
              if (embedded?.dimensions === dimensions && dimensions > 0) {
                const hybrid = await context.supabase
                  .rpc("search_uth_regulation_candidates", {
                    p_query: q,
                    p_limit: 12,
                    p_scope: constraints?.scope ?? null,
                    p_facets: constraints?.facets ?? [],
                    p_query_embedding: embedded.vectorLiteral,
                    p_embedding_model: embedded.model,
                  })
                  .abortSignal(signal);
                if (!hybrid.error) {
                  const rows = Array.isArray(hybrid.data) ? hybrid.data.map(mapRpcRowToReviewedPassage) : [];
                  console.info(JSON.stringify({event:"student_assistant_retrieval",mode:"hybrid",count:rows.length,elapsed_ms:Math.round(performance.now()-started)}));
                  return rows;
                }
              }
              const { data, error } = await context.supabase
                .rpc("search_uth_regulation_candidates", { p_query: q, p_limit: 12, p_query_embedding:null, p_embedding_model:null, p_scope:constraints?.scope ?? null, p_facets:constraints?.facets ?? [] })
                .abortSignal(signal);
              if (error) throw new Error("DOCUMENT_RPC_UNAVAILABLE");
              const rows = Array.isArray(data) ? data.map(mapRpcRowToReviewedPassage) : [];
              console.info(JSON.stringify({event:"student_assistant_retrieval",mode:"lexical",count:rows.length,embedding_ready:dimensions > 0,elapsed_ms:Math.round(performance.now()-started)}));
              return rows;
            },
          },
        }
        : {}),
      ...(providerConfig.enabled ? {
        supplementKeywords: createKeywordSupplementer({ config: providerConfig, quota: quotaStore }),
        extractGroundedIntent: createGroundedIntentExtractor({ config: providerConfig, quota: quotaStore }),
        planAcademicIntent: createAcademicIntentPlanner({ config: providerConfig, quota: quotaStore }),
        synthesizeAnswer: createGroundedAnswerSynthesizer({ config: providerConfig, quota: quotaStore }),
      } : {}),
      consumeRequest: async (actorId, signal) => {
        try {
          const { data, error } = await context.supabaseAdmin.rpc("consume_student_assistant_request", { p_actor: actorId }).abortSignal(signal);
          if (error) return "unavailable";
          return data === true ? "allowed" : data === false ? "limited" : "unavailable";
        } catch {
          return "unavailable";
        }
      },
      recordKnowledgeGap: async (gap, signal) => {
        await context.supabaseAdmin
          .rpc("record_student_assistant_knowledge_gap", {
            p_sample_query: gap.sampleQuery,
            p_failure_reason: gap.failureReason,
            p_detected_cohort: gap.detectedCohort,
          })
          .abortSignal(signal);
      },
    });
    return handleAssistant(request, context);
  }),
  };
}

export default createStudentAssistantEntry();

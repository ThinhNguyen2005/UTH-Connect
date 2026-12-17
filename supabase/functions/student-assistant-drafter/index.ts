import { fromSupabaseUrl, withSupabase } from "npm:@supabase/server@1";
import { GROQ_STRUCTURED_MODEL } from "../student-assistant/provider.ts";
import {
  createViettelQueryEmbedder,
  readViettelEmbeddingConfig,
} from "../student-assistant/viettel.ts";
import {
  buildGroqDraftExtractionBody,
  createKnowledgeDrafterHandler,
  type ReviewPassageResult,
} from "./drafter.ts";

const GROQ_CHAT_COMPLETIONS_URL = "https://api.groq.com/openai/v1/chat/completions";
const GROQ_TIMEOUT_MS = 4500;

const supabaseUrl = (() => {
  const value = Deno.env.get("SUPABASE_PUBLIC_URL") || Deno.env.get("SUPABASE_URL");
  if (!value) throw new Error("SUPABASE_URL_REQUIRED");
  return value;
})();

export function createKnowledgeDrafterEntry() {
  return {
    fetch: withSupabase({ auth: "user", issuer: fromSupabaseUrl(supabaseUrl) }, async (request, context) => {
      const subject = context.jwtClaims?.sub;
      if (!subject || typeof subject !== "string" || context.jwtClaims?.is_anonymous === true) {
        return new Response(JSON.stringify({ code: "UNAUTHENTICATED" }), {
          status: 401,
          headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" },
        });
      }

      try {
        const { data: authData, error: authError } = await context.supabase.auth.getUser();
        const activeUser = authData.user as (typeof authData.user & { is_anonymous?: unknown }) | null;
        if (
          authError ||
          !activeUser ||
          activeUser.id.toLowerCase() !== subject.toLowerCase() ||
          activeUser.is_anonymous === true
        ) {
          return new Response(JSON.stringify({ code: "UNAUTHENTICATED" }), {
            status: 401,
            headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" },
          });
        }
      } catch {
        return new Response(JSON.stringify({ code: "UNAUTHENTICATED" }), {
          status: 401,
          headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" },
        });
      }

      const groqApiKey = (Deno.env.get("GROQ_API_KEY") ?? "").trim();
      const groqEnabled = Deno.env.get("AI_ENABLED") !== "false" && groqApiKey.length > 0;
      const viettelConfig = readViettelEmbeddingConfig((key) => Deno.env.get(key));
      const embedder = createViettelQueryEmbedder({
        config: viettelConfig,
        maxInputLength: 1000,
        timeoutMs: 2500,
        trustedPublicCorpus: true,
        consumeQuota: async (cap) => {
          const { data, error } = await context.supabaseAdmin.rpc(
            "consume_student_assistant_embedding_quota",
            { p_cap: cap },
          );
          return !error && data === true;
        },
      });

      const handler = createKnowledgeDrafterHandler({
        checkIsAdmin: async (signal) => {
          const { data, error } = await context.supabase.rpc("is_admin").abortSignal(signal);
          return !error && data === true;
        },
        ...(groqEnabled
          ? {
              extractWithGroq: async (input, parentSignal) => {
                const child = new AbortController();
                const onAbort = () => child.abort();
                parentSignal.addEventListener("abort", onAbort, { once: true });
                const timer = setTimeout(() => child.abort(), GROQ_TIMEOUT_MS);
                try {
                  const res = await fetch(GROQ_CHAT_COMPLETIONS_URL, {
                    method: "POST",
                    redirect: "manual",
                    headers: {
                      "content-type": "application/json",
                      authorization: `Bearer ${groqApiKey}`,
                    },
                    body: buildGroqDraftExtractionBody(GROQ_STRUCTURED_MODEL, input),
                    signal: child.signal,
                  });
                  if (!res.ok || res.redirected || res.url !== GROQ_CHAT_COMPLETIONS_URL) return null;
                  const rawBytes = new Uint8Array(await res.arrayBuffer());
                  if (rawBytes.byteLength === 0 || rawBytes.byteLength > 65_536) return null;
                  const payload = JSON.parse(new TextDecoder("utf-8", { fatal: true }).decode(rawBytes)) as {
                    choices?: Array<{
                      finish_reason?: string;
                      message?: { content?: string; refusal?: string | null };
                    }>;
                  };
                  const choice = payload.choices?.[0];
                  if (choice?.finish_reason !== "stop" || choice.message?.refusal) return null;
                  const content = choice.message?.content;
                  return typeof content === "string" ? JSON.parse(content) : null;
                } finally {
                  clearTimeout(timer);
                  parentSignal.removeEventListener("abort", onAbort);
                }
              },
            }
          : {}),
        ...(viettelConfig.enabled
          ? {
              embedPassageText: async (text, signal) => {
                const embedded = await embedder(text, signal);
                return embedded ? { vectorLiteral: embedded.vectorLiteral, model: embedded.model } : null;
              },
            }
          : {}),
        saveDraft: async (args, signal) => {
          const { data, error } = await context.supabase
            .rpc("admin_save_uth_knowledge_draft", {
              p_document_id: args.documentId,
              p_title: args.title,
              p_source_url: args.sourceUrl,
              p_version: args.version,
              p_source_sha256: args.sourceSha256,
              p_cohort_scope: args.cohortScope,
              p_effective_from: args.effectiveFrom,
              p_effective_until: args.effectiveUntil,
              p_passages: args.passages,
              p_gap_fingerprint: args.gapFingerprint,
            })
            .abortSignal(signal);
          if (error) throw new Error(error.message || "SAVE_DRAFT_FAILED");
          return Array.isArray(data) ? data : [];
        },
        setPassageEmbedding: async (passageId, vectorLiteral, model, signal) => {
          const { data, error } = await context.supabaseAdmin
            .rpc("set_uth_passage_embedding", {
              p_passage_id: passageId,
              p_embedding: vectorLiteral,
              p_embedding_model: model,
            })
            .abortSignal(signal);
          return !error && data === true;
        },
        reviewPassage: async (args, signal) => {
          const { data, error } = await context.supabase
            .rpc("admin_review_uth_knowledge_passage", {
              p_passage_id: args.passageId,
              p_decision: args.decision,
              p_resolve_gap_fingerprint: args.gapFingerprint,
            })
            .abortSignal(signal);
          if (error) throw new Error(error.message || "REVIEW_PASSAGE_FAILED");
          const first = Array.isArray(data) ? data[0] : null;
          return (first as ReviewPassageResult | undefined) ?? null;
        },
      });

      return handler(request, context);
    }),
  };
}

export default createKnowledgeDrafterEntry();

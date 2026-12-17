#!/usr/bin/env node
/**
 * Backfills Viettel AI (VAI Embedding 1B) pgvector embeddings for
 * public.uth_document_passages using SUPABASE_SERVICE_ROLE_KEY.
 *
 * Flags:
 *   --dry-run   Inspect passages needing embeddings without calling APIs or writing DB
 *   --force     Re-embed all passages even when embedding_model already matches
 */
import {
  formatPgVectorLiteral,
  isAllowedViettelUrl,
  readViettelEmbeddingConfig,
} from "../supabase/functions/student-assistant/viettel.ts";

const args = new Set(process.argv.slice(2));
const dryRun = args.has("--dry-run");
const force = args.has("--force");

const supabaseUrl = (process.env.SUPABASE_URL ?? "").trim().replace(/\/+$/, "");
const serviceRoleKey = (process.env.SUPABASE_SERVICE_ROLE_KEY ?? "").trim();
const viettelConfig = readViettelEmbeddingConfig((key) => process.env[key]);

if (!supabaseUrl || !/^https:\/\/[a-z0-9-]+\.supabase\.co$/i.test(supabaseUrl)) {
  console.error("Missing or invalid SUPABASE_URL (expected https://<project>.supabase.co).");
  process.exit(1);
}
if (!serviceRoleKey) {
  console.error("Missing SUPABASE_SERVICE_ROLE_KEY.");
  process.exit(1);
}
if (!dryRun && (!viettelConfig.apiKey || !isAllowedViettelUrl(viettelConfig.endpointUrl))) {
  console.error("Missing VIETTEL_AI_API_KEY or disallowed VIETTEL_AI_EMBEDDING_URL.");
  process.exit(1);
}

const restHeaders = {
  apikey: serviceRoleKey,
  authorization: `Bearer ${serviceRoleKey}`,
  "content-type": "application/json",
};

const listRes = await fetch(
  `${supabaseUrl}/rest/v1/uth_document_passages?select=id,section,search_keywords,excerpt,embedding_model&order=id.asc`,
  { headers: restHeaders },
);
if (!listRes.ok) {
  console.error(`Failed to list uth_document_passages: HTTP ${listRes.status}`);
  process.exit(1);
}

const rows = await listRes.json();
const targets = rows.filter((row) => force || row.embedding_model !== viettelConfig.model);
console.log(
  JSON.stringify({
    totalPassages: rows.length,
    toEmbed: targets.length,
    model: viettelConfig.model,
    endpointUrl: viettelConfig.endpointUrl,
    dryRun,
  }),
);

if (dryRun || targets.length === 0) {
  process.exit(0);
}

let updated = 0;
for (const row of targets) {
  const textToEmbed = [row.section, row.search_keywords, row.excerpt]
    .map((part) => String(part ?? "").trim())
    .filter(Boolean)
    .join("\n");

  const embedRes = await fetch(viettelConfig.endpointUrl, {
    method: "POST",
    headers: {
      "content-type": "application/json",
      authorization: `Bearer ${viettelConfig.apiKey}`,
    },
    body: JSON.stringify({
      model: viettelConfig.model,
      input: textToEmbed,
    }),
  });
  if (!embedRes.ok) {
    console.error(`Viettel embedding failed for passage ${row.id}: HTTP ${embedRes.status}`);
    process.exit(1);
  }
  const embedPayload = await embedRes.json();
  const vectorList = Array.isArray(embedPayload?.data)
    ? embedPayload.data[0]?.embedding
    : embedPayload?.result?.[0]?.embedding;
  const vectorLiteral = formatPgVectorLiteral(vectorList);
  if (!vectorLiteral) {
    console.error(`Invalid embedding vector dimensions/values for passage ${row.id}.`);
    process.exit(1);
  }

  const patchRes = await fetch(
    `${supabaseUrl}/rest/v1/uth_document_passages?id=eq.${encodeURIComponent(row.id)}`,
    {
      method: "PATCH",
      headers: { ...restHeaders, prefer: "return=minimal" },
      body: JSON.stringify({
        embedding: vectorLiteral,
        embedding_model: viettelConfig.model,
        embedded_at: new Date().toISOString(),
        updated_at: new Date().toISOString(),
      }),
    },
  );
  if (!patchRes.ok) {
    console.error(`Failed updating passage ${row.id}: HTTP ${patchRes.status}`);
    process.exit(1);
  }
  updated += 1;
}

console.log(JSON.stringify({ event: "backfill_complete", updated, model: viettelConfig.model }));

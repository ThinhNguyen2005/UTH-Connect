import assert from "node:assert/strict";
import test from "node:test";
import {
  createViettelQueryEmbedder,
  formatPgVectorLiteral,
  isAllowedViettelUrl,
  readViettelEmbeddingConfig,
} from "../functions/student-assistant/viettel.ts";

function makeVector(dims = 256, first = 0.5) {
  return Array.from({ length: dims }, (_, idx) => (idx === 0 ? first : 0.01));
}

test("readViettelEmbeddingConfig applies safe defaults and honors VIETTEL_AI_ENABLED kill switch", () => {
  const unset = readViettelEmbeddingConfig(() => undefined);
  assert.equal(unset.enabled, false);
  assert.equal(unset.endpointUrl, "https://viettelai.vn/model-as-a-service/v1/embeddings");
  assert.equal(unset.model, "VAI-Embedding-1B");
  assert.equal(unset.dailyCap, 2000);

  const active = readViettelEmbeddingConfig((key) =>
    key === "VIETTEL_AI_API_KEY" ? "vai-secret-key" : undefined,
  );
  assert.equal(active.enabled, true);

  const killed = readViettelEmbeddingConfig((key) => {
    if (key === "VIETTEL_AI_API_KEY") return "vai-secret-key";
    if (key === "VIETTEL_AI_ENABLED") return "false";
    return undefined;
  });
  assert.equal(killed.enabled, false);
});

test("isAllowedViettelUrl blocks SSRF, plain HTTP, credentials, and non-viettelai hosts", () => {
  assert.equal(isAllowedViettelUrl("https://viettelai.vn/model-as-a-service/v1/embeddings"), true);
  assert.equal(isAllowedViettelUrl("https://api.viettelai.vn/v1/embeddings"), true);
  assert.equal(isAllowedViettelUrl("http://api.viettelai.vn/v1/embeddings"), false);
  assert.equal(isAllowedViettelUrl("https://evil-viettelai.vn/v1/embeddings"), false);
  assert.equal(isAllowedViettelUrl("https://user:pass@api.viettelai.vn/v1/embeddings"), false);
  assert.equal(isAllowedViettelUrl("https://api.viettelai.vn:8443/v1/embeddings"), false);
});

test("createViettelQueryEmbedder blocks PII, SSRF, and exhausted daily quota before calling fetch", async () => {
  let fetchCount = 0;
  const fetcher = async () => {
    fetchCount += 1;
    return new Response(JSON.stringify({ data: [{ embedding: makeVector(256) }] }), {
      status: 200,
      headers: { "content-type": "application/json" },
    });
  };
  const baseConfig = {
    enabled: true,
    apiKey: "vai-secret",
    endpointUrl: "https://viettelai.vn/model-as-a-service/v1/embeddings",
    model: "VAI-Embedding-1B",
    dailyCap: 2000,
  };

  // 1. Sensitive PII in question -> 0 quota reservations, 0 fetches
  let quotaCalls = 0;
  const piiEmbedder = createViettelQueryEmbedder({
    config: baseConfig,
    consumeQuota: async () => {
      quotaCalls += 1;
      return true;
    },
    fetcher,
  });
  const parent = new AbortController();
  assert.equal(await piiEmbedder("học phí của sv@ut.edu.vn kỳ này", parent.signal), null);
  assert.equal(await piiEmbedder("gọi cho mình 0912345678 hỏi quy chế", parent.signal), null);
  assert.equal(await piiEmbedder("mssv 2251120099 còn nợ tín chỉ không", parent.signal), null);
  assert.equal(quotaCalls, 0);
  assert.equal(fetchCount, 0);

  // 2. Disallowed URL -> 0 fetches
  const ssrfEmbedder = createViettelQueryEmbedder({
    config: { ...baseConfig, endpointUrl: "https://attacker.example/v1/embeddings" },
    consumeQuota: async () => true,
    fetcher,
  });
  assert.equal(await ssrfEmbedder("1 tín chỉ quy đổi mấy tiết", parent.signal), null);
  assert.equal(fetchCount, 0);

  // 3. Daily quota exhausted -> 0 fetches
  const cappedEmbedder = createViettelQueryEmbedder({
    config: baseConfig,
    consumeQuota: async () => false,
    fetcher,
  });
  assert.equal(await cappedEmbedder("1 tín chỉ quy đổi mấy tiết", parent.signal), null);
  assert.equal(fetchCount, 0);
});

test("createViettelQueryEmbedder enforces child timeout without aborting parent signal and validates vectors", async () => {
  const config = {
    enabled: true,
    apiKey: "vai-secret",
    endpointUrl: "https://api.viettelai.vn/v1/embeddings",
    model: "VAI-Embedding-1B",
    dailyCap: 2000,
  };

  // Slow upstream exceeding timeoutMs -> returns null cleanly while parent signal stays open
  const parent = new AbortController();
  const slowEmbedder = createViettelQueryEmbedder({
    config,
    consumeQuota: async () => true,
    timeoutMs: 40,
    fetcher: (_url, init) =>
      new Promise((_resolve, reject) => {
        init?.signal?.addEventListener("abort", () => reject(new DOMException("Aborted", "AbortError")), {
          once: true,
        });
      }),
  });
  const timedOut = await slowEmbedder("mình lỡ bị dưới 4 chấm kỳ trước", parent.signal);
  assert.equal(timedOut, null);
  assert.equal(parent.signal.aborted, false);

  // Valid vector response -> returns formatted pgvector literal & dimensions
  const okEmbedder = createViettelQueryEmbedder({
    config,
    consumeQuota: async () => true,
    fetcher: async (url, init) => {
      assert.equal(url, "https://api.viettelai.vn/v1/embeddings");
      const body = JSON.parse(String(init?.body));
      assert.equal(body.model, "VAI-Embedding-1B");
      assert.equal(body.input, "mình lỡ bị dưới 4 chấm kỳ trước");
      return new Response(JSON.stringify({ data: [{ embedding: makeVector(128, -0.25) }] }), {
        status: 200,
        headers: { "content-type": "application/json" },
      });
    },
  });
  const embedded = await okEmbedder("mình lỡ bị dưới 4 chấm kỳ trước", parent.signal);
  assert.ok(embedded);
  assert.equal(embedded.model, "VAI-Embedding-1B");
  assert.equal(embedded.dimensions, 128);
  assert.ok(embedded.vectorLiteral.startsWith("[-0.25,0.01,"));

  // Invalid dimensions (< 128), NaN, or zero-norm vector -> rejected
  assert.equal(formatPgVectorLiteral([0.1, 0.2, 0.3]), null);
  assert.equal(formatPgVectorLiteral([Number.NaN, ...makeVector(128)]), null);
  assert.equal(formatPgVectorLiteral(Array(128).fill(0)), null);
});

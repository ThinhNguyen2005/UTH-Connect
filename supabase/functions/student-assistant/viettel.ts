const DEFAULT_VIETTEL_EMBEDDING_URL = "https://viettelai.vn/model-as-a-service/v1/embeddings";
const DEFAULT_VIETTEL_EMBEDDING_MODEL = "VAI-Embedding-1B";
const DEFAULT_VIETTEL_DAILY_CAP = 2000;
const DEFAULT_TIMEOUT_MS = 1200;
const MAX_QUESTION_LENGTH = 400;
const MIN_VECTOR_DIMS = 128;
const MAX_VECTOR_DIMS = 4096;
const MAX_RESPONSE_BYTES = 128 * 1024;

export interface ViettelEmbeddingConfig {
  enabled: boolean;
  apiKey: string;
  endpointUrl: string;
  model: string;
  dailyCap: number;
}

export interface EmbeddedQuery {
  vectorLiteral: string;
  model: string;
  dimensions: number;
}

export type ViettelQueryEmbedder = (
  question: string,
  signal: AbortSignal,
) => Promise<EmbeddedQuery | null>;

function normalizeForSensitivity(value: string): string {
  return value
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .replace(/đ/gi, "d")
    .toLocaleLowerCase("vi-VN")
    .replace(/[^\p{L}\p{N}]+/gu, " ")
    .trim()
    .replace(/\s+/g, " ");
}

function hasSensitiveData(question: string, allowPublicDocCodes = false): boolean {
  const normalized = normalizeForSensitivity(question);
  return (
    /\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}\b/i.test(question) ||
    /(?<!\d)(?:\+?84|0)(?:[\s().-]*\d){8,10}(?!\d)/.test(question) ||
    (!allowPublicDocCodes && /\b\d{8,12}\b/.test(question)) ||
    /\b(?:password|passcode|mat khau|token|bearer|secret|credential)\b/.test(normalized) ||
    /\b(?:bearer\s+[a-z0-9._~-]+|sk-[a-z0-9_-]{8,}|eyJ[a-z0-9_-]+\.[a-z0-9_-]+\.[a-z0-9_-]+)\b/i.test(question)
  );
}

export function isAllowedViettelUrl(rawUrl: string): boolean {
  try {
    const parsed = new URL(rawUrl);
    if (parsed.protocol !== "https:") return false;
    if (parsed.username || parsed.password || parsed.port) return false;
    const host = parsed.hostname.toLowerCase();
    return host === "viettelai.vn" || host.endsWith(".viettelai.vn");
  } catch {
    return false;
  }
}

export function readViettelEmbeddingConfig(
  getEnv: (key: string) => string | undefined,
): ViettelEmbeddingConfig {
  const apiKey = (getEnv("VIETTEL_AI_API_KEY") ?? "").trim();
  const endpointUrl = (getEnv("VIETTEL_AI_EMBEDDING_URL") ?? "").trim() || DEFAULT_VIETTEL_EMBEDDING_URL;
  const model = (getEnv("VIETTEL_AI_EMBEDDING_MODEL") ?? "").trim() || DEFAULT_VIETTEL_EMBEDDING_MODEL;
  const rawCap = (getEnv("VIETTEL_AI_DAILY_CAP") ?? "").trim();
  const parsedCap = /^\d+$/.test(rawCap) ? Number(rawCap) : DEFAULT_VIETTEL_DAILY_CAP;
  const dailyCap = Number.isSafeInteger(parsedCap) && parsedCap >= 0 ? parsedCap : DEFAULT_VIETTEL_DAILY_CAP;
  const enabled =
    getEnv("VIETTEL_AI_ENABLED") !== "false" &&
    apiKey.length > 0 &&
    model.length > 0 &&
    model.length <= 80 &&
    dailyCap > 0 &&
    isAllowedViettelUrl(endpointUrl);

  return {
    enabled,
    apiKey,
    endpointUrl,
    model,
    dailyCap,
  };
}

export function formatPgVectorLiteral(values: readonly number[]): string | null {
  if (!Array.isArray(values) || values.length < MIN_VECTOR_DIMS || values.length > MAX_VECTOR_DIMS) {
    return null;
  }
  const parts: string[] = [];
  let hasNonZero = false;
  for (const v of values) {
    if (typeof v !== "number" || !Number.isFinite(v)) return null;
    const rounded = Number(v.toFixed(8));
    if (rounded !== 0) hasNonZero = true;
    parts.push(String(rounded));
  }
  return hasNonZero ? `[${parts.join(",")}]` : null;
}

async function readBoundedJson(response: Response, signal: AbortSignal): Promise<unknown> {
  const declaredLength = Number(response.headers.get("content-length"));
  if (Number.isFinite(declaredLength) && declaredLength > MAX_RESPONSE_BYTES) return null;
  if (!response.body) return null;
  const reader = response.body.getReader();
  const cancelOnAbort = () => {
    void reader.cancel().catch(() => undefined);
  };
  signal.addEventListener("abort", cancelOnAbort, { once: true });
  const chunks: Uint8Array[] = [];
  let total = 0;
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      total += value.byteLength;
      if (total > MAX_RESPONSE_BYTES) {
        await reader.cancel();
        return null;
      }
      chunks.push(value);
    }
  } finally {
    signal.removeEventListener("abort", cancelOnAbort);
    reader.releaseLock();
  }
  const merged = new Uint8Array(total);
  let offset = 0;
  for (const chunk of chunks) {
    merged.set(chunk, offset);
    offset += chunk.byteLength;
  }
  return JSON.parse(new TextDecoder("utf-8", { fatal: true }).decode(merged));
}

function extractEmbeddingVector(payload: unknown): number[] | null {
  if (!payload || typeof payload !== "object" || Array.isArray(payload)) return null;
  const record = payload as Record<string, unknown>;
  const list = Array.isArray(record.data)
    ? record.data
    : Array.isArray(record.result)
      ? record.result
      : null;
  if (!list || list.length === 0) return null;
  const first = list[0];
  if (!first || typeof first !== "object" || Array.isArray(first)) return null;
  const embedding = (first as Record<string, unknown>).embedding;
  return Array.isArray(embedding) ? (embedding as number[]) : null;
}

export function createViettelQueryEmbedder(deps: {
  config: ViettelEmbeddingConfig;
  consumeQuota: (cap: number) => Promise<boolean>;
  fetcher?: typeof fetch;
  timeoutMs?: number;
  maxInputLength?: number;
  trustedPublicCorpus?: boolean;
}): ViettelQueryEmbedder {
  const fetcher = deps.fetcher ?? fetch;
  const timeoutMs = deps.timeoutMs ?? DEFAULT_TIMEOUT_MS;
  const maxLength = deps.maxInputLength ?? MAX_QUESTION_LENGTH;

  return async (question: string, parentSignal: AbortSignal): Promise<EmbeddedQuery | null> => {
    const { config } = deps;
    if (
      !config.enabled ||
      !config.apiKey ||
      !config.model ||
      config.model.length > 80 ||
      config.dailyCap <= 0 ||
      !isAllowedViettelUrl(config.endpointUrl) ||
      parentSignal.aborted
    ) {
      return null;
    }

    const cleaned = question.normalize("NFC").replace(/\s+/g, " ").trim();
    if (!cleaned || cleaned.length > maxLength || hasSensitiveData(cleaned, deps.trustedPublicCorpus === true)) {
      return null;
    }

    try {
      const allowed = await deps.consumeQuota(config.dailyCap);
      if (!allowed || parentSignal.aborted) return null;
    } catch {
      return null;
    }

    const child = new AbortController();
    const onParentAbort = () => child.abort();
    parentSignal.addEventListener("abort", onParentAbort, { once: true });
    const timer = setTimeout(() => child.abort(), timeoutMs);

    try {
      const response = await fetcher(config.endpointUrl, {
        method: "POST",
        headers: {
          "content-type": "application/json",
          authorization: `Bearer ${config.apiKey}`,
        },
        body: JSON.stringify({
          model: config.model,
          input: cleaned,
        }),
        signal: child.signal,
      });
      if (!response.ok) return null;
      const payload = await readBoundedJson(response, child.signal);
      const vector = extractEmbeddingVector(payload);
      if (!vector) return null;
      const vectorLiteral = formatPgVectorLiteral(vector);
      if (!vectorLiteral) return null;
      return {
        vectorLiteral,
        model: config.model,
        dimensions: vector.length,
      };
    } catch {
      return null;
    } finally {
      clearTimeout(timer);
      parentSignal.removeEventListener("abort", onParentAbort);
    }
  };
}

import type { CohortScope, DocumentProcedureOrTopic } from "./documents.ts";
import { isTuitionConversationState, type TuitionConversationState } from "./tuition.ts";
import { isIntent, type Intent } from "./search.ts";

const encoder = new TextEncoder();
const MAX_CONTEXT_MS = 5 * 60 * 1000;
const TOKEN_LIMIT = 3072;
const MAX_ANCHOR_LENGTH = 160;
const MAX_CITATION_IDS = 3;
const CITATION_ID_PATTERN = /^[a-z0-9-]{1,80}$/;
const VALID_PROCEDURES = new Set<string>([
  "STUDENT_CERTIFICATE_REGISTRATION",
  "ACADEMIC_REGULATION_PHASE2",
  "TUITION_AND_SCHOLARSHIP",
  "STUDENT_POLICY",
]);
const VALID_COHORTS = new Set<string>(["ALL_ACTIVE", "K2021_K2025", "K2026_PLUS"]);
const SENSITIVE_STRING =
  /(?:\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}\b|(?:\+?84|0)(?:[ .()-]*\d){8,10}|\b\d{8,12}\b)/i;

export interface RegulationContextState {
  procedure: DocumentProcedureOrTopic;
  cohortScope: CohortScope;
  anchorQuery: string;
  citationIds: string[];
}

export type AssistantContext =
  | { kind: "SEARCH"; intent: Intent }
  | { kind: "REGULATION"; regulation: RegulationContextState }
  | { kind: "TUITION"; tuition: TuitionConversationState };

function encodeBase64Url(bytes: Uint8Array): string {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function decodeBase64Url(value: string): Uint8Array | null {
  if (!/^[A-Za-z0-9_-]+$/.test(value)) return null;
  try {
    const padded = value.replace(/-/g, "+").replace(/_/g, "/") + "=".repeat((4 - (value.length % 4)) % 4);
    const binary = atob(padded);
    return Uint8Array.from(binary, (char) => char.charCodeAt(0));
  } catch {
    return null;
  }
}

function hmacKey(secret: string): Promise<CryptoKey | null> {
  const bytes = encoder.encode(secret);
  if (bytes.length < 32) return Promise.resolve(null);
  return crypto.subtle.importKey("raw", bytes, { name: "HMAC", hash: "SHA-256" }, false, ["sign", "verify"]);
}

function signingBytes(
  versionTag: "v1" | "v2",
  encodedPayload: string,
  expiresAt: number,
  subject: string,
  sessionId: string,
): Uint8Array<ArrayBuffer> {
  return encoder.encode(
    `student-assistant-context-${versionTag}\n${expiresAt}\n${encodedPayload}\n${subject}\n${sessionId}`,
  );
}

function isValidRegulationContextState(value: unknown): value is RegulationContextState {
  if (!value || typeof value !== "object" || Array.isArray(value)) return false;
  const candidate = value as Record<string, unknown>;
  if (Object.keys(candidate).length !== 4) return false;
  if (typeof candidate.procedure !== "string" || !VALID_PROCEDURES.has(candidate.procedure)) return false;
  if (typeof candidate.cohortScope !== "string" || !VALID_COHORTS.has(candidate.cohortScope)) return false;
  if (
    typeof candidate.anchorQuery !== "string" ||
    candidate.anchorQuery.trim().length === 0 ||
    candidate.anchorQuery.length > MAX_ANCHOR_LENGTH ||
    /[\p{Cc}\p{Cf}<>]/u.test(candidate.anchorQuery) ||
    SENSITIVE_STRING.test(candidate.anchorQuery)
  ) {
    return false;
  }
  if (
    !Array.isArray(candidate.citationIds) ||
    candidate.citationIds.length < 1 ||
    candidate.citationIds.length > MAX_CITATION_IDS ||
    !candidate.citationIds.every((id) => typeof id === "string" && CITATION_ID_PATTERN.test(id))
  ) {
    return false;
  }
  return true;
}

export async function issueContext(
  intent: Intent,
  subject: string,
  sessionId: string | null,
  secret: string | undefined,
  now: number,
): Promise<string | undefined> {
  if (!secret || !sessionId || !isIntent(intent)) return undefined;
  const textFields = Object.values(intent.filters)
    .flatMap((value) => (Array.isArray(value) ? value : [value]))
    .filter((value): value is string => typeof value === "string");
  if (textFields.some((value) => SENSITIVE_STRING.test(value))) return undefined;
  const key = await hmacKey(secret);
  if (!key) return undefined;
  const expiresAt = now + MAX_CONTEXT_MS;
  const payload = encodeBase64Url(encoder.encode(JSON.stringify({ version: 1, intent })));
  const message = signingBytes("v1", payload, expiresAt, subject, sessionId);
  const signature = new Uint8Array(await crypto.subtle.sign("HMAC", key, message));
  return `v1.${expiresAt}.${payload}.${encodeBase64Url(signature)}`;
}

export async function issueRegulationContext(
  regulation: RegulationContextState,
  subject: string,
  sessionId: string | null,
  secret: string | undefined,
  now: number,
): Promise<string | undefined> {
  if (!secret || !sessionId || !isValidRegulationContextState(regulation)) return undefined;
  const key = await hmacKey(secret);
  if (!key) return undefined;
  const cleanAnchor = regulation.anchorQuery.replace(/\s+/g, " ").trim();
  const normalized: RegulationContextState = {
    procedure: regulation.procedure,
    cohortScope: regulation.cohortScope,
    anchorQuery: cleanAnchor,
    citationIds: [...new Set(regulation.citationIds)].slice(0, MAX_CITATION_IDS),
  };
  if (!isValidRegulationContextState(normalized)) return undefined;
  const expiresAt = now + MAX_CONTEXT_MS;
  const payload = encodeBase64Url(
    encoder.encode(JSON.stringify({ version: 2, kind: "REGULATION", regulation: normalized })),
  );
  const message = signingBytes("v2", payload, expiresAt, subject, sessionId);
  const signature = new Uint8Array(await crypto.subtle.sign("HMAC", key, message));
  return `v2.${expiresAt}.${payload}.${encodeBase64Url(signature)}`;
}

// Reuse the v2 signed envelope understood by existing clients. Only typed slots
// are retained, never question text, citation data, or amounts.
export async function issueTuitionContext(
  tuition: TuitionConversationState, subject: string, sessionId: string | null,
  secret: string | undefined, now: number,
): Promise<string | undefined> {
  if (!secret || !sessionId || !isTuitionConversationState(tuition)) return undefined;
  const key = await hmacKey(secret);
  if (!key) return undefined;
  const expiresAt = now + MAX_CONTEXT_MS;
  const payload = encodeBase64Url(encoder.encode(JSON.stringify({ version: 2, kind: "TUITION", tuition })));
  const signature = new Uint8Array(await crypto.subtle.sign("HMAC", key, signingBytes("v2", payload, expiresAt, subject, sessionId)));
  return `v2.${expiresAt}.${payload}.${encodeBase64Url(signature)}`;
}

export async function verifyAssistantContext(
  token: unknown,
  subject: string,
  sessionId: string | null,
  secret: string | undefined,
  now: number,
): Promise<AssistantContext | null> {
  if (typeof token !== "string" || token.length > TOKEN_LIMIT || !sessionId || !secret) return null;
  const match = token.match(/^(v1|v2)\.(\d{13})\.([A-Za-z0-9_-]+)\.([A-Za-z0-9_-]+)$/);
  if (!match) return null;
  const versionTag = match[1] as "v1" | "v2";
  const expiresAt = Number(match[2]);
  if (!Number.isSafeInteger(expiresAt) || expiresAt <= now || expiresAt > now + MAX_CONTEXT_MS) return null;
  const payloadBytes = decodeBase64Url(match[3]);
  const signature = decodeBase64Url(match[4]);
  const key = await hmacKey(secret);
  if (!signature || !payloadBytes || !key) return null;
  const message = signingBytes(versionTag, match[3], expiresAt, subject, sessionId);
  const signatureBuffer = new Uint8Array(signature).buffer;
  const verified = await crypto.subtle.verify("HMAC", key, signatureBuffer, message);
  if (!verified) return null;
  try {
    const payload: unknown = JSON.parse(new TextDecoder("utf-8", { fatal: true }).decode(payloadBytes));
    if (!payload || typeof payload !== "object" || Array.isArray(payload)) return null;
    const value = payload as Record<string, unknown>;
    if (versionTag === "v1") {
      if (Object.keys(value).length !== 2 || value.version !== 1 || !isIntent(value.intent)) return null;
      return { kind: "SEARCH", intent: value.intent };
    }
    if (value.version !== 2) return null;
    if (value.kind === "TUITION" && Object.keys(value).length === 3 && isTuitionConversationState(value.tuition)) {
      return { kind: "TUITION", tuition: value.tuition };
    }
    if (value.kind === "SEARCH" && Object.keys(value).length === 3 && isIntent(value.intent)) {
      return { kind: "SEARCH", intent: value.intent };
    }
    if (
      value.kind === "REGULATION" &&
      Object.keys(value).length === 3 &&
      isValidRegulationContextState(value.regulation)
    ) {
      return { kind: "REGULATION", regulation: value.regulation };
    }
    return null;
  } catch {
    return null;
  }
}

export async function verifyContext(
  token: unknown,
  subject: string,
  sessionId: string | null,
  secret: string | undefined,
  now: number,
): Promise<Intent | null> {
  const verified = await verifyAssistantContext(token, subject, sessionId, secret, now);
  return verified?.kind === "SEARCH" ? verified.intent : null;
}

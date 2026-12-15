import { isIntent, type Intent } from "./search.ts";

const encoder = new TextEncoder();
const MAX_CONTEXT_MS = 5 * 60 * 1000;
const TOKEN_LIMIT = 3072;
const SENSITIVE_STRING = /(?:\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}\b|(?:\+?84|0)(?:[ .()-]*\d){8,10}|\b\d{8,12}\b)/i;

function encodeBase64Url(bytes: Uint8Array): string {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function decodeBase64Url(value: string): Uint8Array | null {
  if (!/^[A-Za-z0-9_-]+$/.test(value)) return null;
  try {
    const padded = value.replace(/-/g, "+").replace(/_/g, "/") + "=".repeat((4 - value.length % 4) % 4);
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

function signingBytes(encodedPayload: string, expiresAt: number, subject: string, sessionId: string): Uint8Array<ArrayBuffer> {
  return encoder.encode(`student-assistant-context-v1\n${expiresAt}\n${encodedPayload}\n${subject}\n${sessionId}`);
}

export async function issueContext(
  intent: Intent,
  subject: string,
  sessionId: string | null,
  secret: string | undefined,
  now: number,
): Promise<string | undefined> {
  if (!secret || !sessionId || !isIntent(intent)) return undefined;
  const textFields = Object.values(intent.filters).flatMap((value) => Array.isArray(value) ? value : [value]).filter((value): value is string => typeof value === "string");
  if (textFields.some((value) => SENSITIVE_STRING.test(value))) return undefined;
  const key = await hmacKey(secret);
  if (!key) return undefined;
  const expiresAt = now + MAX_CONTEXT_MS;
  const payload = encodeBase64Url(encoder.encode(JSON.stringify({ version: 1, intent })));
  const message = signingBytes(payload, expiresAt, subject, sessionId);
  const signature = new Uint8Array(await crypto.subtle.sign("HMAC", key, message));
  return `v1.${expiresAt}.${payload}.${encodeBase64Url(signature)}`;
}

export async function verifyContext(
  token: unknown,
  subject: string,
  sessionId: string | null,
  secret: string | undefined,
  now: number,
): Promise<Intent | null> {
  if (typeof token !== "string" || token.length > TOKEN_LIMIT || !sessionId || !secret) return null;
  const match = token.match(/^v1\.(\d{13})\.([A-Za-z0-9_-]+)\.([A-Za-z0-9_-]+)$/);
  if (!match) return null;
  const expiresAt = Number(match[1]);
  if (!Number.isSafeInteger(expiresAt) || expiresAt <= now || expiresAt > now + MAX_CONTEXT_MS) return null;
  const signature = decodeBase64Url(match[3]);
  const payloadBytes = decodeBase64Url(match[2]);
  const key = await hmacKey(secret);
  if (!signature || !payloadBytes || !key) return null;
  const message = signingBytes(match[2], expiresAt, subject, sessionId);
  const signatureBuffer = new Uint8Array(signature).buffer;
  const verified = await crypto.subtle.verify("HMAC", key, signatureBuffer, message);
  if (!verified) return null;
  try {
    const payload: unknown = JSON.parse(new TextDecoder("utf-8", { fatal: true }).decode(payloadBytes));
    if (!payload || typeof payload !== "object" || Array.isArray(payload)) return null;
    const value = payload as Record<string, unknown>;
    if (Object.keys(value).length !== 2 || value.version !== 1 || !isIntent(value.intent)) return null;
    return value.intent;
  } catch {
    return null;
  }
}

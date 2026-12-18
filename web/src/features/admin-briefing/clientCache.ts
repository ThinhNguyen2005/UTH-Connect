import {
  getSessionEpoch,
  isSessionEpochCurrent,
  purgeLegacyPrivilegedBrowserStorage,
  subscribeSessionInvalidation,
  type SessionAuthScope,
  type SessionEpoch,
} from "@/utils/sessionCacheCoordinator";
import {
  ALLOWED_ACTION_TARGETS,
  type AdminBriefingAction,
  type AdminBriefingPriority,
  type AdminBriefingResult,
  type AdminBriefingScope,
  type AdminBriefingTargetKey,
} from "./model";

export const ADMIN_BRIEFING_STORAGE_KEY = "uth_admin_briefing_cache_v1";
export const CLIENT_BRIEFING_TTL_MS = 30 * 60 * 1000;
export const MAX_CLIENT_BRIEFING_ENTRIES = 20;

interface StoredBriefingEntry {
  generation: number;
  userId: string;
  authScope: SessionAuthScope;
  inputSignature: string | null;
  expiresAtMs: number;
  data: AdminBriefingResult;
}

export interface ClientBriefingCacheOptions {
  nowMs?: number;
  epoch?: SessionEpoch;
  inputSignature?: string | null;
}

const VALID_PRIORITIES = new Set<string>(["high", "medium", "low"]);
const memoryStore = new Map<string, StoredBriefingEntry>();

// Ensure logout, account switch, permission revocation, and cross-tab events clear memory synchronously.
subscribeSessionInvalidation(() => {
  memoryStore.clear();
});

function trimNonEmptyString(value: unknown): string | null {
  if (typeof value !== "string") return null;
  const trimmed = value.trim();
  return trimmed.length > 0 ? trimmed : null;
}

export function sanitizeStoredBriefing(
  raw: unknown,
  expectedScope: AdminBriefingScope,
): AdminBriefingResult | null {
  if (!raw || typeof raw !== "object" || Array.isArray(raw)) return null;
  const obj = raw as Record<string, unknown>;
  if (obj.scope !== expectedScope) return null;

  const model = trimNonEmptyString(obj.model);
  const headline = trimNonEmptyString(obj.headline);
  const summary = trimNonEmptyString(obj.summary);
  const generatedAt = trimNonEmptyString(obj.generatedAt);
  if (!model || !headline || !summary || !generatedAt) return null;
  if (!Array.isArray(obj.highlights) || !Array.isArray(obj.nextActions)) return null;

  const highlights: string[] = [];
  for (const item of obj.highlights) {
    const point = trimNonEmptyString(item);
    if (point && !highlights.includes(point)) {
      highlights.push(point);
    }
    if (highlights.length >= 3) break;
  }

  const nextActions: AdminBriefingAction[] = [];
  const seenTargets = new Set<AdminBriefingTargetKey>();
  for (const item of obj.nextActions) {
    if (!item || typeof item !== "object" || Array.isArray(item)) continue;
    const action = item as Record<string, unknown>;
    const targetKey = action.targetKey;
    if (typeof targetKey !== "string" || !Object.hasOwn(ALLOWED_ACTION_TARGETS, targetKey)) {
      continue;
    }
    const typedTarget = targetKey as AdminBriefingTargetKey;
    if (seenTargets.has(typedTarget)) continue;

    const priority: AdminBriefingPriority =
      typeof action.priority === "string" && VALID_PRIORITIES.has(action.priority)
        ? (action.priority as AdminBriefingPriority)
        : "medium";
    const title = trimNonEmptyString(action.title);
    const reason = trimNonEmptyString(action.reason);
    if (!title || !reason) continue;

    const targetMeta = ALLOWED_ACTION_TARGETS[typedTarget];
    const customLabel = trimNonEmptyString(action.actionLabel);
    seenTargets.add(typedTarget);
    nextActions.push({
      priority,
      title,
      reason,
      targetKey: typedTarget,
      href: targetMeta.href,
      actionLabel: customLabel ?? targetMeta.defaultLabel,
    });
    if (nextActions.length >= 3) break;
  }

  return {
    scope: expectedScope,
    model,
    headline,
    summary,
    highlights,
    nextActions,
    inputTokens:
      typeof obj.inputTokens === "number" && Number.isFinite(obj.inputTokens)
        ? obj.inputTokens
        : null,
    outputTokens:
      typeof obj.outputTokens === "number" && Number.isFinite(obj.outputTokens)
        ? obj.outputTokens
        : null,
    generatedAt,
    cached: true,
  };
}

function buildScopedKey(epoch: SessionEpoch, contextKey: string): string {
  return `${epoch.generation}:${epoch.userId}:${contextKey}`;
}

function setMemoryEntry(scopedKey: string, entry: StoredBriefingEntry): void {
  if (memoryStore.has(scopedKey)) {
    memoryStore.delete(scopedKey);
  } else if (memoryStore.size >= MAX_CLIENT_BRIEFING_ENTRIES) {
    const oldestKey = memoryStore.keys().next().value;
    if (typeof oldestKey === "string") {
      memoryStore.delete(oldestKey);
    }
  }
  memoryStore.set(scopedKey, entry);
}

export function readClientBriefingCache(
  contextKey: string,
  expectedScope: AdminBriefingScope,
  options: number | ClientBriefingCacheOptions = {},
): AdminBriefingResult | null {
  purgeLegacyPrivilegedBrowserStorage();
  const resolved = typeof options === "number" ? { nowMs: options } : options;
  const nowMs = resolved.nowMs ?? Date.now();
  const epoch = resolved.epoch ?? getSessionEpoch();
  if (!isSessionEpochCurrent(epoch) || !epoch.userId) {
    return null;
  }

  const scopedKey = buildScopedKey(epoch, contextKey);
  const mem = memoryStore.get(scopedKey);
  if (!mem) {
    return null;
  }
  if (
    mem.expiresAtMs <= nowMs ||
    mem.generation !== epoch.generation ||
    mem.userId !== epoch.userId ||
    mem.data.scope !== expectedScope
  ) {
    memoryStore.delete(scopedKey);
    return null;
  }

  setMemoryEntry(scopedKey, mem);
  const stale =
    resolved.inputSignature !== undefined &&
    mem.inputSignature !== null &&
    resolved.inputSignature !== mem.inputSignature;
  return { ...mem.data, cached: true, ...(stale ? { stale: true } : {}) };
}

export function writeClientBriefingCache(
  contextKey: string,
  data: AdminBriefingResult,
  options: number | ClientBriefingCacheOptions = {},
): boolean {
  purgeLegacyPrivilegedBrowserStorage();
  const resolved = typeof options === "number" ? { nowMs: options } : options;
  const nowMs = resolved.nowMs ?? Date.now();
  const epoch = resolved.epoch ?? getSessionEpoch();
  // Fail closed when unauthenticated or writing from a stale pre-switch session epoch.
  if (!isSessionEpochCurrent(epoch) || !epoch.userId) {
    return false;
  }

  const sanitized = sanitizeStoredBriefing(data, data.scope);
  if (!sanitized) return false;

  const entry: StoredBriefingEntry = {
    generation: epoch.generation,
    userId: epoch.userId,
    authScope: epoch.authScope,
    inputSignature: resolved.inputSignature ?? null,
    expiresAtMs: nowMs + CLIENT_BRIEFING_TTL_MS,
    data: sanitized,
  };
  setMemoryEntry(buildScopedKey(epoch, contextKey), entry);
  return true;
}

export function clearClientBriefingCache(): void {
  memoryStore.clear();
  purgeLegacyPrivilegedBrowserStorage();
}

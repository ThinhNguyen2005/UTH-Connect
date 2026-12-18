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
  expiresAtMs: number;
  data: AdminBriefingResult;
}

const VALID_PRIORITIES = new Set<string>(["high", "medium", "low"]);
const memoryStore = new Map<string, StoredBriefingEntry>();

function getBrowserStorage(): Storage | null {
  if (typeof window === "undefined") return null;
  try {
    return window.localStorage ?? null;
  } catch {
    return null;
  }
}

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

function setMemoryEntry(contextKey: string, entry: StoredBriefingEntry): void {
  if (memoryStore.has(contextKey)) {
    memoryStore.delete(contextKey);
  } else if (memoryStore.size >= MAX_CLIENT_BRIEFING_ENTRIES) {
    const oldestKey = memoryStore.keys().next().value;
    if (typeof oldestKey === "string") {
      memoryStore.delete(oldestKey);
    }
  }
  memoryStore.set(contextKey, entry);
}

function readStorageEntries(nowMs: number): Record<string, { expiresAtMs: number; data: unknown }> {
  const storage = getBrowserStorage();
  if (!storage) return {};

  let rawText: string | null = null;
  try {
    rawText = storage.getItem(ADMIN_BRIEFING_STORAGE_KEY);
  } catch {
    return {};
  }
  if (!rawText) return {};

  let parsed: unknown;
  try {
    parsed = JSON.parse(rawText);
  } catch {
    try {
      storage.removeItem(ADMIN_BRIEFING_STORAGE_KEY);
    } catch {
      // Ignore storage cleanup error
    }
    return {};
  }
  if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) return {};

  const pruned: Record<string, { expiresAtMs: number; data: unknown }> = {};
  let changed = false;
  for (const [key, value] of Object.entries(parsed as Record<string, unknown>)) {
    if (!value || typeof value !== "object" || Array.isArray(value)) {
      changed = true;
      continue;
    }
    const record = value as Record<string, unknown>;
    if (
      typeof record.expiresAtMs !== "number" ||
      !Number.isFinite(record.expiresAtMs) ||
      record.expiresAtMs <= nowMs
    ) {
      changed = true;
      continue;
    }
    pruned[key] = { expiresAtMs: record.expiresAtMs, data: record.data };
  }

  if (changed) {
    try {
      if (Object.keys(pruned).length === 0) {
        storage.removeItem(ADMIN_BRIEFING_STORAGE_KEY);
      } else {
        storage.setItem(ADMIN_BRIEFING_STORAGE_KEY, JSON.stringify(pruned));
      }
    } catch {
      // Ignore storage write error
    }
  }

  return pruned;
}

export function readClientBriefingCache(
  contextKey: string,
  expectedScope: AdminBriefingScope,
  nowMs = Date.now(),
): AdminBriefingResult | null {
  const mem = memoryStore.get(contextKey);
  if (mem) {
    if (mem.expiresAtMs > nowMs && mem.data.scope === expectedScope) {
      setMemoryEntry(contextKey, mem);
      return { ...mem.data, cached: true };
    }
    memoryStore.delete(contextKey);
  }

  const stored = readStorageEntries(nowMs);
  const candidate = stored[contextKey];
  if (!candidate || candidate.expiresAtMs <= nowMs) {
    return null;
  }

  const sanitized = sanitizeStoredBriefing(candidate.data, expectedScope);
  if (!sanitized) {
    return null;
  }

  setMemoryEntry(contextKey, { expiresAtMs: candidate.expiresAtMs, data: sanitized });
  return { ...sanitized, cached: true };
}

export function writeClientBriefingCache(
  contextKey: string,
  data: AdminBriefingResult,
  nowMs = Date.now(),
): void {
  const sanitized = sanitizeStoredBriefing(data, data.scope);
  if (!sanitized) return;

  const entry: StoredBriefingEntry = {
    expiresAtMs: nowMs + CLIENT_BRIEFING_TTL_MS,
    data: sanitized,
  };
  setMemoryEntry(contextKey, entry);

  const storage = getBrowserStorage();
  if (!storage) return;

  const current = readStorageEntries(nowMs);
  delete current[contextKey];
  const entries = Object.entries(current);
  while (entries.length >= MAX_CLIENT_BRIEFING_ENTRIES) {
    entries.shift();
  }
  const next: Record<string, { expiresAtMs: number; data: unknown }> = Object.fromEntries(entries);
  next[contextKey] = entry;

  try {
    storage.setItem(ADMIN_BRIEFING_STORAGE_KEY, JSON.stringify(next));
  } catch {
    // Ignore quota/security storage errors while preserving memory mirror
  }
}

export function clearClientBriefingCache(): void {
  memoryStore.clear();
  const storage = getBrowserStorage();
  if (!storage) return;
  try {
    storage.removeItem(ADMIN_BRIEFING_STORAGE_KEY);
  } catch {
    // Ignore storage cleanup error
  }
}

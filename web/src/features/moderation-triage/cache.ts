import {
  fromTriageDbRow,
  isTriageCacheFresh,
  toTriageDbRow,
  type ModerationTriageResult,
  type TriageDbRow,
  type TriageStorageBackend,
} from "./model";

export const MAX_MEMORY_CACHE_ENTRIES = 200;
export const MAX_BATCH_CACHE_IDS = 50;

export interface TriageCacheClient {
  from(table: string): {
    select(columns: string): {
      eq(column: string, value: string): {
        maybeSingle(): PromiseLike<{ data: unknown; error: unknown }>;
      };
      in(column: string, values: string[]): PromiseLike<{ data: unknown[] | null; error: unknown }>;
    };
    upsert(
      row: TriageDbRow,
      options: { onConflict: string },
    ): PromiseLike<{ error: unknown }>;
  };
}

const memoryCache = new Map<string, ModerationTriageResult>();
const inFlightRequests = new Map<string, Promise<ModerationTriageResult>>();

function setMemoryEntry(result: ModerationTriageResult): void {
  if (memoryCache.has(result.listingId)) {
    memoryCache.delete(result.listingId);
  } else if (memoryCache.size >= MAX_MEMORY_CACHE_ENTRIES) {
    const oldestKey = memoryCache.keys().next().value;
    if (typeof oldestKey === "string") {
      memoryCache.delete(oldestKey);
    }
  }
  memoryCache.set(result.listingId, {
    ...result,
    cached: true,
    storage: "memory_fallback",
  });
}

export function clearMemoryTriageCache(): void {
  memoryCache.clear();
  inFlightRequests.clear();
}

export function isMissingTriageTableError(error: unknown): boolean {
  if (!error || typeof error !== "object") return false;
  const record = error as Record<string, unknown>;
  const code = typeof record.code === "string" ? record.code : "";
  if (code === "42P01" || code === "PGRST205") return true;
  const message = typeof record.message === "string" ? record.message : "";
  return (
    message.includes("housing_moderation_triage") &&
    (message.includes("does not exist") || message.includes("schema cache") || message.includes("Could not find"))
  );
}

export async function readCachedTriage(
  client: TriageCacheClient,
  listingId: string,
  listingUpdatedAt: string,
): Promise<{ result: ModerationTriageResult | null; storage: TriageStorageBackend }> {
  try {
    const { data, error } = await client
      .from("housing_moderation_triage")
      .select("*")
      .eq("listing_id", listingId)
      .maybeSingle();

    if (!error) {
      if (data) {
        const parsed = fromTriageDbRow(data, "supabase");
        if (parsed && isTriageCacheFresh(parsed.listingUpdatedAt, listingUpdatedAt)) {
          setMemoryEntry(parsed);
          return { result: { ...parsed, cached: true, storage: "supabase" }, storage: "supabase" };
        }
      }
      return { result: null, storage: "supabase" };
    }

    if (!isMissingTriageTableError(error)) {
      // Fall through to memory cache
    }
  } catch {
    // Fall back to memory cache below
  }

  const mem = memoryCache.get(listingId);
  if (mem && isTriageCacheFresh(mem.listingUpdatedAt, listingUpdatedAt)) {
    return {
      result: { ...mem, cached: true, storage: "memory_fallback" },
      storage: "memory_fallback",
    };
  }
  return { result: null, storage: "memory_fallback" };
}

export async function readCachedTriageBatch(
  client: TriageCacheClient,
  listingIds: ReadonlyArray<string>,
): Promise<{ items: Record<string, ModerationTriageResult>; storage: TriageStorageBackend }> {
  const uniqueIds = [...new Set(listingIds)].slice(0, MAX_BATCH_CACHE_IDS);
  const items: Record<string, ModerationTriageResult> = {};
  if (uniqueIds.length === 0) {
    return { items, storage: "supabase" };
  }

  try {
    const { data, error } = await client
      .from("housing_moderation_triage")
      .select("*")
      .in("listing_id", uniqueIds);

    if (!error && Array.isArray(data)) {
      for (const row of data) {
        const parsed = fromTriageDbRow(row, "supabase");
        if (parsed) {
          items[parsed.listingId] = { ...parsed, cached: true, storage: "supabase" };
          setMemoryEntry(parsed);
        }
      }
      return { items, storage: "supabase" };
    }
  } catch {
    // Fall back to memory cache below
  }

  for (const id of uniqueIds) {
    const mem = memoryCache.get(id);
    if (mem) {
      items[id] = { ...mem, cached: true, storage: "memory_fallback" };
    }
  }
  return { items, storage: "memory_fallback" };
}

export async function saveCachedTriage(
  client: TriageCacheClient,
  result: ModerationTriageResult,
): Promise<TriageStorageBackend> {
  setMemoryEntry(result);
  try {
    const { error } = await client
      .from("housing_moderation_triage")
      .upsert(toTriageDbRow(result), { onConflict: "listing_id" });
    if (!error) {
      return "supabase";
    }
  } catch {
    // Keep memory cache entry when DB table is unavailable
  }
  return "memory_fallback";
}

export function dedupeInFlightTriage(
  key: string,
  work: () => Promise<ModerationTriageResult>,
): Promise<ModerationTriageResult> {
  const existing = inFlightRequests.get(key);
  if (existing) return existing;

  const promise = work().finally(() => {
    inFlightRequests.delete(key);
  });
  inFlightRequests.set(key, promise);
  return promise;
}

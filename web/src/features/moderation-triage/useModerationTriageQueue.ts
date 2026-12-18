"use client";

import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { isTriageCacheFresh, type ModerationTriageResult } from "./model";
import { mapTriageErrorCode } from "./components/ModerationTriagePanel";

export const MAX_AUTO_TRIAGE_PER_LOAD = 5;
const MAX_CLIENT_TRIAGE_CACHE_ENTRIES = 200;
const clientTriageCache = new Map<string, ModerationTriageResult>();

function writeClientTriageEntries(entries: Iterable<ModerationTriageResult>): void {
  for (const item of entries) {
    if (clientTriageCache.has(item.listingId)) {
      clientTriageCache.delete(item.listingId);
    } else if (clientTriageCache.size >= MAX_CLIENT_TRIAGE_CACHE_ENTRIES) {
      const oldestKey = clientTriageCache.keys().next().value;
      if (typeof oldestKey === "string") {
        clientTriageCache.delete(oldestKey);
      }
    }
    clientTriageCache.set(item.listingId, item);
  }
}

function readClientTriageSnapshot(): Record<string, ModerationTriageResult> {
  return Object.fromEntries(clientTriageCache.entries());
}

export function clearClientTriageCache(): void {
  clientTriageCache.clear();
}

export interface QueuePostRef {
  id: string;
  updated_at: string;
  status: string;
}

export interface UseModerationTriageQueueResult {
  triageById: Readonly<Record<string, ModerationTriageResult>>;
  activeListingId: string | null;
  backgroundRunning: boolean;
  backgroundError: string | null;
  uncachedPendingCount: number;
  runMoreBackgroundTriage: () => void;
  recordTriageResult: (result: ModerationTriageResult) => void;
}

export function useModerationTriageQueue(params: {
  visiblePosts: ReadonlyArray<QueuePostRef>;
  pendingPosts: ReadonlyArray<QueuePostRef>;
}): UseModerationTriageQueueResult {
  const [triageById, setTriageById] = useState<Record<string, ModerationTriageResult>>(() =>
    readClientTriageSnapshot(),
  );
  const [activeListingId, setActiveListingId] = useState<string | null>(null);
  const [backgroundRunning, setBackgroundRunning] = useState(false);
  const [backgroundError, setBackgroundError] = useState<string | null>(null);
  const [batchHydrated, setBatchHydrated] = useState(false);
  const [manualBatchTrigger, setManualBatchTrigger] = useState(0);

  const failedIdsRef = useRef<Set<string>>(new Set());
  const disabledReasonRef = useRef<string | null>(null);
  const triageRef = useRef<Record<string, ModerationTriageResult>>({});
  triageRef.current = triageById;

  const allTrackedPosts = useMemo(() => {
    const byId = new Map<string, QueuePostRef>();
    for (const post of params.pendingPosts) byId.set(post.id, post);
    for (const post of params.visiblePosts) byId.set(post.id, post);
    return [...byId.values()];
  }, [params.pendingPosts, params.visiblePosts]);

  const allTrackedPostsRef = useRef<ReadonlyArray<QueuePostRef>>(allTrackedPosts);
  allTrackedPostsRef.current = allTrackedPosts;
  const pendingPostsRef = useRef<ReadonlyArray<QueuePostRef>>(params.pendingPosts);
  pendingPostsRef.current = params.pendingPosts;
  const lastBatchRunKeyRef = useRef<string | null>(null);

  const trackedSignature = useMemo(
    () => allTrackedPosts.map((p) => `${p.id}:${p.updated_at}`).join("|"),
    [allTrackedPosts],
  );
  const pendingSignature = useMemo(
    () => params.pendingPosts.map((p) => `${p.id}:${p.updated_at}`).join("|"),
    [params.pendingPosts],
  );

  const recordTriageResult = useCallback((result: ModerationTriageResult) => {
    failedIdsRef.current.delete(result.listingId);
    writeClientTriageEntries([result]);
    triageRef.current = { ...triageRef.current, [result.listingId]: result };
    setTriageById((prev) => ({ ...prev, [result.listingId]: result }));
  }, []);

  // 1. Hydrate existing cached evaluations from Supabase/memory in one batch read.
  useEffect(() => {
    const tracked = allTrackedPostsRef.current;
    if (tracked.length === 0) {
      setBatchHydrated(true);
      return;
    }

    const idsToFetch = tracked
      .filter((post) => {
        const cached = triageRef.current[post.id];
        return !cached || !isTriageCacheFresh(cached.listingUpdatedAt, post.updated_at);
      })
      .map((post) => post.id)
      .slice(0, 50);

    if (idsToFetch.length === 0) {
      setBatchHydrated(true);
      return;
    }

    const controller = new AbortController();
    setBatchHydrated(false);

    fetch(`/api/admin/moderation/triage?ids=${encodeURIComponent(idsToFetch.join(","))}`, {
      method: "GET",
      signal: controller.signal,
    })
      .then(async (res) => {
        if (!res.ok) return null;
        return (await res.json().catch(() => null)) as {
          items?: Record<string, ModerationTriageResult>;
        } | null;
      })
      .then((payload) => {
        if (controller.signal.aborted) return;
        const items = payload?.items;
        if (items && typeof items === "object") {
          writeClientTriageEntries(Object.values(items));
          triageRef.current = { ...triageRef.current, ...items };
          setTriageById((prev) => ({ ...prev, ...items }));
        }
        setBatchHydrated(true);
      })
      .catch(() => {
        if (!controller.signal.aborted) {
          setBatchHydrated(true);
        }
      });

    return () => {
      controller.abort();
    };
  }, [trackedSignature]);

  const uncachedPending = useMemo(
    () =>
      params.pendingPosts.filter((post) => {
        const existing = triageById[post.id];
        return (
          (!existing || !isTriageCacheFresh(existing.listingUpdatedAt, post.updated_at)) &&
          !failedIdsRef.current.has(post.id)
        );
      }),
    [params.pendingPosts, triageById],
  );

  // 2. Automatically triage up to MAX_AUTO_TRIAGE_PER_LOAD uncached PENDING listings per load or manual trigger.
  useEffect(() => {
    if (!batchHydrated || disabledReasonRef.current || pendingSignature.length === 0) {
      return;
    }

    const batchRunKey = `${pendingSignature}#${manualBatchTrigger}`;
    if (lastBatchRunKeyRef.current === batchRunKey) {
      return;
    }

    // Freeze at most 5 IDs for this session/trigger so updating triageById never spawns extra batches.
    const queue = pendingPostsRef.current
      .filter((post) => {
        const existing = triageRef.current[post.id];
        return (
          (!existing || !isTriageCacheFresh(existing.listingUpdatedAt, post.updated_at)) &&
          !failedIdsRef.current.has(post.id)
        );
      })
      .slice(0, MAX_AUTO_TRIAGE_PER_LOAD);

    lastBatchRunKeyRef.current = batchRunKey;
    if (queue.length === 0) {
      return;
    }

    const controller = new AbortController();
    let cancelled = false;

    async function processQueue() {
      setBackgroundRunning(true);
      setBackgroundError(null);

      for (const post of queue) {
        if (cancelled || controller.signal.aborted) break;
        const latest = triageRef.current[post.id];
        if (latest && isTriageCacheFresh(latest.listingUpdatedAt, post.updated_at)) {
          continue;
        }

        setActiveListingId(post.id);
        try {
          const response = await fetch("/api/admin/moderation/triage", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ listingId: post.id, force: false }),
            signal: controller.signal,
          });

          const payload = (await response.json().catch(() => null)) as
            | (ModerationTriageResult & { error?: string })
            | { error?: string }
            | null;

          if (cancelled || controller.signal.aborted) break;

          if (!response.ok || !payload || !("recommendation" in payload)) {
            const errorCode = payload?.error;
            const message = mapTriageErrorCode(errorCode);
            if (errorCode === "AI_NOT_CONFIGURED" || errorCode === "FORBIDDEN" || errorCode === "UNAUTHENTICATED") {
              disabledReasonRef.current = message;
              setBackgroundError(message);
              break;
            }
            if (errorCode === "AI_RATE_LIMITED") {
              setBackgroundError(message);
              break;
            }
            failedIdsRef.current.add(post.id);
            continue;
          }

          writeClientTriageEntries([payload]);
          triageRef.current = { ...triageRef.current, [post.id]: payload };
          setTriageById((prev) => ({ ...prev, [post.id]: payload }));
        } catch (err: unknown) {
          if (cancelled || controller.signal.aborted || (err instanceof Error && err.name === "AbortError")) {
            break;
          }
          failedIdsRef.current.add(post.id);
        }
      }

      if (!cancelled) {
        setActiveListingId(null);
        setBackgroundRunning(false);
      }
    }

    void processQueue();

    return () => {
      cancelled = true;
      controller.abort();
    };
  }, [batchHydrated, pendingSignature, manualBatchTrigger]);

  const runMoreBackgroundTriage = useCallback(() => {
    disabledReasonRef.current = null;
    failedIdsRef.current.clear();
    setBackgroundError(null);
    setManualBatchTrigger((count) => count + 1);
  }, []);

  return {
    triageById,
    activeListingId,
    backgroundRunning,
    backgroundError,
    uncachedPendingCount: uncachedPending.length,
    runMoreBackgroundTriage,
    recordTriageResult,
  };
}

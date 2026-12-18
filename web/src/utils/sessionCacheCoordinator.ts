export type SessionAuthScope = "guest" | "user" | "admin" | "technical-admin";

export interface SessionEpoch {
  readonly generation: number;
  readonly userId: string | null;
  readonly authScope: SessionAuthScope;
}

export type SessionInvalidationReason =
  | "logout"
  | "account-switch"
  | "session-expired"
  | "permission-revoked"
  | "permission-changed"
  | "cross-tab";

export interface SessionInvalidationEvent {
  readonly reason: SessionInvalidationReason;
  readonly previousEpoch: SessionEpoch;
  readonly nextEpoch: SessionEpoch;
}

type SessionInvalidationListener = (event: SessionInvalidationEvent) => void;

const SESSION_BROADCAST_CHANNEL = "uth_connect_session_sync_v1";
const SESSION_STORAGE_EVENT_KEY = "uth_connect_session_event_v1";
const LEGACY_BRIEFING_STORAGE_KEY = "uth_admin_briefing_cache_v1";

const SCOPE_RANK: Readonly<Record<SessionAuthScope, number>> = {
  guest: 0,
  user: 1,
  admin: 2,
  "technical-admin": 3,
};

let initialized = false;
let currentEpoch: SessionEpoch = {
  generation: 0,
  userId: null,
  authScope: "guest",
};

const invalidationListeners = new Set<SessionInvalidationListener>();
const instanceSenderId =
  typeof crypto !== "undefined" && typeof crypto.randomUUID === "function"
    ? crypto.randomUUID()
    : `tab_${Math.random().toString(36).slice(2)}_${Date.now()}`;

let broadcastSeq = 0;

function getBrowserStorage(): Storage | null {
  if (typeof window === "undefined") return null;
  try {
    return window.localStorage ?? null;
  } catch {
    return null;
  }
}

export function purgeLegacyPrivilegedBrowserStorage(): void {
  const storage = getBrowserStorage();
  if (!storage) return;
  try {
    storage.removeItem(LEGACY_BRIEFING_STORAGE_KEY);
  } catch {
    // Ignore storage cleanup errors in restricted browser environments.
  }
}

function broadcastCrossTabInvalidation(
  reason: SessionInvalidationReason,
  nextUserId: string | null,
): void {
  if (typeof window === "undefined") return;
  // Payload contains only non-sensitive metadata (never tokens, emails, or admin payloads).
  const payload = {
    senderId: instanceSenderId,
    eventId: `${instanceSenderId}:${++broadcastSeq}`,
    reason,
    hasUser: nextUserId !== null,
    ts: Date.now(),
  };

  if (typeof BroadcastChannel !== "undefined") {
    try {
      const channel = new BroadcastChannel(SESSION_BROADCAST_CHANNEL);
      channel.postMessage(payload);
      channel.close();
    } catch {
      // Fall back to storage ping below.
    }
  }

  const storage = getBrowserStorage();
  if (!storage) return;
  try {
    storage.setItem(SESSION_STORAGE_EVENT_KEY, JSON.stringify(payload));
    storage.removeItem(SESSION_STORAGE_EVENT_KEY);
  } catch {
    // Ignore restricted storage errors.
  }
}

function notifyInvalidationListeners(event: SessionInvalidationEvent): void {
  for (const listener of [...invalidationListeners]) {
    try {
      listener(event);
    } catch {
      // Never let a failing subscriber skip clearing remaining caches.
    }
  }
}

export function getSessionEpoch(): SessionEpoch {
  return currentEpoch;
}

export function isPrivilegedScope(scope: SessionAuthScope): boolean {
  return scope === "admin" || scope === "technical-admin";
}

export function isSessionEpochCurrent(
  captured: SessionEpoch,
  requiredUserId?: string,
  requiredScope?: SessionAuthScope,
): boolean {
  if (captured.userId === null || currentEpoch.userId === null) {
    return false;
  }
  if (captured.generation !== currentEpoch.generation) {
    return false;
  }
  if (captured.userId !== currentEpoch.userId) {
    return false;
  }
  if (captured.authScope !== currentEpoch.authScope) {
    return false;
  }
  if (requiredUserId !== undefined && currentEpoch.userId !== requiredUserId) {
    return false;
  }
  if (requiredScope !== undefined && currentEpoch.authScope !== requiredScope) {
    return false;
  }
  return true;
}

export function subscribeSessionInvalidation(
  listener: SessionInvalidationListener,
): () => void {
  invalidationListeners.add(listener);
  return () => {
    invalidationListeners.delete(listener);
  };
}

export function invalidateSessionCaches(
  reason: SessionInvalidationReason,
  options?: {
    nextUserId?: string | null;
    nextScope?: SessionAuthScope;
    broadcast?: boolean;
  },
): SessionEpoch {
  const previousEpoch = currentEpoch;
  const resolvedUserId =
    reason === "account-switch"
      ? (options?.nextUserId ?? null)
      : reason === "permission-revoked" || reason === "permission-changed"
        ? (options?.nextUserId !== undefined ? options.nextUserId : previousEpoch.userId)
        : (options?.nextUserId ?? null);

  const defaultScope: SessionAuthScope =
    resolvedUserId === null
      ? "guest"
      : reason === "permission-revoked"
        ? "user"
        : "user";
  const resolvedScope: SessionAuthScope =
    resolvedUserId === null ? "guest" : (options?.nextScope ?? defaultScope);

  initialized = true;
  currentEpoch = {
    generation: previousEpoch.generation + 1,
    userId: resolvedUserId,
    authScope: resolvedScope,
  };

  purgeLegacyPrivilegedBrowserStorage();
  notifyInvalidationListeners({
    reason,
    previousEpoch,
    nextEpoch: currentEpoch,
  });

  if (options?.broadcast !== false) {
    broadcastCrossTabInvalidation(reason, resolvedUserId);
  }

  return currentEpoch;
}

export function syncSessionOwner(
  nextUserId: string | null,
  nextScope?: SessionAuthScope,
  options?: {
    broadcast?: boolean;
    initialHydration?: boolean;
  },
): SessionEpoch {
  const normalizedUserId =
    typeof nextUserId === "string" && nextUserId.trim().length > 0
      ? nextUserId.trim()
      : null;
  const resolvedScope: SessionAuthScope =
    normalizedUserId === null ? "guest" : (nextScope ?? "user");

  if (!initialized && (options?.initialHydration || currentEpoch.userId === null)) {
    initialized = true;
    currentEpoch = {
      generation: currentEpoch.generation === 0 ? 1 : currentEpoch.generation,
      userId: normalizedUserId,
      authScope: resolvedScope,
    };
    purgeLegacyPrivilegedBrowserStorage();
    return currentEpoch;
  }

  if (
    options?.initialHydration &&
    currentEpoch.userId === normalizedUserId &&
    normalizedUserId !== null &&
    SCOPE_RANK[resolvedScope] < SCOPE_RANK[currentEpoch.authScope]
  ) {
    return currentEpoch;
  }

  if (currentEpoch.userId !== normalizedUserId) {
    if (normalizedUserId === null) {
      return invalidateSessionCaches("logout", {
        nextUserId: null,
        nextScope: "guest",
        broadcast: options?.broadcast,
      });
    }
    return invalidateSessionCaches("account-switch", {
      nextUserId: normalizedUserId,
      nextScope: resolvedScope,
      broadcast: options?.broadcast,
    });
  }

  if (normalizedUserId !== null && SCOPE_RANK[resolvedScope] < SCOPE_RANK[currentEpoch.authScope]) {
    return invalidateSessionCaches("permission-revoked", {
      nextUserId: normalizedUserId,
      nextScope: resolvedScope,
      broadcast: options?.broadcast,
    });
  }

  if (normalizedUserId !== null && SCOPE_RANK[resolvedScope] > SCOPE_RANK[currentEpoch.authScope]) {
    // Default broadcast=false on scope verification/escalation so sibling Admin tabs never ping-pong resets.
    return invalidateSessionCaches("permission-changed", {
      nextUserId: normalizedUserId,
      nextScope: resolvedScope,
      broadcast: options?.broadcast ?? false,
    });
  }

  return currentEpoch;
}

export function attachCrossTabSessionSync(
  onRemoteInvalidation: (reason: SessionInvalidationReason, meta: { hasUser: boolean }) => void,
): () => void {
  if (typeof window === "undefined") {
    return () => undefined;
  }

  const seenEventIds = new Set<string>();

  const handlePayload = (raw: unknown) => {
    if (!raw || typeof raw !== "object" || Array.isArray(raw)) return;
    const obj = raw as Record<string, unknown>;
    if (obj.senderId === instanceSenderId) return;
    if (typeof obj.eventId === "string" && obj.eventId.length > 0) {
      if (seenEventIds.has(obj.eventId)) return;
      if (seenEventIds.size >= 64) {
        const oldest = seenEventIds.values().next().value;
        if (oldest !== undefined) seenEventIds.delete(oldest);
      }
      seenEventIds.add(obj.eventId);
    }
    const remoteReason =
      obj.reason === "logout" ||
      obj.reason === "account-switch" ||
      obj.reason === "session-expired" ||
      obj.reason === "permission-revoked" ||
      obj.reason === "permission-changed" ||
      obj.reason === "cross-tab"
        ? obj.reason
        : "cross-tab";
    const hasUser = Boolean(obj.hasUser);
    if ((remoteReason === "permission-revoked" || remoteReason === "permission-changed") && hasUser) {
      // Never trust cross-tab messages to escalate scope; reset to least-privilege "user" until re-verified.
      invalidateSessionCaches(remoteReason, {
        nextUserId: currentEpoch.userId,
        nextScope: "user",
        broadcast: false,
      });
    } else {
      invalidateSessionCaches("cross-tab", {
        nextUserId: null,
        nextScope: "guest",
        broadcast: false,
      });
    }
    onRemoteInvalidation(remoteReason, { hasUser });
  };

  let channel: BroadcastChannel | null = null;
  if (typeof BroadcastChannel !== "undefined") {
    try {
      channel = new BroadcastChannel(SESSION_BROADCAST_CHANNEL);
      channel.onmessage = (event) => handlePayload(event.data);
    } catch {
      channel = null;
    }
  }

  const handleStorage = (event: StorageEvent) => {
    if (event.key !== SESSION_STORAGE_EVENT_KEY || !event.newValue) return;
    try {
      handlePayload(JSON.parse(event.newValue));
    } catch {
      // Ignore malformed cross-tab event payloads.
    }
  };

  window.addEventListener("storage", handleStorage);

  return () => {
    window.removeEventListener("storage", handleStorage);
    if (channel) {
      try {
        channel.close();
      } catch {
        // Ignore close errors.
      }
    }
  };
}

export function resetSessionCoordinatorForTests(): void {
  initialized = false;
  currentEpoch = {
    generation: 0,
    userId: null,
    authScope: "guest",
  };
}

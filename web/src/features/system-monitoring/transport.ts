export class ProviderError extends Error {
  constructor(readonly state: "error" | "quota" | "unavailable") {
    super(state);
  }
}

export async function googleJson<T>(url: string, token: string, body?: unknown): Promise<T> {
  const response = await fetch(url, {
    method: body === undefined ? "GET" : "POST",
    headers: {
      authorization: `Bearer ${token}`,
      ...(body === undefined ? {} : { "content-type": "application/json" }),
    },
    ...(body === undefined ? {} : { body: JSON.stringify(body) }),
    signal: AbortSignal.timeout(12_000),
    cache: "no-store",
    redirect: "error",
  });
  if (!response.ok) {
    let quota = response.status === 429;
    if (response.status !== 429 && response.status !== 403) {
      throw new ProviderError(response.status >= 500 ? "unavailable" : "error");
    }
    if (response.status === 403) {
      const payload = await response.json().catch(() => null) as { error?: { status?: string; details?: { reason?: string }[] } } | null;
      quota = payload?.error?.status === "RESOURCE_EXHAUSTED" ||
        payload?.error?.details?.some(detail => detail.reason === "RATE_LIMIT_EXCEEDED" || detail.reason === "QUOTA_EXCEEDED") === true;
    }
    throw new ProviderError(quota ? "quota" : "error");
  }
  return await response.json() as T;
}

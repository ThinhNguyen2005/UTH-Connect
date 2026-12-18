import { NextRequest, NextResponse } from "next/server";
import {
  dedupeInFlightTriage,
  MAX_BATCH_CACHE_IDS,
  readCachedTriage,
  readCachedTriageBatch,
  saveCachedTriage,
  type TriageCacheClient,
} from "@/features/moderation-triage/cache";
import { isValidListingId, readModerationTriageConfig } from "@/features/moderation-triage/config";
import {
  classifyGeminiError,
  SAFE_HOUSING_SELECT_COLUMNS,
  triageHousingListing,
  type TriageListingRecord,
} from "@/features/moderation-triage/service";
import { getServerAuthContext } from "@/utils/supabase-server";

export const dynamic = "force-dynamic";
export const runtime = "nodejs";

function jsonResponse(body: unknown, status = 200) {
  return NextResponse.json(body, {
    status,
    headers: {
      "Cache-Control": "private, no-store, max-age=0",
      "Vary": "Cookie",
      "X-Content-Type-Options": "nosniff",
    },
  });
}

type AdminAuthSuccess = {
  ok: true;
  client: NonNullable<Awaited<ReturnType<typeof getServerAuthContext>>["client"]>;
};
type AdminAuthFailure = { ok: false; response: NextResponse };

async function requireAdminAuth(): Promise<AdminAuthSuccess | AdminAuthFailure> {
  let auth;
  try {
    auth = await getServerAuthContext();
  } catch {
    return { ok: false, response: jsonResponse({ error: "AUTH_UNAVAILABLE" }, 503) };
  }
  if (auth.status === "guest") {
    return { ok: false, response: jsonResponse({ error: "UNAUTHENTICATED" }, 401) };
  }
  if (auth.status !== "authenticated") {
    return { ok: false, response: jsonResponse({ error: "AUTH_UNAVAILABLE" }, 503) };
  }

  let role: unknown;
  try {
    const { data, error } = await auth.client
      .from("profiles")
      .select("role")
      .eq("id", auth.user.id)
      .maybeSingle();
    if (error) {
      return { ok: false, response: jsonResponse({ error: "AUTHORIZATION_UNAVAILABLE" }, 503) };
    }
    role = data?.role;
  } catch {
    return { ok: false, response: jsonResponse({ error: "AUTHORIZATION_UNAVAILABLE" }, 503) };
  }

  if (role !== "admin") {
    return { ok: false, response: jsonResponse({ error: "FORBIDDEN" }, 403) };
  }

  return { ok: true, client: auth.client };
}

export async function GET(request: NextRequest) {
  const auth = await requireAdminAuth();
  if (!auth.ok) return auth.response;

  const rawIds = request.nextUrl.searchParams.get("ids") ?? "";
  const parsedIds = [
    ...new Set(
      rawIds
        .split(",")
        .map((id) => id.trim())
        .filter((id) => isValidListingId(id)),
    ),
  ].slice(0, MAX_BATCH_CACHE_IDS);

  if (parsedIds.length === 0) {
    return jsonResponse({ error: "INVALID_LISTING_IDS" }, 400);
  }

  const batch = await readCachedTriageBatch(
    auth.client as unknown as TriageCacheClient,
    parsedIds,
  );
  return jsonResponse(batch, 200);
}

export async function POST(request: NextRequest) {
  const auth = await requireAdminAuth();
  if (!auth.ok) return auth.response;

  const config = readModerationTriageConfig();
  if (!config.apiKey) return jsonResponse({ error: "AI_NOT_CONFIGURED" }, 503);

  let body: unknown;
  try {
    body = await request.json();
  } catch {
    return jsonResponse({ error: "INVALID_LISTING_ID" }, 400);
  }

  const bodyObj =
    body && typeof body === "object" && !Array.isArray(body)
      ? (body as Record<string, unknown>)
      : null;
  const listingId = bodyObj?.listingId;
  const force = bodyObj?.force === true;

  if (!isValidListingId(listingId)) {
    return jsonResponse({ error: "INVALID_LISTING_ID" }, 400);
  }

  let listing: TriageListingRecord | null = null;
  try {
    const { data, error } = await auth.client
      .from("housing_posts")
      .select(SAFE_HOUSING_SELECT_COLUMNS)
      .eq("id", listingId)
      .maybeSingle();
    if (error) return jsonResponse({ error: "LISTING_UNAVAILABLE" }, 503);
    listing = (data as TriageListingRecord | null) ?? null;
  } catch {
    return jsonResponse({ error: "LISTING_UNAVAILABLE" }, 503);
  }

  if (!listing) return jsonResponse({ error: "LISTING_NOT_FOUND" }, 404);

  const cacheClient = auth.client as unknown as TriageCacheClient;
  if (!force) {
    const cached = await readCachedTriage(cacheClient, listing.id, listing.updated_at);
    if (cached.result) {
      return jsonResponse({ ...cached.result, cached: true, storage: cached.storage }, 200);
    }
  }

  try {
    const result = await dedupeInFlightTriage(
      `${listing.id}:${listing.updated_at}`,
      async () => {
        let reports: { reason: string }[] = [];
        if ((listing.report_count ?? 0) > 0) {
          try {
            const { data, error } = await auth.client.rpc("get_housing_reports", {
              p_listing_id: listingId,
            });
            if (!error && Array.isArray(data)) {
              reports = data.filter(
                (row): row is { reason: string } =>
                  Boolean(
                    row &&
                      typeof row === "object" &&
                      typeof (row as Record<string, unknown>).reason === "string",
                  ),
              );
            }
          } catch {
            reports = [];
          }
        }

        const fresh = await triageHousingListing({
          listing,
          reports,
          config,
        });
        const storage = await saveCachedTriage(cacheClient, fresh);
        return { ...fresh, cached: false, storage };
      },
    );
    return jsonResponse(result, 200);
  } catch (err: unknown) {
    const errorCode = classifyGeminiError(err);
    return jsonResponse(
      { error: errorCode },
      errorCode === "AI_RATE_LIMITED" ? 429 : 503,
    );
  }
}

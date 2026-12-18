import { NextRequest, NextResponse } from "next/server";
import {
  collectMonitoringBriefingData,
  collectOperationsBriefingData,
  collectReportsBriefingData,
  generateAdminBriefing,
} from "@/features/admin-briefing/service";
import { isValidBriefingScope } from "@/features/admin-briefing/model";
import { readModerationTriageConfig } from "@/features/moderation-triage/config";
import { classifyGeminiError } from "@/features/moderation-triage/service";
import { parseMonitoringDays } from "@/features/system-monitoring/config";
import type { OperationsDashboardClient } from "@/utils/operationsDashboardCore";
import { isValidOperationsDateRange, operationsRangeForDays } from "@/utils/operationsDateRange";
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

function isTechnicalAdmin(userId: string) {
  const allowed = (process.env.OBSERVABILITY_ADMIN_IDS ?? "")
    .split(",")
    .map((id) => id.trim().toLowerCase())
    .filter((id) =>
      /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/.test(id),
    );
  return allowed.includes(userId.toLowerCase());
}

export async function POST(request: NextRequest) {
  let auth;
  try {
    auth = await getServerAuthContext();
  } catch {
    return jsonResponse({ error: "AUTH_UNAVAILABLE" }, 503);
  }
  if (auth.status === "guest") return jsonResponse({ error: "UNAUTHENTICATED" }, 401);
  if (auth.status !== "authenticated") return jsonResponse({ error: "AUTH_UNAVAILABLE" }, 503);

  let role: unknown;
  try {
    const { data, error } = await auth.client
      .from("profiles")
      .select("role")
      .eq("id", auth.user.id)
      .maybeSingle();
    if (error) return jsonResponse({ error: "AUTHORIZATION_UNAVAILABLE" }, 503);
    role = data?.role;
  } catch {
    return jsonResponse({ error: "AUTHORIZATION_UNAVAILABLE" }, 503);
  }
  if (role !== "admin") return jsonResponse({ error: "FORBIDDEN" }, 403);

  let body: unknown;
  try {
    body = await request.json();
  } catch {
    return jsonResponse({ error: "INVALID_BRIEFING_REQUEST" }, 400);
  }

  const obj =
    body && typeof body === "object" && !Array.isArray(body)
      ? (body as Record<string, unknown>)
      : null;
  const scope = obj?.scope;
  const force = obj?.force === true;

  if (!isValidBriefingScope(scope)) {
    return jsonResponse({ error: "INVALID_BRIEFING_SCOPE" }, 400);
  }

  if (scope === "monitoring" && !isTechnicalAdmin(auth.user.id)) {
    return jsonResponse({ error: "FORBIDDEN" }, 403);
  }

  let cacheKey = "default";
  let daysParam: 7 | 30 | 90 | null = null;
  let rangeParam = operationsRangeForDays(30);

  if (scope === "monitoring") {
    daysParam = parseMonitoringDays(
      obj?.days !== undefined && obj?.days !== null ? String(obj.days) : null,
    );
    if (!daysParam) {
      return jsonResponse({ error: "INVALID_RANGE" }, 400);
    }
    cacheKey = `${daysParam}d`;
  } else if (scope === "operations") {
    if (obj?.range !== undefined) {
      const r =
        obj.range && typeof obj.range === "object" && !Array.isArray(obj.range)
          ? (obj.range as Record<string, unknown>)
          : null;
      const from = typeof r?.from === "string" ? r.from : "";
      const to = typeof r?.to === "string" ? r.to : "";
      if (!isValidOperationsDateRange(from, to)) {
        return jsonResponse({ error: "INVALID_RANGE" }, 400);
      }
      rangeParam = { from, to };
    }
    cacheKey = `${rangeParam.from}..${rangeParam.to}`;
  }

  const config = readModerationTriageConfig();
  if (!config.apiKey) {
    return jsonResponse({ error: "AI_NOT_CONFIGURED" }, 503);
  }

  try {
    let contextData: Record<string, unknown>;
    if (scope === "operations") {
      contextData = await collectOperationsBriefingData(
        auth.client as unknown as OperationsDashboardClient & Parameters<typeof collectOperationsBriefingData>[0],
        rangeParam,
      );
    } else if (scope === "monitoring") {
      contextData = await collectMonitoringBriefingData(
        daysParam!,
        request.headers.get("x-vercel-oidc-token"),
      );
    } else {
      contextData = await collectReportsBriefingData(
        auth.client as unknown as Parameters<typeof collectReportsBriefingData>[0],
      );
    }

    const briefing = await generateAdminBriefing({
      scope,
      cacheKey,
      contextData,
      config,
      actorId: auth.user.id,
      actorScope: scope === "monitoring" ? "technical-admin" : "admin",
      force,
    });
    return jsonResponse(briefing, 200);
  } catch (err: unknown) {
    const errorCode = classifyGeminiError(err);
    return jsonResponse(
      { error: errorCode },
      errorCode === "AI_RATE_LIMITED" ? 429 : 503,
    );
  }
}

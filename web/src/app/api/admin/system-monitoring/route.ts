import { NextRequest, NextResponse } from "next/server";
import { readMonitoringConfig, parseMonitoringDays } from "@/features/system-monitoring/config";
import { getMonitoringReport } from "@/features/system-monitoring/service";
import { getServerAuthContext } from "@/utils/supabase-server";

export const dynamic = "force-dynamic";
export const runtime = "nodejs";

function response(body: unknown, status = 200) {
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
    .split(",").map(id => id.trim().toLowerCase()).filter(id => /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/.test(id));
  return allowed.includes(userId.toLowerCase());
}

export async function GET(request: NextRequest) {
  let auth;
  try {
    auth = await getServerAuthContext();
  } catch {
    return response({ error: "AUTH_UNAVAILABLE" }, 503);
  }
  if (auth.status === "guest") return response({ error: "UNAUTHENTICATED" }, 401);
  if (auth.status !== "authenticated") return response({ error: "AUTH_UNAVAILABLE" }, 503);

  let role: unknown;
  try {
    const { data, error } = await auth.client.from("profiles").select("role").eq("id", auth.user.id).maybeSingle();
    if (error) return response({ error: "AUTHORIZATION_UNAVAILABLE" }, 503);
    role = data?.role;
  } catch {
    return response({ error: "AUTHORIZATION_UNAVAILABLE" }, 503);
  }
  if (role !== "admin" || !isTechnicalAdmin(auth.user.id)) return response({ error: "FORBIDDEN" }, 403);

  const days = parseMonitoringDays(request.nextUrl.searchParams.get("days"));
  if (!days) return response({ error: "INVALID_RANGE" }, 400);
  const config = readMonitoringConfig();
  try {
    const report = await getMonitoringReport(days, config, request.headers.get("x-vercel-oidc-token"));
    return response(report);
  } catch {
    return response({ error: "MONITORING_UNAVAILABLE" }, 503);
  }
}

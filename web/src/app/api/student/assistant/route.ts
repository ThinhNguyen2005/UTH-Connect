import { NextRequest, NextResponse } from "next/server";
import { getServerAuthContext } from "@/utils/supabase-server";

export const dynamic = "force-dynamic";

export async function POST(request: NextRequest) {
  let auth;
  try { auth = await getServerAuthContext(); } catch { return NextResponse.json({ error: "AUTH_UNAVAILABLE" }, { status: 503 }); }
  if (auth.status !== "authenticated") return NextResponse.json({ error: "UNAUTHENTICATED" }, { status: 401 });
  const { data: profile, error: profileError } = await auth.client.from("profiles").select("role").eq("id", auth.user.id).maybeSingle();
  if (profileError) return NextResponse.json({ error: "AUTHORIZATION_UNAVAILABLE" }, { status: 503 });
  if (profile?.role !== "student") return NextResponse.json({ error: "FORBIDDEN" }, { status: 403 });
  if (!request.headers.get("content-type")?.toLowerCase().startsWith("application/json")) {
    return NextResponse.json({ error: "INVALID_REQUEST" }, { status: 415 });
  }
  let body: unknown;
  try { body = await request.json(); } catch { return NextResponse.json({ error: "INVALID_REQUEST" }, { status: 400 }); }
  if (!body || typeof body !== "object" || Array.isArray(body)) return NextResponse.json({ error: "INVALID_REQUEST" }, { status: 400 });
  const payload = body as Record<string, unknown>;
  if (payload.expectedUserId !== undefined && payload.expectedUserId !== auth.user.id) {
    return NextResponse.json({ error: "SESSION_CHANGED" }, { status: 403 });
  }
  if (typeof payload.question !== "string" || !payload.question.trim() || payload.question.length > 400
    || typeof payload.requestId !== "string" || !/^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(payload.requestId)
    || payload.locale !== "vi" || (payload.context !== undefined && (typeof payload.context !== "string" || payload.context.length > 3072))) {
    return NextResponse.json({ error: "INVALID_REQUEST" }, { status: 400 });
  }
  const { data: { session }, error: sessionError } = await auth.client.auth.getSession();
  const url = process.env.NEXT_PUBLIC_SUPABASE_URL;
  const key = process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY;
  if (sessionError || !session?.access_token || !url || !key) return NextResponse.json({ error: "AUTH_UNAVAILABLE" }, { status: 503 });
  try {
    const upstream = await fetch(`${url}/functions/v1/student-assistant?regulationHints=1&tuitionClarification=1&academicClarification=1&academicAnswer=1`, {
      method: "POST",
      headers: { Authorization: `Bearer ${session.access_token}`, apikey: key, "Content-Type": "application/json" },
      body: JSON.stringify({ question: payload.question, requestId: payload.requestId, locale: "vi",
        ...(typeof payload.context === "string" ? { context: payload.context } : {}),
        ...(payload.providerConsentVersion === 1 ? { providerConsentVersion: 1 } : {}),
        groqConsent: payload.providerConsentVersion === 1 && payload.groqConsent === true,
        viettelConsent: payload.providerConsentVersion === 1 && payload.viettelConsent === true, documentCitations: true, smartClarify: true, aiAnswer: true }),
      cache: "no-store",
      signal: AbortSignal.timeout(15_000),
    });
    return NextResponse.json(await upstream.json(), { status: upstream.status, headers: { "Cache-Control": "private, no-store", Vary: "Cookie" } });
  } catch {
    return NextResponse.json({ error: "ASSISTANT_UNAVAILABLE" }, { status: 503 });
  }
}

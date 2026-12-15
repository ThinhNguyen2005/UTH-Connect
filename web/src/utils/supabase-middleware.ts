import { createServerClient, type SetAllCookies } from "@supabase/ssr";
import type { User } from "@supabase/supabase-js";
import { NextResponse, type NextRequest } from "next/server";
import { normalizeRole } from "./roles";
import { isUnauthenticatedAuthError } from "./student-verification";
import {
  acceptsLegacyAuthCallback,
  buildLoginRedirect,
  isProtectedAuthPath,
  isUniversityEmail,
  protectedAuthRedirect,
  trustedSiteOrigin,
  verificationPath,
} from "./uth-auth";

export async function updateSession(request: NextRequest) {
  const { pathname, searchParams, origin } = request.nextUrl;
  const siteOrigin = trustedSiteOrigin(origin);
  const code = searchParams.get("code");
  const tokenHash = searchParams.get("token_hash");
  const type = searchParams.get("type");
  const hasSupabaseCookie = request.cookies.getAll().some(({ name }) => name.startsWith("sb-"));
  const preventSharedCache = (target: NextResponse) => {
    target.headers.set("Cache-Control", "private, no-store, max-age=0");
    target.headers.set("Expires", "0");
    target.headers.set("Pragma", "no-cache");
  };
  if (acceptsLegacyAuthCallback(pathname) && (code || (tokenHash && type))) {
    const callbackUrl = new URL("/auth/callback", siteOrigin);
    callbackUrl.search = searchParams.toString();
    const redirect = NextResponse.redirect(callbackUrl);
    if (hasSupabaseCookie) preventSharedCache(redirect);
    return redirect;
  }

  let response = NextResponse.next({ request });
  const pendingCookies: Parameters<SetAllCookies>[0] = [];
  const supabase = createServerClient(
    process.env.NEXT_PUBLIC_SUPABASE_URL!,
    process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY!,
    {
      cookies: {
        getAll: () => request.cookies.getAll(),
        setAll(cookiesToSet: Parameters<SetAllCookies>[0]) {
          pendingCookies.push(...cookiesToSet);
          cookiesToSet.forEach(({ name, value }) => request.cookies.set(name, value));
          response = NextResponse.next({ request });
          pendingCookies.forEach(({ name, value, options }) => response.cookies.set(name, value, options));
          preventSharedCache(response);
        },
      },
    },
  );

  let user: User | null = null;
  let authError: unknown = null;
  try {
    const result = await supabase.auth.getUser();
    user = result.data.user;
    authError = result.error;
  } catch (error) {
    authError = error;
  }
  if (user || pendingCookies.length || hasSupabaseCookie) preventSharedCache(response);
  if (authError && !isUnauthenticatedAuthError(authError) && isProtectedAuthPath(pathname)) {
    response = new NextResponse("Không thể xác thực lúc này. Vui lòng tải lại trang.", { status: 503 });
    pendingCookies.forEach(({ name, value, options }) => response.cookies.set(name, value, options));
    response.headers.set("Retry-After", "1");
    response.headers.set("Content-Type", "text/plain; charset=utf-8");
    preventSharedCache(response);
    return response;
  }
  if (!isProtectedAuthPath(pathname)) return response;

  const profile = user
    ? await supabase.from("profiles").select("student_id, student_id_verified, role")
      .eq("id", user.id).maybeSingle()
    : null;
  const showingProfileRetry = pathname === verificationPath && searchParams.get("retry") === "profile";
  const needsProfileRetry = Boolean(profile?.error) && !showingProfileRetry;
  const target = protectedAuthRedirect(pathname, user, profile?.data ?? null, needsProfileRetry);
  if (!target) return response;

  const redirectTarget =
    !user && target === "/login"
      ? buildLoginRedirect(pathname, request.nextUrl.search)
      : target;

  if (user && !isUniversityEmail(user.email) && normalizeRole(profile?.data?.role) !== "admin") {
    await supabase.auth.signOut({ scope: "local" });
  }
  const redirect = NextResponse.redirect(new URL(redirectTarget, siteOrigin));
  pendingCookies.forEach(({ name, value, options }) => redirect.cookies.set(name, value, options));
  if (user || pendingCookies.length || hasSupabaseCookie) preventSharedCache(redirect);
  return redirect;
}

import { createServerClient, type SetAllCookies } from "@supabase/ssr";
import { NextResponse, type NextRequest } from "next/server";
import { normalizeRole } from "./roles";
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
  if (acceptsLegacyAuthCallback(pathname) && (code || (tokenHash && type))) {
    const callbackUrl = new URL("/auth/callback", siteOrigin);
    callbackUrl.search = searchParams.toString();
    return NextResponse.redirect(callbackUrl);
  }

  let response = NextResponse.next({ request });
  const pendingCookies: Parameters<SetAllCookies>[0] = [];
  const preventSharedCache = (target: NextResponse) => {
    target.headers.set("Cache-Control", "private, no-store, max-age=0");
    target.headers.set("Expires", "0");
    target.headers.set("Pragma", "no-cache");
  };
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

  const { data: { user } } = await supabase.auth.getUser();
  if (user || pendingCookies.length || request.cookies.getAll().some(({ name }) => name.startsWith("sb-"))) preventSharedCache(response);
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
  if (user || pendingCookies.length || request.cookies.getAll().some(({ name }) => name.startsWith("sb-"))) preventSharedCache(redirect);
  return redirect;
}

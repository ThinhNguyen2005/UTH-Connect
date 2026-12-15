import { NextResponse } from "next/server";
import type { User } from "@supabase/supabase-js";
import { createClient } from "@/utils/supabase-server";
import { getRoleWorkspaceHref, normalizeRole } from "@/utils/roles";
import {
  hasVerifiedStudentId,
  isUniversityEmail,
  isPendingStudentSignup,
  resolveAuthorizedDestination,
  roleMatchesLoginAudience,
  safeAuthDestination,
  trustedSiteOrigin,
  verificationPath,
} from "@/utils/uth-auth";

export async function GET(request: Request) {
  const { searchParams, origin } = new URL(request.url);
  const redirect = (path: string) => NextResponse.redirect(new URL(path, trustedSiteOrigin(origin)));
  const code = searchParams.get("code");
  const tokenHash = searchParams.get("token_hash");
  const type = searchParams.get("type");
  const requestedNext = searchParams.get("next") ?? searchParams.get("redirect");
  const audience = searchParams.get("audience") === "staff" ? "staff" : "student";
  const loginPath = audience === "staff" ? "/staff-login" : "/login";
  const next = safeAuthDestination(requestedNext);
  const recovery = type === "recovery" || next === "/reset-password";
  const supabase = createClient();

  let user: User | null = null;
  if (tokenHash && (type === "recovery" || type === "signup" || type === "email")) {
    const { data, error } = await supabase.auth.verifyOtp({ type, token_hash: tokenHash });
    if (!error) user = data.user;
  } else if (code) {
    const { data, error } = await supabase.auth.exchangeCodeForSession(code);
    if (!error) user = data.user;
  }

  if (!user) {
    return redirect(recovery
      ? "/reset-password#error=access_denied&error_code=otp_expired"
      : `${loginPath}?error=auth_callback_failed`);
  }

  if (recovery) return redirect("/reset-password");

  const { data: profile, error } = await supabase.from("profiles")
    .select("student_id, student_id_verified, role").eq("id", user.id).maybeSingle();
  if (error) return redirect(`${loginPath}?error=auth_callback_failed`);

  const role = normalizeRole(profile?.role);
  if (!isUniversityEmail(user.email) && role !== "admin") {
    await supabase.auth.signOut({ scope: "local" });
    return redirect(`${loginPath}?error=domain_restriction`);
  }
  if (
    !roleMatchesLoginAudience(profile?.role, audience) &&
    !isPendingStudentSignup(profile?.role, audience, type)
  ) {
    await supabase.auth.signOut({ scope: "local" });
    return redirect(`${audience === "staff" ? "/login" : "/staff-login"}?error=role_restriction`);
  }
  const isVerified = hasVerifiedStudentId(profile);
  const defaultDestination =
    role === "admin" || isVerified ? getRoleWorkspaceHref(role) : verificationPath;
  return redirect(
    resolveAuthorizedDestination(role, isVerified, requestedNext, defaultDestination),
  );
}

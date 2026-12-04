import { NextResponse } from "next/server";
import type { User } from "@supabase/supabase-js";
import { createClient } from "@/utils/supabase-server";
import {
  hasVerifiedStudentId,
  isUniversityEmail,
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
  const requestedNext = searchParams.get("next");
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
      : "/login?error=auth_callback_failed");
  }

  const { data: profile, error } = await supabase.from("profiles")
    .select("student_id, student_id_verified, role").eq("id", user.id).maybeSingle();
  if (error) return redirect("/login?error=auth_callback_failed");

  if (!isUniversityEmail(user.email) && profile?.role !== "admin") {
    await supabase.auth.signOut({ scope: "local" });
    return redirect("/login?error=domain_restriction");
  }
  if (recovery) return redirect("/reset-password");
  if (profile?.role === "admin") {
    return redirect(requestedNext === null ? "/admin" : next);
  }
  if (!hasVerifiedStudentId(profile)) return redirect(verificationPath);
  if (type === "signup" || type === "email") return redirect(next === "/" ? "/" : next);
  return redirect(next);
}

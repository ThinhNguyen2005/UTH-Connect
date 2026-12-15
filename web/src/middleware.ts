import { type NextRequest } from "next/server";
import { updateSession } from "@/utils/supabase-middleware";

export async function middleware(request: NextRequest) {
  return await updateSession(request);
}

export const config = {
  matcher: [
    /*
     * Match all request paths except for:
     * - _next/static (static files)
     * - _next/image (image optimization files)
     * - favicon.ico (favicon file)
     * - API handlers (which enforce access at their own route/RLS boundary)
     * - crawler metadata and public assets
     */
    "/((?!api(?:/|$)|_next/static|_next/image|favicon.ico|robots\\.txt|sitemap\\.xml|manifest\\.(?:json|webmanifest)|.*\\.(?:svg|png|jpg|jpeg|gif|webp)$).*)",
  ],
};

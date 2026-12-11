import { createServerClient, type CookieOptions } from "@supabase/ssr";
import { cookies } from "next/headers";
import type { User } from "@supabase/supabase-js";

export function createClient() {
  const cookieStore = cookies();

  const supabaseUrl = process.env.NEXT_PUBLIC_SUPABASE_URL;
  const supabaseAnonKey = process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY;

  if (!supabaseUrl || !supabaseAnonKey) {
    if (process.env.NODE_ENV !== "test") {
      throw new Error(
        "Missing required Supabase environment variables: NEXT_PUBLIC_SUPABASE_URL and NEXT_PUBLIC_SUPABASE_ANON_KEY must be defined."
      );
    }
  }

  return createServerClient(supabaseUrl!, supabaseAnonKey!, {
    cookies: {
      getAll() {
        return cookieStore.getAll();
      },
      setAll(cookiesToSet: { name: string; value: string; options: CookieOptions }[]) {
        try {
          cookiesToSet.forEach(({ name, value, options }) =>
            cookieStore.set(name, value, options)
          );
        } catch {
          // The `setAll` method was called from a Server Component.
          // This can be ignored if you have middleware refreshing user sessions.
        }
      },
    },
  });
}

export type ServerAuthContext =
  | { status: "authenticated"; client: ReturnType<typeof createClient>; user: User }
  | { status: "guest"; client: ReturnType<typeof createClient>; user: null }
  | { status: "error"; client: ReturnType<typeof createClient>; user: null };

export async function getServerAuthContext(
  client: ReturnType<typeof createClient> = createClient(),
): Promise<ServerAuthContext> {
  try {
    const { data, error } = await client.auth.getUser();
    if (error?.name === "AuthSessionMissingError") {
      return { status: "guest", client, user: null };
    }
    if (error) return { status: "error", client, user: null };
    return data.user && !data.user.is_anonymous
      ? { status: "authenticated", client, user: data.user }
      : { status: "guest", client, user: null };
  } catch (error) {
    if (error instanceof Error && error.name === "AuthSessionMissingError") {
      return { status: "guest", client, user: null };
    }
    return { status: "error", client, user: null };
  }
}

import type { AppUserIdentity } from "@/providers/auth-provider";

export function resolveActiveHomeIdentity(
  mounted: boolean,
  identity: AppUserIdentity | null | undefined,
  sessionId: string | null | undefined,
): AppUserIdentity | null {
  return mounted && identity && identity.id === sessionId ? identity : null;
}

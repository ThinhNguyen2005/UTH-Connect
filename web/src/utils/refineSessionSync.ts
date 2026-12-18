import type { QueryClient } from "@tanstack/react-query";
import { getSessionEpoch, invalidateSessionCaches, syncSessionOwner } from "./sessionCacheCoordinator";

export function createRefineSessionSync(
  queryClient: Pick<QueryClient, "cancelQueries" | "clear" | "getMutationCache">,
  refresh: () => void,
  setBrowserUserId: (id: string | null) => void,
) {
  let previousUserId: string | null | undefined;
  let generation = 0;

  return {
    change(nextUserId: string | null) {
      const previous = previousUserId;
      previousUserId = nextUserId;
      setBrowserUserId(nextUserId);
      if (previous === undefined) {
        syncSessionOwner(nextUserId, nextUserId ? "user" : "guest", {
          initialHydration: true,
          broadcast: false,
        });
        return;
      }
      if (previous === nextUserId) return;

      const currentEpoch = getSessionEpoch();
      const preservedScope =
        nextUserId !== null && currentEpoch.userId === nextUserId
          ? currentEpoch.authScope
          : nextUserId
            ? "user"
            : "guest";

      const current = ++generation;
      invalidateSessionCaches(nextUserId ? "account-switch" : "logout", {
        nextUserId,
        nextScope: preservedScope,
        broadcast: previous !== null,
      });
      const cancelPromise = queryClient.cancelQueries();
      queryClient.clear();
      queryClient.getMutationCache?.().clear?.();

      void cancelPromise.then(() => {
        if (current !== generation) return;
        // Sweep a second time in case a non-cancellable query settled before clear completed.
        queryClient.clear();
        refresh();
      });
    },
    dispose() {
      generation++;
    },
  };
}

import type { QueryClient } from "@tanstack/react-query";

export function createRefineSessionSync(
  queryClient: QueryClient,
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
      if (previous === undefined || previous === nextUserId) return;

      const current = ++generation;
      const queryKeys = [["getUserIdentity"], ["usePermissions"], ["useCan"]];
      void Promise.all(queryKeys.map((queryKey) => queryClient.cancelQueries({ queryKey }))).then(() => {
        if (current !== generation) return;
        queryKeys.forEach((queryKey) => { void queryClient.resetQueries({ queryKey }); });
        refresh();
      });
    },
    dispose() { generation++; },
  };
}

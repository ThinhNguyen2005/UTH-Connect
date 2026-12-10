import { keys } from "@refinedev/core";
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
      const authKey = keys().auth().get();
      const accessKey = keys().access().get();
      void Promise.all([
        queryClient.cancelQueries({ queryKey: authKey }),
        queryClient.cancelQueries({ queryKey: accessKey }),
      ]).then(() => {
        if (current !== generation) return;
        void queryClient.resetQueries({ queryKey: authKey });
        void queryClient.resetQueries({ queryKey: accessKey });
        refresh();
      });
    },
    dispose() { generation++; },
  };
}

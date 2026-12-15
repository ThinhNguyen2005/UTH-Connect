import { supabaseBrowserClient } from "@/utils/supabase-client";
import { loadOperationsDashboardWithClient } from "./operationsDashboardCore";
import type { OperationsDashboardClient, OperationsDateRange } from "./operationsDashboardCore";

export type {
  OperationsCapacityEvent,
  OperationsCapacityResult,
  OperationsDashboardSnapshot,
  OperationsDateRange,
  OperationsMetricResult,
  OperationsPeriodMetric,
  OperationsQueue,
  OperationsQueueId,
  OperationsTimestampResult,
} from "./operationsDashboardCore";

export function loadOperationsDashboard(range: OperationsDateRange) {
  return loadOperationsDashboardWithClient(
    range,
    supabaseBrowserClient as unknown as OperationsDashboardClient,
  );
}

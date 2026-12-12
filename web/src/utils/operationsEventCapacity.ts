import type { OperationsCapacityEvent } from "@/utils/operationsDashboard";

export type EventCapacityState =
  | { kind: "finite"; registered: number; capacity: number; occupancyPercent: number; remainingPlaces: number }
  | { kind: "unlimited"; registered: number | null }
  | { kind: "unknown"; registered: number | null };

function isCount(value: number | null): value is number {
  return typeof value === "number" && Number.isSafeInteger(value) && value >= 0;
}

export function getEventCapacityState(event: OperationsCapacityEvent): EventCapacityState {
  const registered = isCount(event.registered) ? event.registered : null;
  const capacity = isCount(event.capacity) ? event.capacity : null;
  if (capacity === null) return { kind: "unknown", registered };
  if (capacity === 0) return { kind: "unlimited", registered };
  if (registered === null) return { kind: "unknown", registered };

  return {
    kind: "finite",
    registered,
    capacity,
    occupancyPercent: (registered / capacity) * 100,
    remainingPlaces: capacity - registered,
  };
}

export function rankEventCapacities(events: OperationsCapacityEvent[]): OperationsCapacityEvent[] {
  return events
    .map((event, index) => ({ event, index, state: getEventCapacityState(event) }))
    .sort((left, right) => {
      const leftFinite = left.state.kind === "finite";
      const rightFinite = right.state.kind === "finite";
      if (leftFinite !== rightFinite) return leftFinite ? -1 : 1;

      if (left.state.kind === "finite" && right.state.kind === "finite") {
        const occupancyDifference = right.state.occupancyPercent - left.state.occupancyPercent;
        if (occupancyDifference !== 0) return occupancyDifference;
      }

      const startDifference = left.event.startAt.localeCompare(right.event.startAt);
      return startDifference || left.index - right.index;
    })
    .map(({ event }) => event);
}

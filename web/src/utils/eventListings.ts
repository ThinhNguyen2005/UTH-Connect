import type { SupabaseClient } from "@supabase/supabase-js";
import type { EventCampus, EventListData, EventListItem } from "@/types/events";

export function normalizeEventCampus(value: unknown): EventCampus {
  return value === "CS1" || value === "CS2" || value === "CS3" ? value : "ALL";
}

export async function fetchEventListings(
  client: Pick<SupabaseClient, "from">,
  userId: string | null,
  campus: EventCampus,
  nowIso = new Date().toISOString(),
): Promise<EventListData> {
  let query = client.from("events")
    .select("id, title, description, campus, location, start_at, banner_url, points, current_registered, max_participants")
    .eq("status", "PUBLISHED")
    .gt("start_at", nowIso)
    .or(`registration_deadline.is.null,registration_deadline.gt.${nowIso}`)
    .order("start_at", { ascending: true });
  if (campus !== "ALL") query = query.eq("campus", campus);
  const { data: events, error } = await query.returns<EventListItem[]>();
  if (error) throw error;

  let registeredEventIds: string[] = [];
  if (userId) {
    const { data: registrations, error: registrationError } = await client.from("registrations")
      .select("event_id")
      .eq("user_id", userId)
      .eq("status", "REGISTERED")
      .returns<{ event_id: string }[]>();
    if (registrationError) throw registrationError;
    registeredEventIds = (registrations ?? []).map(row => row.event_id);
  }
  return { events: events ?? [], registeredEventIds };
}

import type { SupabaseClient } from "@supabase/supabase-js";
import type { HomeData } from "@/types/home";

export function emptyHomeData(): HomeData {
  return {
    stats: { eventsCount: 0, notificationsCount: 0, housingCount: 0 },
    notifications: [], events: [], housing: [], hasError: false,
  };
}

export async function fetchHomeData(client: Pick<SupabaseClient, "from">): Promise<HomeData> {
  const nowIso = new Date().toISOString();
  const [eventCount, notificationCount, housingCount, notifications, events, housing] = await Promise.all([
    client.from("events").select("*", { count: "exact", head: true })
      .eq("status", "PUBLISHED").gt("start_at", nowIso),
    client.from("notifications").select("*", { count: "exact", head: true })
      .is("user_id", null).is("recipient_id", null),
    client.from("housing_posts").select("*", { count: "exact", head: true }).eq("status", "OPEN"),
    client.from("notifications").select("id, title, category, published_at, is_pinned")
      .is("user_id", null).is("recipient_id", null)
      .order("is_pinned", { ascending: false }).order("published_at", { ascending: false })
      .limit(4).returns<HomeData["notifications"]>(),
    client.from("events").select("id, title, campus, location, start_at, points, banner_url")
      .eq("status", "PUBLISHED").gt("start_at", nowIso).order("start_at", { ascending: true })
      .limit(3).returns<HomeData["events"]>(),
    client.from("housing_posts").select("id, title, monthly_rent_vnd, campus, type")
      .eq("status", "OPEN").order("created_at", { ascending: false })
      .limit(3).returns<HomeData["housing"]>(),
  ]);
  return {
    stats: {
      eventsCount: eventCount.error ? 0 : eventCount.count ?? 0,
      notificationsCount: notificationCount.error ? 0 : notificationCount.count ?? 0,
      housingCount: housingCount.error ? 0 : housingCount.count ?? 0,
    },
    notifications: notifications.error ? [] : notifications.data ?? [],
    events: events.error ? [] : events.data ?? [],
    housing: housing.error ? [] : housing.data ?? [],
    hasError: [eventCount, notificationCount, housingCount, notifications, events, housing].some(result => Boolean(result.error)),
  };
}

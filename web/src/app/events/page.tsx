import EventsList from "@/components/events/EventsList";
import { createClient } from "@/utils/supabase-server";
import { fetchEventListings, normalizeEventCampus } from "@/utils/eventListings";
import type { EventListData } from "@/types/events";

export const dynamic = "force-dynamic";

export default async function EventsListPage({ searchParams }: {
  searchParams?: { campus?: string | string[] };
}) {
  const campus = normalizeEventCampus(searchParams?.campus);
  let data: EventListData = { events: [], registeredEventIds: [] };
  let error: string | null = null;
  let userId: string | null = null;
  try {
    const client = createClient();
    const { data: { user }, error: authError } = await client.auth.getUser();
    if (authError && authError.name !== "AuthSessionMissingError") throw authError;
    userId = user?.id ?? null;
    data = await fetchEventListings(client, userId, campus);
  } catch {
    error = "Không tải được danh sách sự kiện. Vui lòng thử lại.";
  }
  return <EventsList initialData={data} initialError={error} initialUserId={userId} selectedCampus={campus} />;
}

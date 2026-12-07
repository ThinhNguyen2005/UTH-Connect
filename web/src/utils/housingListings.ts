import type { SupabaseClient } from "@supabase/supabase-js";
import type { HousingCampus, HousingPostListItem } from "@/types/housing";

export function normalizeHousingCampus(value: unknown): HousingCampus {
  return value === "CS1_QUANG_TRUNG" || value === "CS2_THU_DUC" || value === "CS3_TO_KY"
    ? value
    : "ALL";
}

export async function fetchHousingListings(
  client: Pick<SupabaseClient, "from">,
  campus: HousingCampus = "ALL",
): Promise<HousingPostListItem[]> {
  let query = client.from("housing_posts")
    .select("*, profiles:author_id(display_name, email)")
    .eq("status", "OPEN")
    .order("created_at", { ascending: false });
  if (campus !== "ALL") {
    query = query.or(`campus.eq.${campus},campus.eq.${campus.split("_")[0]}`);
  }
  const { data, error } = await query.returns<HousingPostListItem[]>();
  if (error) throw error;
  return data ?? [];
}

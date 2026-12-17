import HousingListings, { type HousingPostListItem } from "@/components/housing/HousingListings";
import { getServerAuthContext } from "@/utils/supabase-server";

export const dynamic = "force-dynamic";

const BASE_HOUSING_COLUMNS =
  "id,title,type,campus,monthly_rent_vnd,area_m2,available_slots,utilities_included,address_label,images";
const HOUSING_COLUMNS_WITH_ROAD_DISTANCE = `${BASE_HOUSING_COLUMNS},road_distance_m`;

function isMissingRoadDistanceColumnError(
  error: { code?: string | null; message?: string | null; details?: string | null } | null
): boolean {
  if (!error) return false;
  const text = `${error.message ?? ""} ${error.details ?? ""}`.toLowerCase();
  if (!text.includes("road_distance_m")) return false;
  return (
    error.code === "42703" ||
    error.code === "PGRST204" ||
    text.includes("does not exist") ||
    text.includes("schema cache")
  );
}

export default async function HousingPostsPage() {
  const auth = await getServerAuthContext();
  if (auth.status === "error") {
    return <HousingListings initialPosts={[]} initialError initialUserId={null} />;
  }

  if (auth.status === "guest") {
    return <main className="mx-auto max-w-xl p-8"><p>Vui lòng đăng nhập để xem nội dung này.</p><a className="text-blue-700 underline" href="/login">Đăng nhập</a></main>;
  }

  const queryHousing = (columns: string) =>
    auth.client
      .from("housing_posts")
      .select(columns)
      .eq("status", "OPEN")
      .order("created_at", { ascending: false })
      .returns<HousingPostListItem[]>();

  let { data, error } = await queryHousing(HOUSING_COLUMNS_WITH_ROAD_DISTANCE);
  if (isMissingRoadDistanceColumnError(error)) {
    ({ data, error } = await queryHousing(BASE_HOUSING_COLUMNS));
  }

  return <HousingListings initialPosts={data ?? []} initialError={Boolean(error)} initialUserId={auth.user?.id ?? null} />;
}

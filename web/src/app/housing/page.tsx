import HousingListings, { type HousingPostListItem } from "@/components/housing/HousingListings";
import { getServerAuthContext } from "@/utils/supabase-server";

export const dynamic = "force-dynamic";

export default async function HousingPostsPage() {
  const auth = await getServerAuthContext();
  if (auth.status === "error") {
    return <HousingListings initialPosts={[]} initialError initialUserId={null} />;
  }

  const { data, error } = await auth.client
    .from("housing_posts")
    .select("id,title,type,campus,monthly_rent_vnd,area_m2,available_slots,utilities_included,address_label,images")
    .eq("status", "OPEN")
    .order("created_at", { ascending: false })
    .returns<HousingPostListItem[]>();

  return <HousingListings initialPosts={data ?? []} initialError={Boolean(error)} initialUserId={auth.user?.id ?? null} />;
}

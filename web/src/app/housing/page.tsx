import HousingListings, { type HousingPostListItem } from "@/components/housing/HousingListings";
import { getServerAuthContext } from "@/utils/supabase-server";

export const dynamic = "force-dynamic";

export default async function HousingPostsPage() {
  const auth = await getServerAuthContext();
  if (auth.status === "error") {
    return <HousingListings initialPosts={[]} initialError initialUserId={null} />;
  }

  if (auth.status === "guest") {
    return <main className="mx-auto max-w-xl p-8"><p>Vui lòng đăng nhập để xem nội dung này.</p><a className="text-blue-700 underline" href="/login">Đăng nhập</a></main>;
  }

  const { data, error } = await auth.client
    .from("housing_posts")
    .select("id,title,type,campus,monthly_rent_vnd,area_m2,available_slots,utilities_included,address_label,road_distance_m,images")
    .eq("status", "OPEN")
    .order("created_at", { ascending: false })
    .returns<HousingPostListItem[]>();

  return <HousingListings initialPosts={data ?? []} initialError={Boolean(error)} initialUserId={auth.user?.id ?? null} />;
}

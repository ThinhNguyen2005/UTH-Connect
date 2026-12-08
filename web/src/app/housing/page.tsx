import HousingListings from "@/components/housing/HousingListings";
import { createClient } from "@/utils/supabase-server";
import { fetchHousingListings, normalizeHousingCampus } from "@/utils/housingListings";
import type { HousingPostListItem } from "@/types/housing";

export const dynamic = "force-dynamic";

export default async function HousingPostsPage({ searchParams }: {
  searchParams?: { campus?: string | string[] };
}) {
  const campus = normalizeHousingCampus(searchParams?.campus);
  let posts: HousingPostListItem[] = [];
  let error: string | null = null;
  let userId: string | null = null;
  try {
    const client = createClient();
    const { data: { user }, error: authError } = await client.auth.getUser();
    if (authError && authError.name !== "AuthSessionMissingError") throw authError;
    userId = user?.id ?? null;
    posts = await fetchHousingListings(client, campus);
  } catch {
    error = "Không tải được tin trọ. Vui lòng tải lại trang.";
  }
  return <HousingListings initialPosts={posts} initialError={error} initialUserId={userId} selectedCampus={campus} />;
}
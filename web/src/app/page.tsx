import PortalHome from "@/components/home/PortalHome";
import { createClient } from "@/utils/supabase-server";
import { emptyHomeData, fetchHomeData } from "@/utils/homeData";

export const dynamic = "force-dynamic";

export default async function PortalHomePage() {
  let data = emptyHomeData();
  let userId: string | null = null;
  try {
    const client = createClient();
    const { data: { user } } = await client.auth.getUser();
    userId = user?.id ?? null;
    data = await fetchHomeData(client);
  } catch {
    data.hasError = true;
  }
  return <PortalHome initialData={data} initialUserId={userId} />;
}
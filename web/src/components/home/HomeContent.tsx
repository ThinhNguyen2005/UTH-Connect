import PortalHome from "@/components/home/PortalHome";
import { createClient } from "@/utils/supabase-server";
import { emptyHomeData, fetchHomeData } from "@/utils/homeData";


export default async function HomeContent() {
  let data = emptyHomeData();
  let userId: string | null = null;
  try {
    const client = createClient();
    const { data: { user }, error: authError } = await client.auth.getUser();
    if (authError && authError.name !== "AuthSessionMissingError") throw authError;
    userId = user?.id ?? null;
    data = await fetchHomeData(client);
  } catch {
    data.hasError = true;
  }
  return <PortalHome initialData={data} initialUserId={userId} />;
}
import LostFoundMarket from "@/components/lost-found/LostFoundMarket";
import { fetchLostFoundPage } from "@/features/lost-found/queries";
import { getServerAuthContext } from "@/utils/supabase-server";
import { redirect } from "next/navigation";

export const dynamic = "force-dynamic";

export default async function LostFoundPage({ searchParams }: { searchParams?: { item?: string } }) {
  if (searchParams?.item && /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(searchParams.item)) {
    redirect(`/lost-found/${searchParams.item}`);
  }
  const auth = await getServerAuthContext();
  if (auth.status !== "authenticated") {
    return <LostFoundMarket initialItems={[]} initialTotal={0} initialUserId={null} initialError={auth.status === "error"} />;
  }

  try {
    const result = await fetchLostFoundPage(auth.client, { page: 0, userId: auth.user.id, filters: { status: "OPEN" }, includeDescription: false });
    return <LostFoundMarket initialItems={result.items} initialTotal={result.total} initialUserId={auth.user.id} />;
  } catch {
    return <LostFoundMarket initialItems={[]} initialTotal={0} initialUserId={auth.user.id} initialError />;
  }
}

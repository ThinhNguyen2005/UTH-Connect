import LostFoundDetail from "@/components/lost-found/LostFoundDetail";
import { fetchLostFoundItem } from "@/features/lost-found/queries";
import { getServerAuthContext } from "@/utils/supabase-server";
import { notFound } from "next/navigation";

export const dynamic = "force-dynamic";

export default async function LostFoundDetailPage({ params }: { params: { id: string } }) {
  const auth = await getServerAuthContext();
  if (auth.status !== "authenticated") return <main className="mx-auto max-w-xl p-8"><p>Vui lòng đăng nhập để xem tin đồ thất lạc.</p><a className="text-blue-700 underline" href={`/login?redirect=${encodeURIComponent(`/lost-found/${params.id}`)}`}>Đăng nhập</a></main>;
  if (!/^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(params.id)) notFound();
  let item = null;
  try { item = await fetchLostFoundItem(auth.client, params.id); } catch { return <LostFoundDetail item={null} userId={auth.user.id} initialError />; }
  if (!item) notFound();
  return <LostFoundDetail item={item} userId={auth.user.id} initialError={false}/>;
}

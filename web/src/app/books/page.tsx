import BookMarket from "@/components/books/BookMarket";
import type { BookListingSummary } from "@/types/books";
import { getServerAuthContext } from "@/utils/supabase-server";

export const dynamic = "force-dynamic";

export default async function BooksPage() {
  const auth = await getServerAuthContext();
  if (auth.status === "error") return <BookMarket initialListings={[]} initialError initialUserId={null} />;

  if (auth.status === "guest") {
    return <main className="mx-auto max-w-xl p-8"><p>Vui lòng đăng nhập để xem nội dung này.</p><a className="text-blue-700 underline" href="/login">Đăng nhập</a></main>;
  }

  const { data, error } = await auth.client
    .from("book_listings")
    .select("id,owner_user_id,title,subject,condition,deal_type,price_vnd,description,seller_name,image_path,status,created_at")
    .order("created_at", { ascending: false })
    .returns<BookListingSummary[]>();

  return <BookMarket initialListings={data ?? []} initialError={Boolean(error)} initialUserId={auth.user?.id ?? null} />;
}

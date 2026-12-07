import BookMarket from "@/components/books/BookMarket";
import { createClient } from "@/utils/supabase-server";
import { fetchBookListings } from "@/utils/bookListings";
import type { BookListingItem } from "@/types/books";

export type { BookListingItem } from "@/types/books";

// Cookies and RLS apply to each request; never share a user's response through a route cache.
export const dynamic = "force-dynamic";

export default async function BookMarketPage() {
  let listings: BookListingItem[] = [];
  let error: string | null = null;
  let userId: string | null = null;
  try {
    const client = createClient();
    const { data: { user } } = await client.auth.getUser();
    userId = user?.id ?? null;
    listings = await fetchBookListings(client);
  } catch {
    error = "Không thể tải danh sách sách giáo trình. Vui lòng thử lại.";
  }
  return <BookMarket initialListings={listings} initialError={error} initialUserId={userId} />;
}
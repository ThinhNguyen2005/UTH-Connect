import type { SupabaseClient } from "@supabase/supabase-js";
import type { BookListItem } from "@/types/books";

export async function fetchBookListings(client: Pick<SupabaseClient, "from">): Promise<BookListItem[]> {
  const { data, error } = await client
    .from("book_listings")
    .select("id, owner_user_id, title, subject, condition, deal_type, price_vnd, description, seller_name, image_path, status, created_at")
    .order("created_at", { ascending: false })
    .returns<BookListItem[]>();
  if (error) throw error;
  return data ?? [];
}

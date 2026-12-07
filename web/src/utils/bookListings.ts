import type { SupabaseClient } from "@supabase/supabase-js";
import type { BookListingItem } from "@/types/books";

export async function fetchBookListings(client: Pick<SupabaseClient, "from">): Promise<BookListingItem[]> {
  const { data, error } = await client
    .from("book_listings")
    .select("*, profiles:owner_user_id(display_name, email, student_id)")
    .order("created_at", { ascending: false })
    .returns<BookListingItem[]>();
  if (error) throw error;
  return data ?? [];
}

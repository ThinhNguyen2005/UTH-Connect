import BookMarket from "@/components/books/BookMarket";
import { BOOK_LIST_COLUMNS, BOOK_MARKET_PAGE_SIZE } from "@/features/books/queries";
import type { BookListingSummary } from "@/types/books";
import { getServerAuthContext } from "@/utils/supabase-server";

export const dynamic = "force-dynamic";

export default async function BooksPage() {
  const auth = await getServerAuthContext();
  if (auth.status === "error") {
    return (
      <BookMarket
        initialListings={[]}
        initialTotalCount={0}
        initialError
        initialUserId={null}
      />
    );
  }

  if (auth.status === "guest") {
    return (
      <main className="mx-auto max-w-xl p-8">
        <p>Vui lòng đăng nhập để xem nội dung này.</p>
        <a className="text-blue-700 underline" href="/login">
          Đăng nhập
        </a>
      </main>
    );
  }

  const { data, error, count } = await auth.client
    .from("book_listings")
    .select(BOOK_LIST_COLUMNS, { count: "exact" })
    .eq("status", "AVAILABLE")
    .order("created_at", { ascending: false })
    .order("id", { ascending: true })
    .range(0, BOOK_MARKET_PAGE_SIZE - 1)
    .returns<BookListingSummary[]>();

  return (
    <BookMarket
      initialListings={data ?? []}
      initialTotalCount={typeof count === "number" ? count : (data?.length ?? 0)}
      initialError={Boolean(error)}
      initialUserId={auth.user?.id ?? null}
    />
  );
}

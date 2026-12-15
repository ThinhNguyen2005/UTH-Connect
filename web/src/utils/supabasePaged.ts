export interface PagedFetchResult<T> {
  data: T[] | null;
  error: unknown;
}

export type PageFetcher<T> = (
  from: number,
  to: number
) => Promise<PagedFetchResult<T>>;

export const DEFAULT_PAGE_SIZE = 1000;

export async function fetchAllRows<T>(
  fetchPage: PageFetcher<T>,
  pageSize: number = DEFAULT_PAGE_SIZE
): Promise<{ data: T[]; error: unknown | null }> {
  const rows: T[] = [];
  let from = 0;

  while (true) {
    const { data, error } = await fetchPage(from, from + pageSize - 1);
    if (error) return { data: rows, error };

    const page = data ?? [];
    // Trang ngắn chưa chắc là trang cuối: PostgREST có thể trả ít hơn range
    // khi max-rows của server nhỏ hơn pageSize, nên chỉ dừng ở trang rỗng và
    // tiến offset theo số dòng thực nhận để không bỏ sót dữ liệu.
    if (page.length === 0) return { data: rows, error: null };

    rows.push(...page);
    from += page.length;
  }
}

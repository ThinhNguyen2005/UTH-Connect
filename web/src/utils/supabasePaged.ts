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
    rows.push(...page);
    if (page.length < pageSize) return { data: rows, error: null };

    from += pageSize;
  }
}

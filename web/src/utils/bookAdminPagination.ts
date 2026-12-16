export function getBookPageRange(page: number, pageSize: number) {
  return { from: page * pageSize, to: (page + 1) * pageSize - 1 };
}

export function isBookRangeNotSatisfiableError(
  error: { code?: string | null; status?: number | null } | null | undefined,
  status?: number | null,
): boolean {
  return error?.code === "PGRST103" || error?.status === 416 || status === 416;
}

export function getAdjustedBookPage(
  page: number,
  pageSize: number,
  count: number | null | undefined,
): number | null {
  if (page <= 0 || typeof count !== "number") return null;
  if (count === 0) return 0;
  if (page * pageSize >= count) {
    return Math.max(0, Math.ceil(count / pageSize) - 1);
  }
  return null;
}

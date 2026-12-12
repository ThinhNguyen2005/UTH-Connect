export function paginateIncidents<T>(items: T[], page: number, pageSize: number) {
  const pageCount = Math.max(1, Math.ceil(items.length / pageSize));
  const currentPage = Math.max(1, Math.min(page, pageCount));
  return { pageCount, currentPage, items: items.slice((currentPage - 1) * pageSize, currentPage * pageSize) };
}

export async function acceptSelectedIncidents<T extends { id: string; code: string; status: string; row_version: number }>(
  items: T[],
  selected: string[],
  transition: (item: T) => PromiseLike<{ error: unknown }>
) {
  const targets = items.filter((item) => selected.includes(item.id) && item.status === "SUBMITTED");
  const failed: string[] = [];
  let succeeded = 0;
  for (const item of targets) {
    try {
      const { error } = await transition(item);
      if (error) failed.push(item.code); else succeeded++;
    } catch {
      failed.push(item.code);
    }
  }
  return { succeeded, failed };
}

export function getBookPageRange(page: number, pageSize: number) {
  return { from: page * pageSize, to: (page + 1) * pageSize - 1 };
}

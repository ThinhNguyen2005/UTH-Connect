export async function acceptSelectedIncidents<T extends { id: string; code: string; status: string; row_version: number }>(
  items: T[],
  selected: string[],
  transition: (item: T) => PromiseLike<{ error: unknown }>,
  excludeId?: string
) {
  const targets = items.filter((item) => selected.includes(item.id) && item.status === "SUBMITTED" && item.id !== excludeId);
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

export function isEligibleDuplicateOriginal(item: { status: string }): boolean {
  return item.status !== "DUPLICATE";
}

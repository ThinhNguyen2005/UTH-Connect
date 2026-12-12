// This is a review hint, not proof that a contact is reachable.
export function needsContactReview(contact: string): boolean {
  const value = contact.trim();
  if (/^https:\/\/zalo\.me\/\S+$/i.test(value)) return false;
  return !/^(?:0\d{9}|\+84\d{9})$/.test(value.replace(/[\s.()-]/g, ""));
}

type BookStatus = "AVAILABLE" | "SOLD";
type BookSummary = { status: BookStatus; is_hidden?: boolean; deal_type: string };
export type AdminBookStatusFilter = "ALL" | BookStatus | "HIDDEN";

export function bookMatchesStatus(item: BookSummary, filter: AdminBookStatusFilter): boolean {
  if (filter === "ALL") return true;
  if (filter === "HIDDEN") return Boolean(item.is_hidden);
  return !item.is_hidden && item.status === filter;
}

export function getBookStats(items: BookSummary[]) {
  return {
    total: items.length,
    available: items.filter((item) => bookMatchesStatus(item, "AVAILABLE")).length,
    sold: items.filter((item) => bookMatchesStatus(item, "SOLD")).length,
    exchange: items.filter((item) => item.deal_type === "EXCHANGE").length,
  };
}

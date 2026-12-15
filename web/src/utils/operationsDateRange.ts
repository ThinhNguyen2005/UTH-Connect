import type { OperationsDateRange } from "@/utils/operationsDashboard";

const BUSINESS_TIME_ZONE = "Asia/Ho_Chi_Minh";

export function getBusinessCalendarDate(now: Date = new Date()): string {
  const parts = new Intl.DateTimeFormat("en-US", {
    timeZone: BUSINESS_TIME_ZONE,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).formatToParts(now);
  const values = Object.fromEntries(parts.map((part) => [part.type, part.value]));
  return `${values.year}-${values.month}-${values.day}`;
}

export function shiftCalendarDate(value: string, amount: number): string {
  const [year, month, day] = value.split("-").map(Number);
  const shifted = new Date(Date.UTC(year, month - 1, day));
  shifted.setUTCDate(shifted.getUTCDate() + amount);
  return shifted.toISOString().slice(0, 10);
}

export function operationsRangeForDays(days: number, now: Date = new Date()): OperationsDateRange {
  if (!Number.isInteger(days) || days < 1) throw new RangeError("Day count must be a positive integer.");
  const to = getBusinessCalendarDate(now);
  return { from: shiftCalendarDate(to, 1 - days), to };
}

export function isValidOperationsDateRange(from: string, to: string): boolean {
  const validDate = (value: string) => {
    if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return false;
    const [year, month, day] = value.split("-").map(Number);
    const parsed = new Date(Date.UTC(year, month - 1, day));
    return parsed.getUTCFullYear() === year && parsed.getUTCMonth() === month - 1 && parsed.getUTCDate() === day;
  };
  return validDate(from) && validDate(to) && from <= to;
}

export function formatBusinessTimestamp(value: string): string | null {
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return null;
  return new Intl.DateTimeFormat("vi-VN", {
    dateStyle: "medium",
    timeStyle: "short",
    timeZone: BUSINESS_TIME_ZONE,
  }).format(date);
}

import type { SupabaseClient } from "npm:@supabase/supabase-js@2";
import { isMissingLostFoundVisibilityColumn, type Intent, type Topic } from "./search.ts";

const PAGE_SIZE = 50;
const MAX_PAGES = 3;
const HOUSING_COLUMNS = "id,status,type,campus,title,address_label,monthly_rent_vnd,available_slots,amenities,created_at";
const EVENT_COLUMNS = "id,status,title,location,campus,start_at,end_at,registration_deadline,max_participants,current_registered,category";
const BOOK_COLUMNS = "id,status,title,subject,condition,deal_type,price_vnd,created_at";
const LOST_FOUND_COLUMNS = "id,title,description,kind,category,location,is_resolved,is_hidden,created_at";

function dayAfter(day: string): string {
  const value = new Date(`${day}T00:00:00.000Z`);
  value.setUTCDate(value.getUTCDate() + 1);
  return `${value.toISOString().slice(0, 10)}T00:00:00+07:00`;
}

export interface QueryResult {
  rows: Record<string, unknown>[];
  incomplete: boolean;
}

type QueryClient = Pick<SupabaseClient, "from">;

function buildPage(client: QueryClient, intent: Intent, now: number, offset: number, signal: AbortSignal, preferSoft = false, legacyLostFound = false) {
  if (intent.topic === "LOST_FOUND_SEARCH") {
    const columns = legacyLostFound ? LOST_FOUND_COLUMNS.replace(",is_hidden", "") : LOST_FOUND_COLUMNS;
    let query = client.from("lost_found_items").select(columns)
      .eq("is_resolved", false).order("created_at", { ascending: false }).order("id", { ascending: true });
    if (!legacyLostFound) query = query.eq("is_hidden", false);
    if (intent.hard.includes("kind") && typeof intent.filters.kind === "string") query = query.eq("kind", intent.filters.kind);
    if (intent.hard.includes("category") && typeof intent.filters.category === "string") query = query.eq("category", intent.filters.category);
    return query.range(offset, offset + PAGE_SIZE - 1).abortSignal(signal);
  }
  if (intent.topic === "HOUSING_SEARCH") {
    let query = client.from("housing_posts").select(HOUSING_COLUMNS)
      .eq("status", "OPEN").gt("available_slots", 0)
      .in("type", ["ROOM_FOR_RENT", "LOOKING_FOR_ROOMMATE"])
      .order("created_at", { ascending: false }).order("id", { ascending: true });
    const f = intent.filters;
    if (intent.hard.includes("campus") && typeof f.campus === "string") query = query.eq("campus", f.campus);
    else if (preferSoft && intent.soft.includes("campus") && typeof f.campus === "string") query = query.eq("campus", f.campus);
    if (intent.hard.includes("type") && typeof f.type === "string") query = query.eq("type", f.type);
    if (intent.hard.includes("minRentVnd") && typeof f.minRentVnd === "number") query = f.minRentInclusive === false
      ? query.gt("monthly_rent_vnd", f.minRentVnd) : query.gte("monthly_rent_vnd", f.minRentVnd);
    if (intent.hard.includes("maxRentVnd") && typeof f.maxRentVnd === "number") query = f.maxRentInclusive === false
      ? query.lt("monthly_rent_vnd", f.maxRentVnd) : query.lte("monthly_rent_vnd", f.maxRentVnd);
    if (intent.hard.includes("minSlots") && typeof f.minSlots === "number") query = query.gte("available_slots", f.minSlots);
    return query.range(offset, offset + PAGE_SIZE - 1).abortSignal(signal);
  }
  if (intent.topic === "EVENT_SEARCH") {
    let query = client.from("events").select(EVENT_COLUMNS)
      .in("status", ["PUBLISHED", "HAPPENING"]).gt("end_at", new Date(now).toISOString())
      .order("start_at", { ascending: true }).order("id", { ascending: true });
    const f = intent.filters;
    if (intent.hard.includes("fromDate") && typeof f.fromDate === "string") query = query.gte("start_at", `${f.fromDate}T00:00:00+07:00`);
    if (intent.hard.includes("toDate") && typeof f.toDate === "string") query = query.lt("start_at", dayAfter(f.toDate));
    if (preferSoft && !intent.hard.includes("fromDate") && intent.soft.includes("fromDate") && typeof f.fromDate === "string") query = query.gte("start_at", `${f.fromDate}T00:00:00+07:00`);
    if (preferSoft && !intent.hard.includes("toDate") && intent.soft.includes("toDate") && typeof f.toDate === "string") query = query.lt("start_at", dayAfter(f.toDate));
    return query.range(offset, offset + PAGE_SIZE - 1).abortSignal(signal);
  }
  let query = client.from("book_listings").select(BOOK_COLUMNS)
    .eq("status", "AVAILABLE")
    .order("created_at", { ascending: false }).order("id", { ascending: true });
  const f = intent.filters;
  if (intent.hard.includes("minPriceVnd") && typeof f.minPriceVnd === "number") query = f.minPriceInclusive === false
    ? query.gt("price_vnd", f.minPriceVnd) : query.gte("price_vnd", f.minPriceVnd);
  if (intent.hard.includes("maxPriceVnd") && typeof f.maxPriceVnd === "number") query = f.maxPriceInclusive === false
    ? query.lt("price_vnd", f.maxPriceVnd) : query.lte("price_vnd", f.maxPriceVnd);
  if (intent.hard.includes("dealType") && typeof f.dealType === "string") query = query.eq("deal_type", f.dealType);
  else if (preferSoft && intent.soft.includes("dealType") && typeof f.dealType === "string") query = query.eq("deal_type", f.dealType);
  if (intent.hard.includes("condition") && typeof f.condition === "string") query = query.eq("condition", f.condition);
  else if (preferSoft && intent.soft.includes("condition") && typeof f.condition === "string") query = query.eq("condition", f.condition);
  return query.range(offset, offset + PAGE_SIZE - 1).abortSignal(signal);
}

function validProjection(topic: Topic, row: unknown): row is Record<string, unknown> {
  if (!row || typeof row !== "object" || Array.isArray(row)) return false;
  const value = row as Record<string, unknown>;
  if (topic === "HOUSING_SEARCH") {
    return value.status === "OPEN" && value.type !== "LOOKING_FOR_ROOM"
      && Number.isSafeInteger(value.available_slots) && (value.available_slots as number) > 0;
  }
  if (topic === "EVENT_SEARCH") {
    return (value.status === "PUBLISHED" || value.status === "HAPPENING")
      && typeof value.end_at === "string" && Number.isFinite(Date.parse(value.end_at));
  }
  if (topic === "LOST_FOUND_SEARCH") return value.is_resolved === false && ["LOST", "FOUND"].includes(String(value.kind));
  return value.status === "AVAILABLE";
}

export async function searchRows(client: QueryClient, intent: Intent, now: number, signal: AbortSignal): Promise<QueryResult> {
  const rows: Record<string, unknown>[] = [];
  const hasPushdownPreference = (intent.topic === "HOUSING_SEARCH" && intent.soft.includes("campus"))
    || (intent.topic === "EVENT_SEARCH" && ["fromDate", "toDate"].some((key) => intent.soft.includes(key)))
    || (intent.topic === "BOOK_SEARCH" && intent.soft.includes("condition"));
  let pages = 0;
  let incomplete = false;
  const seen = new Set<string>();
  const readPage = async (offset: number, preferSoft: boolean): Promise<number> => {
    let { data, error } = await buildPage(client, intent, now, offset, signal, preferSoft);
    if (intent.topic === "LOST_FOUND_SEARCH" && isMissingLostFoundVisibilityColumn(error)) {
      ({ data, error } = await buildPage(client, intent, now, offset, signal, preferSoft, true));
    }
    if (error || !Array.isArray(data)) throw new Error("SEARCH_QUERY_FAILED");
    const values: unknown[] = data;
    for (const row of values) {
      if (!validProjection(intent.topic, row)) continue;
      const id = String((row as Record<string, unknown>).id ?? "");
      if (seen.has(id)) continue;
      seen.add(id);
      rows.push(row as Record<string, unknown>);
    }
    pages += 1;
    return values.length;
  };

  // Fetch exact soft matches from PostgreSQL first so early unrelated rows cannot hide them.
  if (hasPushdownPreference) {
    for (let page = 0; page < MAX_PAGES; page += 1) {
      const count = await readPage(page * PAGE_SIZE, true);
      if (count < PAGE_SIZE) break;
      if (page === MAX_PAGES - 1) incomplete = true;
    }
  }

  // Preserve soft semantics by using any remaining page budget for broader alternatives.
  const broadPageBudget = MAX_PAGES - pages;
  if (hasPushdownPreference && broadPageBudget === 0) incomplete = true;
  for (let page = 0; page < broadPageBudget; page += 1) {
    const count = await readPage(page * PAGE_SIZE, false);
    if (count < PAGE_SIZE) { incomplete = false; break; }
    if (page === broadPageBudget - 1) incomplete = true;
  }
  return { rows, incomplete };
}

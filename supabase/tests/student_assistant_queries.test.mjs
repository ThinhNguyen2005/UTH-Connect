import assert from "node:assert/strict";
import test from "node:test";
import { searchRows } from "../functions/student-assistant/queries.ts";
import { parseIntent, search } from "../functions/student-assistant/search.ts";

const now = Date.parse("2026-12-14T04:00:00Z");
const uuid = (n) => `00000000-0000-4000-8000-${String(n).padStart(12, "0")}`;
const room = (n, campus) => ({
  id: uuid(n), status: "OPEN", type: "ROOM_FOR_RENT", campus, title: `Phòng ${n}`,
  address_label: "Võ Oanh", monthly_rent_vnd: 1_800_000, available_slots: 1,
  amenities: [], created_at: `2026-12-${String(14 - Math.floor((n - 1) / 50)).padStart(2, "0")}T00:00:00Z`,
});

function queryClient(data) {
  const calls = [];
  return {
    calls,
    client: {
      from(table) {
        const call = { table, filters: [], ranges: [] };
        calls.push(call);
        let offset = 0;
        let end = 49;
        const query = {
          select() { return query; },
          eq(column, value) { call.filters.push(["eq", column, value]); return query; },
          in(column, values) { call.filters.push(["in", column, values]); return query; },
          gt(column, value) { call.filters.push(["gt", column, value]); return query; },
          gte(column, value) { call.filters.push(["gte", column, value]); return query; },
          lt(column, value) { call.filters.push(["lt", column, value]); return query; },
          lte(column, value) { call.filters.push(["lte", column, value]); return query; },
          order() { return query; },
          range(from, to) { offset = from; end = to; call.ranges.push([from, to]); return query; },
          abortSignal() {
            const rows = (data[table] ?? []).filter((row) => call.filters.every(([op, column, value]) => {
              if (op === "eq") return row[column] === value;
              if (op === "in") return value.includes(row[column]);
              const current = row[column];
              if (op === "gt") return current > value;
              if (op === "gte") return current >= value;
              if (op === "lt") return current < value;
              return current <= value;
            }));
            return Promise.resolve({ data: rows.slice(offset, end + 1), error: null });
          },
        };
        return query;
      },
    },
  };
}

test("soft campus match beyond the broad 150-row window is pushed down without dropping alternatives", async () => {
  const intent = parseIntent("Tìm phòng trọ ưu tiên gần CS2", now);
  assert.ok(intent);
  assert.deepEqual(intent.hard, []);
  assert.ok(intent.soft.includes("campus"));
  const data = { housing_posts: [...Array.from({ length: 150 }, (_, i) => room(i + 1, "CS1_QUANG_TRUNG")), room(151, "CS2_THU_DUC")] };
  const { client, calls } = queryClient(data);
  const result = await searchRows(client, intent, now, new AbortController().signal);

  assert.ok(result.rows.some((row) => row.id === uuid(151)), "the exact preference row is found beyond the broad window");
  assert.ok(result.rows.some((row) => row.campus === "CS1_QUANG_TRUNG"), "broader alternatives remain available");
  assert.equal(calls.length, 3, "soft and broad scans share the unchanged three-page budget");
  assert.ok(calls[0].filters.some(([op, column, value]) => op === "eq" && column === "campus" && value === "CS2_THU_DUC"));
  assert.ok(!calls[1].filters.some(([, column]) => column === "campus"), "fallback query does not constrain away alternatives");
  assert.equal(search(intent, result.rows, now)[0].id, uuid(151), "exact matches still rank ahead of alternatives");
  assert.equal(result.incomplete, true, "a full final page reports potentially truncated broader alternatives");
});

test("hard campus filter stays hard and does not run a broader fallback", async () => {
  const intent = parseIntent("Tìm phòng trọ chỉ CS2", now);
  assert.ok(intent);
  assert.ok(intent.hard.includes("campus"));
  const { client, calls } = queryClient({ housing_posts: [room(1, "CS1_QUANG_TRUNG"), room(2, "CS2_THU_DUC")] });
  const result = await searchRows(client, intent, now, new AbortController().signal);
  assert.deepEqual(result.rows.map((row) => row.id), [uuid(2)]);
  assert.equal(calls.length, 1);
  assert.ok(calls[0].filters.some(([op, column]) => op === "eq" && column === "campus"));
});

test("exhausted preference pages report incomplete even when no broad page budget remains", async () => {
  const intent = parseIntent("Tìm phòng ưu tiên gần CS2 bắt buộc có máy lạnh", now);
  assert.ok(intent);
  const preferredButInvalid = Array.from({ length: 101 }, (_, i) => room(i + 1, "CS2_THU_DUC"));
  const nonpreferredValid = room(102, "CS1_QUANG_TRUNG");
  nonpreferredValid.amenities = ["AIR_CONDITIONER"];
  const { client, calls } = queryClient({ housing_posts: [...preferredButInvalid, nonpreferredValid] });
  const result = await searchRows(client, intent, now, new AbortController().signal);
  assert.equal(calls.length, 3, "the page cap includes the preferred scan");
  assert.equal(result.rows.length, 101, "the preferred scan returns only its selected campus cohort");
  assert.deepEqual(search(intent, result.rows, now), [], "hard amenity requirements are still applied after candidate retrieval");
  assert.equal(result.incomplete, true, "the omitted broader cohort remains explicitly undiscovered");
});

test("default near-campus housing search pushes hard campus and max rent to PostgreSQL without broad fallback", async () => {
  const intent = parseIntent("Tìm phòng gần CS2 dưới 2 triệu", now);
  assert.ok(intent);
  assert.ok(intent.hard.includes("campus"));
  assert.ok(intent.hard.includes("maxRentVnd"));
  const { client, calls } = queryClient({
    housing_posts: [
      room(1, "CS1_QUANG_TRUNG"),
      room(2, "CS3_TO_KY"),
      { ...room(3, "CS2_THU_DUC"), monthly_rent_vnd: 2_100_000 },
    ],
  });
  const result = await searchRows(client, intent, now, new AbortController().signal);
  assert.equal(calls.length, 1);
  assert.ok(calls[0].filters.some(([op, col, val]) => op === "eq" && col === "campus" && val === "CS2_THU_DUC"));
  assert.ok(calls[0].filters.some(([op, col, val]) => op === "lt" && col === "monthly_rent_vnd" && val === 2_000_000));
  assert.deepEqual(result.rows, []);
});

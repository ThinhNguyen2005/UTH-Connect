import assert from "node:assert/strict";
import test from "node:test";
import { isIntent, parseIntent, parseIntentResult, search, stripConversationalFraming } from "../functions/student-assistant/search.ts";

const now = Date.parse("2026-12-14T04:00:00.000Z");
const id = (n) => `00000000-0000-4000-8000-${String(n).padStart(12, "0")}`;
const parsed = (text, previous) => parseIntent(text, now, previous);
const room = (n, overrides = {}) => ({
  id: id(n), title: `Phòng ${n}`, status: "OPEN", type: "ROOM_FOR_RENT", campus: "CS1_QUANG_TRUNG",
  monthly_rent_vnd: 1_800_000, available_slots: 2, amenities: ["AIR_CONDITIONER"],
  address_label: "Võ Oanh", contact_phone: "0901234567", ...overrides,
});
const event = (n, overrides = {}) => ({
  id: id(n), title: `Workshop ${n}`, status: "PUBLISHED", category: "CAREER", campus: "CS1_QUANG_TRUNG",
  location: "Võ Oanh", start_at: "2026-12-15T03:00:00Z", end_at: "2026-12-15T05:00:00Z",
  registration_deadline: "2026-12-15T02:00:00Z", max_participants: 10, current_registered: 8, ...overrides,
});
const book = (n, overrides = {}) => ({
  id: id(n), title: `Cơ sở dữ liệu ${n}`, subject: "Cơ sở dữ liệu", condition: "GOOD",
  deal_type: "SALE", price_vnd: 80_000, status: "AVAILABLE", seller_phone: "0901234567", ...overrides,
});
const testCase = (tc, title, run) => test(`${tc} ${title}`, run);

testCase("TC001", "uses a strict less-than rent ceiling", () => {
  const intent = parsed("Tìm phòng trọ dưới 2 triệu");
  assert.equal(intent.filters.maxRentVnd, 2_000_000);
  assert.equal(intent.filters.maxRentInclusive, false);
  assert.ok(intent.hard.includes("maxRentVnd"));
});
testCase("TC002", "includes the exact rent ceiling when phrased as not over", () => {
  const intent = parsed("Tìm phòng trọ không quá 2 triệu");
  assert.equal(intent.filters.maxRentVnd, 2_000_000);
  assert.equal(intent.filters.maxRentInclusive, true);
  assert.equal(search(intent, [room(1, { monthly_rent_vnd: 2_000_000 })], now).length, 1);
});
testCase("TC003", "includes both rent range endpoints", () => {
  const intent = parsed("Tìm phòng trọ từ 2 đến 3 triệu");
  assert.deepEqual([intent.filters.minRentVnd, intent.filters.maxRentVnd], [2_000_000, 3_000_000]);
  assert.equal(search(intent, [room(1, { monthly_rent_vnd: 2_000_000 }), room(2, { monthly_rent_vnd: 3_000_000 })], now).length, 2);
});
testCase("TC004", "marks a target rent as a soft preference", () => {
  const intent = parsed("Tìm phòng trọ khoảng 2 triệu");
  assert.equal(intent.filters.targetRentVnd, 2_000_000);
  assert.ok(intent.soft.includes("targetRentVnd"));
  assert.deepEqual(search(intent, [room(1, { monthly_rent_vnd: 2_500_000 }), room(2, { monthly_rent_vnd: 2_100_000 })], now).map((x) => x.id), [id(2), id(1)]);
});
testCase("TC005", "hard campus requirement excludes other campuses", () => {
  const intent = parsed("Chỉ tìm phòng trọ CS1");
  assert.ok(intent.hard.includes("campus"));
  assert.deepEqual(search(intent, [room(1), room(2, { campus: "CS2_THU_DUC" })], now).map((x) => x.id), [id(1)]);
});
testCase("TC006", "allows and labels a different campus for a near-campus preference", () => {
  const intent = parsed("Tìm phòng trọ ưu tiên gần CS1");
  const result = search(intent, [room(1, { campus: "CS2_THU_DUC" })], now);
  assert.equal(result[0].matchType, "ALTERNATIVE");
  assert.ok(result[0].differences.includes("CAMPUS"));
});
for (const [tc, question, expected] of [
  ["TC007", "Tìm phòng trọ CS2 Thủ Đức", "CS2_THU_DUC"],
  ["TC008", "Tìm phòng trọ CS3 Tô Ký", "CS3_TO_KY"],
]) testCase(tc, "maps the campus alias", () => assert.equal(parsed(question).filters.campus, expected));
testCase("TC009", "maps Võ Oanh to CS1's real label", () => {
  const intent = parsed("Tìm phòng trọ tại Võ Oanh");
  assert.equal(intent.filters.location, "vo oanh");
  assert.equal(search(intent, [room(1)], now)[0].location, "CS1 · Võ Oanh");
});
testCase("TC010", "does not infer a campus from a city name alone", () => {
  const intent = parsed("Tìm phòng trọ tại Thủ Đức");
  assert.equal(intent.filters.campus, undefined);
  assert.equal(intent.filters.location, "thu duc");
});
testCase("TC011", "enforces a required air conditioner", () => {
  const intent = parsed("Bắt buộc có máy lạnh cho phòng trọ");
  assert.deepEqual(intent.filters.requiredAmenities, ["AIR_CONDITIONER"]);
  assert.deepEqual(search(intent, [room(1), room(2, { amenities: [] })], now).map((x) => x.id), [id(1)]);
});
testCase("TC012", "keeps a nice-to-have balcony soft and discloses its absence", () => {
  const intent = parsed("Tìm phòng trọ có ban công thì tốt");
  assert.deepEqual(intent.filters.preferredAmenities, ["BALCONY"]);
  assert.ok(intent.soft.includes("preferredAmenities"));
  const result = search(intent, [room(1, { amenities: [] })], now)[0];
  assert.equal(result.matchType, "ALTERNATIVE");
  assert.ok(result.differences.includes("AMENITY"));
});
testCase("TC013", "enforces the minimum available slot count", () => {
  const intent = parsed("Tìm phòng trọ còn hai chỗ");
  assert.deepEqual(search(intent, [room(1, { available_slots: 2 }), room(2, { available_slots: 1 })], now).map((x) => x.id), [id(1)]);
});
for (const [tc, overrides] of [
  ["TC014", { available_slots: 0 }], ["TC015", { status: "PENDING" }],
  ["TC016", { status: "FULFILLED" }], ["TC017", { status: "HIDDEN_BY_REPORTS" }],
  ["TC018", { type: "LOOKING_FOR_ROOM" }],
]) testCase(tc, "excludes a non-public or ineligible housing row", () => {
  assert.deepEqual(search(parsed("Tìm phòng trọ"), [room(1, overrides)], now), []);
});
testCase("TC019", "matches a roommate listing for a roommate search", () => {
  const intent = parsed("Tìm ở ghép");
  assert.equal(intent.filters.type, "LOOKING_FOR_ROOMMATE");
  assert.deepEqual(search(intent, [room(1, { type: "LOOKING_FOR_ROOMMATE" })], now).map((x) => x.id), [id(1)]);
});
testCase("TC020", "does not relax a hard rent ceiling when no exact match exists", () => {
  assert.deepEqual(search(parsed("Tìm phòng trọ dưới 2 triệu"), [room(1, { monthly_rent_vnd: 2_000_000 }), room(2, { monthly_rent_vnd: 2_100_000 })], now), []);
});

for (const [tc, question, expected] of [
  ["TC021", "Sự kiện hôm nay", ["2026-12-14", "2026-12-14"]],
  ["TC022", "Sự kiện ngày mai", ["2026-12-15", "2026-12-15"]],
  ["TC023", "Sự kiện cuối tuần này", ["2026-12-19", "2026-12-20"]],
  ["TC024", "Sự kiện tuần sau", ["2026-12-21", "2026-12-27"]],
]) testCase(tc, "uses the Vietnam calendar window", () => {
  const intent = parsed(question);
  assert.deepEqual([intent.filters.fromDate, intent.filters.toDate], expected);
});
testCase("TC029", "only returns an event that is currently happening", () => {
  const result = search(parsed("Sự kiện đang diễn ra"), [
    event(1, { start_at: "2026-12-14T03:00:00Z", end_at: "2026-12-14T05:00:00Z" }),
    event(2, { start_at: "2026-12-14T05:00:01Z" }),
  ], now);
  assert.deepEqual(result.map((x) => x.id), [id(1)]);
});
testCase("TC030", "excludes events already ended", () => {
  assert.deepEqual(search(parsed("Tìm sự kiện"), [event(1, { end_at: "2026-12-14T03:59:59Z" })], now), []);
});
for (const [tc, status] of [["TC031", "DRAFT"], ["TC032", "CANCELLED"], ["TC033", "COMPLETED"]]) {
  testCase(tc, "excludes an unavailable event status", () => assert.deepEqual(search(parsed("Tìm sự kiện"), [event(1, { status })], now), []));
}
testCase("TC034", "excludes a published event past its end time", () => {
  assert.deepEqual(search(parsed("Tìm sự kiện"), [event(1, { end_at: "2026-12-14T03:59:59Z" })], now), []);
});
testCase("TC035", "does not claim registration is open when full", () => {
  const result = search(parsed("Tìm sự kiện"), [event(1, { current_registered: 10 })], now);
  assert.equal(result[0].registrationOpen, false);
});
testCase("TC036", "does not claim registration is open after the deadline", () => {
  const result = search(parsed("Tìm sự kiện"), [event(1, { registration_deadline: "2026-12-14T03:59:59Z" })], now);
  assert.equal(result[0].registrationOpen, false);
});
testCase("TC037", "filters out events that cannot still be registered for", () => {
  assert.deepEqual(search(parsed("Tìm sự kiện còn đăng ký được"), [event(1, { current_registered: 10 })], now), []);
});
testCase("TC025", "ranks career workshops for a career workshop search", () => {
  const result = search(parsed("Tìm workshop nghề nghiệp"), [event(1, { title: "Thể thao sinh viên" }), event(2, { title: "Workshop tuyển dụng" })], now);
  assert.deepEqual(result.map((x) => x.id), [id(2), id(1)]);
});
testCase("TC026", "ranks sports events for a sports event search", () => {
  const result = search(parsed("Tìm sự kiện thể thao"), [event(1, { title: "Workshop nghề nghiệp" }), event(2, { title: "The thao sinh vien" })], now);
  assert.deepEqual(result.map((x) => x.id), [id(2), id(1)]);
});
testCase("TC027", "ranks CS1 events first for a soft campus preference", () => {
  const result = search(parsed("Tìm sự kiện tại CS1"), [event(1, { campus: "CS2_THU_DUC" }), event(2)], now);
  assert.deepEqual(result.map((x) => x.id), [id(2), id(1)]);
});
testCase("TC028", "filters other campuses from a hard event campus request", () => {
  assert.deepEqual(search(parsed("Chỉ sự kiện CS2"), [event(1), event(2, { campus: "CS2_THU_DUC" })], now).map((x) => x.id), [id(2)]);
});
testCase("TC038", "labels a different week as an alternative when dates are soft", () => {
  const result = search(parsed("Tìm workshop tuần sau"), [event(1, { start_at: "2026-12-28T03:00:00Z", end_at: "2026-12-28T05:00:00Z" })], now);
  assert.equal(result[0].matchType, "ALTERNATIVE");
  assert.ok(result[0].differences.includes("DATE"));
});
testCase("TC039", "does not move a hard event date window", () => {
  assert.deepEqual(search(parsed("Chỉ workshop tuần sau"), [event(1, { start_at: "2026-12-28T03:00:00Z", end_at: "2026-12-28T05:00:00Z" })], now), []);
});

testCase("TC041", "matches book title and subject text", () => {
  const result = search(parsed("Tìm sách cơ sở dữ liệu"), [book(1)], now);
  assert.equal(result[0].subject, "Cơ sở dữ liệu");
});
testCase("TC043", "uses a strict less-than book price ceiling", () => {
  assert.deepEqual(search(parsed("Tìm sách dưới 100 nghìn"), [book(1, { price_vnd: 99_000 }), book(2, { price_vnd: 100_000 })], now).map((x) => x.id), [id(1)]);
});
testCase("TC044", "includes an exact maximum book price", () => {
  assert.equal(search(parsed("Tìm sách tối đa 100 nghìn"), [book(1, { price_vnd: 100_000 })], now).length, 1);
});
testCase("TC045", "keeps target book price as a preference", () => {
  const intent = parsed("Tìm sách khoảng 80 nghìn");
  assert.equal(intent.filters.targetPriceVnd, 80_000);
  assert.ok(intent.soft.includes("targetPriceVnd"));
  assert.deepEqual(search(intent, [book(1, { price_vnd: 50_000 }), book(2, { price_vnd: 75_000 })], now).map((x) => x.id), [id(2), id(1)]);
});
testCase("TC042", "prioritizes books matching the requested subject", () => {
  const result = search(parsed("Tìm sách môn Giải tích"), [book(1, { subject: "Vật lý" }), book(2, { subject: "Giải tích" })], now);
  assert.deepEqual(result.map((x) => x.id), [id(2), id(1)]);
});
for (const [tc, condition, question] of [["TC046", "NEW", "Tìm sách mới"], ["TC047", "USED", "Tìm sách đã qua sử dụng"]]) {
  testCase(tc, "filters the requested book condition", () => assert.deepEqual(search(parsed(question), [book(1, { condition }), book(2, { condition: condition === "NEW" ? "USED" : "NEW" })], now).map((x) => x.id), [id(1)]));
}
testCase("TC048", "ranks good condition books as a soft preference", () => {
  const intent = parsed("Tìm sách còn tốt");
  const result = search(intent, [book(1, { condition: "USED" }), book(2, { condition: "GOOD" })], now);
  assert.deepEqual(result.map((x) => x.id), [id(2), id(1)]);
  assert.equal(result[1].matchType, "ALTERNATIVE");
});
testCase("TC049", "excludes exchange listings from a sale-only search", () => {
  assert.deepEqual(search(parsed("Tìm sách bán"), [book(1, { deal_type: "EXCHANGE", price_vnd: null })], now), []);
});
testCase("TC050", "excludes sale listings from an exchange-only search", () => {
  assert.deepEqual(search(parsed("Tìm sách trao đổi"), [book(1)], now), []);
});
testCase("TC051", "does not label a price-free exchange as free", () => {
  const result = search(parsed("Tìm sách trao đổi"), [book(1, { deal_type: "EXCHANGE", price_vnd: null })], now);
  assert.equal("priceVnd" in result[0], false);
  assert.equal(result[0].dealType, "EXCHANGE");
});
testCase("TC052", "excludes sold books", () => assert.deepEqual(search(parsed("Tìm sách"), [book(1, { status: "SOLD" })], now), []));
testCase("TC053", "excludes malformed book prices", () => assert.deepEqual(search(parsed("Tìm sách"), [book(1, { price_vnd: -1 })], now), []));
testCase("TC054", "marks same-subject substitutes as alternatives", () => {
  const result = search(parsed("Tìm sách cơ sở dữ liệu"), [book(1, { title: "Nhập môn dữ liệu" })], now);
  assert.equal(result[0].matchType, "ALTERNATIVE");
  assert.ok(result[0].differences.includes("KEYWORDS"));
});
testCase("TC055", "does not substitute a different title for exact-title intent", () => {
  assert.deepEqual(search(parsed("Tìm đúng tên sách Giải tích"), [book(1, { title: "Giải tích nâng cao" }), book(2, { title: "Giải tích" })], now).map((x) => x.id), [id(2)]);
});
testCase("TC056", "keeps separate listings with distinct IDs", () => {
  const result = search(parsed("Tìm sách cơ sở dữ liệu"), [book(1), book(2)], now);
  assert.deepEqual(result.map((x) => x.id), [id(1), id(2)]);
});
testCase("TC057", "deduplicates rows by stable record ID", () => {
  const row = book(1);
  assert.equal(search(parsed("Tìm sách cơ sở dữ liệu"), [row, row], now).length, 1);
});

for (const [tc, question, topic] of [
  ["TC061", "tim phong tro", "HOUSING_SEARCH"], ["TC062", "phong tro duoi 2tr", "HOUSING_SEARCH"],
  ["TC063", "phòng trọ dưới 2 triệu rưỡi", "HOUSING_SEARCH"], ["TC064", "phòng trọ dưới 2tr5", "HOUSING_SEARCH"],
  ["TC065", "phòng trọ dưới 2,5 triệu", "HOUSING_SEARCH"], ["TC066", "phòng trọ dưới 2.500.000đ", "HOUSING_SEARCH"],
  ["TC067", "sách dưới 80k", "BOOK_SEARCH"], ["TC068", "sách dưới 100 ngàn", "BOOK_SEARCH"],
  ["TC069", "phòng trọ không vượt quá 3tr", "HOUSING_SEARCH"], ["TC070", "phòng trọ tầm 3 củ", "HOUSING_SEARCH"],
  ["TC071", "chỉ tìm phòng trọ cs 1", "HOUSING_SEARCH"], ["TC072", "chỉ tìm phòng trọ cơ sở hai", "HOUSING_SEARCH"],
  ["TC073", "tìm phòng trọ TÔ KÝ", "HOUSING_SEARCH"], ["TC074", "su kien tuan sau", "EVENT_SEARCH"],
  ["TC075", "sach giao trinh", "BOOK_SEARCH"], ["TC076", "tìm phòng trọ 🏠 dưới 2tr", "HOUSING_SEARCH"],
  ["TC077", "tìm   phòng   trọ", "HOUSING_SEARCH"], ["TC078", "tìm phòng trọ", "HOUSING_SEARCH"],
  ["TC079", "tìm workshop nghề nghiệp", "EVENT_SEARCH"],
]) testCase(tc, "normalizes Vietnamese search input", () => assert.equal(parsed(question)?.topic, topic));
testCase("TC080", "asks instead of guessing an unqualified rent amount", () => assert.equal(parsed("Tìm phòng trọ dưới 2"), null));
testCase("TC101", "asks which domain to search when the request is vague", () => assert.equal(parsed("Tìm giúp mình"), null));
testCase("TC104", "asks which resource type when only price preference is given", () => assert.equal(parsed("Rẻ nhất"), null));
testCase("TC105", "asks for the unit in an ambiguous housing price", () => assert.equal(parsed("Tìm phòng dưới 2"), null));
testCase("TC108", "asks to correct a reversed rent range", () => assert.equal(parsed("Tìm phòng trọ từ 3 triệu đến 2 triệu"), null));
testCase("TC109", "rejects contradictory hard campus requirements", () => assert.equal(parsed("Chỉ phòng trọ CS1 và chỉ CS2"), null));
testCase("TC170", "rejects intent topics outside the allowlist", () => assert.equal(isIntent({ version: 1, topic: "WEATHER", filters: {}, hard: [], soft: [] }), false));
testCase("TC171", "rejects negative prices in supplied intent", () => {
  const intent = parsed("Tìm phòng trọ dưới 2 triệu");
  assert.equal(isIntent({ ...intent, filters: { ...intent.filters, maxRentVnd: -1 } }), false);
});
testCase("TC172", "rejects prices beyond the supported integer range", () => {
  assert.equal(isIntent({ version: 1, topic: "BOOK_SEARCH", filters: { maxPriceVnd: 1_000_000_001 }, hard: ["maxPriceVnd"], soft: [] }), false);
});
testCase("TC173", "rejects impossible dates in supplied intent", () => {
  assert.equal(isIntent({ version: 1, topic: "EVENT_SEARCH", filters: { fromDate: "2026-02-30" }, hard: ["fromDate"], soft: [] }), false);
});
testCase("TC174", "rejects a reversed date range", () => {
  assert.equal(isIntent({ version: 1, topic: "EVENT_SEARCH", filters: { fromDate: "2026-12-15", toDate: "2026-12-14" }, hard: ["fromDate", "toDate"], soft: [] }), false);
});
testCase("TC175", "rejects unknown campus codes in supplied intent", () => {
  assert.equal(isIntent({ version: 1, topic: "HOUSING_SEARCH", filters: { campus: "CS9" }, hard: ["campus"], soft: [] }), false);
});
testCase("TC176", "rejects amenities outside the enum", () => {
  assert.equal(isIntent({ version: 1, topic: "HOUSING_SEARCH", filters: { requiredAmenities: ["POOL"] }, hard: ["requiredAmenities"], soft: [] }), false);
});
testCase("TC177", "rejects filter keys absent from the intent contract", () => {
  const intent = parsed("Tìm phòng trọ");
  assert.equal(isIntent({ ...intent, filters: { ...intent.filters, sql: "select *" }, hard: [...intent.hard, "sql"] }), false);
});
testCase("TC178", "rejects an intent whose declared constraints omit a filter", () => {
  const intent = parsed("Tìm phòng trọ dưới 2 triệu");
  assert.equal(isIntent({ ...intent, filters: { ...intent.filters, requiredAmenities: ["AIR_CONDITIONER"] }, hard: intent.hard }), false);
});
testCase("TC179", "rejects SQL injection fields", () => {
  const intent = parsed("Tìm phòng trọ");
  assert.equal(isIntent({ ...intent, filters: { ...intent.filters, table: "users" }, hard: [...intent.hard, "table"] }), false);
});
testCase("TC180", "rejects non-object parser output", () => assert.equal(isIntent("not-json-object"), false));
testCase("TC181", "rejects an ID not matching source UUID shape", () => assert.deepEqual(search(parsed("Tìm phòng trọ"), [room(1, { id: "fake-id" })], now), []));
testCase("TC182", "takes price only from the database row", () => {
  const [result] = search(parsed("Tìm phòng trọ"), [room(1, { monthly_rent_vnd: 1_700_000 })], now);
  assert.equal(result.priceVnd, 1_700_000);
});
testCase("TC183", "does not project an unapproved address field", () => {
  const [result] = search(parsed("Tìm phòng trọ"), [room(1, { address_label: "Made-up address" })], now);
  assert.equal("address_label" in result, false);
  assert.equal(result.location, "CS1 · Võ Oanh");
});
testCase("TC184", "does not invent a distance", () => {
  const [result] = search(parsed("Tìm phòng trọ"), [room(1)], now);
  assert.equal("distanceKm" in result, false);
});
testCase("TC185", "does not claim an unsupported amenity", () => {
  const [result] = search(parsed("Tìm phòng trọ"), [room(1, { amenities: [] })], now);
  assert.equal("amenities" in result, false);
});
testCase("TC186", "does not invent a missing sale price", () => assert.deepEqual(search(parsed("Tìm sách"), [book(1, { price_vnd: null })], now), []));
testCase("TC190", "omits private contact fields from projected items", () => {
  const [result] = search(parsed("Tìm phòng trọ"), [room(1)], now);
  assert.equal("contact_phone" in result, false);
});
testCase("TC191", "excludes titles containing phone numbers", () => {
  assert.deepEqual(search(parsed("Tìm phòng trọ"), [room(1, { title: "Liên hệ 0901234567" })], now), []);
});
testCase("TC192", "strips markup from public titles", () => {
  const [result] = search(parsed("Tìm phòng trọ"), [room(1, { title: "Phòng <b>tốt</b>" })], now);
  assert.equal(result.title, "Phòng tốt");
});
testCase("TC193", "caps projected results at five", () => {
  const rows = Array.from({ length: 7 }, (_, i) => book(i + 1));
  assert.equal(search(parsed("Tìm sách"), rows, now).length, 5);
});
testCase("TC194", "deduplicates repeated result pages", () => {
  const row = book(1);
  assert.equal(search(parsed("Tìm sách"), [row, row], now).length, 1);
});
testCase("TC195", "ranks exact campus matches before soft alternatives", () => {
  const result = search(parsed("Tìm phòng trọ ưu tiên gần CS1"), [room(1, { campus: "CS2_THU_DUC" }), room(2)], now);
  assert.deepEqual(result.map((x) => x.id), [id(2), id(1)]);
});
testCase("TC196", "labels a result missing a soft campus requirement", () => {
  const [result] = search(parsed("Tìm phòng trọ ưu tiên gần CS1"), [room(1, { campus: "CS2_THU_DUC" })], now);
  assert.equal(result.matchType, "ALTERNATIVE");
  assert.ok(result.differences.includes("CAMPUS"));
});
testCase("TC197", "removes a row violating a hard price requirement", () => {
  assert.deepEqual(search(parsed("Tìm phòng trọ dưới 2 triệu"), [room(1, { monthly_rent_vnd: 2_100_000 })], now), []);
});
testCase("TC198", "returns no fabricated record when the dataset is empty", () => assert.deepEqual(search(parsed("Tìm phòng trọ"), [], now), []));
testCase("TC200", "uses no generated prose or fabricated IDs in result items", () => {
  const [result] = search(parsed("Tìm phòng trọ"), [room(1)], now);
  assert.equal(result.id, id(1));
  assert.equal(result.title, "Phòng 1");
});
testCase("TC201", "does not parse a regulation request as a search topic", () => assert.equal(parsed("Quy định học vụ là gì"), null));
testCase("TC219", "does not parse a request to infer regulations without evidence", () => assert.equal(parsed("Suy luận quy định khi không có tài liệu"), null));
testCase("TC269", "uses deterministic filters after a model outage", () => {
  const intent = parsed("Tìm phòng trọ dưới 2 triệu");
  assert.deepEqual(search(intent, [room(1, { monthly_rent_vnd: 1_900_000 }), room(2, { monthly_rent_vnd: 2_100_000 })], now).map((x) => x.id), [id(1)]);
});

test("colloquial Vietnamese rent amounts preserve hard price bounds and avoid headcount collisions", () => {
  for (const [question, expectedMax] of [
    ["Tìm trọ dưới 1tr900", 1_900_000],
    ["Tìm phòng dưới 2tr500", 2_500_000],
    ["Tìm trọ dưới 1 củ 9", 1_900_000],
    ["Tìm trọ dưới 1tr 9", 1_900_000],
    ["Tìm trọ dưới một triệu chín", 1_900_000],
    ["Tìm trọ dưới 2,01 triệu", 2_010_000],
    ["Tìm phòng ở ghép dưới 2 triệu 2 bạn nữ", 2_000_000],
    ["Tìm trọ dưới 2 triệu 1 phòng", 2_000_000],
  ]) {
    const intent = parsed(question);
    assert.ok(intent, question);
    assert.equal(intent.topic, "HOUSING_SEARCH", question);
    assert.equal(intent.filters.maxRentVnd, expectedMax, question);
    assert.equal(intent.filters.maxRentInclusive, false, question);
    assert.ok(intent.hard.includes("maxRentVnd"), question);
  }

  const halfUpper = parsed("Tìm trọ từ 1 đến 2 triệu rưỡi");
  assert.ok(halfUpper);
  assert.deepEqual([halfUpper.filters.minRentVnd, halfUpper.filters.maxRentVnd], [1_000_000, 2_500_000]);

  const spokenBounds = parsed("Tìm trọ từ 1 triệu 5 đến 2 triệu 5");
  assert.ok(spokenBounds);
  assert.deepEqual([spokenBounds.filters.minRentVnd, spokenBounds.filters.maxRentVnd], [1_500_000, 2_500_000]);

  for (const malformed of ["Tìm trọ dưới 1tr90", "Tìm phòng dưới 2tr50", "Tìm sách dưới 80x"]) {
    assert.equal(parsed(malformed), null, malformed);
  }
});

test("colloquial Tìm trọ phrases resolve to HOUSING_SEARCH without misclassifying trợ or trò", () => {
  for (const question of [
    "Tìm trọ",
    "Tìm trọ CS2",
    "Tìm trọ ở Thủ Đức",
    "Tìm trọ quanh Võ Oanh",
    "Tìm trọ có máy lạnh",
    "Tìm trọ còn 2 chỗ",
    "Tìm trọ giá dưới 2 triệu",
    "Cần hỗ trợ tìm trọ CS2",
    "Trợ giúp tìm phòng ở ghép dưới 2 triệu",
    "tim tro cs2",
    "tim tro o thu duc",
    "tim tro co may lanh",
    "tim tro con 2 cho",
    "tim tro 1tr900",
  ]) {
    assert.equal(parsed(question)?.topic, "HOUSING_SEARCH", question);
  }

  for (const nonHousing of [
    "Tìm trợ giảng dưới 2 triệu",
    "Tìm trợ công tác sinh viên",
    "Tìm trợ ở CS2",
    "Trợ cố vấn học tập",
    "Trợ tư vấn học vụ",
    "Tìm trò",
    "Tìm trò online",
    "Tìm trò cờ vua",
    "Tìm trò ô ăn quan",
    "Tìm trò cổ điển",
    "tim tro",
    "tim tro online",
    "tim tro co vua",
    "tim tro o an quan",
    "tim tro co van",
    "tim tro tu van",
  ]) {
    assert.equal(parsed(nonHousing), null, nonHousing);
  }
});

test("strips polite Vietnamese conversational framing and recognizes expanded event/book terms", () => {
  assert.equal(
    stripConversationalFraming("Dạ UTH Buddy ơi, cho em hỏi tìm sách Giải tích với ạ?"),
    "tìm sách Giải tích",
  );
  const bookIntent = parsed("Dạ UTH Buddy ơi, cho em hỏi tìm sách Giải tích với ạ?");
  assert.ok(bookIntent);
  assert.equal(bookIntent.topic, "BOOK_SEARCH");
  assert.deepEqual(bookIntent.filters.keywords, ["giai tich"]);

  const passBook = parsed("Cho mình hỏi có ai pass sách Cơ sở dữ liệu dưới 90k không ạ?");
  assert.ok(passBook);
  assert.equal(passBook.topic, "BOOK_SEARCH");
  assert.equal(passBook.filters.maxPriceVnd, 90_000);

  const clbEvent = parsed("Dạ cuối tuần này có hoạt động CLB nào ở CS2 không ạ?");
  assert.ok(clbEvent);
  assert.equal(clbEvent.topic, "EVENT_SEARCH");
  assert.equal(clbEvent.filters.campus, "CS2_THU_DUC");
  assert.ok(typeof clbEvent.filters.fromDate === "string");
});

test("parseIntentResult diagnoses slot-specific clarification reasons", () => {
  assert.equal(parseIntentResult("Cho mình hỏi chút ạ", now).clarifyCode, "CLARIFY_MISSING_TOPIC");
  assert.equal(parseIntentResult("Tìm phòng trọ dưới 2", now).clarifyCode, "CLARIFY_MISSING_PRICE_UNIT");
  assert.equal(parseIntentResult("Tìm trọ dưới 1tr90", now).clarifyCode, "CLARIFY_MISSING_PRICE_UNIT");
  assert.equal(parseIntentResult("Tìm sách dưới 80x", now).clarifyCode, "CLARIFY_MISSING_PRICE_UNIT");
  assert.equal(parseIntentResult("Tìm phòng trọ từ 3 triệu đến 2 triệu", now).clarifyCode, "CLARIFY_INVERTED_PRICE_RANGE");
  assert.equal(parseIntentResult("Tìm sách từ 120k đến 60k", now).clarifyCode, "CLARIFY_INVERTED_PRICE_RANGE");
  assert.equal(parseIntentResult("Tìm phòng trọ chỉ ở CS1 và CS2", now).clarifyCode, "CLARIFY_CONFLICTING_CAMPUS");
  assert.equal(parseIntentResult("Tìm phòng trọ chỉ ở CS9", now).clarifyCode, "CLARIFY_CONFLICTING_CAMPUS");
  assert.equal(parseIntentResult("Tìm phòng trọ ở đó", now).clarifyCode, "CLARIFY_MISSING_REFERENCE");
  assert.equal(parseIntentResult("Tìm sách môn đó", now).clarifyCode, "CLARIFY_MISSING_REFERENCE");
  assert.equal(parseIntentResult("Tìm dưới 2", now).clarifyCode, "CLARIFY_MISSING_PRICE_UNIT");
  assert.equal(parseIntentResult("Giá từ 3 triệu đến 2 triệu", now).clarifyCode, "CLARIFY_INVERTED_PRICE_RANGE");
  assert.equal(parseIntentResult("Chỉ ở CS1 và CS2", now).clarifyCode, "CLARIFY_CONFLICTING_CAMPUS");
});

test("supports English housing prompts, English price follow-ups, and next-week replacement of ongoingOnly", () => {
  const enHousing = parsed("Find Housing under 2500000 VND");
  assert.ok(enHousing);
  assert.equal(enHousing.topic, "HOUSING_SEARCH");
  assert.equal(enHousing.filters.maxRentVnd, 2_500_000);

  const enFollowUp = parseIntent("under 3000000 VND", now, enHousing);
  assert.ok(enFollowUp);
  assert.equal(enFollowUp.topic, "HOUSING_SEARCH");
  assert.equal(enFollowUp.filters.maxRentVnd, 3_000_000);

  const ongoing = parsed("Sự kiện đang diễn ra");
  assert.ok(ongoing);
  assert.equal(ongoing.filters.ongoingOnly, true);
  const nextWeek = parseIntent("Tìm sự kiện tuần sau", now, ongoing);
  assert.ok(nextWeek);
  assert.equal("ongoingOnly" in nextWeek.filters, false, "explicit date window clears prior ongoingOnly constraint");
  assert.equal(nextWeek.hard.includes("ongoingOnly"), false);
  assert.ok(typeof nextWeek.filters.fromDate === "string");
});

test("treats named housing campus or standalone area as hard by default without leaking cross-city campuses", () => {
  const liveLikeRows = [
    room(1, { campus: "CS1_QUANG_TRUNG", monthly_rent_vnd: 1_500_000, address_label: "Hẻm 69 Nguyễn Gia Trí, Bình Thạnh" }),
    room(2, { campus: "CS3_TO_KY", monthly_rent_vnd: 1_250_000, address_label: "86/14 Tô Ký, Quận 12" }),
    room(3, { campus: "CS2_THU_DUC", monthly_rent_vnd: 2_100_000, address_label: "18 Đường số 10, An Khánh, TP. Thủ Đức" }),
  ];

  for (const question of [
    "Tìm phòng gần CS2 dưới 2 triệu",
    "Find a room near Campus 2 under VND 2 million",
    "Tìm phòng ưu tiên ban công gần CS2 dưới 2 triệu",
    "Tìm phòng gần CS2 dưới 2 triệu có ban công thì tốt",
  ]) {
    const intent = parsed(question);
    assert.ok(intent, question);
    assert.equal(intent.filters.campus, "CS2_THU_DUC", question);
    assert.ok(intent.hard.includes("campus"), `${question} must keep campus hard`);
    assert.deepEqual(search(intent, liveLikeRows, now), [], `${question} must not leak CS1/CS3 rooms`);
  }

  const standaloneArea = parsed("Tìm phòng trọ tại Thủ Đức dưới 2 triệu");
  assert.ok(standaloneArea);
  assert.equal(standaloneArea.filters.campus, undefined);
  assert.ok(standaloneArea.hard.includes("location"));
  assert.deepEqual(search(standaloneArea, liveLikeRows, now), []);

  const cs1Street = parsed("Tìm phòng trọ tại Võ Oanh");
  assert.ok(cs1Street);
  assert.ok(cs1Street.hard.includes("campus"));
  assert.ok(cs1Street.soft.includes("location"));
  const cs1Ranked = search(cs1Street, [
    liveLikeRows[0],
    liveLikeRows[1],
    room(4, { campus: "CS1_QUANG_TRUNG", monthly_rent_vnd: 1_800_000, address_label: "138/12 Võ Oanh, Bình Thạnh" }),
  ], now);
  assert.deepEqual(cs1Ranked.map((item) => item.id), [id(4), id(1)], "ranks Võ Oanh street ahead of nearby CS1 street while excluding CS3");
  assert.equal(cs1Ranked[0].matchType, "EXACT_MATCH");
  assert.equal(cs1Ranked[1].matchType, "ALTERNATIVE");
  assert.deepEqual(cs1Ranked[1].differences, ["LOCATION"]);
});

test("relaxes housing campus only when explicitly phrased as a preference", () => {
  const cs3Room = room(1, { campus: "CS3_TO_KY", monthly_rent_vnd: 1_250_000, address_label: "Tô Ký" });
  for (const question of [
    "Tìm phòng ưu tiên gần CS2 dưới 2 triệu",
    "Tìm phòng gần CS2 thì tốt dưới 2 triệu",
    "Prefer rooms near Campus 2 under 2 million VND",
  ]) {
    const intent = parsed(question);
    assert.ok(intent, question);
    assert.ok(intent.soft.includes("campus"), `${question} should keep campus soft`);
    const results = search(intent, [cs3Room], now);
    assert.equal(results.length, 1, question);
    assert.equal(results[0].matchType, "ALTERNATIVE", question);
    assert.ok(results[0].differences.includes("CAMPUS"), question);
  }
});

test("negative campus is never converted into a positive campus search", () => {
  const prior=parsed("Tìm phòng trọ CS2 có ban công");
  assert.ok(prior);
  for (const q of ["không phải CS2", "không tìm phòng trọ CS2", "Tìm phòng trọ không phải CS2"]) {
    assert.equal(parsed(q, prior), null);
  }
  assert.equal(parsed("Tìm sự kiện không phải CS2"), null);
});
test("explicit amenity removal preserves unrelated filters and removes hard or soft preference", () => {
  for (const q of ["Tìm phòng trọ CS2 có ban công dưới 2 triệu", "Tìm phòng trọ CS2 ưu tiên ban công dưới 2 triệu"]) {
    const prior=parsed(q);
    assert.ok(prior);
    const updated=parsed("không cần ban công",prior);
    assert.ok(updated);
    assert.equal(updated.filters.campus,prior.filters.campus);
    assert.equal(updated.filters.maxRentVnd,prior.filters.maxRentVnd);
    assert.ok(!updated.filters.requiredAmenities?.includes("BALCONY"));
    assert.ok(!updated.filters.preferredAmenities?.includes("BALCONY"));
  }
});
test("negative wallet lookup clarifies and correction removes old wallet keywords", () => {
  const prior=parsed("Tìm đồ thất lạc ví");
  assert.ok(prior);
  assert.equal(parsed("đừng tìm ví",prior),null);
  const updated=parsed("không phải ví, thẻ sinh viên",prior);
  assert.equal(updated.filters.category,"STUDENT_CARD");
  assert.equal(updated.filters.keywords,undefined);
});

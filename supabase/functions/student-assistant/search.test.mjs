import assert from "node:assert/strict";
import test from "node:test";
import { isIntent, isMissingLostFoundVisibilityColumn, parseIntent, search } from "./search.ts";

const now = Date.parse("2026-12-14T04:00:00Z");
const id = (n) => `00000000-0000-4000-8000-${String(n).padStart(12, "0")}`;

test("parses strict, inclusive, and range rent bounds", () => {
  const under = parseIntent("Tìm phòng trọ dưới 2 triệu", now);
  assert.equal(under?.filters.maxRentVnd, 2_000_000);
  assert.equal(under?.filters.maxRentInclusive, false);
  assert.ok(under?.hard.includes("maxRentVnd"));

  const inclusive = parseIntent("Tìm phòng trọ không quá 2 triệu", now);
  assert.equal(inclusive?.filters.maxRentInclusive, true);
  assert.equal(inclusive?.filters.maxRentVnd, 2_000_000);

  const range = parseIntent("Tìm phòng từ 2 đến 3 triệu", now);
  assert.equal(range?.filters.minRentVnd, 2_000_000);
  assert.equal(range?.filters.maxRentVnd, 3_000_000);
});

test("lost and found questions infer the requested opposite kind and match related public fields", () => {
  const lost = parseIntent("Em bị mất ví ở thư viện, có ai nhặt được không?", now);
  assert.equal(lost?.topic, "LOST_FOUND_SEARCH");
  assert.equal(lost?.filters.kind, "FOUND");
  const found = parseIntent("Mình nhặt được ví, có ai báo mất?", now);
  assert.equal(found?.topic, "LOST_FOUND_SEARCH");
  assert.equal(found?.filters.kind, "LOST");
  assert.equal(parseIntent("Mất giáo trình ở thư viện", now)?.topic, "LOST_FOUND_SEARCH");
  const rows = [
    { id: id(90), title: "Ví màu đen", description: "Ví da nhặt gần thư viện", kind: "FOUND", category: "WALLET_PAPERS", location: "Thư viện", is_resolved: false },
    { id: id(91), title: "Ví màu nâu", description: "Mất ví tại căn tin", kind: "LOST", category: "WALLET_PAPERS", location: "Căn tin", is_resolved: false },
    { id: id(92), title: "Ví màu đỏ", description: "Đã trao trả", kind: "FOUND", category: "WALLET_PAPERS", location: "Thư viện", is_resolved: true },
  ];
  assert.deepEqual(search(lost, rows, now).map(({ id: resultId }) => resultId), [id(90)]);
  assert.deepEqual(search(found, rows, now).map(({ id: resultId }) => resultId), [id(91)]);
  assert.equal(search(parseIntent("Mất giáo trình", now), rows, now).length, 0);
});

test("AI Lost & Found legacy fallback matches only the missing is_hidden column error", () => {
  assert.equal(isMissingLostFoundVisibilityColumn({ code: "42703", message: "column lost_found_items.is_hidden does not exist" }), true);
  assert.equal(isMissingLostFoundVisibilityColumn({ code: "42703", message: "column lost_found_items.is_resolved does not exist" }), false);
  assert.equal(isMissingLostFoundVisibilityColumn({ code: "42501", message: "permission denied for column is_hidden" }), false);
  assert.equal(isMissingLostFoundVisibilityColumn({ message: "network error involving is_hidden" }), false);
});

test("normalizes Vietnamese money forms", () => {
  assert.equal(parseIntent("Phòng trọ dưới 2 triệu rưỡi", now)?.filters.maxRentVnd, 2_500_000);
  assert.equal(parseIntent("Phòng trọ dưới 2tr5", now)?.filters.maxRentVnd, 2_500_000);
  assert.equal(parseIntent("Phòng trọ tầm 2,5 triệu", now)?.filters.targetRentVnd, 2_500_000);
  assert.equal(parseIntent("Phòng trọ tầm 2.500.000đ", now)?.filters.targetRentVnd, 2_500_000);
  assert.equal(parseIntent("Tìm phòng 2,5 triệu", now)?.filters.targetRentVnd, 2_500_000);
  assert.equal(parseIntent("Tìm phòng 2.500.000đ", now)?.filters.targetRentVnd, 2_500_000);
  assert.equal(parseIntent("Sách dưới 80k", now)?.filters.maxPriceVnd, 80_000);
  assert.equal(parseIntent("Sách tối đa 100 ngàn", now)?.filters.maxPriceVnd, 100_000);
  assert.equal(parseIntent("Phòng trọ tầm 3 củ", now)?.filters.targetRentVnd, 3_000_000);
});

test("TC001: validates strict rent bounds against actual public housing rows", () => {
  const strict = parseIntent("Chỉ phòng trọ CS2 Thủ Đức có máy lạnh còn hai chỗ", now);
  assert.equal(strict?.filters.campus, "CS2_THU_DUC");
  assert.equal(strict?.filters.minSlots, 2);
  assert.deepEqual(strict?.filters.requiredAmenities, ["AIR_CONDITIONER"]);
  assert.equal(isIntent(strict), true);
  assert.equal(parseIntent("Tìm phòng trọ tại Thủ Đức", now)?.filters.campus, undefined);
  assert.equal(parseIntent("Tìm phòng trọ tại Thủ Đức", now)?.filters.location, "thu duc");
  assert.equal(parseIntent("Tìm phòng trọ Tô Ký", now)?.filters.location, "to ky");
  assert.equal(parseIntent("Tìm phòng trọ gần CS1", now)?.filters.campus, "CS1_QUANG_TRUNG");

  const intent = parseIntent("Tìm phòng trọ dưới 2 triệu", now);
  const rows = [
    { id: id(1), title: "Phòng A", campus: "CS1_QUANG_TRUNG", type: "ROOM_FOR_RENT", monthly_rent_vnd: 1_900_000, available_slots: 2, amenities: [], address_label: "Võ Oanh 12", status: "OPEN", contact_phone: "0901234567" },
    { id: id(4), title: "Phòng at limit", campus: "CS1_QUANG_TRUNG", type: "ROOM_FOR_RENT", monthly_rent_vnd: 2_000_000, available_slots: 2, amenities: [], address_label: "Võ Oanh 13", status: "OPEN" },
    { id: id(2), title: "Phòng B", campus: "CS1_QUANG_TRUNG", type: "ROOM_FOR_RENT", monthly_rent_vnd: 2_000_000, available_slots: 2, amenities: [], address_label: "Võ Oanh 14", status: "OPEN" },
    { id: id(3), title: "Phòng C", campus: "CS1_QUANG_TRUNG", type: "ROOM_FOR_RENT", monthly_rent_vnd: 1_000_000, available_slots: 2, amenities: [], address_label: "Võ Oanh 16", status: "PENDING" },
  ];
  const result = search(intent, rows, now);
  assert.deepEqual(result.map((item) => item.id), [id(1)]);
  assert.equal(result[0].priceVnd, 1_900_000);
  assert.equal(result[0].location, "CS1 · Võ Oanh");
  assert.equal("contact_phone" in result[0], false);
});

test("filters books and emits only safe fields", () => {
  const sale = parseIntent("Chỉ tìm sách bán Giải tích dưới 100k", now);
  assert.equal(sale?.topic, "BOOK_SEARCH");
  assert.equal(sale?.filters.maxPriceVnd, 100_000);
  assert.equal(sale?.filters.dealType, "SALE");
  const rows = [
    { id: id(10), title: "Giải tích 1", subject: "Giải tích", condition: "GOOD", deal_type: "SALE", price_vnd: 90_000, status: "AVAILABLE", seller_name: "A", contact: "secret" },
    { id: id(11), title: "Giải tích 2", subject: "Giải tích", condition: "GOOD", deal_type: "SALE", price_vnd: 100_000, status: "AVAILABLE" },
    { id: id(12), title: "Giải tích 3", subject: "Giải tích", condition: "GOOD", deal_type: "EXCHANGE", price_vnd: null, status: "AVAILABLE" },
    { id: id(13), title: "Giải tích 4", subject: "Giải tích", condition: "GOOD", deal_type: "SALE", price_vnd: 50_000, status: "SOLD" },
  ];
  const result = search(sale, rows, now);
  assert.deepEqual(result.map((item) => item.id), [id(10)]);
  assert.equal(result[0].dealType, "SALE");
  assert.equal("contact" in result[0], false);
});

test("applies Vietnam date and effective event status", () => {
  const today = parseIntent("Sự kiện hôm nay đang diễn ra", now);
  assert.equal(today?.filters.fromDate, "2026-12-14");
  const rows = [
    { id: id(20), title: "Workshop", category: "CAREER", campus: "CS1_QUANG_TRUNG", location: "Hall 1", status: "PUBLISHED", start_at: "2026-12-14T03:00:00Z", end_at: "2026-12-14T05:00:00Z", registration_deadline: "2026-12-14T02:00:00Z", max_participants: 10, current_registered: 9 },
    { id: id(21), title: "Ended", status: "PUBLISHED", start_at: "2026-12-13T03:00:00Z", end_at: "2026-12-13T05:00:00Z", max_participants: 10, current_registered: 0 },
    { id: id(22), title: "Draft", status: "DRAFT", start_at: "2026-12-14T04:30:00Z", end_at: "2026-12-14T06:00:00Z", max_participants: 10, current_registered: 0 },
  ];
  const result = search(today, rows, now);
  assert.deepEqual(result.map((item) => item.id), [id(20)]);
  assert.equal(result[0].registrationOpen, false);
  assert.equal(result[0].category, "CAREER");
  assert.equal(result[0].location, "CS1 · Võ Oanh");
});

test("context follow-ups keep same-topic hard constraints and replace explicit filters", () => {
  const first = parseIntent("Tìm phòng dưới 3 triệu", now);
  const followup = parseIntent("còn dưới 2 triệu thì sao?", now, first);
  assert.equal(followup?.filters.maxRentVnd, 2_000_000);
  assert.equal(followup?.filters.maxRentInclusive, false);
  assert.equal(followup?.topic, "HOUSING_SEARCH");
  const campus = parseIntent("chỉ CS2", now, followup);
  assert.equal(campus?.filters.campus, "CS2_THU_DUC");
  assert.equal(campus?.filters.maxRentVnd, 2_000_000);
  assert.equal(parseIntent("Tìm workshop", now, campus)?.topic, "EVENT_SEARCH");

  const maximum = parseIntent("Tìm phòng dưới 3 triệu", now);
  const target = parseIntent("tầm 2 triệu", now, maximum);
  const replacement = parseIntent("dưới 1 triệu", now, target);
  assert.equal(replacement?.filters.maxRentVnd, 1_000_000);
  assert.equal("targetRentVnd" in (replacement?.filters ?? {}), false);
  assert.equal(isIntent(replacement), true);
});

test("exact book title follow-up uses equality, not substring matching", () => {
  const intent = parseIntent("Chỉ tìm sách đúng tên Giải tích", now);
  assert.equal(intent?.filters.keywords?.[0], "giai tich");
  assert.equal(intent?.filters.exactTitle, true);
  const rows = [
    { id: id(30), title: "Giải tích", subject: "Toán", condition: "NEW", deal_type: "SALE", price_vnd: 80_000, status: "AVAILABLE" },
    { id: id(31), title: "Giải tích nâng cao", subject: "Toán", condition: "NEW", deal_type: "SALE", price_vnd: 80_000, status: "AVAILABLE" },
  ];
  assert.deepEqual(search(intent, rows, now).map((item) => item.id), [id(30)]);
});

test("TC054: same-subject books are alternatives when the title differs", () => {
  const intent = parseIntent("Tìm sách cơ sở dữ liệu", now);
  const result = search(intent, [{
    id: id(40), title: "Nhập môn dữ liệu", subject: "Cơ sở dữ liệu", condition: "GOOD",
    deal_type: "SALE", price_vnd: 90_000, status: "AVAILABLE",
  }], now);
  assert.equal(result[0].matchType, "ALTERNATIVE");
  assert.deepEqual(result[0].differences, ["KEYWORDS"]);
});

test("TC106: an unresolved deictic book subject needs clarification", () => {
  assert.equal(parseIntent("Tìm sách môn đó", now), null);
});

test("TC107: next-month event queries with an unresolved location need clarification", () => {
  assert.equal(parseIntent("Tìm sự kiện tháng tới ở đó", now), null);
});

test("TC173: rejects a normalized impossible calendar date", () => {
  assert.equal(parseIntent("Sự kiện chỉ ngày 31/02/2027", now), null);
});

test("TC175: unsupported campus or hard location never becomes an empty filter", () => {
  assert.equal(parseIntent("Tìm phòng chỉ CS4", now), null);
  assert.equal(parseIntent("Tìm phòng chỉ ở Quận 7", now), null);
});

test("TC176: unsupported mandatory amenities are clarified, not ignored", () => {
  assert.equal(parseIntent("Tìm phòng bắt buộc có thang máy", now), null);
});

test("spoken amounts and paired strict bounds preserve every price constraint", () => {
  const words = parseIntent("Tìm phòng dưới hai triệu", now);
  assert.equal(words?.filters.maxRentVnd, 2_000_000);
  const range = parseIntent("Tìm phòng dưới 2 triệu và trên 1 triệu", now);
  assert.equal(range?.filters.minRentVnd, 1_000_000);
  assert.equal(range?.filters.minRentInclusive, false);
  assert.equal(range?.filters.maxRentVnd, 2_000_000);
  assert.equal(range?.filters.maxRentInclusive, false);
});

test("strict minimum rent excludes its exact boundary", () => {
  const intent = parseIntent("Tìm phòng trên 2 triệu", now);
  const rows = [
    { id: id(50), title: "At minimum", type: "ROOM_FOR_RENT", campus: "CS1_QUANG_TRUNG", status: "OPEN", monthly_rent_vnd: 2_000_000, available_slots: 1 },
    { id: id(51), title: "Above minimum", type: "ROOM_FOR_RENT", campus: "CS1_QUANG_TRUNG", status: "OPEN", monthly_rent_vnd: 2_000_001, available_slots: 1 },
  ];
  assert.deepEqual(search(intent, rows, now).map((item) => item.id), [id(51)]);
});

test("local preference and required filters stay separate across same-topic follow-ups", () => {
  const intent = parseIntent("Tìm phòng trọ ưu tiên CS2 và bắt buộc có máy lạnh", now);
  assert.ok(intent?.soft.includes("campus"));
  assert.ok(intent?.hard.includes("requiredAmenities"));
  const followup = parseIntent("thêm ban công", now, intent);
  assert.deepEqual(followup?.filters.requiredAmenities, ["AIR_CONDITIONER", "BALCONY"]);
  assert.equal(isIntent(followup), true);
});

test("rejects unsupported mandatory campus values generically while preserving supported campuses", () => {
  for (const campus of ["CS4", "CS5", "CS9", "cơ sở bốn", "cơ sở 12", "campus 7"]) {
    assert.equal(parseIntent(`Tìm phòng chỉ ${campus}`, now), null, campus);
  }
  for (const campus of ["CS1", "CS2", "CS3", "cơ sở một", "cơ sở hai", "cơ sở ba"]) {
    const intent = parseIntent(`Tìm phòng chỉ ${campus}`, now);
    assert.ok(intent, campus);
    assert.ok(intent.hard.includes("campus"), campus);
  }
});

test("rejects every unresolved required amenity without dropping valid hard filters", () => {
  for (const amenity of ["hồ bơi", "thang máy", "sân tennis", "phòng xông hơi"]) {
    assert.equal(parseIntent(`Tìm phòng bắt buộc có ${amenity}`, now), null, amenity);
  }
  for (const amenity of ["máy lạnh", "ban công", "wifi", "bãi xe", "máy giặt"]) {
    const intent = parseIntent(`Tìm phòng bắt buộc có ${amenity} dưới 2 triệu còn 2 chỗ`, now);
    assert.ok(intent, amenity);
    assert.ok(intent.hard.includes("requiredAmenities"), amenity);
    assert.equal(intent.filters.maxRentVnd, 2_000_000);
    assert.equal(intent.filters.minSlots, 2);
  }
  assert.equal(parseIntent("Tìm phòng bắt buộc có máy lạnh và hồ bơi", now), null);
});

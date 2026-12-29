import test from "node:test";
import assert from "node:assert/strict";
import { canAttemptContextlessRecovery, canContinueRegulationContext, canContinueSearchContext } from "../functions/student-assistant/conversation-routing.ts";
import { parseIntentResult, parseIntent } from "../functions/student-assistant/search.ts";

const now = Date.parse("2026-12-29T03:00:00Z");
const topics = ["HOUSING_SEARCH", "EVENT_SEARCH", "BOOK_SEARCH", "LOST_FOUND_SEARCH"];
const initial = {
  HOUSING_SEARCH: "Tìm phòng trọ dưới 3 triệu",
  EVENT_SEARCH: "Tìm sự kiện đang diễn ra",
  BOOK_SEARCH: "Tìm sách Giải tích dưới 120k",
  LOST_FOUND_SEARCH: "Mình mất ví",
};

test("bare references, thanks and small talk do not inherit any search or regulation topic or invoke recovery", () => {
  for (const question of ["Còn không?", "Bao nhiêu?", "Cái đó thì sao?", "Chào bạn", "Cảm ơn", "Tìm tiếp", "cho mình hỏi chút", "Ngày mai có mưa không?", "Bạn khoẻ không?"]) {
    for (const topic of topics) {
      assert.equal(canContinueSearchContext(question, topic), false, question + " " + topic);
      const previous = parseIntent(initial[topic], now);
      assert.ok(previous, topic);
      assert.equal(parseIntentResult(question, now, previous).intent, null, question + " " + topic);
    }
    assert.equal(canContinueRegulationContext(question), false, question);
    assert.equal(canAttemptContextlessRecovery(question), false, question);
  }
});

test("relative constraints need the relevant established domain; contextless campus/date/price never selects housing", () => {
  const cases = [
    ["còn dưới 2 triệu thì sao?", ["HOUSING_SEARCH", "BOOK_SEARCH"]],
    ["chỉ CS2", ["HOUSING_SEARCH", "EVENT_SEARCH"]],
    ["thêm ban công", ["HOUSING_SEARCH"]],
    ["ngày mai", ["EVENT_SEARCH"]],
    ["trao đổi", ["BOOK_SEARCH"]],
    ["chỉ thẻ sinh viên", ["LOST_FOUND_SEARCH"]],
  ];
  for (const [question, matching] of cases) {
    assert.equal(canAttemptContextlessRecovery(question), false, question);
    assert.equal(parseIntentResult(question, now).intent, null, question);
    for (const topic of topics) assert.equal(canContinueSearchContext(question, topic), matching.includes(topic), question + " " + topic);
  }
  assert.equal(canContinueRegulationContext("Còn K2025 thì sao?"), true);
  assert.equal(canContinueRegulationContext("Thời hạn bao lâu?"), true);
  assert.equal(canContinueRegulationContext("ngày mai"), false);
});

test("prior hard filters preserved for valid relative requests and explicit topic switch does not carry stale filters", () => {
  const housing = parseIntent(initial.HOUSING_SEARCH, now);
  const filtered = parseIntent("chỉ CS2", now, housing);
  assert.equal(filtered.filters.maxRentVnd, 3000000);
  assert.equal(filtered.filters.campus, "CS2_THU_DUC");
  const event = parseIntent("Tìm sự kiện ngày mai", now, filtered);
  assert.equal(event.topic, "EVENT_SEARCH");
  assert.equal(event.filters.campus, undefined);
  assert.equal(event.filters.maxRentVnd, undefined);
  const nextEvent = parseIntent("tuần sau", now, event);
  assert.equal(nextEvent.topic, "EVENT_SEARCH");
  assert.notEqual(nextEvent.filters.fromDate, event.filters.fromDate);
  assert.equal(canAttemptContextlessRecovery("Cuối tuần này có gì vui về công nghệ không?"), true);
  assert.equal(canAttemptContextlessRecovery("Tìm phòng trọ thoáng mát"), true);
});

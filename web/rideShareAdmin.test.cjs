const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const ts = require("typescript");

function loadRideShareAdmin() {
  const source = fs.readFileSync(`${__dirname}/src/utils/rideShareAdmin.ts`, "utf8");
  const code = ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
  }).outputText;
  const mod = { exports: {} };
  new Function("module", "exports", code)(mod, mod.exports);
  return mod.exports;
}

const {
  normalizeReportFilter,
  reasonLabel,
  reportStatusLabel,
  postStatusLabel,
  campusLabel,
  directionLabel,
  roleLabel,
  formatMatchRate,
  buildResolvePayload,
  formatRideTripSummary,
  formatVietnamTimestamp,
  rideParticipants,
  canModerateRide,
  rideStatusOptions,
} = loadRideShareAdmin();

test("match columns consistently identify driver and passenger regardless of who posted", () => {
  assert.deepEqual(rideParticipants({ role: "DRIVER", author: "A", requester: "B" }), ["A", "B"]);
  assert.deepEqual(rideParticipants({ role: "PASSENGER", author: "A", requester: "B" }), ["B", "A"]);
});

test("only live posts and pending or confirmed matches can be moderated", () => {
  for (const kind of ["posts", "matches"]) {
    const statuses = Object.keys(rideStatusOptions(kind));
    assert.equal(statuses.length, 5);
    assert.deepEqual(statuses.filter((status) => canModerateRide(kind, status)),
      kind === "posts" ? ["OPEN", "MATCHED"] : ["PENDING", "CONFIRMED"]);
    assert.equal(canModerateRide(kind, "UNKNOWN"), false);
  }
});

test("normalizeReportFilter accepts valid filters and falls back to OPEN", () => {
  assert.equal(normalizeReportFilter("OPEN"), "OPEN");
  assert.equal(normalizeReportFilter("REVIEWED"), "REVIEWED");
  assert.equal(normalizeReportFilter("DISMISSED"), "DISMISSED");
  assert.equal(normalizeReportFilter("ALL"), "ALL");
  assert.equal(normalizeReportFilter(" reviewed "), "REVIEWED");
  assert.equal(normalizeReportFilter("all"), "ALL");
  assert.equal(normalizeReportFilter("PENDING"), "OPEN");
  assert.equal(normalizeReportFilter(""), "OPEN");
  assert.equal(normalizeReportFilter(null), "OPEN");
  assert.equal(normalizeReportFilter(undefined), "OPEN");
  assert.equal(normalizeReportFilter(42), "OPEN");
});

test("reasonLabel maps all six ride report reasons to Vietnamese labels", () => {
  assert.equal(reasonLabel("NO_SHOW"), "Không đến điểm hẹn");
  assert.equal(reasonLabel("HARASSMENT"), "Quấy rối / hành vi không phù hợp");
  assert.equal(reasonLabel("UNSAFE_DRIVING"), "Lái xe không an toàn");
  assert.equal(reasonLabel("FAKE_INFO"), "Thông tin sai sự thật");
  assert.equal(reasonLabel("COMMERCIAL"), "Dấu hiệu chạy dịch vụ / thương mại");
  assert.equal(reasonLabel("OTHER"), "Khác");
  assert.equal(reasonLabel("no_show"), "Không đến điểm hẹn");
  assert.equal(reasonLabel(null), "Khác");
  assert.equal(reasonLabel("CUSTOM_CODE"), "CUSTOM_CODE");
});

test("status, campus, direction, and role labels format Vietnamese UI text cleanly", () => {
  assert.equal(reportStatusLabel("OPEN"), "Đang mở");
  assert.equal(reportStatusLabel("REVIEWED"), "Đã xử lý");
  assert.equal(reportStatusLabel("DISMISSED"), "Đã bỏ qua");
  assert.equal(postStatusLabel("MATCHED"), "Đã ghép");
  assert.equal(postStatusLabel("CANCELLED"), "Đã hủy");
  assert.equal(postStatusLabel("EXPIRED"), "Hết hạn");
  assert.equal(campusLabel("CS1_QUANG_TRUNG"), "CS1 Võ Oanh");
  assert.equal(campusLabel("CS2_THU_DUC"), "CS2 Thủ Đức");
  assert.equal(campusLabel("CS3_TO_KY"), "CS3 Tô Ký");
  assert.equal(campusLabel(null), "Chưa rõ cơ sở");
  assert.equal(campusLabel("CS9_UNKNOWN"), "CS9_UNKNOWN");
  assert.equal(directionLabel("TO_CAMPUS"), "Đến cơ sở");
  assert.equal(directionLabel("FROM_CAMPUS"), "Từ cơ sở về");
  assert.equal(directionLabel("CAMPUS_TO_CAMPUS"), "Giữa 2 cơ sở");
  assert.equal(roleLabel("DRIVER"), "Tài xế");
  assert.equal(roleLabel("PASSENGER"), "Người đi ghép");
});

test("formatMatchRate guards zero and invalid denominators", () => {
  assert.equal(formatMatchRate(0, 0), "—");
  assert.equal(formatMatchRate(3, 0), "—");
  assert.equal(formatMatchRate(3, -1), "—");
  assert.equal(formatMatchRate(Number.NaN, 4), "—");
  assert.equal(formatMatchRate(0, 10), "0%");
  assert.equal(formatMatchRate(3, 4), "75%");
  assert.equal(formatMatchRate(2, 3), "67%");
  assert.equal(formatMatchRate(5, 4), "100%");
});

test("buildResolvePayload trims note and includes p_report_id only when passed", () => {
  assert.deepEqual(
    buildResolvePayload({
      status: "REVIEWED",
      closePost: true,
      note: "  Đã xác minh và nhắc nhở tài xế  ",
    }),
    {
      p_status: "REVIEWED",
      p_close_post: true,
      p_note: "Đã xác minh và nhắc nhở tài xế",
    }
  );

  assert.deepEqual(
    buildResolvePayload({
      reportId: "  rep-123  ",
      status: "DISMISSED",
      closePost: false,
      note: null,
    }),
    {
      p_report_id: "rep-123",
      p_status: "DISMISSED",
      p_close_post: false,
      p_note: "",
    }
  );

  assert.deepEqual(
    buildResolvePayload({
      reportId: "   ",
      status: "DISMISSED",
      closePost: 0,
      note: undefined,
    }),
    {
      p_status: "DISMISSED",
      p_close_post: false,
      p_note: "",
    }
  );
});

test("formatRideTripSummary and formatVietnamTimestamp handle missing and valid values", () => {
  assert.equal(formatRideTripSummary(null), "Không gắn chuyến");
  assert.equal(
    formatRideTripSummary({
      direction: "TO_CAMPUS",
      area_label: "Ngã tư Hàng Xanh",
      destination_campus: "CS3_TO_KY",
    }),
    "Ngã tư Hàng Xanh -> CS3 Tô Ký"
  );
  assert.equal(
    formatRideTripSummary({
      direction: "FROM_CAMPUS",
      area_label: "Bình Thạnh",
      origin_campus: "CS1_QUANG_TRUNG",
    }),
    "CS1 Võ Oanh -> Bình Thạnh"
  );
  assert.equal(
    formatRideTripSummary({
      direction: "CAMPUS_TO_CAMPUS",
      origin_campus: "CS1_QUANG_TRUNG",
      destination_campus: "CS2_THU_DUC",
    }),
    "CS1 Võ Oanh -> CS2 Thủ Đức"
  );
  assert.equal(formatVietnamTimestamp(null), "—");
  assert.equal(formatVietnamTimestamp("not-a-date"), "—");
  assert.match(formatVietnamTimestamp("2026-12-31T06:30:00Z"), /2026/);
});

test("shared trips only accept complete bearer fragments", () => {
  const { tripToken } = loadRideShareAdmin();
  const token = "f".repeat(64);
  assert.equal(tripToken("#" + token), token);
  for (const invalid of ["", "#", token, "?token=" + token, "#" + token + "&t", "#" + "g".repeat(64)]) {
    assert.equal(tripToken(invalid), null);
  }
});

test("an incident location is hidden at either expiry, after closure or for a different admin", () => {
  const { incidentVisible } = loadRideShareAdmin();
  const issue = { mine: true, until: "2027-01-01T00:15Z", consent: "2027-01-01T00:12Z" };
  const now = Date.parse("2027-01-01T00:11Z");
  assert.equal(incidentVisible(issue, now), true);
  assert.equal(incidentVisible({ ...issue, closed: issue.until }, now), false);
  assert.equal(incidentVisible({ ...issue, mine: false }, now), false);
  assert.equal(incidentVisible(issue, Date.parse(issue.consent)), false);
  assert.equal(incidentVisible({ ...issue, until: "invalid" }, now), false);
});

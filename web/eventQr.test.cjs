const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");

function loadEventQr() {
  const src = fs.readFileSync(
    path.join(__dirname, "src/utils/eventQr.ts"),
    "utf8"
  );
  const code = ts.transpileModule(src, {
    compilerOptions: {
      module: ts.ModuleKind.CommonJS,
      target: ts.ScriptTarget.ES2020,
      esModuleInterop: true,
    },
  }).outputText;
  const mod = { exports: {} };
  new Function("require", "module", "exports", code)(
    require,
    mod,
    mod.exports
  );
  return mod.exports;
}

const EVENT_UUID = "11111111-1111-1111-1111-111111111111";
const USER_UUID = "22222222-2222-2222-2222-222222222222";
const EPOCH = "1795840000";
const NONCE = "0123456789abcdef0123456789abcdef";
const HMAC =
  "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

const VALID_EVENT_QR = `EVQR.${EVENT_UUID}.${EPOCH}.${NONCE}.${HMAC}`;
const VALID_TICKET_QR = `${EVENT_UUID}.${USER_UUID}.${HMAC}`;
const LEGACY_TICKET_QR = `${EVENT_UUID}.${USER_UUID}.${EPOCH}.${NONCE}.${HMAC}`;

test("classifyScannedQr phân biệt đúng EVQR, vé sinh viên 3 phần, 5 phần và mã rác", () => {
  const { classifyScannedQr } = loadEventQr();

  assert.deepEqual(classifyScannedQr(`  ${VALID_EVENT_QR}  `), {
    kind: "event",
    token: VALID_EVENT_QR,
  });
  assert.deepEqual(classifyScannedQr(VALID_TICKET_QR), {
    kind: "student_ticket",
    token: VALID_TICKET_QR,
  });
  assert.deepEqual(classifyScannedQr(LEGACY_TICKET_QR), {
    kind: "student_ticket",
    token: LEGACY_TICKET_QR,
  });
  assert.deepEqual(classifyScannedQr("   "), { kind: "unrecognized" });
  assert.deepEqual(classifyScannedQr("https://uth.edu.vn"), {
    kind: "unrecognized",
  });
  assert.deepEqual(
    classifyScannedQr(`EVQR.${EVENT_UUID}.${EPOCH}.${NONCE}.badhex`),
    { kind: "unrecognized" }
  );
});

test("parseQrErrorCode ưu tiên token dài hơn và nhận diện đủ mã lỗi cụ thể", () => {
  const { parseQrErrorCode, formatQrErrorMessage } = loadEventQr();

  assert.equal(parseQrErrorCode({ message: "EVENT_QR_EXPIRED" }), "EVENT_QR_EXPIRED");
  assert.equal(parseQrErrorCode({ message: "QR_EXPIRED" }), "QR_EXPIRED");
  assert.equal(parseQrErrorCode({ message: "CHECKIN_NOT_STARTED" }), "CHECKIN_NOT_STARTED");
  assert.equal(parseQrErrorCode({ message: "CHECKIN_NOT_OPEN" }), "CHECKIN_NOT_OPEN");
  assert.equal(
    parseQrErrorCode({
      code: "PGRST202",
      message: "Could not find the function public.self_check_in_event_qr",
    }),
    "EVENT_QR_RPC_MISSING"
  );
  assert.equal(
    parseQrErrorCode(new TypeError("Failed to fetch")),
    "NETWORK"
  );

  const codes = [
    "INVALID_QR",
    "QR_EXPIRED",
    "EVENT_QR_EXPIRED",
    "CHECKIN_NOT_STARTED",
    "CHECKIN_CLOSED",
    "NOT_REGISTERED",
    "REGISTRATION_CANCELLED",
    "STUDENT_NOT_VERIFIED",
    "EVENT_NOT_PUBLISHED",
    "EVENT_CANCELLED",
    "EVENT_COMPLETED",
    "WRONG_QR_TYPE_FOR_STUDENT",
    "WRONG_QR_TYPE_FOR_ORGANIZER",
    "EVENT_QR_RPC_MISSING",
  ];
  for (const code of codes) {
    const msg = formatQrErrorMessage(code);
    assert.ok(msg.length > 10, `${code}: missing Vietnamese message`);
  }
});

test("executeTwoWayQrScan cho phép sinh viên tự quét EVQR và báo lỗi chi tiết từng case", async () => {
  const { executeTwoWayQrScan } = loadEventQr();

  const calls = [];
  const client = {
    rpc: async (fn, args) => {
      calls.push([fn, args]);
      return {
        data: {
          status: "CHECKED_IN",
          checked_in_at: "2026-11-28T12:00:00Z",
          event_title: "Hội thảo AI",
        },
        error: null,
      };
    },
  };

  const ok = await executeTwoWayQrScan(client, VALID_EVENT_QR, "student");
  assert.equal(ok.outcome, "checked_in");
  assert.equal(ok.eventTitle, "Hội thảo AI");
  assert.equal(ok.direction, "student_self");
  assert.deepEqual(calls, [
    ["self_check_in_event_qr", { p_token: VALID_EVENT_QR }],
  ]);

  const errorCases = [
    "EVENT_QR_EXPIRED",
    "CHECKIN_NOT_STARTED",
    "CHECKIN_CLOSED",
    "NOT_REGISTERED",
    "REGISTRATION_CANCELLED",
    "STUDENT_NOT_VERIFIED",
    "EVENT_CANCELLED",
    "EVENT_COMPLETED",
  ];
  for (const errCode of errorCases) {
    const errClient = {
      rpc: async () => ({ data: null, error: { message: errCode } }),
    };
    const res = await executeTwoWayQrScan(errClient, VALID_EVENT_QR, "student");
    assert.equal(res.outcome, "error");
    assert.equal(res.code, errCode);
  }
});

test("executeTwoWayQrScan chặn sinh viên và giảng viên quét vé sinh viên, không gọi RPC", async () => {
  const { executeTwoWayQrScan } = loadEventQr();
  let rpcCount = 0;
  const client = {
    rpc: async () => {
      rpcCount += 1;
      return { data: null, error: null };
    },
  };

  for (const role of ["student", "lecturer"]) {
    const wrongType = await executeTwoWayQrScan(
      client,
      VALID_TICKET_QR,
      role
    );
    assert.equal(wrongType.outcome, "error");
    assert.equal(wrongType.code, "WRONG_QR_TYPE_FOR_STUDENT");
    assert.equal(rpcCount, 0);
  }

  const invalid = await executeTwoWayQrScan(client, "random-text", "organizer");
  assert.equal(invalid.outcome, "error");
  assert.equal(invalid.code, "INVALID_QR");
  assert.equal(rpcCount, 0);
});

test("executeTwoWayQrScan hỗ trợ organizer/admin quét cả 2 chiều", async () => {
  const { executeTwoWayQrScan } = loadEventQr();
  const called = [];
  const client = {
    rpc: async (fn) => {
      called.push(fn);
      return {
        data: {
          status: "ALREADY_CHECKED_IN",
          checked_in_at: "2026-11-28T12:00:00Z",
          event_title: "Hội thảo AI",
        },
        error: null,
      };
    },
  };

  const r1 = await executeTwoWayQrScan(client, VALID_TICKET_QR, "organizer");
  const r2 = await executeTwoWayQrScan(client, VALID_EVENT_QR, "admin");
  assert.equal(r1.outcome, "already_checked_in");
  assert.equal(r1.direction, "organizer_scan");
  assert.equal(r2.outcome, "already_checked_in");
  assert.equal(r2.direction, "student_self");
  assert.deepEqual(called, [
    "check_in_ticket_qr_with_result",
    "self_check_in_event_qr",
  ]);
});

test("executeTwoWayQrScan rejects malformed RPC data without reporting a successful check-in", async () => {
  const { executeTwoWayQrScan } = loadEventQr();
  for (const data of [null, undefined, false, 42, "CHECKED_IN", [], {}, { status: 42 }]) {
    const result = await executeTwoWayQrScan(
      { rpc: async () => ({ data, error: null }) },
      VALID_EVENT_QR,
      "student"
    );
    assert.equal(result.outcome, "error");
    assert.equal(result.code, "UNKNOWN");
  }
});

test("executeTwoWayQrScan only exposes string metadata from a successful RPC", async () => {
  const { executeTwoWayQrScan } = loadEventQr();
  const result = await executeTwoWayQrScan(
    { rpc: async () => ({
      data: { status: "CHECKED_IN", checked_in_at: 123, event_title: { text: "invalid" } },
      error: null,
    }) },
    VALID_EVENT_QR,
    "student"
  );
  assert.equal(result.outcome, "checked_in");
  assert.equal(result.checkedInAt, "");
  assert.equal(result.eventTitle, undefined);
});

test("Migration 20261130000000_event_self_check_in_qr.sql tuân thủ security definer & grants", () => {
  const sql = fs.readFileSync(
    path.join(
      __dirname,
      "../supabase/migrations/20261130000000_event_self_check_in_qr.sql"
    ),
    "utf8"
  );
  assert.ok(sql.includes("public.issue_event_checkin_qr(p_event_id uuid)"));
  assert.ok(sql.includes("public.self_check_in_event_qr(p_token text)"));
  assert.ok(sql.includes("security definer"));
  assert.ok(sql.includes("set search_path = ''"));
  assert.ok(
    sql.includes(
      "revoke all on function public.issue_event_checkin_qr(uuid), public.self_check_in_event_qr(text) from public, anon, authenticated"
    )
  );
  assert.ok(
    sql.includes(
      "grant execute on function public.issue_event_checkin_qr(uuid), public.self_check_in_event_qr(text) to authenticated"
    )
  );
});

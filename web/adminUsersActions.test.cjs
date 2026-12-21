const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");

function loadActions(user, promptValue, confirmValue = false) {
  const calls = [];
  const elements = [];
  const rowActionsMarker = () => {};
  const react = {
    createElement(type, props, ...children) {
      const element = { type, props: { ...props, children } };
      elements.push(element);
      return element;
    },
  };
  let stateIndex = 0;
  const mocks = {
    react: { __esModule: true, default: react, useState: (initial) => {
      const index = stateIndex++;
      return [index === 0 ? [user] : index === 3 ? false : initial, () => {}];
    }, useRef: () => ({ current: null }), useEffect: () => {}, useCallback: (fn) => fn },
    "@/components/layout/AdminLayout": { AdminLayout: () => {} },
    "@/components/admin/AdminWorklistToolbar": { AdminWorklistToolbar: () => {} },
    "@/components/admin/AdminRowActions": { AdminRowActions: rowActionsMarker },
    "@/utils/supabase-client": { supabaseBrowserClient: { rpc: async (...args) => { calls.push(args); return { error: null }; } } },
    "lucide-react": { CheckCircle: () => {}, ChevronDown: () => {}, ChevronUp: () => {}, RefreshCw: () => {} },
    "@refinedev/core": { useGetIdentity: () => ({ data: { id: "actor" } }) },
    "@/utils/roles": { normalizeRole: (role) => role, ROLE_META: { student: { shortLabel: "Sinh viên", badgeClass: "", summary: "" }, organizer: { shortLabel: "Ban tổ chức", badgeClass: "", summary: "" } } },
    "@/utils/adminWorklistFilters": { parseAdminUsersVerificationFilter: () => "ALL" },
    "@/utils/adminUsers": { ADMIN_USERS_PAGE_SIZE: 25, getStudentIdStatus: () => "pending", requiresRoleChangeConfirmation: () => false },
  };
  global.window = { prompt: () => promptValue, confirm: () => confirmValue };
  const source = fs.readFileSync(path.join(__dirname, "src/app/admin/users/page.tsx"), "utf8");
  const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, jsx: ts.JsxEmit.React, esModuleInterop: true } }).outputText;
  const mod = { exports: {} };
  new Function("require", "module", "exports", code)((name) => {
    if (!(name in mocks)) throw new Error(`Unexpected import ${name}`);
    return mocks[name];
  }, mod, mod.exports);
  mod.exports.default();
  const row = elements.find((element) => element.type === rowActionsMarker)?.props;
  return { actions: row?.actions, primary: row?.primary, calls };
}

const pendingUser = {
  id: "user-1", email: "student@ut.edu.vn", display_name: "Sinh viên A", role: "student",
  student_id: "2251120001", student_id_verified: false, pendingStudentRequestId: "req-1",
};

test("rejection is available only for matched pending requests and sends a trimmed reason", async () => {
  const pending = loadActions(pendingUser, "  MSSV không khớp  ");
  pending.actions.find((action) => action.label === "Từ chối yêu cầu").onClick();
  await new Promise(setImmediate);
  assert.deepEqual(pending.calls, [["admin_review_student_verification", {
    p_request_id: "req-1", p_decision: "REJECTED", p_reason: "MSSV không khớp",
  }]]);
  const noRequest = loadActions({ ...pendingUser, pendingStudentRequestId: null }, "lý do");
  assert.equal(noRequest.actions.some((action) => action.label === "Từ chối yêu cầu"), false);
});

test("cancel and blank rejection reason make no write", async () => {
  for (const answer of [null, "  "]) {
    const result = loadActions(pendingUser, answer);
    result.actions.find((action) => action.label === "Từ chối yêu cầu").onClick();
    await new Promise(setImmediate);
    assert.deepEqual(result.calls, []);
  }
});

test("approval still requires confirmation", async () => {
  const cancelled = loadActions(pendingUser, null, false);
  cancelled.primary.onClick();
  await new Promise(setImmediate);
  assert.deepEqual(cancelled.calls, []);
  const confirmed = loadActions(pendingUser, null, true);
  confirmed.primary.onClick();
  await new Promise(setImmediate);
  assert.deepEqual(confirmed.calls, [["admin_review_student_verification", {
    p_request_id: "req-1", p_decision: "APPROVED", p_reason: null,
  }]]);
});

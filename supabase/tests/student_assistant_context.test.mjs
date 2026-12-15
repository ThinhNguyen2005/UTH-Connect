import assert from "node:assert/strict";
import test from "node:test";
import { issueContext, verifyContext } from "../functions/student-assistant/context.ts";
import { parseIntent } from "../functions/student-assistant/search.ts";

const now = Date.parse("2026-12-14T04:00:00.000Z");
const secret = "test-secret-0123456789-abcdefghij-ABCDEFGHIJ";
const intent = parseIntent("Tìm phòng trọ dưới 2 triệu", now);
const issue = (value = intent, subject = "student-a", session = "session-a", key = secret) => issueContext(value, subject, session, key, now);
const verify = (token, subject = "student-a", session = "session-a", key = secret, at = now) => verifyContext(token, subject, session, key, at);

test("TC110: signs a short validated filter context for a follow-up", async () => {
  const token = await issue();
  assert.ok(token?.startsWith("v1."));
  assert.deepEqual(await verify(token), intent);
});
test("context: binds signed context to its subject", async () => {
  const token = await issue();
  assert.equal(await verify(token, "student-b"), null);
});
test("context: binds signed context to the current session", async () => {
  const token = await issue();
  assert.equal(await verify(token, "student-a", "session-b"), null);
});
test("context: expires the signed token at the five-minute boundary", async () => {
  const token = await issue();
  assert.deepEqual(await verify(token, "student-a", "session-a", secret, now + 5 * 60 * 1000 - 1), intent);
  assert.equal(await verify(token, "student-a", "session-a", secret, now + 5 * 60 * 1000), null);
});
test("TC177: rejects tampered context tokens", async () => {
  const token = await issue();
  assert.equal(await verify(`${token.slice(0, -1)}x`), null);
});
test("context: refuses to issue a token without a session or strong secret", async () => {
  assert.equal(await issue(intent, "student-a", null), undefined);
  assert.equal(await issue(intent, "student-a", "session-a", "short"), undefined);
});

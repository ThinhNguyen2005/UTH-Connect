import assert from "node:assert/strict";
import { test } from "node:test";
import { getErrorMessage } from "./src/utils/errorMessage.ts";

test("preserves Error and Supabase-style object messages", () => {
  assert.equal(getErrorMessage(new Error("Network unavailable"), "Retry"), "Network unavailable");
  assert.equal(getErrorMessage({ message: "Permission denied", code: "42501" }, "Retry"), "Permission denied");
});

test("malformed thrown values produce the caller's fallback without crashing or rendering an object", () => {
  for (const value of [null, undefined, false, 42, "failure", {}, { message: "" }, { message: 42 }, { message: {} }]) {
    assert.equal(getErrorMessage(value, "Please try again"), "Please try again");
  }
});

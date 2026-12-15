import assert from "node:assert/strict";
import { test } from "node:test";
import { isRegistrationInput } from "./src/utils/registrationInput.ts";

test("registration input allows string fields and optional blank profile metadata", () => {
  assert.equal(isRegistrationInput({ email: "fixture@ut.edu.vn", password: "fixture-only", name: "QA", studentId: "12345678" }), true);
  assert.equal(isRegistrationInput({ email: "fixture@ut.edu.vn", password: "fixture-only", faculty: null }), true);
  // Required-field and domain/password checks still belong to auth-provider.
  assert.equal(isRegistrationInput({}), true);
});

test("registration input rejects malformed fields before trimming or passing credentials to Supabase", () => {
  for (const input of [null, undefined, [], "input", 42, { email: 42 }, { password: {} }, { name: [] }, { phoneNumber: false }]) {
    assert.equal(isRegistrationInput(input), false);
  }
  assert.equal(isRegistrationInput(Object.create({ name: 123 })), false);
});

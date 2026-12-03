import assert from "node:assert/strict";
import { test } from "node:test";
import {
  acceptsLegacyAuthCallback,
  normalizeAndValidateUthIdentifier,
  protectedAuthRedirect,
  safeAuthDestination,
} from "./src/utils/uth-auth.ts";

test("callback accepts only an internal redirect destination", () => {
  assert.equal(safeAuthDestination("/settings/security?tab=password"), "/settings/security?tab=password");
  for (const destination of ["https://example.invalid", "//example.invalid", "/\\example.invalid", "/.//example.invalid", "/%2foutside", "/%00", null]) {
    assert.equal(safeAuthDestination(destination), "/");
  }
});

test("normalizes both university domains and only 8–12 digit student IDs", () => {
  assert.equal(normalizeAndValidateUthIdentifier(" 12345678 "), "12345678@ut.edu.vn");
  assert.equal(normalizeAndValidateUthIdentifier("Student@UTH.EDU.VN"), "student@uth.edu.vn");
  assert.equal(normalizeAndValidateUthIdentifier("student@example.invalid"), null);
  assert.equal(normalizeAndValidateUthIdentifier("1234567"), null);
});

test("middleware uses live role and verification state for protected routes", () => {
  const user = { email: "student@ut.edu.vn", app_metadata: { role: "admin" } };
  const verified = { student_id: "12345678", student_id_verified: true };
  assert.equal(protectedAuthRedirect("/admin/users", null, null), "/login");
  assert.equal(protectedAuthRedirect("/events/create", user, null), "/student-verification");
  assert.equal(protectedAuthRedirect("/student-verification", user, null), null);
  assert.equal(protectedAuthRedirect("/settings/security", user, verified), null);
  assert.equal(protectedAuthRedirect("/admin/users", user, { ...verified, role: "student" }), "/");
  assert.equal(protectedAuthRedirect("/admin/users", user, { ...verified, role: "admin" }), null);
  assert.equal(protectedAuthRedirect("/books/create", { email: "legacy@example.invalid" }, verified), "/login?error=domain_restriction");
  assert.equal(acceptsLegacyAuthCallback("/login"), true);
  assert.equal(acceptsLegacyAuthCallback("/events"), false);
});

test("a failed profile lookup blocks protected pages and offers a retry", () => {
  const user = { email: "student@ut.edu.vn" };
  assert.equal(protectedAuthRedirect("/admin/users", user, null, true), "/student-verification?retry=profile");
  assert.equal(protectedAuthRedirect("/admin/users", null, null, true), "/login");
});

const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");

function loadAccessControl(role) {
  const source = fs.readFileSync(
    path.join(__dirname, "src/providers/access-control-provider.ts"),
    "utf8",
  );
  const code = ts.transpileModule(source, {
    compilerOptions: {
      module: ts.ModuleKind.CommonJS,
      target: ts.ScriptTarget.ES2020,
      esModuleInterop: true,
    },
  }).outputText;
  const mod = { exports: {} };
  const mockRequire = (id) => id === "./auth-provider"
    ? { authProvider: { getPermissions: async () => role } }
    : require(id);
  new Function("require", "module", "exports", code)(mockRequire, mod, mod.exports);
  return mod.exports.accessControlProvider;
}

test("organizers can publish scoped notices but only admins can edit or delete", async () => {
  const organizer = loadAccessControl("organizer");
  for (const action of ["list", "show", "create"]) {
    assert.equal((await organizer.can({ resource: "notifications", action })).can, true);
  }
  for (const action of ["edit", "delete"]) {
    assert.equal((await organizer.can({ resource: "notifications", action })).can, false);
  }
  assert.equal((await loadAccessControl("admin").can({ resource: "notifications", action: "delete" })).can, true);
});

test("students and organizers can use owner-scoped Lost & Found operations", async () => {
  for (const role of ["student", "organizer"]) {
    const access = loadAccessControl(role);
    for (const action of ["list", "show", "create", "edit", "delete"]) {
      assert.equal((await access.can({ resource: "lost_found_items", action })).can, true, `${role} ${action}`);
    }
  }
});

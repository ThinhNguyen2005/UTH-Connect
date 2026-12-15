const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");

function loadEventImages() {
  const src = fs.readFileSync(
    path.join(__dirname, "src/utils/eventImages.ts"),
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
  const stubClient = {
    storage: { from: () => ({ upload: async () => ({}), getPublicUrl: () => ({ data: { publicUrl: "" } }) }) },
  };
  new Function("require", "module", "exports", code)(
    (id) => {
      if (id.includes("supabase-client")) return { supabaseBrowserClient: stubClient };
      return require(id);
    },
    mod,
    mod.exports
  );
  return mod.exports;
}

test("buildEventBannerPath khớp policy bucket <uid>/<uuid>.webp", () => {
  const { buildEventBannerPath } = loadEventImages();
  assert.equal(
    buildEventBannerPath(
      "11111111-1111-1111-1111-111111111111",
      "22222222-2222-2222-2222-222222222222"
    ),
    "11111111-1111-1111-1111-111111111111/22222222-2222-2222-2222-222222222222.webp"
  );
});

test("isEventImagePublishable chỉ chấp nhận https", () => {
  const { isEventImagePublishable } = loadEventImages();
  assert.equal(isEventImagePublishable(null), false);
  assert.equal(isEventImagePublishable(undefined), false);
  assert.equal(isEventImagePublishable("  "), false);
  assert.equal(isEventImagePublishable("https://x.test/a.webp"), true);
  assert.equal(isEventImagePublishable("http://x.test/a.webp"), false);
});

test("EVENT_IMAGE_MAX_BYTES là 150KB", () => {
  const { EVENT_IMAGE_MAX_BYTES } = loadEventImages();
  assert.equal(EVENT_IMAGE_MAX_BYTES, 150 * 1024);
});

const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");
const React = require("react");

function load(file, mocks) {
  const code = ts.transpileModule(fs.readFileSync(path.join(__dirname, file), "utf8"), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, jsx: ts.JsxEmit.ReactJSX, esModuleInterop: true },
  }).outputText;
  const mod = { exports: {} };
  new Function("require", "module", "exports", code)(name => mocks[name] ?? require(name), mod, mod.exports);
  return mod.exports.default;
}

for (const [file, component, helper, fetchName, data] of [
  ["src/app/books/page.tsx", "books/BookMarket", "bookListings", "fetchBookListings", []],
  ["src/app/events/page.tsx", "events/EventsList", "eventListings", "fetchEventListings", { events: [], registeredEventIds: [] }],
  ["src/app/housing/page.tsx", "housing/HousingListings", "housingListings", "fetchHousingListings", []],
  ["src/components/home/HomeContent.tsx", "home/PortalHome", "homeData", "fetchHomeData", { stats: {}, notifications: [], events: [], housing: [], hasError: false }],
]) {
  test(`${file}: auth outage is retryable; a missing session still serves the guest`, async () => {
    let authError = { name: "AuthRetryableFetchError", message: "internal diagnostic" };
    let fetched = 0;
    const Page = load(file, {
      [`@/components/${component}`]: () => null,
      "@/utils/supabase-server": { createClient: () => ({ auth: { getUser: async () => ({ data: { user: null }, error: authError }) } }) },
      [`@/utils/${helper}`]: {
        [fetchName]: async () => { fetched++; return data; },
        normalizeEventCampus: () => "ALL", normalizeHousingCampus: () => "ALL",
        emptyHomeData: () => ({ ...data }),
      },
    });
    const failed = await Page({});
    assert.equal(fetched, 0);
    assert.ok(failed.props.initialError || failed.props.initialData?.hasError);
    assert.doesNotMatch(JSON.stringify(failed.props), /internal diagnostic/);
    authError = { name: "AuthSessionMissingError" };
    const guest = await Page({});
    assert.equal(fetched, 1);
    assert.equal(guest.props.initialUserId, null);
    assert.ok(!guest.props.initialError && !guest.props.initialData?.hasError);
  });
}

test("recovery redirect mounts outside the pending home data boundary", () => {
  const Redirect = () => null, Content = () => null;
  const Page = load("src/app/page.tsx", {
    "@/components/home/RecoveryRedirect": Redirect,
    "@/components/home/HomeContent": Content,
  });
  const [redirect, boundary] = React.Children.toArray(Page().props.children);
  assert.equal(redirect.type, Redirect);
  assert.equal(boundary.type, React.Suspense);
  assert.equal(boundary.props.children.type, Content);
});

const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");
const React = require("react");
const { renderToStaticMarkup } = require("react-dom/server");

test("extracted book card preserves owner actions and visitor detail link", async () => {
  const source = fs.readFileSync(path.join(__dirname, "src/components/books/BookListingCard.tsx"), "utf8");
  const code = ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, jsx: ts.JsxEmit.ReactJSX, esModuleInterop: true },
  }).outputText;
  const mod = { exports: {} };
  const mocks = {
    "next/link": ({ children, ...props }) => React.createElement("a", props, children),
    "next/image": () => null,
    "lucide-react": new Proxy({}, { get: () => () => null }),
    "@/components/ui/FullImageFrame": { FullImageFrame: ({ fallback, overlay }) => React.createElement("div", null, fallback, overlay) },
    "@/utils/bookImages": { getBookImageUrl: () => null },
  };
  new Function("require", "module", "exports", code)(name => mocks[name] ?? require(name), mod, mod.exports);
  const item = { id: "book-a", title: "Book A", subject: "Math", status: "AVAILABLE", condition: "GOOD", deal_type: "SALE", price_vnd: 10000, seller_name: "Seller", created_at: "2026-12-08T00:00:00Z" };
  let toggled, deleted;
  const props = { item, isOwner: true, togglingId: null, deletingId: null, handleToggleStatus: async value => { toggled = value; }, handleDeleteListing: async value => { deleted = value; } };
  const tree = mod.exports.BookListingCard(props);
  const buttons = [];
  function visit(node) {
    if (!node || typeof node !== "object") return;
    if (node.type === "button") buttons.push(node);
    React.Children.toArray(node.props?.children).forEach(visit);
  }
  visit(tree);
  assert.equal(buttons.length, 2);
  await buttons[0].props.onClick(); await buttons[1].props.onClick();
  assert.equal(toggled, item); assert.equal(deleted, item);
  const visitor = renderToStaticMarkup(React.createElement(mod.exports.BookListingCard, { ...props, isOwner: false }));
  assert.match(visitor, /href="\/books\/book-a"/);
  assert.doesNotMatch(visitor, /<button/);
  const busy = renderToStaticMarkup(React.createElement(mod.exports.BookListingCard, { ...props, togglingId: item.id, deletingId: item.id }));
  assert.equal((busy.match(/disabled=""/g) ?? []).length, 2);
});

const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");

function loadTsModule(relativePath) {
  const filePath = path.join(__dirname, relativePath);
  const source = fs.readFileSync(filePath, "utf8");
  const { outputText } = ts.transpileModule(source, {
    compilerOptions: {
      module: ts.ModuleKind.CommonJS,
      target: ts.ScriptTarget.ES2020,
      esModuleInterop: true,
    },
  });
  const mod = { exports: {} };
  const fn = new Function("require", "module", "exports", outputText);
  fn(require, mod, mod.exports);
  return mod.exports;
}

const { selectRelatedBooks } = loadTsModule("src/utils/relatedBooks.ts");

function makeBook(overrides) {
  return {
    id: "book-default",
    owner_user_id: "user-1",
    title: "Giáo trình mẫu",
    subject: "CNTT",
    condition: "GOOD",
    deal_type: "SALE",
    price_vnd: 50000,
    description: "",
    seller_name: "Sinh viên UTH",
    image_path: null,
    status: "AVAILABLE",
    created_at: "2026-12-10T00:00:00.000Z",
    ...overrides,
  };
}

test("selectRelatedBooks excludes current, SOLD, and hidden books and prioritizes same subject", () => {
  const current = makeBook({
    id: "cur",
    title: "Bài giảng Kỹ thuật lập trình",
    subject: "CNTT",
    deal_type: "SALE",
  });

  const candidates = [
    current,
    makeBook({ id: "sold-same", subject: "CNTT", status: "SOLD", created_at: "2026-12-15T00:00:00.000Z" }),
    makeBook({ id: "hidden-same", subject: "CNTT", is_hidden: true, created_at: "2026-12-15T00:00:00.000Z" }),
    makeBook({ id: "other-new", title: "Kinh tế lượng", subject: "Kinh tế", deal_type: "EXCHANGE", created_at: "2026-12-15T00:00:00.000Z" }),
    makeBook({ id: "same-subject-old", title: "Kiến trúc máy tính", subject: "cntt", deal_type: "EXCHANGE", created_at: "2026-12-01T00:00:00.000Z" }),
    makeBook({ id: "same-subject-sale", title: "Cấu trúc dữ liệu", subject: "CNTT", deal_type: "SALE", created_at: "2026-12-02T00:00:00.000Z" }),
    makeBook({ id: "keyword-match", title: "Kỹ thuật lập trình nâng cao", subject: "Khoa học máy tính", deal_type: "SALE", created_at: "2026-12-12T00:00:00.000Z" }),
    makeBook({ id: "other-sale", title: "Tiếng Anh chuyên ngành", subject: "Ngoại ngữ", deal_type: "SALE", created_at: "2026-12-14T00:00:00.000Z" }),
  ];

  const related = selectRelatedBooks(current, candidates, 4);

  assert.deepEqual(
    related.map((b) => b.id),
    ["same-subject-sale", "same-subject-old", "keyword-match", "other-sale"]
  );
});

test("selectRelatedBooks falls back to other available book categories when same-subject count is low", () => {
  const current = makeBook({
    id: "cur",
    title: "Luật Hàng hải",
    subject: "Hàng hải",
    deal_type: "SALE",
  });

  const candidates = [
    makeBook({ id: "b1", title: "Kinh tế vận tải", subject: "Kinh tế", deal_type: "EXCHANGE", created_at: "2026-12-14T00:00:00.000Z" }),
    makeBook({ id: "b2", title: "Giải tích 1", subject: "Đại cương", deal_type: "SALE", created_at: "2026-12-13T00:00:00.000Z" }),
  ];

  const related = selectRelatedBooks(current, candidates, 4);
  assert.deepEqual(
    related.map((b) => b.id),
    ["b2", "b1"]
  );
});

test("all books and incidents Web surfaces reuse FullImageFrame and contain zero object-cover", () => {
  const files = [
    "src/components/ui/FullImageFrame.tsx",
    "src/components/books/BookListingCard.tsx",
    "src/app/books/[id]/page.tsx",
    "src/app/books/create/page.tsx",
    "src/app/admin/books/page.tsx",
    "src/app/admin/incidents/page.tsx",
    "src/app/admin/incidents/[id]/page.tsx",
  ];

  for (const rel of files) {
    const content = fs.readFileSync(path.join(__dirname, rel), "utf8");
    assert.equal(
      content.includes("object-cover"),
      false,
      `${rel} must not use object-cover (images must display 100% uncropped)`
    );
    if (rel !== "src/components/ui/FullImageFrame.tsx") {
      assert.equal(
        content.includes("FullImageFrame"),
        true,
        `${rel} should reuse FullImageFrame`
      );
    }
  }

  const fullImageSrc = fs.readFileSync(
    path.join(__dirname, "src/components/ui/FullImageFrame.tsx"),
    "utf8"
  );
  assert.equal(fullImageSrc.includes("object-contain"), true);

  const detailSrc = fs.readFileSync(
    path.join(__dirname, "src/app/books/[id]/page.tsx"),
    "utf8"
  );
  assert.equal(detailSrc.includes("BookListingCard"), true, "Book detail should reuse BookListingCard for related books");
  assert.equal(detailSrc.includes("selectRelatedBooks"), true, "Book detail should compute related books");
});

test("Android IncidentImage and Books surfaces use ContentScale.Fit (never ContentScale.Crop)", () => {
  const androidFiles = [
    "../app/src/main/java/com/giathinh/uthconnect/presentation/incidents/IncidentImage.kt",
    "../app/src/main/java/com/giathinh/uthconnect/presentation/books/BooksScreen.kt",
    "../app/src/main/java/com/giathinh/uthconnect/presentation/books/BooksSheets.kt",
  ];

  for (const rel of androidFiles) {
    const content = fs.readFileSync(path.join(__dirname, rel), "utf8");
    assert.equal(
      content.includes("ContentScale.Crop"),
      false,
      `${rel} must not use ContentScale.Crop`
    );
    assert.equal(
      content.includes("ContentScale.Fit"),
      true,
      `${rel} should use ContentScale.Fit`
    );
  }
});

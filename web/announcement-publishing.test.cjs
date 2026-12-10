const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");

const source = fs.readFileSync(path.join(__dirname, "src/utils/announcementPublishing.ts"), "utf8");
const compiled = ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
}).outputText;

const userId = "owner";
const draft = {
  title: "Notice", summary: "", content: "Details", category: "GENERAL", author: "UTH Connect",
  user_id: null, recipient_id: null, is_pinned: false,
};
const success = { error: null, status: 201 };
const rejected = { error: { code: "42501" }, status: 403 };
const timeout = { error: { code: "57014" }, status: 504 };

function setup(outcomes, cleanupErrors = [], lookupErrors = [], hidePersonal = false) {
  const rows = new Map();
  const objects = new Set();
  const uploads = [];
  const deletions = [];
  const requests = [];
  const values = new Map();
  const localStorage = {
    getItem: (key) => values.get(key) ?? null,
    setItem: (key, value) => values.set(key, value),
    removeItem: (key) => values.delete(key),
  };
  const client = {
    auth: { getSession: async () => ({ data: { session: { user: { id: userId }, access_token: "test" } } }) },
    storage: { from: () => ({
      getPublicUrl: (key) => ({ data: { publicUrl: "https://storage.example/" + key } }),
      upload: async (key) => {
        uploads.push(key);
        objects.add(key);
        return { error: null };
      },
      remove: async ([key]) => {
        deletions.push(key);
        const error = cleanupErrors.shift() ?? null;
        if (!error) objects.delete(key);
        return { error };
      },
    }) },
    from(tableName) {
      assert.equal(tableName, "notifications");
      const assertAuth = (name, value) => assert.deepEqual([name, value], ["Authorization", "Bearer test"]);
      return {
        insert: (row) => ({
          async setHeader(name, value) {
            assertAuth(name, value);
            const audience = row.recipient_id ? "personal" : "general";
            assert.equal(JSON.parse(values.get("pending-announcement:" + userId + ":" + audience)).id, row.id);
            requests.push(row);
            const result = outcomes.shift() ?? success;
            if (result.committed || !result.error) rows.set(row.id, row);
            return result;
          },
        }),
        select() {
          let selectedId;
          const query = {
            eq(column, id) { assert.equal(column, "id"); selectedId = id; return query; },
            setHeader(name, value) { assertAuth(name, value); return query; },
            async maybeSingle() {
              const error = lookupErrors.shift() ?? null;
              const row = rows.get(selectedId);
              return { data: error || (hidePersonal && row?.recipient_id) ? null : row ?? null, error };
            },
          };
          return query;
        },
      };
    },
  };
  function reload() {
    const exports = {};
    new Function("require", "exports", "localStorage", compiled)((name) => {
      if (name === "./supabase-client") return { supabaseBrowserClient: client };
      if (name === "./eventImages") return { EVENT_IMAGE_BUCKET: "media_uploads", prepareEventBanner: async () => new Blob() };
      throw new Error("Unexpected dependency: " + name);
    }, exports, localStorage);
    return exports;
  }
  return { ...reload(), reload, values, objects, uploads, deletions, requests, rows };
}

for (const nextCover of [{ name: "B" }, null]) {
  test("confirmed rejection removes cover A before retrying " + (nextCover ? "with cover B" : "without a cover"), async () => {
    const { publishAnnouncement, requests, objects, uploads, deletions } = setup([rejected, success]);
    assert.equal((await publishAnnouncement(draft, { name: "A" }, userId)).status, "rejected");
    assert.equal((await publishAnnouncement(draft, nextCover, userId)).status, "published");

    assert.deepEqual(deletions, [uploads[0]]);
    assert.equal(objects.size, nextCover ? 1 : 0);
    assert.equal(requests[1].image_url, nextCover ? "https://storage.example/" + uploads[1] : null);
  });
}

test("unknown timeout retains the cover and retries with the same notice and image", async () => {
  const { publishAnnouncement, requests, uploads, deletions } = setup([timeout, success]);
  const result = await publishAnnouncement(draft, { name: "A" }, userId);
  assert.equal(result.status, "unknown");
  assert.deepEqual(deletions, []);
  assert.equal((await publishAnnouncement(draft, { name: "B" }, userId, result.attempt)).status, "published");

  assert.equal(uploads.length, 1);
  assert.deepEqual(requests, [requests[0], requests[0]]);
  assert.deepEqual(deletions, []);
});

test("timeout after commit is reconciled without reinserting or deleting", async () => {
  const { publishAnnouncement, requests, deletions, rows } = setup([{ ...timeout, committed: true }]);
  assert.equal((await publishAnnouncement(draft, { name: "A" }, userId)).status, "published");
  assert.equal(requests.length, 1);
  assert.equal(rows.size, 1);
  assert.deepEqual(deletions, []);
});

test("cleanup that failed is retried when the same account reopens the composer", async () => {
  const { publishAnnouncement, cleanupRejectedAnnouncementCovers, objects, deletions, uploads } =
    setup([rejected], [new Error("offline")]);
  assert.equal((await publishAnnouncement(draft, { name: "A" }, userId)).status, "rejected");
  assert.deepEqual([...objects], uploads);
  await cleanupRejectedAnnouncementCovers("different-account");
  assert.deepEqual(deletions, uploads);
  await cleanupRejectedAnnouncementCovers(userId);
  assert.equal(objects.size, 0);
  assert.deepEqual(deletions, [uploads[0], uploads[0]]);
});

test("lost insert and confirmation responses survive a reload without duplicating a published notice", async () => {
  const { publishAnnouncement, reload, values, requests, uploads, rows } =
    setup([{ ...timeout, committed: true }], [], [new Error("confirmation lost")]);
  assert.equal((await publishAnnouncement(draft, { name: "A" }, userId)).status, "unknown");

  const receipt = { id: requests[0].id, hasCover: true };
  assert.deepEqual([...values.values()].map(JSON.parse), [receipt]);

  const restored = reload();
  assert.equal(restored.readAnnouncementReceipt("other-user", "general"), null);
  assert.equal(restored.readAnnouncementReceipt(userId, "personal"), null);
  assert.deepEqual(restored.readAnnouncementReceipt(userId, "general"), receipt);
  assert.equal(await restored.checkAnnouncementReceipt(userId, "general", receipt), "published");
  assert.equal(restored.readAnnouncementReceipt(userId, "general"), null);
  assert.equal(rows.size, 1);
  assert.equal(requests.length, 1);
  assert.equal(uploads.length, 1);
});

test("retry after reload reuses the same ID and cover when the first request did not save", async () => {
  const { publishAnnouncement, reload, requests, uploads, rows } = setup([timeout, success]);
  assert.equal((await publishAnnouncement(draft, { name: "A" }, userId)).status, "unknown");

  const restored = reload();
  const receipt = restored.readAnnouncementReceipt(userId, "general");
  assert.equal(await restored.checkAnnouncementReceipt(userId, "general", receipt), "not-found");
  assert.equal((await restored.publishAnnouncement(draft, null, userId)).status, "published");

  assert.equal(requests.length, 2);
  assert.equal(requests[1].id, requests[0].id);
  assert.equal(requests[1].image_url, requests[0].image_url);
  assert.equal(uploads.length, 1);
  assert.equal(rows.size, 1);
  assert.equal(restored.readAnnouncementReceipt(userId, "general"), null);
});

test("retry from a restored form keeps the same ID when a second tab already confirmed it", async () => {
  const { publishAnnouncement, reload, requests, uploads, rows } =
    setup([{ ...timeout, committed: true }], [], [new Error("offline")]);
  assert.equal((await publishAnnouncement(draft, { name: "A" }, userId)).status, "unknown");

  const restored = reload();
  const receipt = restored.readAnnouncementReceipt(userId, "general");
  assert.equal(await reload().checkAnnouncementReceipt(userId, "general", receipt), "published");
  assert.equal(restored.readAnnouncementReceipt(userId, "general"), null);

  assert.equal((await restored.publishAnnouncement(draft, null, userId, undefined, receipt)).status, "already-published");
  assert.equal(requests.length, 1);
  assert.equal(uploads.length, 1);
  assert.equal(rows.size, 1);
});

test("a rejected retry after reload allows an edited draft with the same ID and cover", async () => {
  const validationError = { error: { code: "23514" }, status: 422 };
  const { publishAnnouncement, reload, requests, uploads, rows, deletions } = setup([timeout, validationError, success]);
  assert.equal((await publishAnnouncement(draft, { name: "A" }, userId)).status, "unknown");

  const restored = reload();
  const receipt = restored.readAnnouncementReceipt(userId, "general");
  assert.equal(await restored.checkAnnouncementReceipt(userId, "general", receipt), "not-found");
  const willEdit = await restored.publishAnnouncement(draft, null, userId, undefined, receipt);
  assert.deepEqual(willEdit, { status: "editable", receipt });
  assert.deepEqual(restored.readAnnouncementReceipt(userId, "general"), receipt);
  assert.deepEqual(deletions, []);

  const revisedDraft = { ...draft, content: "Corrected details" };
  assert.equal((await restored.publishAnnouncement(revisedDraft, null, userId, undefined, willEdit.receipt)).status, "published");
  assert.deepEqual(requests.map(({ id }) => id), [receipt.id, receipt.id, receipt.id]);
  assert.deepEqual(requests.map(({ image_url }) => image_url), Array(3).fill(requests[0].image_url));
  assert.equal(rows.get(receipt.id).content, revisedDraft.content);
  assert.equal(rows.size, 1);
  assert.equal(uploads.length, 1);
  assert.equal(restored.readAnnouncementReceipt(userId, "general"), null);
});


for (const constraint of ["notifications_pkey", "unrelated_constraint"]) {
  test("retries an invisible personal notice and only confirms a conflict on the primary key: " + constraint, async () => {
    const duplicate = {
      error: { code: "23505", message: 'duplicate key value violates unique constraint "' + constraint + '"' },
      status: 409,
    };
    const personal = { ...draft, recipient_id: "student" };
    const { publishAnnouncement, reload, requests, uploads, deletions, rows } =
      setup([{ ...timeout, committed: true }, duplicate], [], [], true);

    assert.equal((await publishAnnouncement(personal, { name: "A" }, userId)).status, "unknown");

    const restored = reload();
    const receipt = restored.readAnnouncementReceipt(userId, "personal");
    assert.equal(await restored.checkAnnouncementReceipt(userId, "personal", receipt), "not-found");
    const result = await restored.publishAnnouncement(personal, null, userId, undefined, receipt);

    const confirmed = constraint === "notifications_pkey";
    assert.equal(result.status, confirmed ? "already-published" : "editable");
    assert.deepEqual(restored.readAnnouncementReceipt(userId, "personal"), confirmed ? null : receipt);
    assert.deepEqual(requests.map(({ id }) => id), [receipt.id, receipt.id]);
    assert.equal(Object.hasOwn(requests[0], "published_at"), false);
    assert.equal(rows.size, 1);
    assert.equal(uploads.length, 1);
    assert.deepEqual(deletions, []);
  });
}

const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");

const source = fs.readFileSync(path.join(__dirname, "src/utils/portal-notifications.ts"), "utf8");
const compiled = ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
}).outputText;

const displaySource = fs.readFileSync(path.join(__dirname, "src/utils/announcement-display.ts"), "utf8");
const display = {};
new Function("exports", ts.transpileModule(displaySource, {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
}).outputText)(display);

const userId = "self";
const campusId = "fce3b122-9d32-4dab-96d7-35773196394b";
const filtersFor = (audience) => ({ audience, category: "ALL", search: "" });
const content = { title: "Notice", summary: "", content: "", category: "GENERAL", author: null,
  published_at: "2026-12-01T00:00:00Z" };

function loadWithSupabase(respond) {
  function query(table) {
    const filters = {};
    const builder = {
      then(resolve, reject) {
        return Promise.resolve(respond(table, filters))
          .then((data) => ({ data, error: null }))
          .then(resolve, reject);
      },
    };
    for (const method of ["select", "order", "range", "lte", "gt", "in", "eq", "is", "or", "setHeader", "abortSignal", "returns", "update", "limit", "not", "single"]) {
      builder[method] = (...args) => {
        (filters[method] ??= []).push(args);
        return builder;
      };
    }
    return builder;
  }
  const client = {
    auth: { getSession: async () => ({ data: { session: { user: { id: userId }, access_token: "fake-jwt" } } }) },
    from: query,
    rpc: query,
  };
  const exports = {};
  new Function("require", "exports", compiled)((name) =>
    name === "@/utils/supabase-client" ? { supabaseBrowserClient: client }
      : name === "./announcement-display" ? display : require(name), exports);
  return exports;
}

test("personal inbox includes recipient deliveries and hides dismissed entries", async () => {
  const { loadPortalNotificationPage, markPortalNotificationRead } = loadWithSupabase((table, filters) => {
    assert.deepEqual(filters.setHeader, [["Authorization", "Bearer fake-jwt"]]);
    if (filters.update) {
      assert.equal(table, "notification_inbox");
      assert.deepEqual(filters.eq, [["recipient_id", userId], ["id", "orphan"]]);
      return null;
    }
    if (table === "notifications") {
      assert.deepEqual(filters.lte, [["published_at", "now"]]);
      return [];
    }
    if (table === "notification_inbox") {
      assert.deepEqual(filters.eq, [["recipient_id", userId]]);
      return [
        { ...content, id: "incident", source_table: "incident_reports", source_id: "incident", read_at: null },
        { ...content, id: "orphan", source_table: "notifications", source_id: "deleted-source", read_at: null },
        { ...content, id: "suppressed", source_table: "notifications", source_id: "dismissed-source", read_at: null },
      ];
    }
    if (table === "notification_dismissals") return [{ source_table: "notifications", source_id: "dismissed-source" }];
    return [];
  });
  const { items } = await loadPortalNotificationPage(userId, filtersFor("personal"));
  assert.deepEqual(items.map(({ id, audience, isRead }) => ({ id, audience, isRead })), [
    { id: "incident", audience: "personal", isRead: false },
    { id: "orphan", audience: "personal", isRead: false },
  ]);
  await markPortalNotificationRead(userId, items[1]);
});

test("opening the campus link keeps cover, attachment and pin state when an inbox copy exists", async () => {
  const sourceNotice = {
    ...content, id: campusId, user_id: null, recipient_id: null, is_pinned: true,
    image_url: "https://example.com/cover.webp", attachment_url: "https://example.com/attachment.pdf",
  };
  const { loadCampusNotification } = loadWithSupabase((table, filters) => {
    if (table === "notifications") {
      assert.deepEqual(filters.eq, [["id", campusId]]);
      assert.deepEqual(filters.is, [["user_id", null], ["recipient_id", null]]);
      assert.deepEqual(filters.lte, [["published_at", "now"]]);
      return [sourceNotice];
    }
    if (table === "notification_inbox") {
      return [{ ...content, id: "copy", source_table: "notifications", source_id: campusId, read_at: null }];
    }
    return [];
  });
  const item = await loadCampusNotification(campusId, userId);
  assert.equal(item.id, "copy");
  assert.equal(item.sourceId, campusId);
  assert.equal(item.coverUrl, sourceNotice.image_url);
  assert.equal(item.attachmentUrl, sourceNotice.attachment_url);
  assert.equal(item.isPinned, true);
});

test("pin and unpin update only the published campus source for the authenticated account", async () => {
  const changes = [];
  const { setCampusNotificationPinned } = loadWithSupabase((table, filters) => {
    assert.equal(table, "notifications");
    assert.deepEqual(filters.eq, [["id", campusId]]);
    assert.deepEqual(filters.is, [["user_id", null], ["recipient_id", null]]);
    assert.deepEqual(filters.lte, [["published_at", "now"]]);
    assert.deepEqual(filters.setHeader, [["Authorization", "Bearer fake-jwt"]]);
    changes.push(filters.update[0][0]);
    return { id: campusId };
  });
  await setCampusNotificationPinned(userId, campusId, true);
  await setCampusNotificationPinned(userId, campusId, false);
  assert.deepEqual(changes, [{ is_pinned: true }, { is_pinned: false }]);
});

test("badge excludes only scheduled source notices that the unread RPC counts", async () => {
  const campus = (id) => ({ id, user_id: null, recipient_id: null });
  const { loadUnreadNotificationCount } = loadWithSupabase((table, filters) => {
    if (table === "count_unread_user_notifications") return 5;
    if (table === "notifications") {
      assert.deepEqual(filters.gt, [["published_at", "now"]]);
      if (filters.range[0][0] !== 0) return [];
      return [campus("new"), campus("already-read"), campus("dismissed"), campus("in-inbox"),
        { id: "personal", user_id: userId, recipient_id: null }];
    }
    if (table === "notification_inbox") return [{ source_id: "in-inbox" }];
    if (table === "notification_dismissals") return [{ source_id: "dismissed" }];
    return [{ notification_id: "already-read" }, { notification_id: "personal" }];
  });
  assert.equal(await loadUnreadNotificationCount(userId), 3);
});

test("paging resumes after the last visible notice across the pin boundary", async () => {
  const notices = Array.from({ length: 14 }, (_, index) => ({
    ...content, id: String(14 - index), user_id: null, recipient_id: null, is_pinned: index < 12, is_read: false,
  }));
  const { loadPortalNotificationPage } = loadWithSupabase((table, filters) => {
    assert.equal(table, "notifications");
    assert.deepEqual(filters.limit, [[12]]);
    const cursor = filters.or?.at(-1)?.[0];
    if (!cursor) return notices.slice(0, 12);
    assert.match(cursor, /^is_pinned[.]eq[.]false,/);
    assert.match(cursor, /id[.]lt[.]3/);
    return notices.slice(12);
  });
  const first = await loadPortalNotificationPage(null, filtersFor("general"));
  assert.deepEqual(first.items.map(({ id }) => id), notices.slice(0, 12).map(({ id }) => id));
  assert.ok(first.next);
  const next = await loadPortalNotificationPage(null, filtersFor("general"), first.next);
  assert.deepEqual(next.items.map(({ id }) => id), ["2", "1"]);
  assert.equal(next.next, undefined);
});

test("opening a second card during a pending read marks both and keeps retry state per card", () => {
  const items = ["first", "second"].map((id) => ({
    ...content, id, table: "notifications", audience: "general", isRead: false, isPinned: false,
  }));
  items.push({ ...content, id: "delivery-copy", table: "notification_inbox", audience: "general",
    sourceId: campusId, isRead: true, isPinned: false });
  const calls = [];
  const hookValues = [];
  let hookIndex;
  let settle;
  const hooks = {
    useState(initial) {
      const index = hookIndex++;
      if (!(index in hookValues)) hookValues[index] = initial;
      return [hookValues[index], (next) => {
        hookValues[index] = typeof next === "function" ? next(hookValues[index]) : next;
      }];
    },
    useEffect() {},
    useRef(initial) {
      const index = hookIndex++;
      return hookValues[index] ??= { current: initial };
    },
  };
  const query = {
    useQuery: () => ({}),
    useInfiniteQuery: () => ({ data: { pages: [{ items }] } }),
    useQueryClient: () => ({}),
    useMutation(options) {
      settle = options.onSettled;
      return { isLoading: calls.length > 0, mutate: (variables) => calls.push(variables) };
    },
  };
  const notices = {
    notificationInboxKey: (id) => [id],
    notificationKey: (table, id) => `${table}:${id}`,
  };
  const page = fs.readFileSync(path.join(__dirname, "src/app/notifications/page.tsx"), "utf8");
  const code = ts.transpileModule(`${page}\nexport { NotificationInbox };`, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, jsx: ts.JsxEmit.ReactJSX, target: ts.ScriptTarget.ES2022 },
  }).outputText;
  const exports = {};
  new Function("require", "exports", code)((name) => {
    if (name === "react") return hooks;
    if (name === "@tanstack/react-query") return query;
    if (name === "@/utils/portal-notifications") return notices;
    if (name === "@/utils/announcement-display") return {
      ...display, announcementCategories: [],
    };
    if (name === "lucide-react") return { Bell: "svg", ChevronDown: "svg", ChevronRight: "svg", Pin: "svg", Plus: "svg", Search: "svg" };
    if (name === "@/components/announcements/AnnouncementMedia") {
      return { AnnouncementBody: "section", AnnouncementThumbnail: "img" };
    }
    if (name.startsWith("@/") || name === "@refinedev/core") return {};
    return require(name);
  }, exports);

  function find(node, predicate) {
    if (Array.isArray(node)) return node.reduce((match, child) => match ?? find(child, predicate), undefined);
    if (!node || !node.props) return undefined;
    return predicate(node) ? node : find(node.props.children, predicate);
  }
  function card(id) {
    hookIndex = 0;
    const inbox = exports.NotificationInbox({ account: userId });
    return find(inbox, (node) => node.props.item?.id === id);
  }
  function open(id) {
    const element = card(id);
    const title = find(element.type(element.props), (node) => node.props["aria-expanded"] !== undefined);
    title.props.onClick();
  }

  const campus = card("delivery-copy");
  const campusCard = campus.type(campus.props);
  assert.ok(find(campusCard, (node) => node.props.href === "/notifications/" + campusId));
  assert.equal(find(campusCard, (node) => node.props["aria-expanded"] !== undefined), undefined);

  open("first");
  assert.equal(card("first").props.isMarking, true);
  assert.equal(card("second").props.isMarking, false);
  open("second");
  assert.deepEqual(calls.map(({ item }) => item.id), ["first", "second"]);
  settle(undefined, new Error("Temporary error"), calls[0]);
  assert.equal(card("first").props.markFailed, true);
  assert.equal(card("second").props.isMarking, true);
  settle(undefined, null, calls[1]);
  assert.equal(card("first").props.markFailed, true);
  assert.equal(card("second").props.isMarking, false);
});

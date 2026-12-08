const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");

const source = fs.readFileSync(path.join(__dirname, "src/utils/portal-notifications.ts"), "utf8");
const compiled = ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
}).outputText;

const userId = "self";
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
    for (const method of ["select", "order", "range", "lte", "gt", "in", "eq", "is", "or", "setHeader", "abortSignal", "returns", "update"]) {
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
    name === "@/utils/supabase-client" ? { supabaseBrowserClient: client } : require(name), exports);
  return exports;
}

test("published notices use the database clock and orphan deliveries retain a readable inbox entry", async () => {
  const { loadPortalNotifications, markPortalNotificationRead } = loadWithSupabase((table, filters) => {
    assert.deepEqual(filters.setHeader, [["Authorization", "Bearer fake-jwt"]]);
    if (filters.update) {
      assert.equal(table, "notification_inbox");
      assert.deepEqual(filters.eq, [["recipient_id", userId], ["id", "orphan"]]);
      return null;
    }
    if (filters.range[0][0] !== 0) return [];
    if (table === "notifications") {
      assert.deepEqual(filters.lte, [["published_at", "now"]]);
      return [{ ...content, id: "campus", user_id: null, recipient_id: null, is_pinned: false, is_read: false }];
    }
    if (table === "notification_inbox") {
      assert.deepEqual(filters.eq, [["recipient_id", userId]]);
      return [
        { ...content, id: "orphan", source_table: "notifications", source_id: "deleted-source", read_at: null },
        { ...content, id: "suppressed", source_table: "notifications", source_id: "dismissed-source", read_at: null },
        { ...content, id: "broadcast", source_table: "events", source_id: "event", read_at: null },
      ];
    }
    if (table === "notification_dismissals") return [{ source_table: "notifications", source_id: "dismissed-source" }];
    return [];
  });
  const result = await loadPortalNotifications(userId);
  const orphan = result.find(({ id }) => id === "orphan");
  assert.equal(orphan?.audience, "other");
  assert.equal(orphan.isRead, false);
  assert.equal(result.find(({ id }) => id === "broadcast")?.audience, "general");
  assert.equal(result.find(({ id }) => id === "suppressed"), undefined);
  await markPortalNotificationRead(userId, orphan);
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

test("pagination advances by returned rows and reports an error if a feed never terminates", async () => {
  const offsets = [];
  const { loadPortalNotifications } = loadWithSupabase((table, filters) => {
    assert.equal(table, "notifications");
    const [from] = filters.range[0];
    offsets.push(from);
    return [{ ...content, id: String(from), user_id: null, recipient_id: null, is_pinned: false, is_read: false }];
  });
  await assert.rejects(loadPortalNotifications(null), /vượt quá giới hạn tải/);
  assert.equal(offsets.length, 100);
  assert.deepEqual(offsets.slice(0, 3), [0, 1, 2]);
});

test("opening a second card during a pending read marks both and keeps retry state per card", () => {
  const items = ["first", "second"].map((id) => ({
    ...content, id, table: "notifications", audience: "general", isRead: false, isPinned: false,
  }));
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
    useRef(initial) {
      const index = hookIndex++;
      return hookValues[index] ??= { current: initial };
    },
  };
  const query = {
    useQuery: () => ({ data: items }),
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
    compilerOptions: { module: ts.ModuleKind.CommonJS, jsx: ts.JsxEmit.ReactJSX },
  }).outputText;
  const exports = {};
  new Function("require", "exports", code)((name) => {
    if (name === "react") return hooks;
    if (name === "@tanstack/react-query") return query;
    if (name === "@/utils/portal-notifications") return notices;
    if (name === "lucide-react") return { Bell: "svg", ChevronDown: "svg", Pin: "svg", Plus: "svg", Search: "svg" };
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

const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");

function load(file, mocks = {}) {
  const code = ts.transpileModule(fs.readFileSync(path.join(__dirname, file), "utf8"), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 },
  }).outputText;
  const module = { exports: {} };
  new Function("require", "module", "exports", code)(id => mocks[id] ?? require(id), module, module.exports);
  return module.exports;
}

const eventAdmin = load("src/utils/eventAdmin.ts");
const incidentAdmin = load("src/utils/incidentAdmin.ts", { "./eventAdmin": eventAdmin });
const worklist = load("src/utils/incidentWorklist.ts", {
  "./eventAdmin": eventAdmin,
  "./incidentAdmin": incidentAdmin,
});

function record(index, overrides = {}) {
  const severities = ["CRITICAL", "HIGH", "MEDIUM", "LOW"];
  const statuses = ["SUBMITTED", "ACKNOWLEDGED", "IN_PROGRESS", "REOPENED", "RESOLVED", "CLOSED", "REJECTED", "DUPLICATE", "CANCELLED"];
  return {
    id: `00000000-0000-0000-0000-${String(index).padStart(12, "0")}`,
    code: `INC-${index}`,
    campus: index % 2 === 0 ? "CS1" : "CS2",
    room_code: `H${index}`,
    location_detail: "",
    category: "OTHER",
    severity: severities[index % severities.length],
    title: `Incident ${index}`,
    description: "Fixture description",
    image_paths: [],
    status: statuses[index % statuses.length],
    row_version: 1,
    reporter_id: "00000000-0000-0000-0000-000000000001",
    created_at: new Date(Date.UTC(2026, 0, 1, 0, index)).toISOString(),
    ...overrides,
  };
}

function mockClient(rows) {
  const queries = [];
  return {
    queries,
    from() {
      return {
        select(columns, options = {}) {
          const query = {
            columns, options, filters: [], ranges: [], orders: [], searchOr: null,
            eq(column, value) { this.filters.push(["eq", column, value]); return this; },
            regexIMatch(column, value) { this.filters.push(["match", column, value, "imatch"]); return this; },
            in(column, values) { this.filters.push(["in", column, values]); return this; },
            or(expression) { this.searchOr = expression; return this; },
            order(column, order) { this.orders.push([column, order]); return this; },
            range(from, to) { this.ranges.push([from, to]); return this; },
            returns() { return this; },
            then(resolve, reject) {
              const matches = rows.filter(row => {
                for (const [operator, column, value] of this.filters) {
                  if (operator === "eq" && row[column] !== value) return false;
                  if (operator === "in" && !value.includes(row[column])) return false;
                  if (operator === "match" && !new RegExp(value, "i").test(String(row[column] ?? ""))) return false;
                }
                if (this.searchOr && !matchesExpression(this.searchOr, row)) return false;
                return true;
              });
              if (this.options.head) return Promise.resolve({ data: null, count: matches.length, error: null }).then(resolve, reject);
              matches.sort((a, b) => {
                for (const [column, order] of this.orders) {
                  const left = a[column], right = b[column];
                  if (left === right) continue;
                  const comparison = left < right ? -1 : 1;
                  return order?.ascending === false ? -comparison : comparison;
                }
                return 0;
              });
              const [from = 0, to = matches.length] = this.ranges.at(-1) ?? [];
              return Promise.resolve({ data: matches.slice(from, to + 1), count: null, error: null }).then(resolve, reject);
            },
          };
          queries.push(query);
          return query;
        },
      };
    },
  };
}

function splitTopLevel(value) {
  const parts = [];
  let depth = 0, quoted = false, start = 0;
  for (let index = 0; index < value.length; index += 1) {
    if (value[index] === '"') quoted = !quoted;
    else if (!quoted && value[index] === "(") depth += 1;
    else if (!quoted && value[index] === ")") depth -= 1;
    else if (!quoted && depth === 0 && value[index] === ",") {
      parts.push(value.slice(start, index));
      start = index + 1;
    }
  }
  parts.push(value.slice(start));
  return parts;
}

function matchesExpression(expression, row) {
  const group = expression.match(/^(and|or)\((.*)\)$/);
  if (group) {
    const results = splitTopLevel(group[2]).map(part => matchesExpression(part, row));
    return group[1] === "and" ? results.every(Boolean) : results.some(Boolean);
  }
  const clauses = splitTopLevel(expression);
  if (clauses.length > 1) return clauses.some(clause => matchesExpression(clause, row));
  const [column, operator, ...rawParts] = expression.split(".");
  const raw = rawParts.join(".").replace(/^"|"$/g, "");
  if (operator === "eq") return row[column] === raw;
  if (operator === "imatch") return new RegExp(raw, "i").test(String(row[column] ?? ""));
  if (operator === "ilike") {
    const pattern = raw.replace(/[.*+?^${}()|[\]\\]/g, "\\$&").replace(/%/g, ".*").replace(/_/g, ".");
    return new RegExp(`^${pattern}$`, "i").test(String(row[column] ?? ""));
  }
  return false;
}

test("incident worklist returns bounded priority pages and exact facet counts", async () => {
  const client = mockClient(Array.from({ length: 40 }, (_, index) => record(index)));
  const criteria = { severity: "ALL", statusGroup: "ALL", campus: "ALL", search: "" };
  const first = await worklist.loadIncidentWorklistPage(client, criteria, 0);
  const second = await worklist.loadIncidentWorklistPage(client, criteria, 1);

  assert.equal(first.totalCount, 40);
  assert.equal(first.items.length, 25);
  assert.equal(second.items.length, 15);
  assert.equal(first.severityCounts.CRITICAL, 10);
  assert.equal(first.statusCounts.ALL, 40);
  assert.equal(first.statusCounts.OPEN, 20);
  const open = [...first.items, ...second.items].slice(0, 20);
  assert.ok(open.every(item => ["SUBMITTED", "ACKNOWLEDGED", "IN_PROGRESS", "REOPENED"].includes(item.status)));
  assert.deepEqual([...new Set(open.map(item => item.severity))], ["CRITICAL", "HIGH", "MEDIUM", "LOW"]);
  for (const severity of ["CRITICAL", "HIGH", "MEDIUM", "LOW"]) {
    const group = open.filter(item => item.severity === severity);
    assert.ok(group.findIndex(item => item.status === "SUBMITTED") < group.findIndex(item => item.status !== "SUBMITTED"));
  }
  assert.ok(client.queries.filter(query => !query.options.head).every(query => query.ranges[0][1] - query.ranges[0][0] < 25));
});

test("incident worklist applies status, severity, campus and escaped search on the server", async () => {
  const rows = [
    record(1, { campus: "CS1", severity: "HIGH", status: "SUBMITTED", title: "Water leak" }),
    record(2, { campus: "CS1", severity: "LOW", status: "SUBMITTED", title: "Water leak" }),
    record(3, { campus: "CS2", severity: "HIGH", status: "SUBMITTED", title: "Water leak" }),
    record(4, { campus: "CS1", severity: "HIGH", status: "RESOLVED", title: "Water leak" }),
  ];
  const client = mockClient(rows);
  const result = await worklist.loadIncidentWorklistPage(client, {
    severity: "HIGH", statusGroup: "OPEN", campus: "CS1", search: "Water, leak%",
  }, 0);

  assert.equal(result.totalCount, 1);
  assert.equal(result.items[0].id, rows[0].id);
  assert.ok(client.queries.some(query => query.searchOr?.includes("title.ilike.%Water leak%")));
  assert.ok(client.queries.every(query => query.searchOr === null || !query.searchOr.includes("Water, leak%")));
});

test("search consisting only of PostgREST metacharacters matches no records", async () => {
  const client = mockClient([record(1)]);
  const result = await worklist.loadIncidentWorklistPage(client, {
    severity: "ALL", statusGroup: "ALL", campus: "ALL", search: "%,()_*",
  }, 0);
  assert.equal(result.totalCount, 0, JSON.stringify(client.queries.slice(0, 2).map(query => query.filters)));
  assert.ok(client.queries.every(query => query.filters.some(([operator, column, value]) => operator === "eq" && column === "id" && value === "00000000-0000-0000-0000-000000000000")));
});

test("HIGH plus ALL statuses counts and pages only HIGH incidents in closed statuses", async () => {
  const rows = [
    record(1, { severity: "HIGH", status: "RESOLVED" }),
    record(2, { severity: "LOW", status: "CLOSED" }),
    record(3, { severity: "HIGH", status: "REJECTED" }),
    record(4, { severity: "CRITICAL", status: "SUBMITTED" }),
  ];
  const client = mockClient(rows);
  const result = await worklist.loadIncidentWorklistPage(client, {
    severity: "HIGH", statusGroup: "ALL", campus: "ALL", search: "",
  }, 0);

  assert.equal(result.totalCount, 2);
  assert.deepEqual(result.items.map(item => item.id), [rows[2].id, rows[0].id]);
  assert.ok(client.queries.filter(query => query.options.head && query.filters.some(([, column]) => column === "status")).every(query => {
    const severity = query.filters.find(([, column]) => column === "severity");
    return severity?.[2] === "HIGH";
  }));
});

test("canonical campus filter includes persisted campus names with location suffixes", async () => {
  const rows = [
    record(1, { campus: "Cơ sở 1 - Võ Oanh", status: "SUBMITTED" }),
    record(2, { campus: "CS2 - Võ Oanh", status: "SUBMITTED" }),
    record(3, { campus: "CS10 - Test", status: "SUBMITTED" }),
  ];
  const client = mockClient(rows);
  const result = await worklist.loadIncidentWorklistPage(client, {
    severity: "ALL", statusGroup: "ALL", campus: "CS1", search: "",
  }, 0);

  assert.equal(result.totalCount, 1);
  assert.equal(result.items[0].id, rows[0].id);
  assert.ok(client.queries.some(query => query.filters.some(([, column, , operator]) => column === "campus" && operator === "imatch")));
});

test("incident worklist accepts only known status values for deep links", () => {
  assert.equal(worklist.incidentStatusGroupFromQuery("ALL"), "ALL");
  assert.equal(worklist.incidentStatusGroupFromQuery("OPEN"), "OPEN");
  for (const status of ["SUBMITTED", "PROCESSING", "RESOLVED", "CLOSED_OTHER"]) {
    assert.equal(worklist.incidentStatusGroupFromQuery(status), status);
  }
  for (const status of ["ACKNOWLEDGED", "IN_PROGRESS", "REOPENED", "CLOSED", "not-a-group"]) {
    assert.equal(worklist.incidentStatusGroupFromQuery(status), "ALL");
  }
  assert.equal(worklist.incidentStatusGroupFromQuery("open"), "ALL");
  assert.equal(worklist.incidentStatusGroupFromQuery(" OPEN "), "ALL");
  assert.equal(worklist.incidentStatusGroupFromQuery("unknown,anything"), "ALL");
  assert.equal(worklist.incidentStatusGroupFromQuery(null), "ALL");
  assert.equal(worklist.incidentStatusGroupFromQuery(["OPEN", "PROCESSING"]), "ALL");
  assert.equal(worklist.incidentStatusGroupFromQuery([]), "ALL");
  assert.equal(worklist.incidentStatusGroupFromQuery(["OPEN"]), "OPEN");
});

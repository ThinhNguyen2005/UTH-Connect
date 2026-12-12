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
                }
                if (this.searchOr) {
                  const found = this.searchOr.split(",").some(clause => {
                    const [column, operator, raw] = clause.split(".");
                    if (operator === "eq") return row[column] === raw;
                    if (operator === "ilike") return String(row[column] ?? "").toLocaleLowerCase("vi").includes(raw.slice(1, -1).toLocaleLowerCase("vi"));
                    return false;
                  });
                  if (!found) return false;
                }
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
  assert.equal(first.items[0].severity, "CRITICAL");
  assert.equal(first.items[5].severity, "HIGH");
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

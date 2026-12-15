const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const ts = require("typescript");

function loadBigQuery() {
  const source = fs.readFileSync(path.join(__dirname, "src/features/system-monitoring/bigquery.ts"), "utf8");
  const code = ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022, esModuleInterop: true },
  }).outputText;
  const mod = { exports: {} };
  new Function("require", "module", "exports", code)(name => {
    if (name === "server-only") return {};
    return require(name);
  }, mod, mod.exports);
  return mod.exports;
}

const config = {
  OBSERVABILITY_BQ_PROJECT: "uth-connect-prod",
  OBSERVABILITY_BQ_LOCATION: "US",
  OBSERVABILITY_BQ_STABILITY_VIEW: "uth-connect-prod.monitoring.crash_daily",
  OBSERVABILITY_BQ_PERFORMANCE_VIEW: "uth-connect-prod.monitoring.performance_daily",
};

function encodedRow(names, values) {
  return {
    jobComplete: true,
    schema: { fields: names.map(name => ({ name })) },
    rows: [{ f: values.map(value => ({ v: value })) }],
  };
}

const stabilityNames = [
  "daily_rows", "distinct_days", "complete_days", "data_through", "fatal_crash_count", "anr_count",
];
const performanceNames = [
  "daily_rows", "distinct_days", "complete_days", "data_through", "startup_sample_count",
  "startup_duration_us_sum", "network_response_sample_count", "network_response_duration_us_sum",
  "network_response_code_count", "network_success_response_count",
];

function withEnvironment(overrides, action) {
  const previous = {};
  for (const name of Object.keys(config)) {
    previous[name] = process.env[name];
    if (Object.hasOwn(overrides, name)) process.env[name] = overrides[name];
    else process.env[name] = config[name];
  }
  return Promise.resolve().then(action).finally(() => {
    for (const [name, value] of Object.entries(previous)) {
      if (value === undefined) delete process.env[name];
      else process.env[name] = value;
    }
  });
}

function withFetch(handler, action) {
  const previous = global.fetch;
  global.fetch = handler;
  return Promise.resolve().then(action).finally(() => { global.fetch = previous; });
}

test("missing BigQuery configuration is unavailable without requesting a token", async () => {
  await withEnvironment({
    OBSERVABILITY_BQ_STABILITY_VIEW: "",
    OBSERVABILITY_BQ_PERFORMANCE_VIEW: "",
  }, async () => {
    const { loadBigQuerySections } = loadBigQuery();
    let tokenRequests = 0;
    const result = await loadBigQuerySections(7, async () => { tokenRequests += 1; return "unused"; });
    assert.equal(result.stability.state, "unavailable");
    assert.equal(result.performance.state, "unavailable");
    assert.equal(tokenRequests, 0);
  });
});

test("parameterized bounded queries accept complete zero counts without inventing sessions", async () => {
  await withEnvironment({}, async () => {
    const { loadBigQuerySections } = loadBigQuery();
    const requests = [];
    const responses = [
      encodedRow(stabilityNames, ["7", "7", "7", "2026-12-11", "0", "0"]),
      encodedRow(performanceNames, ["7", "7", "7", "2026-12-11", "0", "0", "0", "0", "0", "0"]),
    ];
    await withFetch(async (url, init) => {
      requests.push({ url, init, body: JSON.parse(init.body) });
      return new Response(JSON.stringify(responses.shift()), { status: 200 });
    }, async () => {
      const sections = await loadBigQuerySections(7, async () => "opaque-test-access-token");
      assert.equal(sections.stability.state, "ready");
      assert.equal(sections.stability.metrics[0].value, 0);
      assert.equal(sections.stability.metrics[1].value, 0);
      assert.equal(sections.performance.state, "ready");
      assert.equal(sections.performance.limited, true);
      assert.equal(sections.performance.metrics[0].value, null);
      assert.equal(sections.performance.metrics[1].value, null);
      assert.equal(sections.performance.metrics[2].value, null);
      assert.equal(sections.performance.metrics[3].value, 0);
      assert.equal(sections.stability.dataThrough, "2026-12-11");
      assert.equal(sections.stability.timezone, "UTC");
      assert.equal(sections.performance.timezone, "America/Los_Angeles");
      assert.equal(JSON.stringify(sections).includes("opaque-test-access-token"), false);
    });

    assert.equal(requests.length, 2);
    for (const { url, init, body } of requests) {
      assert.match(url, /projects\/uth-connect-prod\/queries$/);
      assert.equal(init.method, "POST");
      assert.equal(init.cache, "no-store");
      assert.equal(init.redirect, "error");
      assert.equal(body.useLegacySql, false);
      assert.equal(body.parameterMode, "NAMED");
      assert.equal(body.maximumBytesBilled, "1000000000");
      assert.equal(body.maxResults, 1);
      assert.equal(body.location, "US");
      assert.equal(body.jobCreationMode, "JOB_CREATION_OPTIONAL");
      assert.equal(body.jobTimeoutMs, "10000");
      assert.match(body.query, /@start_date/);
      assert.match(body.query, /@end_date/);
      assert.doesNotMatch(body.query, /SELECT\s+\*|firebase_crashlytics|firebase_performance/);
      assert.equal(body.queryParameters[0].parameterType.type, "DATE");
      assert.equal(body.queryParameters[1].parameterType.type, "DATE");
      assert.match(body.queryParameters[0].parameterValue.value, /^\d{4}-\d{2}-\d{2}$/);
      assert.match(body.queryParameters[1].parameterValue.value, /^\d{4}-\d{2}-\d{2}$/);
    }
    assert.match(requests[0].body.query, /monitoring\.crash_daily/);
    assert.match(requests[1].body.query, /monitoring\.performance_daily/);
  });
});

test("partial date coverage is marked limited, and only complete dates contribute", async () => {
  await withEnvironment({}, async () => {
    const { loadBigQuerySections } = loadBigQuery();
    const responses = [
      encodedRow(stabilityNames, ["7", "7", "6", "2026-12-11", "12", "2"]),
      encodedRow(performanceNames, ["7", "7", "6", "2026-12-11", "3", "3000000", "2", "2000000", "4", "3"]),
    ];
    await withFetch(async () => new Response(JSON.stringify(responses.shift()), { status: 200 }), async () => {
      const sections = await loadBigQuerySections(7, async () => "opaque-test-access-token");
      assert.equal(sections.stability.state, "ready");
      assert.equal(sections.stability.limited, true);
      assert.equal(sections.stability.metrics[0].value, 12);
      assert.equal(sections.performance.limited, true);
      assert.equal(sections.performance.metrics[0].value, 1);
      assert.equal(sections.performance.metrics[1].value, 1000);
      assert.equal(sections.performance.metrics[2].value, 75);
      assert.equal(sections.performance.metrics[3].value, 2);
    });
  });
});

test("a missing daily row cannot be inferred as zero", async () => {
  await withEnvironment({}, async () => {
    const { loadBigQuerySections } = loadBigQuery();
    const responses = [
      encodedRow(stabilityNames, ["0", "0", "0", null, null, null]),
      encodedRow(performanceNames, ["0", "0", "0", null, null, null, null, null, null, null]),
    ];
    await withFetch(async () => new Response(JSON.stringify(responses.shift()), { status: 200 }), async () => {
      const sections = await loadBigQuerySections(7, async () => "opaque-test-access-token");
      assert.equal(sections.stability.state, "unavailable");
      assert.equal(sections.performance.state, "unavailable");
    });
  });
});

test("rows without certified export coverage remain unavailable instead of zero", async () => {
  await withEnvironment({}, async () => {
    const { loadBigQuerySections } = loadBigQuery();
    const responses = [
      encodedRow(stabilityNames, ["7", "7", "0", null, null, null]),
      encodedRow(performanceNames, ["7", "7", "0", null, null, null, null, null, null, null]),
    ];
    await withFetch(async () => new Response(JSON.stringify(responses.shift()), { status: 200 }), async () => {
      const sections = await loadBigQuerySections(7, async () => "opaque-test-access-token");
      assert.equal(sections.stability.state, "unavailable");
      assert.equal(sections.performance.state, "unavailable");
      assert.deepEqual(sections.stability.metrics, []);
      assert.deepEqual(sections.performance.metrics, []);
    });
  });
});

test("BigQuery byte limit failures map to quota and do not expose provider errors", async () => {
  await withEnvironment({}, async () => {
    const { loadBigQuerySections } = loadBigQuery();
    await withFetch(async () => new Response(JSON.stringify({ error: { errors: [{ reason: "quotaExceeded", message: "private" }] } }), {
      status: 403,
    }), async () => {
      const sections = await loadBigQuerySections(30, async () => "opaque-test-access-token");
      assert.equal(sections.stability.state, "quota");
      assert.equal(sections.performance.state, "quota");
      assert.equal(JSON.stringify(sections).includes("private"), false);
    });
  });
});

test("invalid allowlisted view names never reach BigQuery", async () => {
  await withEnvironment({ OBSERVABILITY_BQ_STABILITY_VIEW: "uth-connect-prod.monitoring.events;DROP" }, async () => {
    const { loadBigQuerySections } = loadBigQuery();
    let calls = 0;
    await withFetch(async () => {
      calls += 1;
      return new Response(JSON.stringify(encodedRow(
        performanceNames,
        ["7", "7", "7", "2026-12-11", "0", "0", "0", "0", "0", "0"],
      )), { status: 200 });
    }, async () => {
      const sections = await loadBigQuerySections(90, async () => "opaque-test-access-token");
      assert.equal(sections.stability.state, "unavailable");
      assert.equal(sections.performance.state, "ready");
      assert.equal(calls, 1);
    });
  });
});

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

const stabilityNames = ["report_date", "source_complete", "fatal_crash_count", "anr_count"];
const performanceNames = ["report_date", "source_complete", "startup_sample_count", "startup_duration_us_sum", "network_response_sample_count", "network_response_duration_us_sum", "network_response_code_count", "network_success_response_count"];
function dailyRows(names, completeValues) {
  const timezone = names === performanceNames ? "America/Los_Angeles" : "UTC";
  const parts = new Intl.DateTimeFormat("en-CA", { timeZone: timezone, year: "numeric", month: "2-digit", day: "2-digit" }).formatToParts(new Date());
  const part = type => parts.find(value => value.type === type)?.value;
  const today = `${part("year")}-${part("month")}-${part("day")}`;
  const start = new Date(`${today}T00:00:00Z`);
  start.setUTCDate(start.getUTCDate() - 7);
  const values = Array.from({ length: 7 }, (_, index) => {
    const date = new Date(start);
    date.setUTCDate(date.getUTCDate() + index);
    return [date.toISOString().slice(0, 10), Boolean(completeValues[index]), ...(completeValues[index] ?? Array(names.length - 2).fill(null))];
  });
  return encodedRows(names, values);
}
function encodedRows(names, rows) {
  return { jobComplete: true, schema: { fields: names.map(name => ({ name })) }, rows: rows.map(values => ({ f: values.map(value => ({ v: value })) })) };
}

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
    assert.equal(result.stability.unavailableReason, "not_configured");
    assert.equal(result.performance.unavailableReason, "not_configured");
    assert.equal(tokenRequests, 0);
  });
});

test("missing serving table is reported as unavailable instead of a generic provider failure", async () => {
  await withEnvironment({}, async () => {
    const { loadBigQuerySections } = loadBigQuery();
    let calls = 0;
    await withFetch(async () => {
      calls += 1;
      return new Response(JSON.stringify({ error: { errors: [{ reason: "notFound" }] } }), { status: 404 });
    }, async () => {
      const sections = await loadBigQuerySections(7, async () => "opaque-test-access-token");
      assert.equal(sections.stability.state, "unavailable");
      assert.equal(sections.stability.unavailableReason, "missing_export");
      assert.equal(sections.performance.state, "unavailable");
      assert.equal(sections.performance.unavailableReason, "missing_export");
      assert.equal(calls, 2);
    });
  });
});

test("parameterized bounded queries accept complete zero counts without inventing sessions", async () => {
  await withEnvironment({}, async () => {
    const { loadBigQuerySections } = loadBigQuery();
    const requests = [];
    const responses = [
      dailyRows(stabilityNames, Array(7).fill(["0", "0"])),
      dailyRows(performanceNames, Array(7).fill(["0", "0", "0", "0", "0", "0"])),
    ];
    await withFetch(async (url, init) => {
      requests.push({ url, init, body: JSON.parse(init.body) });
      return new Response(JSON.stringify(responses.shift()), { status: 200 });
    }, async () => {
      const sections = await loadBigQuerySections(7, async () => "opaque-test-access-token");
      assert.equal(sections.stability.state, "ready");
      assert.equal(sections.stability.metrics[0].value, 0);
      assert.equal(sections.stability.metrics[1].value, 0);
      assert.equal(sections.performance.state, "empty");
      assert.equal(sections.performance.limited, true);
      assert.equal(sections.performance.metrics[0].value, null);
      assert.equal(sections.performance.metrics[1].value, null);
      assert.equal(sections.performance.metrics[2].value, null);
      assert.equal(sections.performance.metrics[3].value, 0);
      assert.equal(sections.stability.dataThrough, sections.stability.trend[6].date);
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
      assert.equal(body.maxResults, 91);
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
      dailyRows(stabilityNames, Array.from({ length: 7 }, (_, index) => index < 6 ? ["2", "1"] : null)),
      dailyRows(performanceNames, Array.from({ length: 7 }, (_, index) => index < 6 ? [index < 2 ? "1" : "0", index < 2 ? "1000000" : "0", index < 2 ? "1" : "0", index < 2 ? "1000000" : "0", index < 4 ? "1" : "0", index < 3 ? "1" : "0"] : null)),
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

test("daily reports expose bounded certified trends and preserve missing days as gaps", async () => {
  await withEnvironment({}, async () => {
    const { loadBigQuerySections } = loadBigQuery();
    const rows = (names, values) => ({
      jobComplete: true,
      schema: { fields: names.map(name => ({ name })) },
      rows: values.map(value => ({ f: value.map(v => ({ v })) })),
    });
    const responses = [
      ([date, index]) => rows(["report_date", "source_complete", "fatal_crash_count", "anr_count"], date.map((day, i) => [day, i < 6, i === 0 ? "0" : i < 6 ? "2" : null, i < 6 ? "1" : null])),
      ([date, index]) => rows(["report_date", "source_complete", "startup_sample_count", "startup_duration_us_sum", "network_response_sample_count", "network_response_duration_us_sum", "network_response_code_count", "network_success_response_count"], date.map((day, i) => [day, i < 6, i < 6 ? "2" : null, i < 6 ? "4000000" : null, i < 6 ? "2" : null, i < 6 ? "2000" : null, i < 6 ? "2" : null, i < 6 ? "1" : null])),
    ];
    let requestIndex = 0;
    await withFetch(async (_url, init) => {
      const body = JSON.parse(init.body);
      assert.equal(body.maxResults, 91);
      assert.match(body.query, /ORDER BY report_date ASC[\s\S]*LIMIT 91/);
      const startDate = body.queryParameters[0].parameterValue.value;
      const dailyDates = Array.from({ length: 7 }, (_, index) => {
        const date = new Date(`${startDate}T00:00:00Z`);
        date.setUTCDate(date.getUTCDate() + index);
        return date.toISOString().slice(0, 10);
      });
      return new Response(JSON.stringify(responses[requestIndex++]([dailyDates, requestIndex])), { status: 200 });
    }, async () => {
      const sections = await loadBigQuerySections(7, async () => "opaque-test-access-token");
      assert.equal(sections.stability.metrics[0].value, 10);
      assert.equal(sections.stability.trend.length, 7);
      assert.equal(sections.stability.trend[0].metrics[0].value, 0);
      assert.equal(sections.stability.trend[6].metrics[0].value, null);
      assert.equal(sections.performance.trend[6].metrics[0].value, null);
      assert.equal(sections.performance.metrics[2].value, 50);
    });
  });
});

test("daily result rejects overflow and incomplete BigQuery pages", async () => {
  await withEnvironment({}, async () => {
    const { loadBigQuerySections } = loadBigQuery();
    const row = ["2026-12-10", "true", "1", "0"];
    const schema = { fields: stabilityNames.map(name => ({ name })) };
    const cases = [
      { rows: Array.from({ length: 91 }, () => ({ f: row.map(v => ({ v })) })) },
      { rows: [{ f: row.map(v => ({ v })) }], totalRows: "2" },
      { rows: [{ f: row.map(v => ({ v })) }], pageToken: "more-results" },
    ];
    for (const incomplete of cases) {
      const responses = [
        { jobComplete: true, schema, ...incomplete },
        encodedRows(performanceNames, []),
      ];
      await withFetch(async () => new Response(JSON.stringify(responses.shift()), { status: 200 }), async () => {
        const sections = await loadBigQuerySections(90, async () => "opaque-test-access-token");
        assert.equal(sections.stability.state, "error");
      });
    }
  });
});

test("a missing daily row cannot be inferred as zero", async () => {
  await withEnvironment({}, async () => {
    const { loadBigQuerySections } = loadBigQuery();
    const responses = [
      encodedRows(stabilityNames, []),
      encodedRows(performanceNames, []),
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
      dailyRows(stabilityNames, Array(7).fill(null)),
      dailyRows(performanceNames, Array(7).fill(null)),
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
      return new Response(JSON.stringify(dailyRows(performanceNames, Array(7).fill(["0", "0", "0", "0", "0", "0"]))), { status: 200 });
    }, async () => {
      const sections = await loadBigQuerySections(90, async () => "opaque-test-access-token");
      assert.equal(sections.stability.state, "unavailable");
      assert.equal(sections.performance.state, "ready");
      assert.equal(calls, 1);
    });
  });
});

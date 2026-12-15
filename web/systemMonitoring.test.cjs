const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const ts = require('typescript');

function loadTs(file, dependencies = {}) {
  const code = ts.transpileModule(fs.readFileSync(path.join(__dirname, file), 'utf8'), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, esModuleInterop: true, target: ts.ScriptTarget.ES2022 },
  }).outputText;
  const mod = { exports: {} };
  new Function('require', 'module', 'exports', code)((name) => dependencies[name] ?? require(name), mod, mod.exports);
  return mod.exports;
}

function routeHarness({ auth, role = 'admin', allowedIds, search = 'days=7' }) {
  let providerCalls = 0;
  let profileReads = 0;
  process.env.OBSERVABILITY_ADMIN_IDS = allowedIds ?? auth.user?.id ?? '';
  const route = loadTs('src/app/api/admin/system-monitoring/route.ts', {
    'next/server': { NextResponse: { json(body, init) { return { body, status: init.status ?? 200, headers: init.headers }; } } },
    '@/features/system-monitoring/config': {
      parseMonitoringDays(value) { return value === '7' || value === '30' || value === '90' ? Number(value) : null; },
      readMonitoringConfig() { return { firebaseProjectId: 'test-project' }; },
    },
    '@/features/system-monitoring/service': {
      async getMonitoringReport(days) { providerCalls++; return { days }; },
      unavailableMonitoringReport(days) { return { days }; },
    },
    '@/utils/supabase-server': {
      async getServerAuthContext() {
        return { ...auth, client: { from(table) {
          assert.equal(table, 'profiles');
          return { select(columns) {
            assert.equal(columns, 'role');
            return { eq(column, value) {
              assert.equal(column, 'id');
              assert.equal(value, auth.user.id);
              return { async maybeSingle() { profileReads++; return { data: { role }, error: null }; } };
            } };
          } };
        } } };
      },
    },
  });
  return {
    async get() {
      const response = await route.GET({ nextUrl: { searchParams: new URLSearchParams(search) }, headers: new Headers() });
      return { response, providerCalls, profileReads };
    },
  };
}

const userId = 'd11a7f7e-62f5-48d4-a6e5-b8bc3f8dc950';

test('route denies guests before profile access or provider work', async () => {
  const { response, providerCalls, profileReads } = await routeHarness({ auth: { status: 'guest', user: null } }).get();
  assert.equal(response.status, 401);
  assert.equal(profileReads, 0);
  assert.equal(providerCalls, 0);
});

test('route checks live admin role and technical allowlist before providers', async () => {
  const auth = { status: 'authenticated', user: { id: userId } };
  const nonAdmin = await routeHarness({ auth, role: 'student' }).get();
  assert.equal(nonAdmin.response.status, 403);
  assert.equal(nonAdmin.profileReads, 1);
  assert.equal(nonAdmin.providerCalls, 0);
  const noAllowlist = await routeHarness({ auth, role: 'admin', allowedIds: '' }).get();
  assert.equal(noAllowlist.response.status, 403);
  assert.equal(noAllowlist.providerCalls, 0);
});

test('route allows only authorized fixed ranges and sends private no-store response', async () => {
  const auth = { status: 'authenticated', user: { id: userId } };
  const allowed = await routeHarness({ auth, role: 'admin' }).get();
  assert.equal(allowed.response.status, 200);
  assert.equal(allowed.response.body.days, 7);
  assert.equal(allowed.providerCalls, 1);
  assert.equal(allowed.response.headers['Cache-Control'], 'private, no-store, max-age=0');
  const invalid = await routeHarness({ auth, role: 'admin', search: 'days=365' }).get();
  assert.equal(invalid.response.status, 400);
  assert.equal(invalid.providerCalls, 0);
});

test('date range uses prior complete local calendar days across UTC offsets', () => {
  const { completedDateRange } = loadTs('src/features/system-monitoring/config.ts');
  assert.deepEqual(completedDateRange(7, 'Pacific/Kiritimati', new Date('2026-06-01T12:30:00Z')),
    { startDate: '2026-05-26', endDate: '2026-06-01', dataThrough: '2026-06-01' });
  assert.deepEqual(completedDateRange(7, 'UTC', new Date('2026-06-01T00:01:00Z')),
    { startDate: '2026-05-25', endDate: '2026-05-31', dataThrough: '2026-05-31' });
});

test('GA report filters stream and allowlists screen and event names', async () => {
  const requests = [];
  const replies = [
    { rows: [{ metricValues: [{ value: '12' }, { value: '0.5' }, { value: '24.3' }] }] },
    { rows: [{ dimensionValues: [{ value: '2.4.0' }], metricValues: [{ value: '12' }] }] },
    { rows: [
      { dimensionValues: [{ value: 'home' }], metricValues: [{ value: '9' }] },
      { dimensionValues: [{ value: 'student_email' }], metricValues: [{ value: '4' }] },
    ] },
    { rows: [
      { dimensionValues: [{ value: 'event_checkin_success' }], metricValues: [{ value: '3' }] },
      { dimensionValues: [{ value: 'student_email' }], metricValues: [{ value: '4' }] },
    ] },
  ];
  const { loadAnalyticsSection } = loadTs('src/features/system-monitoring/analytics.ts', {
    './config': { completedDateRange: () => ({ startDate: '2026-05-25', endDate: '2026-05-31', dataThrough: '2026-05-31' }) },
    './transport': {
      ProviderError: class ProviderError extends Error { constructor(state) { super(state); this.state = state; } },
      async googleJson(url, token, request) { requests.push({ url, token, request }); return replies.shift(); },
    },
  });
  const section = await loadAnalyticsSection(7, { propertyId: '12345', androidStreamId: '98765', timezone: 'UTC' }, 'opaque-token', new Date('2026-06-01T12:00:00Z'));
  assert.equal(section.state, 'ready');
  assert.equal(section.metrics[0].value, 12);
  assert.equal(section.metrics[1].value, 50);
  assert.equal(section.metrics[2].value, 24.3);
  assert.deepEqual(section.groups[1].rows.map(row => row.label), ['home']);
  assert.deepEqual(section.groups[2].rows.map(row => row.label), ['event_checkin_success']);
  assert.equal(requests.length, 4);
  for (const { url, token, request } of requests) {
    assert.equal(url, 'https://analyticsdata.googleapis.com/v1beta/properties/12345:runReport');
    assert.equal(token, 'opaque-token');
    const filters = request.dimensionFilter.andGroup?.expressions ?? [request.dimensionFilter];
    assert.deepEqual(filters[0].filter, { fieldName: 'streamId', stringFilter: { matchType: 'EXACT', value: '98765' } });
    assert.deepEqual(request.dateRanges, [{ startDate: '2026-05-25', endDate: '2026-05-31' }]);
  }
  assert.equal(requests[2].request.dimensionFilter.andGroup.expressions[1].filter.fieldName, 'unifiedScreenName');
  assert.equal(requests[3].request.dimensionFilter.andGroup.expressions[1].filter.fieldName, 'eventName');
});

test('analytics quota and malformed numeric response stay explicit', async () => {
  class ProviderError extends Error { constructor(state) { super(state); this.state = state; } }
  const { loadAnalyticsSection } = loadTs('src/features/system-monitoring/analytics.ts', {
    './config': { completedDateRange: () => ({ startDate: '2026-05-25', endDate: '2026-05-31', dataThrough: '2026-05-31' }) },
    './transport': {
      ProviderError,
      async googleJson() { throw new ProviderError('quota'); },
    },
  });
  const quota = await loadAnalyticsSection(7, { propertyId: '12345', androidStreamId: '98765', timezone: 'UTC' }, 'token');
  assert.equal(quota.state, 'quota');

  const replies = [
    { rows: [{ metricValues: [{ value: 'NaN' }, { value: 'NaN' }, { value: '' }] }] },
    { rows: [] }, { rows: [] }, { rows: [] },
  ];
  const malformed = loadTs('src/features/system-monitoring/analytics.ts', {
    './config': { completedDateRange: () => ({ startDate: '2026-05-25', endDate: '2026-05-31', dataThrough: '2026-05-31' }) },
    './transport': { ProviderError: class ProviderError extends Error { constructor(state) { super(state); this.state = state; } }, async googleJson() { return replies.shift(); } },
  });
  const section = await malformed.loadAnalyticsSection(7, { propertyId: '12345', androidStreamId: '98765', timezone: 'UTC' }, 'token');
  assert.equal(section.metrics[0].value, null);
  assert.equal(section.metrics[1].value, null);
  assert.equal(section.metrics[2].value, null);
});

test('WIF exchange and impersonation use fixed Google endpoints and separate least privilege scopes', async () => {
  const requests = [];
  const { getGoogleAccessToken, getBigQueryAccessToken } = loadTs('src/features/system-monitoring/auth.ts', {
    'server-only': {},
  });
  const config = {
    wifAudience: '//iam.googleapis.com/projects/123456/locations/global/workloadIdentityPools/uth/providers/vercel',
    serviceAccountEmail: 'observability@uth-connect.iam.gserviceaccount.com',
  };
  const fetcher = async (url, options) => {
    requests.push({ url, options });
    return { ok: true, async json() { return requests.length % 2 ? { access_token: 'federated' } : { accessToken: 'short-lived' }; } };
  };
  assert.equal(await getGoogleAccessToken('oidc-jwt', config, fetcher), 'short-lived');
  assert.equal(await getBigQueryAccessToken('oidc-jwt', config, fetcher), 'short-lived');
  assert.equal(requests[0].url, 'https://sts.googleapis.com/v1/token');
  assert.equal(requests[1].url, 'https://iamcredentials.googleapis.com/v1/projects/-/serviceAccounts/observability%40uth-connect.iam.gserviceaccount.com:generateAccessToken');
  assert.equal(requests[1].options.redirect, 'error');
  assert.deepEqual(JSON.parse(requests[1].options.body).scope, ['https://www.googleapis.com/auth/analytics.readonly']);
  assert.deepEqual(JSON.parse(requests[3].options.body).scope, ['https://www.googleapis.com/auth/bigquery']);
});

test('cache coalesces requests and bounds stale sections without extending stale lifetime', async () => {
  let analyticsCalls = 0;
  let analyticsFails = false;
  const { getMonitoringReport, clearMonitoringCacheForTests } = loadTs('src/features/system-monitoring/service.ts', {
    'server-only': {},
    './analytics': { async loadAnalyticsSection() {
      analyticsCalls++;
      if (analyticsFails) return { state: 'quota', fetchedAt: 'new', metrics: [], groups: [] };
      await new Promise(resolve => setTimeout(resolve, 5));
      return { state: 'ready', fetchedAt: 'old', metrics: [{ label: 'users', value: 1, unit: 'count' }], groups: [] };
    } },
    './auth': { async getGoogleAccessToken() { return 'ga-token'; }, async getBigQueryAccessToken() { return 'bq-token'; } },
    './config': { completedDateRange: () => ({ dataThrough: '2026-05-31' }) },
    './bigquery': { async loadBigQuerySections() { return { stability: { state: 'unavailable', fetchedAt: null, metrics: [], groups: [] }, performance: { state: 'unavailable', fetchedAt: null, metrics: [], groups: [] } }; } },
  });
  clearMonitoringCacheForTests();
  const config = { propertyId: '12345', androidStreamId: '98765', timezone: 'UTC', wifAudience: 'aud', serviceAccountEmail: 'x@y.iam.gserviceaccount.com', firebaseProjectId: null };
  const first = await Promise.all([
    getMonitoringReport(7, config, 'oidc', 1_000_000), getMonitoringReport(7, config, 'oidc', 1_000_000),
  ]);
  assert.equal(analyticsCalls, 1);
  assert.equal(first[0].analytics.state, 'ready');
  analyticsFails = true;
  const stale = await getMonitoringReport(7, config, 'oidc', 1_061_000);
  assert.equal(stale.analytics.state, 'ready');
  assert.equal(stale.analytics.stale, true);
  await getMonitoringReport(7, config, 'oidc', 1_062_000);
  assert.equal(analyticsCalls, 2);
  const expired = await getMonitoringReport(7, config, 'oidc', 1_302_000);
  assert.equal(expired.analytics.state, 'quota');
});

test('Tailwind config scans src/features so SystemMonitoring spacing and layout classes compile', async () => {
  const tailwindConfig = loadTs('tailwind.config.ts').default;
  assert.ok(
    Array.isArray(tailwindConfig.content) && tailwindConfig.content.some((entry) => String(entry).includes('src/features')),
    'tailwind.config.ts must include src/features/** in content',
  );
  const postcss = require('postcss');
  const tailwindcss = require('tailwindcss');
  const resolvedConfig = {
    ...tailwindConfig,
    content: tailwindConfig.content.map((entry) =>
      typeof entry === 'string' ? path.resolve(__dirname, entry).replace(/\\/g, '/') : entry,
    ),
  };
  const result = await postcss([tailwindcss(resolvedConfig)]).process('@tailwind utilities;', {
    from: path.join(__dirname, 'src/app/globals.css'),
  });
  for (const selector of ['.gap-x-5', '.gap-y-1', '.gap-x-6', '.gap-y-3', '.scroll-mt-24', '.min-w-14']) {
    assert.ok(result.css.includes(selector), `Compiled Tailwind CSS is missing ${selector}`);
  }
  const source = fs.readFileSync(path.join(__dirname, 'src/features/system-monitoring/components/SystemMonitoring.tsx'), 'utf8');
  assert.match(source, /id="monitoring-overview"[^>]*scroll-mt-24/);
  assert.match(source, /href="#monitoring-overview"[^>]*inline-flex[^>]*items-center|inline-flex[^>]*items-center[^>]*href="#monitoring-overview"/);
});

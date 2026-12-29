import assert from 'node:assert/strict'
import test from 'node:test'
import { readFile } from 'node:fs/promises'
import { resolve } from 'node:path'
import { pathToFileURL } from 'node:url'
import { createStudentAssistantHandler } from '../../functions/student-assistant/handler.ts'

const blockedEnvironmentKeys = [
  'SUPABASE_URL', 'SUPABASE_PUBLIC_URL', 'SUPABASE_DB_URL', 'DATABASE_URL',
  'SUPABASE_SERVICE_ROLE_KEY', 'SUPABASE_SECRET_KEY', 'SUPABASE_SECRET_KEYS', 'GROQ_API_KEY',
]

function assertOfflineEnvironment(env) {
  if (env.STUDENT_ASSISTANT_STAGING_TARGET && env.STUDENT_ASSISTANT_STAGING_TARGET !== 'offline') {
    throw new Error('OFFLINE_HARNESS_TARGET_MUST_BE_OFFLINE')
  }
  if (blockedEnvironmentKeys.some((key) => env[key])) throw new Error('OFFLINE_HARNESS_REMOTE_CREDENTIALS_FORBIDDEN')
}

assertOfflineEnvironment(process.env)
if (!process.env.PGLITE_ROOT) throw new Error('Set PGLITE_ROOT to the cached @electric-sql/pglite package directory')
const { PGlite } = await import(pathToFileURL(resolve(process.env.PGLITE_ROOT, 'dist/index.js')).href)
const db = new PGlite()
const migration = await readFile('supabase/migrations/20261214000000_student_assistant_quota_counters.sql', 'utf8')
await db.exec('create role anon; create role authenticated; create role service_role bypassrls;')
await db.exec(migration)

const quotaActor = (n) => `50000000-0000-4000-8000-${String(n).padStart(12, '0')}`
const requestId = (n) => `60000000-0000-4000-8000-${String(n).padStart(12, '0')}`
const reserve = async (actor, request, cap) => (await db.query(
  'select public.reserve_student_assistant_ai_quota($1::uuid, $2::uuid, $3::integer) as result', [actor, request, cap],
)).rows[0].result
const dailyTotal = async () => Number((await db.query(
  'select coalesce(sum(reserved_count), 0) as count from public.student_assistant_ai_global_daily_usage',
)).rows[0].count)

test.beforeEach(async () => {
  await db.exec(`delete from public.student_assistant_ai_reservations;
    delete from public.student_assistant_ai_daily_usage;
    delete from public.student_assistant_ai_global_daily_usage;
    delete from public.student_assistant_request_windows;
    delete from public.student_assistant_ai_circuit;
    insert into public.student_assistant_ai_circuit (singleton) values (true);`)
})
test.after(() => db.close())

function supabaseMock(rows) {
  const calls = []
  return {
    calls,
    supabase: {
      from(table) {
        const call = { table, operations: [], filters: [], orders: [], ranges: [] }
        calls.push(call)
        let offset = 0
        let limit = 50
        const query = {
          select(columns) { call.operations.push('select'); call.columns = columns; return query },
          insert() { throw new Error('STAGING_READ_ONLY_ASSERTION') },
          update() { throw new Error('STAGING_READ_ONLY_ASSERTION') },
          delete() { throw new Error('STAGING_READ_ONLY_ASSERTION') },
          upsert() { throw new Error('STAGING_READ_ONLY_ASSERTION') },
          eq(column, value) { call.filters.push(['eq', column, value]); return query },
          in(column, value) { call.filters.push(['in', column, value]); return query },
          gt(column, value) { call.filters.push(['gt', column, value]); return query },
          gte(column, value) { call.filters.push(['gte', column, value]); return query },
          lt(column, value) { call.filters.push(['lt', column, value]); return query },
          lte(column, value) { call.filters.push(['lte', column, value]); return query },
          order(column, options) { call.orders.push([column, options]); return query },
          range(from, to) { offset = from; limit = to - from + 1; call.ranges.push([from, to]); return query },
          abortSignal(signal) {
            if (signal.aborted) return Promise.resolve({ data: null, error: { message: 'aborted' } })
            return Promise.resolve({ data: rows[table]?.slice(offset, offset + limit) ?? [], error: null })
          },
        }
        return query
      },
    },
  }
}

const fixture = (id, overrides = {}) => ({
  id,
  status: 'OPEN',
  type: 'ROOM_FOR_RENT',
  campus: 'CS1_QUANG_TRUNG',
  title: 'Phòng thử nghiệm',
  address_label: 'Võ Oanh',
  monthly_rent_vnd: 1_800_000,
  available_slots: 2,
  amenities: [],
  created_at: '2026-12-13T00:00:00Z',
  owner_phone: '0901234567',
  ...overrides,
})

function request(question, id, groqConsent = true) {
  return new Request('https://offline.invalid/student-assistant', {
    method: 'POST',
    headers: { 'content-type': 'application/json' },
    body: JSON.stringify({ question, locale: 'vi', requestId: id, groqConsent, providerConsentVersion: 1 }),
  })
}

function claims(subject, role = 'authenticated') {
  return { sub: subject, role, aud: 'authenticated', is_anonymous: false }
}

test('offline guard rejects remote targets and connection credentials', () => {
  assert.doesNotThrow(() => assertOfflineEnvironment({}))
  assert.throws(() => assertOfflineEnvironment({ STUDENT_ASSISTANT_STAGING_TARGET: 'https://prod.supabase.co' }), /MUST_BE_OFFLINE/)
  assert.throws(() => assertOfflineEnvironment({ SUPABASE_URL: 'https://example.supabase.co' }), /CREDENTIALS_FORBIDDEN/)
})

test('synthetic identities, stale fixtures, read-only snapshots, mock provider, and local latency compose offline', async () => {
  const rows = {
    housing_posts: [
      fixture('70000000-0000-4000-8000-000000000001'),
      fixture('70000000-0000-4000-8000-000000000002', { status: 'PENDING' }),
      fixture('70000000-0000-4000-8000-000000000003', { available_slots: 0 }),
    ],
  }
  const snapshot = JSON.stringify(rows)
  const mock = supabaseMock(rows)
  const subjects = [
    '71000000-0000-4000-8000-000000000001',
    '71000000-0000-4000-8000-000000000002',
  ]
  let providerCalls = 0
  const handler = createStudentAssistantHandler({
    enabled: true,
    now: () => Date.parse('2026-12-14T04:00:00Z'),
    consumeRequest: async () => 'allowed',
    supplementKeywords: async () => { providerCalls += 1; return { keywords: ['Võ Oanh'] } },
  })

  const startedAt = performance.now()
  for (const [index, subject] of subjects.entries()) {
    const response = await handler(request('Tìm phòng trọ về Võ Oanh', requestId(index + 1)), {
      jwtClaims: claims(subject),
      supabase: mock.supabase,
    })
    const payload = await response.json()
    assert.equal(response.status, 200)
    assert.deepEqual(payload.items.map((item) => item.id), ['70000000-0000-4000-8000-000000000001'])
    assert.equal(JSON.stringify(payload).includes('0901234567'), false)
  }
  const elapsedMs = performance.now() - startedAt
  assert.ok(elapsedMs < 8_000, `offline synthetic end-to-end run exceeded 8 seconds: ${elapsedMs}ms`)
  assert.equal(providerCalls, 2)
  assert.equal(mock.calls.length, 2)
  assert.ok(mock.calls.every((call) => call.operations.length === 1 && call.operations[0] === 'select'))
  assert.equal(JSON.stringify(rows), snapshot)

  const deniedMock = supabaseMock(rows)
  const denied = await handler(request('Tìm phòng trọ', requestId(3)), {
    jwtClaims: claims(subjects[0], 'anon'),
    supabase: deniedMock.supabase,
  })
  assert.equal(denied.status, 403)
  assert.equal(deniedMock.calls.length, 0)
})

test('concurrent account reservations serialize at the global quota boundary', async () => {
  const results = await Promise.all([
    reserve(quotaActor(1), requestId(1), 2),
    reserve(quotaActor(2), requestId(2), 2),
  ])
  assert.equal(results.filter(Boolean).length, 1)
  assert.equal(await dailyTotal(), 1)
})

test('quota indexes exist and PGlite can explain the expiry predicate', async () => {
  const indexes = (await db.query(`
    select indexname from pg_catalog.pg_indexes
    where schemaname = 'public' and tablename = 'student_assistant_ai_reservations'
  `)).rows.map((row) => row.indexname)
  assert.ok(indexes.includes('student_assistant_ai_reservations_pkey'))
  assert.ok(indexes.includes('student_assistant_ai_reservations_created_at_idx'))
  await db.exec('set enable_seqscan = off')
  const plan = (await db.query(`
    explain select reservation_id from public.student_assistant_ai_reservations
    where created_at < pg_catalog.clock_timestamp() - interval '7 days'
  `)).rows.map((row) => Object.values(row)[0]).join('\n')
  assert.ok(plan.includes('student_assistant_ai_reservations'), plan)
  assert.ok(plan.includes('created_at'), plan)
})

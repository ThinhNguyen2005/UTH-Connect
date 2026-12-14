import assert from 'node:assert/strict'
import test from 'node:test'
import { readFile } from 'node:fs/promises'
import { resolve } from 'node:path'
import { pathToFileURL } from 'node:url'

if (!process.env.PGLITE_ROOT) throw new Error('Set PGLITE_ROOT to the extracted @electric-sql/pglite package directory')
const { PGlite } = await import(pathToFileURL(resolve(process.env.PGLITE_ROOT, 'dist/index.js')).href)
const db = new PGlite()
const migration = await readFile('supabase/migrations/20261214000000_student_assistant_quota_counters.sql', 'utf8')
await db.exec('create role anon; create role authenticated; create role service_role bypassrls;')
await db.exec(migration)

const actor = (n) => `10000000-0000-4000-8000-${String(n).padStart(12, '0')}`
const requestId = (n) => `20000000-0000-4000-8000-${String(n).padStart(12, '0')}`
const reserve = async (who, request, cap = 1000) => (await db.query(
  'select public.reserve_student_assistant_ai_quota($1::uuid, $2::uuid, $3::integer) as result', [who, request, cap],
)).rows[0].result
const finish = (reservation, outcome) => db.query(
  'select public.finish_student_assistant_ai_quota($1::uuid, $2::text)', [reservation, outcome],
)
const state = async () => (await db.query('select * from public.student_assistant_ai_circuit where singleton')).rows[0]
const total = async () => Number((await db.query(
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

test('TC230: global AI reservation stops at 80 percent of the configured cap', async () => {
  for (let i = 1; i <= 8; i += 1) {
    const result = await reserve(actor(i), requestId(i), 10)
    assert.equal(result.used_after_reserve, i)
    await finish(result.reservation_id, 'success')
  }
  assert.equal(await reserve(actor(9), requestId(9), 10), null)
  assert.equal(await total(), 8)
})

test('TC230: exhausting the configured ceiling consumes the reservation without locking the circuit', async () => {
  for (let i = 1; i <= 7; i += 1) {
    const result = await reserve(actor(10 + i), requestId(10 + i), 10)
    await finish(result.reservation_id, 'success')
  }
  const exhausted = await reserve(actor(18), requestId(18), 10)
  assert.equal(exhausted.used_after_reserve, 8)
  await finish(exhausted.reservation_id, 'exhausted')
  const reservation = (await db.query('select outcome from public.student_assistant_ai_reservations where reservation_id = $1', [exhausted.reservation_id])).rows[0]
  assert.equal(reservation.outcome, 'exhausted')
  assert.equal((await state()).breaker_state, 'closed')
  assert.equal(await total(), 8)
})

test('quota exhaustion releases an unused half-open probe for the next provider attempt', async () => {
  await db.query(`update public.student_assistant_ai_circuit set breaker_state = 'open', breaker_open_until = pg_catalog.clock_timestamp() - interval '1 second'`)
  const exhausted = await reserve(actor(19), requestId(19))
  assert.ok(exhausted)
  assert.equal((await state()).half_open_reservation_id, exhausted.reservation_id)
  await finish(exhausted.reservation_id, 'exhausted')
  assert.equal((await state()).breaker_state, 'half_open')
  assert.equal((await state()).half_open_reservation_id, null)
  const nextProbe = await reserve(actor(20), requestId(20))
  assert.ok(nextProbe)
  assert.equal((await state()).half_open_reservation_id, nextProbe.reservation_id)
})

test('TC231: admits the first ten requests in a minute', async () => {
  for (let i = 1; i <= 10; i += 1) {
    assert.equal((await db.query('select public.consume_student_assistant_request($1::uuid) as allowed', [actor(20)])).rows[0].allowed, true)
  }
})

test('TC232: denies the eleventh request in a minute', async () => {
  for (let i = 0; i < 10; i += 1) await db.query('select public.consume_student_assistant_request($1::uuid)', [actor(21)])
  assert.equal((await db.query('select public.consume_student_assistant_request($1::uuid) as allowed', [actor(21)])).rows[0].allowed, false)
})

test('TC233: allows thirty completed AI reservations for one actor per day', async () => {
  for (let i = 1; i <= 30; i += 1) {
    const result = await reserve(actor(30), requestId(100 + i))
    assert.ok(result)
    assert.equal(result.used_after_reserve, i)
    await finish(result.reservation_id, 'success')
  }
})

test('TC234: denies the thirty-first AI reservation for one actor per day', async () => {
  for (let i = 1; i <= 30; i += 1) {
    const result = await reserve(actor(31), requestId(200 + i))
    await finish(result.reservation_id, 'success')
  }
  assert.equal(await reserve(actor(31), requestId(231)), null)
})

test('TC235: allows only one pending AI reservation per actor', async () => {
  const first = await reserve(actor(40), requestId(40))
  assert.ok(first)
  assert.equal(await reserve(actor(40), requestId(41)), null)
  await finish(first.reservation_id, 'success')
  assert.ok(await reserve(actor(40), requestId(42)))
})

test('TC236: concurrent accounts cannot pass the same final global slot', async () => {
  const results = await Promise.all([
    reserve(actor(50), requestId(50), 2),
    reserve(actor(51), requestId(51), 2),
  ])
  assert.equal(results.filter(Boolean).length, 1)
  assert.equal(await total(), 1)
})

test('TC237: duplicate request IDs do not reserve or count twice', async () => {
  const first = await reserve(actor(60), requestId(60))
  assert.ok(first)
  assert.equal(await reserve(actor(60), requestId(60)), null)
  assert.equal(await total(), 1)
})

test('TC263: five failures within one minute open the shared circuit for five minutes', async () => {
  for (let i = 1; i <= 5; i += 1) {
    const result = await reserve(actor(70 + i), requestId(70 + i))
    await finish(result.reservation_id, 'failure')
  }
  const circuit = await state()
  assert.equal(circuit.breaker_state, 'open')
  assert.ok(new Date(circuit.breaker_open_until) > new Date())
})

test('TC264: an open or manually locked circuit denies all actors', async () => {
  const result = await reserve(actor(80), requestId(80))
  await finish(result.reservation_id, 'locked')
  assert.equal((await state()).breaker_state, 'locked')
  assert.equal(await reserve(actor(81), requestId(81)), null)
  await db.query('select public.reset_student_assistant_ai_breaker($1::uuid)', [actor(80)])
  assert.equal((await state()).breaker_state, 'closed')
  assert.ok(await reserve(actor(81), requestId(81)))
})

test('TC265: an expired open circuit admits one half-open probe', async () => {
  const result = await reserve(actor(90), requestId(90))
  await finish(result.reservation_id, 'locked')
  await db.query(`update public.student_assistant_ai_circuit set breaker_state = 'open', breaker_open_until = pg_catalog.clock_timestamp() - interval '1 second'`)
  const probe = await reserve(actor(91), requestId(91))
  assert.ok(probe)
  assert.equal((await state()).breaker_state, 'half_open')
})

test('TC266: a successful half-open probe closes the breaker', async () => {
  const result = await reserve(actor(100), requestId(100))
  await finish(result.reservation_id, 'locked')
  await db.query(`update public.student_assistant_ai_circuit set breaker_state = 'open', breaker_open_until = pg_catalog.clock_timestamp() - interval '1 second'`)
  const probe = await reserve(actor(101), requestId(101))
  await finish(probe.reservation_id, 'success')
  assert.equal((await state()).breaker_state, 'closed')
})

test('TC267: a failed half-open probe reopens the breaker', async () => {
  const result = await reserve(actor(110), requestId(110))
  await finish(result.reservation_id, 'locked')
  await db.query(`update public.student_assistant_ai_circuit set breaker_state = 'open', breaker_open_until = pg_catalog.clock_timestamp() - interval '1 second'`)
  const probe = await reserve(actor(111), requestId(111))
  await finish(probe.reservation_id, 'failure')
  assert.equal((await state()).breaker_state, 'open')
  assert.ok(new Date((await state()).breaker_open_until) > new Date())
})

test('TC268: only one half-open probe can be pending globally', async () => {
  const result = await reserve(actor(120), requestId(120))
  await finish(result.reservation_id, 'locked')
  await db.query(`update public.student_assistant_ai_circuit set breaker_state = 'open', breaker_open_until = pg_catalog.clock_timestamp() - interval '1 second'`)
  const probe = await reserve(actor(121), requestId(121))
  assert.ok(probe)
  assert.equal(await reserve(actor(122), requestId(122)), null)
})

test('TC268: an old success cannot clear a global manual lock', async () => {
  const result = await reserve(actor(130), requestId(130))
  const second = await reserve(actor(130), requestId(131))
  assert.equal(second, null)
  await finish(result.reservation_id, 'locked')
  await finish(result.reservation_id, 'success')
  assert.equal((await state()).breaker_state, 'locked')
})

test('TC230: only service role can invoke counters or read restricted operational tables', async () => {
  await db.exec('set role authenticated')
  await assert.rejects(db.query('select public.consume_student_assistant_request($1::uuid)', [actor(140)]), /permission denied/i)
  await assert.rejects(db.query('select * from public.student_assistant_ai_reservations'), /permission denied/i)
  await db.exec('reset role; set role service_role')
  assert.equal((await db.query('select public.consume_student_assistant_request($1::uuid) as allowed', [actor(140)])).rows[0].allowed, true)
  await db.exec('reset role')
})

test('quota storage: hashes actor UUIDs and expires operational records after seven days', async () => {
  const result = await reserve(actor(150), requestId(150))
  assert.ok(result)
  const rows = (await db.query("select column_name from information_schema.columns where table_schema = 'public' and table_name = 'student_assistant_ai_reservations'")).rows
  assert.equal(rows.some((row) => row.column_name === 'actor_id'), false)
  assert.equal(rows.some((row) => row.column_name === 'actor_hash'), true)
  await db.query("update public.student_assistant_ai_reservations set created_at = pg_catalog.clock_timestamp() - interval '8 days'")
  const oldDay = (await db.query("select ((pg_catalog.clock_timestamp() at time zone 'UTC')::date - 8)::date as day")).rows[0].day
  const oldActorHash = (await db.query("select pg_catalog.sha256(pg_catalog.convert_to($1::text, 'UTF8')) as hash", [actor(151)])).rows[0].hash
  await db.query('insert into public.student_assistant_ai_daily_usage (actor_hash, quota_day) values ($1, $2)', [oldActorHash, oldDay])
  await db.query('insert into public.student_assistant_ai_global_daily_usage (quota_day) values ($1)', [oldDay])
  await reserve(actor(151), requestId(151))
  assert.equal(Number((await db.query('select count(*) as count from public.student_assistant_ai_reservations')).rows[0].count), 1)
  assert.equal(Number((await db.query('select count(*) as count from public.student_assistant_ai_daily_usage where quota_day = $1', [oldDay])).rows[0].count), 0)
  assert.equal(Number((await db.query('select count(*) as count from public.student_assistant_ai_global_daily_usage where quota_day = $1', [oldDay])).rows[0].count), 0)
})

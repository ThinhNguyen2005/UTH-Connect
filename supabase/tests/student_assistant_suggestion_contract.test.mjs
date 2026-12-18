import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import { fileURLToPath } from "node:url";
import test from "node:test";
import { createStudentAssistantHandler } from "../functions/student-assistant/handler.ts";

const root = fileURLToPath(new URL("../../", import.meta.url));
const now = Date.parse("2026-12-14T04:00:00.000Z");
const subject = "00000000-0000-4000-8000-000000000088";
const claims = { sub: subject, session_id: "suggestion-contract", role: "authenticated", aud: "authenticated", is_anonymous: false };
const cases = [
  ["student_assistant_suggestion_housing", "HOUSING_SEARCH", ["CAMPUS", "MAX_PRICE_VND"]],
  ["student_assistant_suggestion_event", "EVENT_SEARCH", ["OPEN_REGISTRATION_ONLY"]],
  ["student_assistant_suggestion_book", "BOOK_SEARCH", ["MAX_PRICE_VND"]],
];

async function strings(locale) {
  const file = `${root}/app/src/main/res/values${locale === "en" ? "-en" : ""}/strings.xml`;
  const xml = await readFile(file, "utf8");
  const allKeys = [
    ...cases.map(([name]) => name),
    "student_assistant_topic_housing",
    "student_assistant_topic_book",
    "student_assistant_refine_relax_price_query",
    "student_assistant_refine_relax_price_campus_query",
    "student_assistant_refine_all_campuses_housing_query",
    "student_assistant_refine_all_campuses_housing_budget_query",
    "student_assistant_refine_all_campuses_housing_budget_inclusive_query",
    "student_assistant_refine_all_campuses_event_query",
    "student_assistant_refine_next_week_events_query",
  ];
  return Object.fromEntries(allKeys.map((name) => {
    const match = xml.match(new RegExp(`<string name="${name}">([^<]*)</string>`));
    assert.ok(match, `${locale}:${name} exists`);
    return [name, match[1].replaceAll("&amp;", "&").replaceAll("&lt;", "<").replaceAll("&gt;", ">").replaceAll("\\'", "'").replaceAll("\\\"", '"')];
  }));
}

function offlineClient(calls) {
  return {
    from(table) {
      calls.push({ table, operations: [] });
      const call = calls.at(-1);
      const query = {
        select() { call.operations.push("select"); return query; },
        eq() { return query; }, in() { return query; }, gt() { return query; }, gte() { return query; },
        lt() { return query; }, lte() { return query; }, order() { return query; }, range() { return query; },
        abortSignal() { return Promise.resolve({ data: [], error: null }); },
      };
      return query;
    },
  };
}

test("localized suggestions from Android strings resolve through the real handler", async () => {
  const localeStrings = { vi: await strings("vi"), en: await strings("en") };
  const handler = createStudentAssistantHandler({ enabled: true, now: () => now, consumeRequest: async () => "allowed" });
  let sequence = 0;
  for (const locale of ["vi", "en"]) for (const [key, topic, expectedFilters] of cases) {
    const calls = [];
    const response = await handler(new Request("https://offline.invalid/student-assistant", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ question: localeStrings[locale][key], locale, requestId: `00000000-0000-4000-8000-${String(++sequence).padStart(12, "0")}` }),
    }), { jwtClaims: claims, supabase: offlineClient(calls) });
    const payload = await response.json();
    assert.equal(response.status, 200, `${locale}:${key} response status`);
    assert.equal(payload.topic, topic, `${locale}:${key} resolves the intended search topic`);
    assert.notEqual(payload.status, "NEEDS_CLARIFICATION", `${locale}:${key} is not a misleading supported-search suggestion`);
    assert.deepEqual(payload.appliedFilters.map(({ field }) => field), expectedFilters, `${locale}:${key} exposes the stated deterministic filters`);
    assert.ok(calls.length > 0, `${locale}:${key} queries only its approved topic source`);
    assert.ok(calls.every((call) => call.operations.every((operation) => operation === "select")), `${locale}:${key} remains read-only`);
  }

  for (const locale of ["vi", "en"]) {
    const s = localeStrings[locale];
    const refinementCases = [
      ["housing_relax_price", s.student_assistant_refine_relax_price_query.replace("%1$s", s.student_assistant_topic_housing).replace("%2$d", "2500000"), "HOUSING_SEARCH"],
      ["housing_relax_price_campus", s.student_assistant_refine_relax_price_campus_query.replace("%1$s", "CS2").replace("%2$d", "2500000"), "HOUSING_SEARCH"],
      ["book_relax_price", s.student_assistant_refine_relax_price_query.replace("%1$s", s.student_assistant_topic_book).replace("%2$d", "150000"), "BOOK_SEARCH"],
      ["housing_all_campuses", s.student_assistant_refine_all_campuses_housing_query, "HOUSING_SEARCH"],
      ["housing_all_campuses_budget", s.student_assistant_refine_all_campuses_housing_budget_query.replace("%1$d", "2000000"), "HOUSING_SEARCH"],
      ["housing_all_campuses_budget_inc", s.student_assistant_refine_all_campuses_housing_budget_inclusive_query.replace("%1$d", "2000000"), "HOUSING_SEARCH"],
      ["event_all_campuses", s.student_assistant_refine_all_campuses_event_query, "EVENT_SEARCH"],
      ["event_next_week", s.student_assistant_refine_next_week_events_query, "EVENT_SEARCH"],
    ];
    for (const [label, question, topic] of refinementCases) {
      const calls = [];
      const response = await handler(new Request("https://offline.invalid/student-assistant?smartClarify=1", {
        method: "POST",
        headers: { "content-type": "application/json" },
        body: JSON.stringify({ question, locale, requestId: `00000000-0000-4000-8000-${String(++sequence).padStart(12, "0")}` }),
      }), { jwtClaims: claims, supabase: offlineClient(calls) });
      const payload = await response.json();
      assert.equal(response.status, 200, `${locale}:${label} response status`);
      assert.equal(payload.topic, topic, `${locale}:${label} ("${question}") resolves ${topic}`);
      assert.notEqual(payload.status, "NEEDS_CLARIFICATION", `${locale}:${label} ("${question}") must not fail with clarification`);
    }
  }
});

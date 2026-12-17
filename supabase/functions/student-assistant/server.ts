import { createStudentAssistantEntry } from "./index.ts";

const PRODUCTION_PROJECT_ID = "bvxilfcctwmgmrwrncvd";
const PILOT_ALLOWED_USER_ID = "85990ede-98ce-42ef-bbfe-00d4e13e3240";
const PILOT_SECOND_USER_ID = "15881b24-8c24-48ae-a591-2cb34e33333e";

function isExpectedProjectUrl(value: string): boolean {
  try {
    const url = new URL(value);
    return (
      url.protocol === "https:" &&
      url.hostname === `${PRODUCTION_PROJECT_ID}.supabase.co` &&
      !url.username &&
      !url.password &&
      !url.port &&
      !url.search &&
      !url.hash &&
      (url.pathname === "/" || url.pathname === "")
    );
  } catch {
    return false;
  }
}

const supabaseUrl = Deno.env.get("SUPABASE_URL");
if (!supabaseUrl || !isExpectedProjectUrl(supabaseUrl)) {
  throw new Error("STUDENT_ASSISTANT_PILOT_PROJECT_MISMATCH");
}

export default createStudentAssistantEntry({
  allowedUserIds: [PILOT_ALLOWED_USER_ID, PILOT_SECOND_USER_ID],
  pilot: true,
  publicAuthenticatedSearch: true,
  publicDocumentQa: true,
  freeGroq: {
    standingAttestation: true,
    quotaCap: 1000,
    provider: "groq",
    model: "openai/gpt-oss-20b",
    freeOnly: true,
    maxPaidCost: 0,
    autoFailover: false,
    freeOnlyAttested: true,
    noOverageAttested: true,
    privacyApproved: true,
  },
});

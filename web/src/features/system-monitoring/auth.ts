import "server-only";
import type { MonitoringConfig } from "./config";

const tokenUrl = "https://sts.googleapis.com/v1/token";
const impersonationUrl = (email: string) =>
  `https://iamcredentials.googleapis.com/v1/projects/-/serviceAccounts/${encodeURIComponent(email)}:generateAccessToken`;

async function getScopedToken(
  oidcToken: string | null,
  config: MonitoringConfig,
  scope: string,
  fetcher: typeof fetch = fetch,
): Promise<string> {
  if (!oidcToken || oidcToken.length > 16_384 || !config.wifAudience || !config.serviceAccountEmail) {
    throw new Error("IDENTITY_UNAVAILABLE");
  }
  const exchange = await fetcher(tokenUrl, {
    method: "POST",
    headers: { "content-type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      audience: config.wifAudience,
      grant_type: "urn:ietf:params:oauth:grant-type:token-exchange",
      requested_token_type: "urn:ietf:params:oauth:token-type:access_token",
      scope: "https://www.googleapis.com/auth/cloud-platform",
      subject_token_type: "urn:ietf:params:oauth:token-type:jwt",
      subject_token: oidcToken,
    }),
    signal: AbortSignal.timeout(8_000),
    cache: "no-store",
    redirect: "error",
  });
  if (!exchange.ok) throw new Error("IDENTITY_UNAVAILABLE");
  const exchanged = await exchange.json() as { access_token?: unknown };
  if (typeof exchanged.access_token !== "string" || exchanged.access_token.length > 8192) {
    throw new Error("IDENTITY_UNAVAILABLE");
  }
  const impersonated = await fetcher(impersonationUrl(config.serviceAccountEmail), {
    method: "POST",
    headers: { authorization: `Bearer ${exchanged.access_token}`, "content-type": "application/json" },
    body: JSON.stringify({ scope: [scope], lifetime: "600s" }),
    signal: AbortSignal.timeout(8_000),
    cache: "no-store",
    redirect: "error",
  });
  if (!impersonated.ok) throw new Error("IDENTITY_UNAVAILABLE");
  const result = await impersonated.json() as { accessToken?: unknown };
  if (typeof result.accessToken !== "string" || result.accessToken.length > 8192) {
    throw new Error("IDENTITY_UNAVAILABLE");
  }
  return result.accessToken;
}

export function getGoogleAccessToken(oidcToken: string | null, config: MonitoringConfig, fetcher: typeof fetch = fetch) {
  return getScopedToken(oidcToken, config, "https://www.googleapis.com/auth/analytics.readonly", fetcher);
}

export function getBigQueryAccessToken(oidcToken: string | null, config: MonitoringConfig, fetcher: typeof fetch = fetch) {
  return getScopedToken(oidcToken, config, "https://www.googleapis.com/auth/bigquery", fetcher);
}

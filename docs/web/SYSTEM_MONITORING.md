# System Monitoring — owner setup

System Monitoring is opt-in. The repository does not confirm that Crashlytics or Performance Monitoring exports are linked to BigQuery, and this guide does not enable cloud resources or change IAM. The server returns only aggregate reports through the admin API; the browser never receives a Google credential or submits SQL.

## 1. Verify sources before enabling them

- **GA4:** confirm the production Firebase project, GA4 property, Android stream, property timezone, and consent/privacy policy. The configured app sends the existing Analytics events; the report allowlists known screens and event names.
- **Crashlytics:** Firebase's direct BigQuery export is for mobile apps. The export has event rows for fatal/non-fatal errors and ANRs. The local Android `AppErrorReporter` passes the original throwable to `recordException`; review exception messages, custom keys, and breadcrumbs for sensitive text before linking the raw export. Serve only the minimized daily aggregate below.
- **Performance:** no Android Performance Monitoring dependency, plugin, or trace instrumentation was found. Export alone does not create useful samples. Verify a real app trace before configuring its serving dataset. The export is sampled provider telemetry, not a census of requests or users.

Firebase's export is asynchronous: Performance Monitoring's initial propagation can take up to 48 hours and daily syncs usually finish within 24 hours after scheduling. Crashlytics batch export is daily. These are provider schedules, not a guarantee that an individual report date is complete. Keep streaming export disabled for this dashboard.

Official references: [Crashlytics BigQuery export](https://firebase.google.com/docs/crashlytics/bigquery-export), [Crashlytics BigQuery schema](https://firebase.google.com/docs/crashlytics/bigquery-dataset-schema), [Performance Monitoring BigQuery export](https://firebase.google.com/docs/perf-mon/bigquery-export?hl=en), [Performance network trace semantics](https://firebase.google.com/docs/perf-mon/network-traces?platform=android).

## 2. Configure Vercel OIDC and Google identity

In the `uth-connect-web` Vercel project, check **Settings → Security → Secure backend access with OIDC federation**. The connected-project read-only view did not expose this setting, so its current state is unverified. Enable the recommended **Team** issuer mode for production and record the actual team slug. Vercel's format is:

```text
Issuer:   https://oidc.vercel.com/<TEAM_SLUG>
Audience: https://vercel.com/<TEAM_SLUG>
Subject:  owner:<TEAM_SLUG>:project:uth-connect-web:environment:production
```

In a dedicated Google Cloud Workload Identity Pool, create an OIDC provider with that issuer and audience. Map the Vercel claims and restrict the provider condition to the exact owner, project, and production environment:

```text
google.subject=assertion.sub
attribute.owner=assertion.owner
attribute.project=assertion.project
attribute.environment=assertion.environment

assertion.owner == '<TEAM_SLUG>' &&
assertion.project == 'uth-connect-web' &&
assertion.environment == 'production'
```

Create a dedicated service account and grant it `roles/iam.workloadIdentityUser` for this exact production subject principal in that pool:

```text
principal://iam.googleapis.com/projects/<POOL_PROJECT_NUMBER>/locations/global/workloadIdentityPools/<POOL_ID>/subject/owner:<TEAM_SLUG>:project:uth-connect-web:environment:production
```

Do not create a service account key. Enable `sts.googleapis.com`, `iam.googleapis.com`, `iamcredentials.googleapis.com`, `analyticsdata.googleapis.com`, and `bigquery.googleapis.com` where required. The server exchanges the incoming `x-vercel-oidc-token` through Google STS using the `cloud-platform` exchange scope, then impersonates the service account for ten minutes with one API-specific scope: `analytics.readonly` for GA4 or `bigquery` for BigQuery.

Set `GOOGLE_WIF_AUDIENCE` to the Google provider resource name, not the Vercel JWT audience:

```text
//iam.googleapis.com/projects/<POOL_PROJECT_NUMBER>/locations/global/workloadIdentityPools/<POOL_ID>/providers/<PROVIDER_ID>
```

Set `GOOGLE_SERVICE_ACCOUNT_EMAIL` to the dedicated service account email. Enable the Google Analytics Data API and BigQuery API. Give the account Google Analytics **Viewer** access on only the selected GA4 property; grant no Analytics Admin role.

Grant the service account these resource-scoped roles only:

| Resource | Role | Scope |
|---|---|---|
| Dedicated service account | `roles/iam.workloadIdentityUser` | Exact Vercel production `principal://` subject above. |
| GA4 property | Google Analytics Viewer | Selected property only. |
| BigQuery job project | `roles/bigquery.jobUser` | `OBSERVABILITY_BQ_PROJECT` only. |
| BigQuery serving dataset | `roles/bigquery.dataViewer` | Dedicated serving dataset only. |

If using authorized views, authorize only the exact view in the source dataset and keep the serving dataset free of raw tables. Do not grant this account access to `firebase_crashlytics`, `firebase_sessions`, or raw Performance tables. See Google's [authorized views guide](https://cloud.google.com/bigquery/docs/authorized-views) and [Vercel-to-GCP OIDC guide](https://vercel.com/docs/oidc/gcp).

## 3. Provide the daily BigQuery serving contract

Configure only fully qualified resources in the dedicated serving dataset. A configured resource must be an owner-reviewed authorized view or a partitioned daily aggregate table with the exact output contract below. The code uses fixed GoogleSQL, named `DATE` parameters, explicit BigQuery location, `maxResults: 1`, `JOB_CREATION_OPTIONAL`, a 10-second job timeout, and `maximumBytesBilled = 1,000,000,000` bytes per query. It rejects duplicate daily rows and marks missing or uncertified dates as limited.

**Stability resource** (one row per report date):

```text
report_date          DATE       -- UTC calendar date
source_complete      BOOL       -- owner-verified export completeness, not a Firebase field
fatal_crash_count    INT64      -- count of source rows with error_type = 'FATAL'
anr_count            INT64      -- count of source rows with error_type = 'ANR'
```

**Performance resource** (one row per report date):

```text
report_date                         DATE       -- America/Los_Angeles calendar date
source_complete                     BOOL       -- owner-verified export completeness
startup_sample_count                INT64      -- non-null DURATION_TRACE _app_start samples
startup_duration_us_sum             INT64      -- sum of trace_info.duration_us for those samples
network_response_sample_count       INT64      -- NETWORK_REQUEST rows with response_completed_time_us
network_response_duration_us_sum    INT64      -- sum of response_completed_time_us for those rows
network_response_code_count         INT64      -- valid response_code values in [100, 599]
network_success_response_count      INT64      -- valid response_code values in [100, 399]
```

The source expressions use documented Crashlytics `event_timestamp` and `error_type` fields (`COUNTIF(error_type = 'FATAL')`, `COUNTIF(error_type = 'ANR')`) and Performance `event_type`, `event_name`, `trace_info.duration_us`, `network_info.response_completed_time_us`, and `network_info.response_code` fields. Startup samples require `event_type = 'DURATION_TRACE' AND event_name = '_app_start'`; Performance network rows use `event_type = 'NETWORK_REQUEST'`. For success, Firebase counts response codes 100–399; divide by valid responses 100–599 and exclude null/invalid codes. The latency sample count and response-code denominator are independent because a response code can exist without a completed-duration value. These are expression examples only: actual source table names and partitioning were not verified, so there is no executable source SQL in this runbook. Don't include URL patterns, issue IDs, stack traces, exception messages, user/install/session identifiers, or custom attributes in the serving output.

The serving resource must include exactly one row for every date it certifies, including zero-event dates with zero counts. `source_complete` must come from verified ingestion/partition readiness, not from a missing event row or a guessed delay. With no certified dates the section is unavailable; some certified days plus gaps produce a limited result; only a fully certified range can represent zero. The current date is excluded. The code sums daily counts and duration sums, then computes pooled duration averages and the pooled response success rate; it does not sum distinct users or average daily averages/percentiles. No p50/p90, crash-free rate, or app-version breakdown is exposed: those need a trustworthy pooled sample/denominator or a separately reviewed output contract. A complete day with zero events is shown as zero; no complete dates are never inferred as zero.

Date and metric notes:

- Stability days use UTC as an explicit reporting convention over Crashlytics event timestamps; this is not a claim that the Firebase Crashlytics Console uses UTC.
- Performance days use `America/Los_Angeles`, which Firebase documents for daily dashboard aggregation. `_app_start` is a supported duration trace; its average here is calculated from the exported sampled observations and is not Firebase's daily p90.
- Network latency is pooled average response-completion offset in milliseconds, and success is the percentage of valid recorded responses in the 100–399 range. No endpoint labels are returned.
- `dataThrough` is the latest `source_complete` date in the view, not the current date.

Firebase source exports are not verified in this workspace. Before creating either serving resource, inspect the actual project/app tables, partitioning, rows, and export settings; match data against Firebase Console and review the SQL/data minimization. A plain aggregate over raw events that lacks a partition filter or quiet-day coverage is not an acceptable serving source. Do not run the templates over raw tables as an unbounded ad hoc query.

## 4. Set server-only variables and test

Set these only in the Vercel **Production** environment after the owner has completed the steps above. Do not use `NEXT_PUBLIC_` prefixes or add tokens/keys:

| Variable | Value |
|---|---|
| `OBSERVABILITY_ADMIN_IDS` | Comma-separated UUIDs of technical administrators; the server also verifies the Supabase admin role on each request. |
| `GA4_PROPERTY_ID` | Numeric GA4 property ID. |
| `GA4_ANDROID_STREAM_ID` | Numeric Android data stream ID. |
| `GA4_PROPERTY_TIMEZONE` | Exact IANA timezone configured on the property, e.g. `Asia/Ho_Chi_Minh`. |
| `GOOGLE_WIF_AUDIENCE` | Google WIF provider resource from section 2. |
| `GOOGLE_SERVICE_ACCOUNT_EMAIL` | Dedicated federated service account email. |
| `FIREBASE_PROJECT_ID` | Firebase project ID for the console link. |
| `OBSERVABILITY_BQ_PROJECT` | BigQuery job project and project prefix of both serving resources. |
| `OBSERVABILITY_BQ_LOCATION` | Exact BigQuery location, matching the serving dataset, e.g. `US` or `asia-southeast1`. |
| `OBSERVABILITY_BQ_STABILITY_VIEW` | Fully qualified `project.dataset.resource`; blank disables Crashlytics. |
| `OBSERVABILITY_BQ_PERFORMANCE_VIEW` | Fully qualified `project.dataset.resource`; blank disables Performance. |

Check the monitoring API as an authorized admin, then confirm source date, timezone, zero-vs-unavailable behavior, and aggregate counts against provider dashboards. Confirm an unauthorized administrator receives `403`, and confirm preview/development cannot impersonate the production identity. The report API is private/no-store; server cache is 60 seconds and can serve a prior successful section as stale for up to five minutes when refresh fails. BigQuery REST calls also disable HTTP caching. An over-budget response or a returned incomplete job maps to quota status; when BigQuery returns a job reference, the server attempts cancellation and blocks another query in that process until BigQuery reports the job done. The API job timeout is best effort, not a guarantee that a running query is cancelled.

## 5. Cost and alerting

The two BigQuery reports each cap billed bytes at 1 GB, so one uncached refresh can process at most 2 GB across both. At Google's current on-demand reference of $6.25/TiB after the first 1 TiB/month free per billing account, 100 uncached refreshes of both reports at the full cap are about 200 GB / 0.182 TiB / **$1.14 gross**. This is a ceiling example, not a forecast; partition pruning and BigQuery query cache may reduce it. It excludes export storage and any scheduled transformation cost. See [BigQuery pricing](https://cloud.google.com/bigquery/pricing). Do not enable paid exports, backfills, scheduled queries, or streaming without the owner's approval.

Crashlytics has native email alerts and integrations including Slack/Jira; Performance Monitoring provides Firebase-managed alerts (including email). Review existing settings in Firebase before relying on alerts. Cloud Monitoring/Logging integration can be evaluated later; this change configures none. References: [Crashlytics alerts](https://firebase.google.com/docs/crashlytics/alerts), [Performance alerts](https://firebase.google.com/docs/perf-mon/alerts).

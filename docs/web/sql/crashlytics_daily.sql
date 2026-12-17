-- Owner-run GoogleSQL template. Replace the source identifier only after confirming
-- the production app table and its ingestion-time partitioning.
-- Required named parameters:
--   @start_date DATE, @end_date DATE (inclusive, <= 59 days)
--   @partition_start_date DATE, @partition_end_date DATE (inclusive UTC partition bounds)
--   @source_complete_dates ARRAY<DATE> (only owner-certified UTC report dates)
CREATE TABLE IF NOT EXISTS `REPLACE_WITH_PROJECT.SERVING_DATASET.DAILY_TABLE` (
  report_date DATE NOT NULL,
  source_complete BOOL NOT NULL,
  fatal_crash_count INT64 NOT NULL,
  anr_count INT64 NOT NULL
) PARTITION BY report_date
OPTIONS(expiration_timestamp = TIMESTAMP_ADD(CURRENT_TIMESTAMP(), INTERVAL 60 DAY));

ASSERT @start_date <= @end_date AS 'Invalid report date range';
ASSERT DATE_DIFF(@end_date, @start_date, DAY) < 60 AS 'Range must be at most 60 days';
ASSERT @end_date < CURRENT_DATE('UTC') AS 'Current UTC date is excluded';
ASSERT @partition_start_date <= @partition_end_date AS 'Invalid partition range';
ASSERT DATE_DIFF(@partition_end_date, @partition_start_date, DAY) < 60
  AS 'Partition scan must be at most 60 days';
ASSERT @partition_start_date <= @start_date
  AND @partition_end_date >= @end_date AS 'Partition range must cover report dates';

CREATE OR REPLACE TABLE `REPLACE_WITH_PROJECT.SERVING_DATASET.DAILY_TABLE`
PARTITION BY report_date
OPTIONS(expiration_timestamp = TIMESTAMP_ADD(CURRENT_TIMESTAMP(), INTERVAL 60 DAY)) AS
WITH date_spine AS (
  SELECT report_date FROM UNNEST(GENERATE_DATE_ARRAY(@start_date, @end_date)) AS report_date
),
certified_days AS (
  SELECT DISTINCT report_date
  FROM UNNEST(@source_complete_dates) AS report_date
  WHERE report_date BETWEEN @start_date AND @end_date
), daily AS (
  SELECT
    DATE(event_timestamp, 'UTC') AS report_date,
    COUNTIF(error_type = 'FATAL') AS fatal_crash_count,
    COUNTIF(error_type = 'ANR') AS anr_count
  FROM `REPLACE_WITH_PROJECT.DATASET.APP_ANDROID_TABLE`
  WHERE _PARTITIONDATE BETWEEN @partition_start_date AND @partition_end_date
    AND DATE(event_timestamp, 'UTC') BETWEEN @start_date AND @end_date
  GROUP BY report_date
)
SELECT
  days.report_date,
  certified.report_date IS NOT NULL AS source_complete,
  COALESCE(daily.fatal_crash_count, 0) AS fatal_crash_count,
  COALESCE(daily.anr_count, 0) AS anr_count
FROM date_spine AS days
LEFT JOIN certified_days AS certified USING (report_date)
LEFT JOIN daily USING (report_date)
WHERE certified.report_date IS NOT NULL
  OR NOT EXISTS (
    SELECT 1 FROM `REPLACE_WITH_PROJECT.SERVING_DATASET.DAILY_TABLE` AS prior
    WHERE prior.report_date = days.report_date AND prior.source_complete
  )
UNION ALL
SELECT previous.report_date, previous.source_complete, previous.fatal_crash_count,
  previous.anr_count
FROM `REPLACE_WITH_PROJECT.SERVING_DATASET.DAILY_TABLE` AS previous
WHERE previous.report_date BETWEEN DATE_SUB(CURRENT_DATE('UTC'), INTERVAL 60 DAY)
  AND DATE_SUB(CURRENT_DATE('UTC'), INTERVAL 1 DAY)
  AND previous.source_complete
  AND previous.report_date NOT IN (SELECT report_date FROM certified_days);

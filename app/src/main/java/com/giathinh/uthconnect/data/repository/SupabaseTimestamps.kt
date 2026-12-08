package com.giathinh.uthconnect.data.repository

import java.time.Instant
import java.time.OffsetDateTime

/** PostgREST timestamps include offsets that Instant.parse does not accept on Android 12 and 13. */
internal fun parseSupabaseTimestamp(value: String): Instant = OffsetDateTime.parse(value).toInstant()

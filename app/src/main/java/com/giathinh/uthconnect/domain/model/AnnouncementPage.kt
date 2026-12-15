package com.giathinh.uthconnect.domain.model

import java.time.Instant

data class AnnouncementCursor(val publishedAt: Instant, val id: String)

data class AnnouncementPage(
    val items: List<Announcement>,
    val nextCursor: AnnouncementCursor? = null,
)

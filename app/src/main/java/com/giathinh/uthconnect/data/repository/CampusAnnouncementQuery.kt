package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.AnnouncementCursor

internal const val CAMPUS_ANNOUNCEMENT_PAGE_SIZE = 5
private const val MAX_SEARCH_LENGTH = 100

internal fun campusAnnouncementPath(query: String, after: AnnouncementCursor?): String = buildString {
    append("notifications?select=id,category,title,summary,author,published_at,image_url,is_pinned")
    append("&user_id=is.null&recipient_id=is.null&order=published_at.desc,id.desc")
    append("&limit=").append(CAMPUS_ANNOUNCEMENT_PAGE_SIZE + 1)

    val filters = buildList {
        if (query.isNotBlank()) {
            // imatch is a POSIX regular expression. Use a literal substring pattern.
            val pattern = query.take(MAX_SEARCH_LENGTH).map { char ->
                if (char in "\\.^$|?*+()[]{}") "\\$char" else char.toString()
            }.joinToString("")
            val search = "\"" + pattern.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
            add("or(title.imatch.$search,author.imatch.$search)")
        }
        if (after != null) {
            val timestamp = "\"" + after.publishedAt + "\""
            val id = uuid(after.id)
            add("or(published_at.lt.$timestamp,and(published_at.eq.$timestamp,id.lt.$id))")
        }
    }
    if (filters.isNotEmpty()) append("&and=").append(urlEncode(filters.joinToString(",", "(", ")")))
}

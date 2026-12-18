package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.BookListing
import com.giathinh.uthconnect.domain.model.BookListingStatus
import com.giathinh.uthconnect.domain.repository.BookListingsQuery
import com.giathinh.uthconnect.domain.repository.BookListingsSortOrder

internal object BookListingQueryBuilder {
    private val SEARCH_METACHAR_REGEX = Regex("[%_*(),]")
    private val WHITESPACE_REGEX = Regex("\\s+")

    fun sanitizeSearchTerm(raw: String): String = raw
        .trim()
        .replace(SEARCH_METACHAR_REGEX, " ")
        .replace(WHITESPACE_REGEX, " ")
        .trim()

    fun usesKeysetPagination(query: BookListingsQuery): Boolean = query.sortOrder == BookListingsSortOrder.NEWEST &&
        sanitizeSearchTerm(query.searchQuery).isEmpty()

    fun comparatorFor(sortOrder: BookListingsSortOrder): Comparator<BookListing> = when (sortOrder) {
        BookListingsSortOrder.NEWEST ->
            compareByDescending<BookListing> { it.createdAt }.thenBy { it.id }

        BookListingsSortOrder.PRICE_LOW ->
            compareBy<BookListing> { it.priceVnd ?: Long.MAX_VALUE }.thenBy { it.id }

        BookListingsSortOrder.PRICE_HIGH ->
            compareByDescending<BookListing> { it.priceVnd ?: Long.MIN_VALUE }.thenBy { it.id }
    }

    fun matchesQuery(listing: BookListing, query: BookListingsQuery, userId: String?): Boolean {
        val statusOk = query.includeSold || listing.status == BookListingStatus.AVAILABLE
        val mineOk = !query.onlyMine || (userId != null && listing.ownerUid == userId)
        val dealOk = query.dealType == null || listing.dealType == query.dealType
        val conditionOk = query.condition == null || listing.condition == query.condition
        val priceOk = matchesPriceRange(listing.priceVnd, query.minPriceVnd, query.maxPriceVnd)
        val searchOk = matchesSearch(listing, query.searchQuery)
        return statusOk && mineOk && dealOk && conditionOk && priceOk && searchOk
    }

    private fun matchesPriceRange(priceVnd: Long?, minPrice: Long?, maxPrice: Long?): Boolean {
        val minOk = minPrice == null || (priceVnd != null && priceVnd >= minPrice)
        val maxOk = maxPrice == null || (priceVnd != null && priceVnd <= maxPrice)
        return minOk && maxOk
    }

    private fun matchesSearch(listing: BookListing, rawSearch: String): Boolean {
        val cleanSearch = sanitizeSearchTerm(rawSearch)
        if (cleanSearch.isEmpty()) return true
        return listing.title.contains(cleanSearch, ignoreCase = true) ||
            listing.subject.contains(cleanSearch, ignoreCase = true) ||
            listing.description.contains(cleanSearch, ignoreCase = true)
    }

    fun buildPagePath(
        query: BookListingsQuery,
        userId: String,
        pageProbeLimit: Int,
        cursor: BookKeysetCursor? = null,
        offset: Int = 0,
    ): String {
        val parts = mutableListOf("select=*", "order=${orderClause(query.sortOrder)}")
        if (!query.includeSold) parts += "status=eq.AVAILABLE"
        if (query.onlyMine) parts += "owner_user_id=eq.${urlEncode(userId)}"
        query.dealType?.let { parts += "deal_type=eq.${it.name}" }
        query.condition?.let { parts += "condition=eq.${it.name}" }
        query.minPriceVnd?.let { parts += "price_vnd=gte.$it" }
        query.maxPriceVnd?.let { parts += "price_vnd=lte.$it" }

        val cleanSearch = sanitizeSearchTerm(query.searchQuery)
        if (cleanSearch.isNotEmpty()) {
            val encodedSearch = urlEncode(cleanSearch)
            val orExpr = "title.ilike.*$encodedSearch*," +
                "subject.ilike.*$encodedSearch*," +
                "description.ilike.*$encodedSearch*"
            parts += "or=($orExpr)"
        }

        if (usesKeysetPagination(query) && cursor != null) {
            val ts = urlEncode(cursor.createdAtIso)
            val id = urlEncode(cursor.id)
            parts += "or=(created_at.lt.$ts,and(created_at.eq.$ts,id.gt.$id))"
        } else if (!usesKeysetPagination(query) && offset > 0) {
            parts += "offset=$offset"
        }

        parts += "limit=$pageProbeLimit"
        return "book_listings?${parts.joinToString("&")}"
    }

    private fun orderClause(sortOrder: BookListingsSortOrder): String = when (sortOrder) {
        BookListingsSortOrder.NEWEST -> "created_at.desc,id.asc"
        BookListingsSortOrder.PRICE_LOW -> "price_vnd.asc.nullslast,id.asc"
        BookListingsSortOrder.PRICE_HIGH -> "price_vnd.desc.nullslast,id.asc"
    }
}

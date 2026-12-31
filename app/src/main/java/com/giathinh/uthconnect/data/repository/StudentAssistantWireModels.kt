package com.giathinh.uthconnect.data.repository

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive

@Serializable
internal data class WireResponse(
    val version: Int,
    val requestId: String,
    val status: String,
    val messageCode: String,
    val items: List<WireItem>,
    val topic: String? = null,
    val parts: List<WirePart>? = null,
    val citations: List<WireCitation> = emptyList(),
    val actions: List<String> = emptyList(),
    val incomplete: Boolean,
    val degraded: Boolean,
    val context: String? = null,
    val appliedFilters: List<WireAppliedFilter> = emptyList(),
    val usedGroq: Boolean = false,
    val aiSummary: String? = null,
    val followUps: List<String> = emptyList(),
    val regulationHint: String? = null,
    val clarificationText: String? = null,
    val rideLines: List<String> = emptyList(),
)

@Serializable
internal data class WireCitation(
    val id: String,
    val title: String,
    val url: String,
    val section: String,
    val excerpt: String,
    val verifiedAt: String,
    val version: String? = null,
    val effectiveFrom: String? = null,
)

@Serializable
internal data class WirePart(
    val topic: String,
    val status: String,
    val messageCode: String,
    val items: List<WireItem>,
    val incomplete: Boolean,
    val appliedFilters: List<WireAppliedFilter> = emptyList(),
)

@Serializable
internal data class WireAppliedFilter(
    val field: String,
    val value: JsonPrimitive,
    val inclusive: Boolean? = null,
    val preference: String? = null,
)

@Serializable
internal data class WireItem(
    val id: String,
    val topic: String,
    val title: String,
    val matchType: String,
    val differences: List<String>,
    val priceVnd: Long? = null,
    val campus: String? = null,
    val location: String? = null,
    val subject: String? = null,
    val startAt: String? = null,
    val endAt: String? = null,
    val dealType: String? = null,
    val condition: String? = null,
    val category: String? = null,
    val kind: String? = null,
    val registrationOpen: Boolean? = null,
)

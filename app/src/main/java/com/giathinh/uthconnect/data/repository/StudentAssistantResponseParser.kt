package com.giathinh.uthconnect.data.repository

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement

private val responseJson = Json { ignoreUnknownKeys = false }

internal fun parseStudentAssistantResponse(
    element: JsonElement,
    expectedRequestId: String,
) = responseJson.decodeFromJsonElement<WireResponse>(element).toDomain(expectedRequestId)

package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.StudentAssistantError
import com.giathinh.uthconnect.domain.model.StudentAssistantFailure
import com.giathinh.uthconnect.domain.model.StudentAssistantRequest
import com.giathinh.uthconnect.domain.model.StudentAssistantResponse
import com.giathinh.uthconnect.domain.repository.StudentAssistantRepository
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.IOException
import java.time.format.DateTimeParseException
import java.util.NoSuchElementException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SupabaseStudentAssistantRepository @Inject constructor(
    private val restClient: SupabaseRestClient,
) : StudentAssistantRepository {

    override suspend fun search(request: StudentAssistantRequest): Result<StudentAssistantResponse> = try {
        validateRequest(request)
        val expectedUserId = restClient.userIdOrNull
            ?: throw StudentAssistantError(StudentAssistantFailure.NotAuthenticated)
        val response = restClient.studentAssistant(request.toJson(), expectedUserId)
        Result.success(parseStudentAssistantResponse(response, request.requestId))
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: StudentAssistantError) {
        Result.failure(error)
    } catch (error: SupabaseHttpException) {
        Result.failure(StudentAssistantError(error.toAssistantFailure()))
    } catch (_: IOException) {
        Result.failure(StudentAssistantError(StudentAssistantFailure.Network))
    } catch (_: SerializationException) {
        Result.failure(StudentAssistantError(StudentAssistantFailure.InvalidResponse))
    } catch (_: IllegalArgumentException) {
        Result.failure(StudentAssistantError(StudentAssistantFailure.InvalidResponse))
    } catch (_: NoSuchElementException) {
        Result.failure(StudentAssistantError(StudentAssistantFailure.InvalidResponse))
    } catch (_: DateTimeParseException) {
        Result.failure(StudentAssistantError(StudentAssistantFailure.InvalidResponse))
    } catch (_: IllegalStateException) {
        Result.failure(StudentAssistantError(StudentAssistantFailure.NotAuthenticated))
    }
}

private fun validateRequest(request: StudentAssistantRequest) {
    val invalid = request.question.isBlank() || request.question.length > MAX_QUESTION_LENGTH ||
        (request.context?.length ?: 0) > MAX_CONTEXT_LENGTH || !request.requestId.isUuid()
    if (invalid) throw StudentAssistantError(StudentAssistantFailure.InvalidRequest)
}

internal fun StudentAssistantRequest.toJson(): JsonObject = buildJsonObject {
    put("question", question)
    put("locale", locale.wireValue)
    put("requestId", requestId)
    context?.let { put("context", it) }
    put("providerConsentVersion", 1)
    put("groqConsent", groqConsent)
    put("viettelConsent", viettelConsent)
}.also {
    if (it.toString().toByteArray(Charsets.UTF_8).size > MAX_REQUEST_BYTES) {
        throw StudentAssistantError(StudentAssistantFailure.InvalidRequest)
    }
}

private fun String.isUuid(): Boolean = runCatching {
    UUID.fromString(this).toString().equals(this, true)
}.getOrDefault(false)

private fun SupabaseHttpException.toAssistantFailure(): StudentAssistantFailure = when (status) {
    HTTP_BAD_REQUEST, HTTP_CONTENT_TOO_LARGE -> StudentAssistantFailure.InvalidRequest
    HTTP_UNAUTHORIZED -> StudentAssistantFailure.NotAuthenticated
    HTTP_FORBIDDEN -> StudentAssistantFailure.AccessDenied
    HTTP_TOO_MANY_REQUESTS -> StudentAssistantFailure.RateLimited
    HTTP_SERVICE_UNAVAILABLE, HTTP_GATEWAY_TIMEOUT -> StudentAssistantFailure.Unavailable
    else -> StudentAssistantFailure.Network
}

private const val HTTP_BAD_REQUEST = 400
private const val HTTP_UNAUTHORIZED = 401
private const val HTTP_FORBIDDEN = 403
private const val HTTP_CONTENT_TOO_LARGE = 413
private const val HTTP_TOO_MANY_REQUESTS = 429
private const val HTTP_SERVICE_UNAVAILABLE = 503
private const val HTTP_GATEWAY_TIMEOUT = 504
private const val MAX_QUESTION_LENGTH = 400
private const val MAX_CONTEXT_LENGTH = 3_072
private const val MAX_REQUEST_BYTES = 4_096

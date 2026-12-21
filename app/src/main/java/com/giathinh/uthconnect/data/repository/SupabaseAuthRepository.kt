package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.BuildConfig
import com.giathinh.uthconnect.domain.model.StudentProfile
import com.giathinh.uthconnect.domain.repository.AuthRepository
import com.giathinh.uthconnect.domain.repository.DomainRestrictionException
import com.giathinh.uthconnect.domain.repository.EmailAlreadyRegisteredException
import com.giathinh.uthconnect.domain.repository.EmailNotConfirmedException
import com.giathinh.uthconnect.domain.repository.EmailOtpVerificationResult
import com.giathinh.uthconnect.domain.repository.SignUpResult
import com.giathinh.uthconnect.domain.repository.StudentContactRepository
import com.giathinh.uthconnect.domain.repository.StudentVerificationRequiredException
import com.giathinh.uthconnect.domain.repository.VerificationRequestResult
import com.giathinh.uthconnect.domain.repository.VerificationStatus
import com.giathinh.uthconnect.domain.repository.VerifiedEmailLink
import com.giathinh.uthconnect.domain.validation.LoginValidator
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import javax.inject.Inject
import javax.inject.Singleton

internal fun passwordRecoveryRedirect(origin: String = BuildConfig.WEB_BASE_URL): String {
    val baseUrl = origin.trimEnd('/')
    return "$baseUrl/auth/callback?next=/reset-password"
}

internal fun emailVerificationRedirect(origin: String = BuildConfig.WEB_BASE_URL): String {
    val baseUrl = origin.trimEnd('/')
    return "$baseUrl/auth/callback"
}

internal data class ParsedSignUpResponse(
    val hasSession: Boolean,
    val needsEmailConfirmation: Boolean,
)

/**
 * GoTrue `/auth/v1/signup` returns user fields either under `response["user"]` (when a session
 * is issued) or directly at the JSON root (when email confirmation is required or GoTrue returns
 * an obfuscated duplicate user with `identities: []`).
 */
internal fun parseSignUpResponse(response: JsonObject, email: String): ParsedSignUpResponse {
    val hasSession = (response["access_token"] as? JsonPrimitive)?.contentOrNull?.isNotBlank() == true
    val userObj = (response["user"] as? JsonObject)
        ?: response.takeIf { it.containsKey("id") || it.containsKey("identities") }
    val identities = userObj?.get("identities") as? JsonArray
    if (identities != null && identities.isEmpty()) {
        throw EmailAlreadyRegisteredException(email)
    }
    val confirmedAt = (userObj?.get("email_confirmed_at") as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank)
        ?: (userObj?.get("confirmed_at") as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank)
    return ParsedSignUpResponse(
        hasSession = hasSession,
        needsEmailConfirmation = !hasSession && confirmedAt.isNullOrBlank(),
    )
}

@Singleton
class SupabaseAuthRepository @Inject constructor(
    private val client: SupabaseRestClient,
    private val google: SupabaseGoogleExchange,
) : AuthRepository,
    StudentContactRepository {
    private val validator = LoginValidator()

    override suspend fun authenticate(identifier: String, password: String): Result<StudentProfile?> = suspendResult {
        val trimmed = identifier.trim()
        val email = if ('@' in trimmed) {
            trimmed
        } else if (trimmed.all { it.isDigit() } && trimmed.length in 8..12) {
            "$trimmed@ut.edu.vn"
        } else {
            trimmed
        }

        try {
            client.signIn(email, password)
        } catch (e: SupabaseHttpException) {
            if (e.isEmailNotConfirmed()) throw EmailNotConfirmedException(email)
            if (e.status == HTTP_BAD_REQUEST || e.status == HTTP_UNAUTHORIZED) return@suspendResult null
            throw e
        }

        val row = ownProfileRow()
        val isVerified = row?.bool("student_id_verified") == true && !row.string("student_id").isNullOrBlank()
        if (!isVerified) {
            val displayName = row?.string("display_name").orEmpty()
            throw StudentVerificationRequiredException(email = email, displayName = displayName)
        }

        try {
            row.toDomainProfile().also { CrashIdentity.set(it.role.name) }
        } catch (e: Exception) {
            client.signOut()
            throw e
        }
    }

    private suspend fun ownProfile(): StudentProfile = (
        ownProfileRow()?.toDomainProfile()
            ?: error("Không tìm thấy hồ sơ người dùng đã xác minh")
        )
        .also { CrashIdentity.set(it.role.name) }

    /** Never trust a remembered student ID: verify identity and MSSV against Supabase. */
    suspend fun currentVerifiedProfile(): StudentProfile {
        val row = ownProfileRow()
        check(row?.bool("student_id_verified") == true && !row.string("student_id").isNullOrBlank()) {
            "Tài khoản chưa được xác minh MSSV"
        }
        return row.toDomainProfile().also { CrashIdentity.set(it.role.name) }
    }

    private suspend fun ownProfileRow(): JsonObject? = client.table(
        "profiles?select=student_id,student_id_verified,email,display_name,class_name,major,faculty,avatar_url,phone_number,personal_email,current_address,role&id=eq.${urlEncode(uuid(client.userId))}",
    ).jsonArray.singleOrNull()?.jsonObject

    override suspend fun authenticateWithGoogle(idToken: String, rawNonce: String): Result<StudentProfile> = suspendResult {
        google.exchange(idToken, rawNonce)
        val row = ownProfileRow()
        val email = row?.string("email").orEmpty()
        if (!validator.isUniversityEmail(email)) {
            client.signOut()
            throw DomainRestrictionException(email)
        }
        // If not verified yet, preserve active session so student can enter MSSV and activate immediately
        if (row == null || !row.bool("student_id_verified") || row.string("student_id").isNullOrBlank()) {
            val displayName = row?.string("display_name").orEmpty()
            throw StudentVerificationRequiredException(email = email, displayName = displayName)
        }
        try {
            row.toDomainProfile().also { CrashIdentity.set(it.role.name) }
        } catch (error: Exception) {
            client.signOut()
            throw error
        }
    }

    override suspend fun signUp(
        email: String,
        password: String,
        displayName: String,
        faculty: String,
        studentId: String?,
    ): Result<SignUpResult> = suspendResult {
        try {
            val response = client.signUp(
                email = email,
                password = password,
                displayName = displayName,
                faculty = faculty,
                redirectTo = emailVerificationRedirect(),
                studentId = studentId,
            )
            val parsed = parseSignUpResponse(response, email)
            val hasSession = parsed.hasSession
            val needsConfirmation = parsed.needsEmailConfirmation

            if (hasSession) {
                try {
                    CrashIdentity.set("pending_profile")
                    val row = ownProfileRow()
                    if (row != null) {
                        row.toDomainProfile().also { CrashIdentity.set(it.role.name) }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Retain "pending_profile" identity if profile fetch fails
                }
            } else {
                CrashIdentity.clear()
            }

            SignUpResult(needsEmailConfirmation = needsConfirmation, email = email)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            CrashIdentity.clear()
            throw error
        }
    }

    suspend fun verifyEmailOtp(
        email: String,
        otp: String,
    ): Result<EmailOtpVerificationResult> = suspendResult {
        client.verifySignupOtp(email, otp)
        val row = ownProfileRow()
        val isVerified = row != null &&
            row.bool("student_id_verified") &&
            !row.string("student_id").isNullOrBlank()
        if (isVerified) {
            val profile = row.toDomainProfile().also { CrashIdentity.set(it.role.name) }
            EmailOtpVerificationResult.Authenticated(profile)
        } else {
            EmailOtpVerificationResult.VerificationRequired(
                email = row?.string("email").orEmpty().ifBlank { email },
                displayName = row?.string("display_name").orEmpty(),
            )
        }
    }

    override suspend fun sendPasswordReset(email: String): Result<Unit> = suspendResult {
        client.recoverPassword(
            email = email,
            redirectTo = passwordRecoveryRedirect(),
        )
    }

    override suspend fun resendSignupConfirmation(email: String): Result<Unit> = suspendResult {
        client.resendSignupConfirmation(email, emailVerificationRedirect())
    }

    override suspend fun verifyEmailTokenHash(tokenHash: String, type: String): Result<VerifiedEmailLink> = suspendResult {
        val response = client.verifyEmailTokenHash(tokenHash, type)
        VerifiedEmailLink(
            recoveryToken = (response["access_token"] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank),
        )
    }

    override suspend fun completePasswordReset(
        email: String,
        otp: String,
        newPassword: String,
        recoveryToken: String?,
    ): Result<Unit> = suspendResult {
        if (!recoveryToken.isNullOrBlank()) {
            client.resetPasswordWithToken(recoveryToken, newPassword)
        } else {
            client.resetPasswordWithOtp(email, otp, newPassword)
        }
    }

    override suspend fun submitVerificationRequest(studentId: String): Result<VerificationRequestResult> = suspendResult {
        val response = client.rpc(
            "submit_student_verification_request",
            buildJsonObject { put("p_student_id", studentId) },
        ).jsonObject
        val reqId = response["request_id"]?.jsonPrimitive?.content.orEmpty()
        val status = when (response["status"]?.jsonPrimitive?.content) {
            "APPROVED" -> VerificationStatus.APPROVED
            "REJECTED" -> VerificationStatus.REJECTED
            else -> VerificationStatus.PENDING
        }
        VerificationRequestResult(requestId = reqId, status = status)
    }

    override suspend fun checkVerificationStatus(): Result<VerificationStatus?> = suspendResult {
        val requests = client.table(ownVerificationStatusQuery(client.userId)).jsonArray
        val latest = requests.firstOrNull()?.jsonObject
        when (latest?.string("status")) {
            "APPROVED" -> VerificationStatus.APPROVED
            "REJECTED" -> VerificationStatus.REJECTED
            "PENDING" -> VerificationStatus.PENDING
            else -> null
        }
    }

    override suspend fun updateContact(
        studentId: String,
        phone: String?,
        personalEmail: String?,
        currentAddress: String?,
        major: String?,
    ): Result<StudentProfile> = suspendResult {
        val payload = buildJsonObject {
            phone?.let { put("phone_number", it) }
            personalEmail?.let { put("personal_email", it) }
            currentAddress?.let { put("current_address", it) }
            major?.let { put("major", it) }
        }
        val userId = client.userId
        client.patchTable(
            "profiles?id=eq.${urlEncode(uuid(userId))}" +
                "&student_id=eq.${urlEncode(studentId)}&student_id_verified=eq.true",
            payload,
            expectedUserId = userId,
        ).jsonArray.single().jsonObject.toDomainProfile()
    }

    override suspend fun findStudent(studentId: String): Result<StudentProfile?> = suspendResult {
        ownProfile().takeIf { it.studentId == studentId }
    }

    override suspend fun changePassword(studentId: String, oldPassword: String, newPassword: String): Result<Boolean> = suspendResult {
        val profile = ownProfile()
        check(profile.studentId == studentId) { "Not signed in as this student" }
        try {
            if (!client.verifyCurrentPassword(profile.email, oldPassword)) return@suspendResult false
        } catch (e: SupabaseHttpException) {
            if (e.status == 400 || e.status == 401) return@suspendResult false
            throw e
        }
        client.updatePassword(newPassword)
        true
    }

    override suspend fun signOut() = client.signOut()

    private fun SupabaseHttpException.isEmailNotConfirmed(): Boolean {
        if (status != HTTP_BAD_REQUEST) return false
        val msg = message.orEmpty()
        return errorCode.equals("email_not_confirmed", ignoreCase = true) ||
            msg.contains("email_not_confirmed", ignoreCase = true) ||
            msg.contains("Email not confirmed", ignoreCase = true)
    }

    private companion object {
        const val HTTP_BAD_REQUEST = 400
        const val HTTP_UNAUTHORIZED = 401
    }
}

internal fun ownVerificationStatusQuery(userId: String): String {
    val encodedId = urlEncode(uuid(userId))
    return "student_verification_requests?select=status&user_id=eq.$encodedId&order=created_at.desc&limit=1"
}

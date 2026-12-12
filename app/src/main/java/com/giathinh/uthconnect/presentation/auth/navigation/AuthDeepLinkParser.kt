package com.giathinh.uthconnect.presentation.auth.navigation

import com.giathinh.uthconnect.domain.analytics.AnalyticsEvent
import com.giathinh.uthconnect.domain.analytics.AnalyticsTracker
import com.giathinh.uthconnect.domain.analytics.NoopAnalyticsTracker
import com.giathinh.uthconnect.domain.repository.HttpStatusError
import com.giathinh.uthconnect.domain.usecase.VerifyEmailTokenHashUseCase
import com.giathinh.uthconnect.presentation.auth.contract.AuthEvent
import com.giathinh.uthconnect.presentation.auth.contract.AuthMessage
import com.giathinh.uthconnect.presentation.auth.contract.AuthScreenStep
import com.giathinh.uthconnect.presentation.auth.contract.AuthUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.URI
import java.net.URISyntaxException
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicLong

sealed interface AuthDeepLinkTarget {
    data class PasswordRecovery(val accessToken: String?, val tokenHash: String?) : AuthDeepLinkTarget
    data class EmailVerification(
        val type: String,
        val tokenHash: String?,
        val accessToken: String?,
    ) : AuthDeepLinkTarget
    data class Error(val message: AuthMessage, val isRecovery: Boolean) : AuthDeepLinkTarget
    data object Unknown : AuthDeepLinkTarget
}

object AuthDeepLinkParser {
    fun parse(uriString: String): AuthDeepLinkTarget {
        val uri = trustedAuthUri(uriString) ?: return AuthDeepLinkTarget.Unknown
        val params = (uri.rawQuery.orEmpty() + "&" + uri.rawFragment.orEmpty())
            .split('&')
            .mapNotNull(::decodeParam)
            .toMap()
        val type = params["type"]
        val recovery = type == "recovery" || uri.path == "/reset-password" || uri.host == "reset-password"
        val accessToken = params["access_token"]?.takeIf(String::isNotBlank)
        val tokenHash = params["token_hash"]?.takeIf(String::isNotBlank)
        val errorCode = params["error_code"]
        val hasError = !params["error"].isNullOrBlank() || !errorCode.isNullOrBlank()
        return when {
            hasError -> AuthDeepLinkTarget.Error(
                if (errorCode == "otp_expired") AuthMessage.LinkExpired else AuthMessage.InvalidLink,
                recovery,
            )

            recovery -> AuthDeepLinkTarget.PasswordRecovery(accessToken, tokenHash)

            type == "signup" || type == "email" -> AuthDeepLinkTarget.EmailVerification(type, tokenHash, accessToken)

            else -> AuthDeepLinkTarget.Unknown
        }
    }

    private fun trustedAuthUri(value: String): URI? = try {
        URI(value).takeIf { it.scheme == "uthconnect" && it.host in trustedHosts }
    } catch (_: URISyntaxException) {
        null
    }

    private fun decodeParam(value: String): Pair<String, String>? {
        val separator = value.indexOf('=')
        if (separator <= 0) return null
        return try {
            val decoded = URLDecoder.decode(value.substring(separator + 1), StandardCharsets.UTF_8.name())
            value.substring(0, separator) to decoded
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private val trustedHosts = setOf("auth", "reset-password")
}

/** Owns pending verification in one ViewModel; the parser holds no session state. */
internal class AuthDeepLinkHandler(
    private val verifyEmailTokenHash: VerifyEmailTokenHashUseCase,
    private val analytics: AnalyticsTracker = NoopAnalyticsTracker,
) {
    private val requestId = AtomicLong()
    private var job: Job? = null

    fun cancel() {
        requestId.incrementAndGet()
        job?.cancel()
        job = null
    }

    fun handle(
        target: AuthDeepLinkTarget,
        uiState: MutableStateFlow<AuthUiState>,
        events: Channel<AuthEvent>,
        scope: CoroutineScope,
    ) {
        if (target == AuthDeepLinkTarget.Unknown) return
        cancel()
        val generation = requestId.get()
        val isRecovery = target is AuthDeepLinkTarget.PasswordRecovery ||
            (target is AuthDeepLinkTarget.Error && target.isRecovery)
        uiState.update {
            it.copy(
                screenStep = if (isRecovery) AuthScreenStep.ResetPassword else it.screenStep,
                isVerifyingAuthLink = isRecovery,
                resetPasswordError = null,
                recoveryAccessToken = null,
            )
        }
        job = scope.launch {
            val result = resolve(target)
            if (generation != requestId.get()) return@launch
            if (result.message == AuthMessage.EmailVerified) analytics.track(AnalyticsEvent.AUTH_EMAIL_VERIFIED)
            uiState.update {
                val step = if (result.message == AuthMessage.EmailVerified) AuthScreenStep.Password else it.screenStep
                it.copy(
                    isVerifyingAuthLink = false,
                    recoveryAccessToken = result.recoveryToken,
                    resetPasswordError = result.message.takeIf { isRecovery && result.recoveryToken == null },
                    screenStep = step,
                )
            }
            if (!isRecovery || result.recoveryToken != null) events.send(AuthEvent.GeneralMessage(result.message))
        }
    }

    private data class LinkResult(val message: AuthMessage, val recoveryToken: String? = null)

    private suspend fun resolve(target: AuthDeepLinkTarget): LinkResult = when (target) {
        is AuthDeepLinkTarget.PasswordRecovery -> {
            target.accessToken?.let { LinkResult(AuthMessage.RecoveryVerified, it) }
                ?: target.tokenHash?.let { resolveTokenHash(it, "recovery", recovery = true) }
                ?: LinkResult(AuthMessage.InvalidLink)
        }

        is AuthDeepLinkTarget.EmailVerification -> {
            target.tokenHash?.let { resolveTokenHash(it, target.type) }
                ?: LinkResult(
                    if (target.accessToken != null) AuthMessage.EmailVerified else AuthMessage.InvalidLink,
                )
        }

        is AuthDeepLinkTarget.Error -> LinkResult(target.message)

        AuthDeepLinkTarget.Unknown -> LinkResult(AuthMessage.InvalidLink)
    }

    private suspend fun resolveTokenHash(
        tokenHash: String,
        type: String,
        recovery: Boolean = false,
    ): LinkResult = verifyEmailTokenHash(tokenHash, type).fold(
        onSuccess = { verified ->
            if (recovery) {
                verified.recoveryToken?.let { LinkResult(AuthMessage.RecoveryVerified, it) }
                    ?: LinkResult(AuthMessage.InvalidLink)
            } else {
                LinkResult(AuthMessage.EmailVerified)
            }
        },
        onFailure = { error ->
            if (error is CancellationException) throw error
            LinkResult(verificationFailureMessage(error))
        },
    )

    private fun verificationFailureMessage(error: Throwable): AuthMessage = when {
        error.httpStatus() == HTTP_TOO_MANY_REQUESTS -> AuthMessage.RateLimited
        error.httpStatus()?.let { it in HTTP_CLIENT_ERROR_RANGE } == true -> AuthMessage.LinkExpired
        error is IOException -> AuthMessage.NetworkError
        else -> AuthMessage.Unexpected
    }

    private fun Throwable.httpStatus() = (this as? HttpStatusError)?.status

    private companion object {
        const val HTTP_TOO_MANY_REQUESTS = 429
        val HTTP_CLIENT_ERROR_RANGE = 400..499
    }
}

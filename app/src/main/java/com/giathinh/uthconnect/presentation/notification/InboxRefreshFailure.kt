package com.giathinh.uthconnect.presentation.notification

import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.domain.repository.HttpStatusError
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.UnknownHostException

internal const val LAST_SERVER_ERROR_STATUS = 599

enum class InboxRefreshFailure(val message: Int) {
    NETWORK(R.string.common_error_network),
    AUTH(R.string.common_error_auth_required),
    FORBIDDEN(R.string.common_error_forbidden),
    SERVER(R.string.notification_refresh_server_error),
    UNKNOWN(R.string.notification_refresh_error),
}

internal fun Throwable.inboxRefreshFailure(): InboxRefreshFailure = when (this) {
    is UnknownHostException, is ConnectException, is NoRouteToHostException -> InboxRefreshFailure.NETWORK

    is HttpStatusError -> when (status) {
        HttpURLConnection.HTTP_UNAUTHORIZED -> InboxRefreshFailure.AUTH
        HttpURLConnection.HTTP_FORBIDDEN -> InboxRefreshFailure.FORBIDDEN
        in HttpURLConnection.HTTP_INTERNAL_ERROR..LAST_SERVER_ERROR_STATUS -> InboxRefreshFailure.SERVER
        else -> InboxRefreshFailure.UNKNOWN
    }

    else -> InboxRefreshFailure.UNKNOWN
}

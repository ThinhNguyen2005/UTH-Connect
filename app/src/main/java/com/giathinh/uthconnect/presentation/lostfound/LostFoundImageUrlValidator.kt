package com.giathinh.uthconnect.presentation.lostfound

import com.giathinh.uthconnect.BuildConfig
import java.net.URI

private const val HTTPS_DEFAULT_PORT = 443
private const val HTTP_DEFAULT_PORT = 80
private const val LOST_FOUND_PUBLIC_BUCKET_PATH = "/storage/v1/object/public/lost-found/"

internal fun String?.isTrustedLostFoundImageUrl(
    supabaseBaseUrl: String = BuildConfig.SUPABASE_URL,
): Boolean {
    val raw = this?.trim().orEmpty()
    val parsedUri = if (raw.isEmpty() || raw.containsTraversalSequence()) {
        null
    } else {
        runCatching { URI(raw) }.getOrNull()
    }
    val validUri = parsedUri?.takeIf { uri ->
        val rawPath = uri.rawPath
        rawPath != null && !rawPath.containsTraversalSequence() && uri.userInfo == null
    }
    val normalized = validUri?.normalize()
    val normalizedPath = normalized?.path?.takeIf { !it.containsTraversalSequence() }
    return normalized != null && normalizedPath != null && (
        isTrustedSupabaseLostFoundUri(normalized, normalizedPath, supabaseBaseUrl) ||
            isTrustedUnsplashUri(normalized, normalizedPath)
        )
}

private fun String.containsTraversalSequence(): Boolean {
    val lower = lowercase()
    return lower.contains("..") || lower.contains("%2e") || lower.contains("%5c") || contains('\\')
}

private fun isTrustedSupabaseLostFoundUri(
    uri: URI,
    normalizedPath: String,
    supabaseBaseUrl: String,
): Boolean {
    val baseUri = runCatching { URI(supabaseBaseUrl.trim()) }.getOrNull()
    val baseHost = baseUri?.host?.takeIf { it.isNotBlank() }
    val validOrigin = baseUri != null &&
        baseHost != null &&
        baseUri.scheme.equals("https", ignoreCase = true) &&
        uri.scheme.equals(baseUri.scheme, ignoreCase = true) &&
        uri.host.equals(baseHost, ignoreCase = true) &&
        effectivePort(uri) == effectivePort(baseUri)
    val expectedPrefix = baseUri?.path.orEmpty().trimEnd('/') + LOST_FOUND_PUBLIC_BUCKET_PATH
    return validOrigin &&
        normalizedPath.startsWith(expectedPrefix) &&
        normalizedPath.length > expectedPrefix.length
}

private fun isTrustedUnsplashUri(uri: URI, normalizedPath: String): Boolean {
    val sameHost = uri.scheme.equals("https", ignoreCase = true) &&
        uri.host.equals("images.unsplash.com", ignoreCase = true) &&
        effectivePort(uri) == HTTPS_DEFAULT_PORT
    return sameHost && normalizedPath.startsWith("/") && normalizedPath.length > 1
}

private fun effectivePort(uri: URI): Int {
    if (uri.port != -1) return uri.port
    return when (uri.scheme?.lowercase()) {
        "https" -> HTTPS_DEFAULT_PORT
        "http" -> HTTP_DEFAULT_PORT
        else -> -1
    }
}

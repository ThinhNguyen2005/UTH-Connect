package com.giathinh.uthconnect.data.reels

import android.util.Log
import com.giathinh.uthconnect.domain.model.ReelSourceMetadata
import com.giathinh.uthconnect.domain.repository.ReelStreamResolver
import com.giathinh.uthconnect.domain.repository.ResolvedReelStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "ReelStreamResolver"
private const val CACHE_TTL_MS = 7_200_000L
private const val EXTRACT_TIMEOUT_MS = 10_000L
private const val HTTP_CONNECT_TIMEOUT_SECONDS = 10L
private const val HTTP_READ_TIMEOUT_SECONDS = 15L
private const val HTTP_TOO_MANY_REQUESTS = 429
private const val MAX_PREFERRED_HEIGHT = 720
private const val MIN_HD_MUXED_HEIGHT = 720
private const val AVATAR_RANK_HIGH = 3
private const val AVATAR_RANK_MEDIUM = 2
private const val AVATAR_RANK_LOW = 1
private const val WATCH_BASE_URL = "https://www.youtube.com/watch?v="
private const val OEMBED_ENDPOINT = "https://www.youtube.com/oembed?format=json&url="
private const val BROWSER_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

private val YOUTUBE_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
private val OEMBED_JSON = Json { ignoreUnknownKeys = true }

// shortcut: uses NewPipeExtractor for 3-week demo window;
// replace with self-hosted CDN + Media3 PreloadManager before Play Store launch.
@Singleton
class NewPipeReelStreamResolver @Inject constructor() : ReelStreamResolver {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cache = ConcurrentHashMap<String, ResolvedReelStream>()
    private val metadataCache = ConcurrentHashMap<String, ReelSourceMetadata>()
    private val inFlight = ConcurrentHashMap<String, Deferred<Result<ResolvedReelStream>>>()

    override fun peekMetadata(youtubeVideoId: String): ReelSourceMetadata? = metadataCache[youtubeVideoId]

    override fun peekStream(youtubeVideoId: String): ResolvedReelStream? {
        val now = System.currentTimeMillis()
        return cache[youtubeVideoId]?.takeIf { it.expiresAtMs > now }
    }

    override suspend fun resolve(youtubeVideoId: String): Result<ResolvedReelStream> {
        val now = System.currentTimeMillis()
        cache[youtubeVideoId]?.takeIf { it.expiresAtMs > now }?.let { cached ->
            if (cached.metadata.hasAnyField) metadataCache[youtubeVideoId] = cached.metadata
            return Result.success(cached)
        }

        val deferred = inFlight.computeIfAbsent(youtubeVideoId) {
            scope.async {
                extractStream(youtubeVideoId).also { result ->
                    result.onSuccess { resolved ->
                        cache[youtubeVideoId] = resolved
                        if (resolved.metadata.hasAnyField) {
                            metadataCache[youtubeVideoId] = resolved.metadata
                        }
                    }
                }
            }
        }
        deferred.invokeOnCompletion { inFlight.remove(youtubeVideoId, deferred) }
        return deferred.await()
    }

    override suspend fun resolveMetadata(youtubeVideoId: String): ReelSourceMetadata? {
        val cached = metadataCache[youtubeVideoId]
        val resolved = when {
            cached != null -> cached
            !YOUTUBE_ID_REGEX.matches(youtubeVideoId) -> null
            else -> fetchOEmbedMetadata(youtubeVideoId)
        }
        return resolved
    }

    private suspend fun fetchOEmbedMetadata(youtubeVideoId: String): ReelSourceMetadata? {
        val oEmbedMetadata = withContext(Dispatchers.IO) {
            try {
                val request = okhttp3.Request.Builder()
                    .url("$OEMBED_ENDPOINT$WATCH_BASE_URL$youtubeVideoId")
                    .header("User-Agent", BROWSER_USER_AGENT)
                    .get()
                    .build()
                sharedHttpClient.newCall(request).execute().use { response ->
                    val body = if (response.isSuccessful) response.body.string() else null
                    body?.let(::parseOEmbedMetadata)
                }
            } catch (error: IOException) {
                Log.w(TAG, "oEmbed fallback failed for $youtubeVideoId: ${error.message}")
                null
            }
        }
        if (oEmbedMetadata != null && oEmbedMetadata.hasAnyField) {
            metadataCache[youtubeVideoId] = oEmbedMetadata
        }
        return oEmbedMetadata
    }

    // NewPipeExtractor throws mixed ExtractionException, ParsingException, and runtime JS errors.
    @Suppress("TooGenericExceptionCaught")
    private suspend fun extractStream(youtubeVideoId: String): Result<ResolvedReelStream> = try {
        ensureNewPipeInitialized()
        val deadlineMs = System.currentTimeMillis() + EXTRACT_TIMEOUT_MS
        val cancellationContext = ExtractionCancellationContext(deadlineMs)
        val resolved = withTimeout(EXTRACT_TIMEOUT_MS) {
            suspendCancellableCoroutine<ResolvedReelStream> { cont ->
                cont.invokeOnCancellation { cancellationContext.cancel() }
                scope.launch(Dispatchers.IO) {
                    activeExtractionContext.set(cancellationContext)
                    try {
                        val extracted = extractStreamOnIo(youtubeVideoId)
                        if (cont.isActive) cont.resume(extracted)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        if (cont.isActive) cont.resumeWithException(error)
                    } finally {
                        activeExtractionContext.remove()
                    }
                }
            }
        }
        Result.success(resolved)
    } catch (timeout: TimeoutCancellationException) {
        Log.w(TAG, "Stream extraction timed out for $youtubeVideoId: ${timeout.message}")
        Result.failure(IOException("Stream extraction timed out for $youtubeVideoId", timeout))
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        Log.w(TAG, "Stream extraction failed for $youtubeVideoId: ${error.message}")
        Result.failure(error)
    }

    private fun extractStreamOnIo(youtubeVideoId: String): ResolvedReelStream {
        val info = StreamInfo.getInfo(ServiceList.YouTube, "$WATCH_BASE_URL$youtubeVideoId")
        val metadata = extractSourceMetadata(info)
        if (metadata.hasAnyField) {
            metadataCache[youtubeVideoId] = metadata
        }
        val videoOnly = info.videoOnlyStreams.map { stream ->
            VideoStreamCandidate(
                url = stream.content,
                height = parseVideoHeight(stream.getResolution()),
                isMp4 = stream.format == MediaFormat.MPEG_4,
                deliverySupported = stream.isUrl && stream.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP,
            )
        }
        val muxed = info.videoStreams.map { stream ->
            VideoStreamCandidate(
                url = stream.content,
                height = parseVideoHeight(stream.getResolution()),
                isMp4 = stream.format == MediaFormat.MPEG_4,
                deliverySupported = stream.isUrl && stream.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP,
            )
        }
        val audio = info.audioStreams.map { stream ->
            AudioStreamCandidate(
                url = stream.content,
                bitrate = stream.averageBitrate,
                isM4a = stream.format == MediaFormat.M4A,
                deliverySupported = stream.isUrl && stream.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP,
            )
        }
        val expiresAtMs = System.currentTimeMillis() + CACHE_TTL_MS
        return selectBestReelStream(videoOnly, muxed, audio, expiresAtMs, metadata)
            ?: error("No playable stream found for $youtubeVideoId")
    }

    private companion object {
        private val activeExtractionContext = ThreadLocal<ExtractionCancellationContext?>()

        private val sharedHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(HTTP_CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(HTTP_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .build()
        }

        @Volatile
        private var initialized = false

        private fun ensureNewPipeInitialized() {
            if (initialized) return
            synchronized(this) {
                if (!initialized) {
                    NewPipe.init(OkHttpNewPipeDownloader(sharedHttpClient, activeExtractionContext))
                    initialized = true
                }
            }
        }
    }
}

private class ExtractionCancellationContext(
    val deadlineMs: Long,
) {
    @Volatile
    var cancelled: Boolean = false
        private set

    private val activeCalls = CopyOnWriteArrayList<Call>()

    fun register(call: Call) {
        activeCalls.add(call)
        if (cancelled || isExpired()) {
            call.cancel()
        }
    }

    fun unregister(call: Call) {
        activeCalls.remove(call)
    }

    fun isExpired(): Boolean = System.currentTimeMillis() >= deadlineMs

    fun remainingMs(): Long = (deadlineMs - System.currentTimeMillis()).coerceAtLeast(0L)

    fun cancel() {
        cancelled = true
        activeCalls.forEach { it.cancel() }
    }
}

private class OkHttpNewPipeDownloader(
    private val client: OkHttpClient,
    private val cancellationContext: ThreadLocal<ExtractionCancellationContext?>,
) : Downloader() {
    override fun execute(request: Request): Response {
        val ctx = cancellationContext.get()
        if (ctx != null && (ctx.cancelled || ctx.isExpired())) {
            throw IOException("Extraction deadline exceeded")
        }
        val body = request.dataToSend()?.toRequestBody()
        val builder = okhttp3.Request.Builder()
            .url(request.url())
            .method(request.httpMethod(), body)
            .header("User-Agent", BROWSER_USER_AGENT)
        request.headers().forEach { (name, values) ->
            values.forEach { value -> builder.addHeader(name, value) }
        }
        val callClient = if (ctx != null) {
            val remaining = ctx.remainingMs().coerceAtLeast(1L)
            client.newBuilder().callTimeout(remaining, TimeUnit.MILLISECONDS).build()
        } else {
            client
        }
        val call = callClient.newCall(builder.build())
        ctx?.register(call)
        return try {
            call.execute().use { response ->
                if (response.code == HTTP_TOO_MANY_REQUESTS) {
                    throw ReCaptchaException("reCaptcha challenge requested", request.url())
                }
                val bodyString = response.body.string()
                Response(
                    response.code,
                    response.message,
                    response.headers.toMultimap(),
                    bodyString,
                    response.request.url.toString(),
                )
            }
        } finally {
            ctx?.unregister(call)
        }
    }
}

@Serializable
private data class YouTubeOEmbedDto(
    val title: String? = null,
    @SerialName("author_name") val authorName: String? = null,
)

internal data class VideoStreamCandidate(
    val url: String,
    val height: Int,
    val isMp4: Boolean,
    val deliverySupported: Boolean = true,
)

internal data class AudioStreamCandidate(
    val url: String,
    val bitrate: Int,
    val isM4a: Boolean,
    val deliverySupported: Boolean = true,
)

internal data class AvatarCandidate(
    val url: String,
    val height: Int,
    val width: Int,
    val resolutionRank: Int = 0,
)

internal fun parseVideoHeight(resolution: String?): Int {
    val digits = Regex("""\d+""").find(resolution.orEmpty())?.value
    return digits?.toIntOrNull() ?: 0
}

internal fun normalizeHttpsAvatarUrl(rawUrl: String?): String? {
    val trimmed = rawUrl?.trim().orEmpty()
    val normalized = when {
        trimmed.startsWith("//") -> "https:$trimmed"
        else -> trimmed
    }
    val hasNoWhitespace = normalized.isNotEmpty() && normalized.none(Char::isWhitespace)
    return normalized.takeIf { hasNoWhitespace && it.startsWith("https://") }
}

internal fun selectBestAvatarUrl(candidates: List<AvatarCandidate>): String? = candidates
    .mapNotNull { candidate ->
        normalizeHttpsAvatarUrl(candidate.url)?.let { safeUrl ->
            candidate.copy(url = safeUrl)
        }
    }
    .maxWithOrNull(compareBy<AvatarCandidate> { it.resolutionRank }.thenBy { it.height }.thenBy { it.width })
    ?.url

internal fun parseOEmbedMetadata(rawJson: String): ReelSourceMetadata? = try {
    if (rawJson.isBlank()) {
        null
    } else {
        val dto = OEMBED_JSON.decodeFromString<YouTubeOEmbedDto>(rawJson)
        ReelSourceMetadata(
            title = dto.title?.trim()?.takeIf { it.isNotEmpty() },
            authorName = dto.authorName?.trim()?.takeIf { it.isNotEmpty() },
        ).takeIf { it.hasAnyField }
    }
} catch (_: SerializationException) {
    null
} catch (_: IllegalArgumentException) {
    null
}

private fun extractSourceMetadata(info: StreamInfo): ReelSourceMetadata {
    val avatars = info.uploaderAvatars.ifEmpty { info.subChannelAvatars }.map { image ->
        AvatarCandidate(
            url = image.url,
            height = image.height,
            width = image.width,
            resolutionRank = image.estimatedResolutionLevel.toRank(),
        )
    }
    val authorName = info.uploaderName?.trim()?.takeIf { it.isNotEmpty() }
        ?: info.subChannelName?.trim()?.takeIf { it.isNotEmpty() }
    return ReelSourceMetadata(
        title = info.name?.trim()?.takeIf { it.isNotEmpty() },
        authorName = authorName,
        authorAvatarUrl = selectBestAvatarUrl(avatars),
    )
}

private fun Image.ResolutionLevel?.toRank(): Int = when (this) {
    Image.ResolutionLevel.HIGH -> AVATAR_RANK_HIGH
    Image.ResolutionLevel.MEDIUM -> AVATAR_RANK_MEDIUM
    Image.ResolutionLevel.LOW -> AVATAR_RANK_LOW
    Image.ResolutionLevel.UNKNOWN, null -> 0
}

internal fun selectBestReelStream(
    videoOnly: List<VideoStreamCandidate>,
    muxed: List<VideoStreamCandidate>,
    audio: List<AudioStreamCandidate>,
    expiresAtMs: Long,
    metadata: ReelSourceMetadata = ReelSourceMetadata(),
): ResolvedReelStream? {
    val validMuxed = muxed.filter { it.deliverySupported && it.url.startsWith("http") }
    val hdMuxed = validMuxed
        .filter { it.isMp4 && it.height in MIN_HD_MUXED_HEIGHT..MAX_PREFERRED_HEIGHT }
        .maxByOrNull { it.height }
    val validVideoOnly = videoOnly.filter { it.deliverySupported && it.url.startsWith("http") }
    val validAudio = audio.filter { it.deliverySupported && it.url.startsWith("http") }
    val pickedVideo = validVideoOnly.pickPreferredVideo()
    val pickedAudio = validAudio.maxWithOrNull(compareBy<AudioStreamCandidate> { it.isM4a }.thenBy { it.bitrate })

    return when {
        hdMuxed != null -> ResolvedReelStream(
            videoUrl = hdMuxed.url,
            audioUrl = null,
            expiresAtMs = expiresAtMs,
            metadata = metadata,
        )

        pickedVideo != null && pickedAudio != null -> ResolvedReelStream(
            videoUrl = pickedVideo.url,
            audioUrl = pickedAudio.url,
            expiresAtMs = expiresAtMs,
            metadata = metadata,
        )

        else -> validMuxed.pickPreferredVideo()?.let {
            ResolvedReelStream(
                videoUrl = it.url,
                audioUrl = null,
                expiresAtMs = expiresAtMs,
                metadata = metadata,
            )
        }
    }
}

private fun List<VideoStreamCandidate>.pickPreferredVideo(): VideoStreamCandidate? {
    val withinCap = filter { it.height in 1..MAX_PREFERRED_HEIGHT }
    if (withinCap.isNotEmpty()) {
        return withinCap.maxWithOrNull(compareBy<VideoStreamCandidate> { it.isMp4 }.thenBy { it.height })
    }
    return maxWithOrNull(compareBy<VideoStreamCandidate> { it.isMp4 }.thenBy { -it.height })
}

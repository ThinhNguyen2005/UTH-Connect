package com.giathinh.uthconnect.presentation.reels

import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.giathinh.uthconnect.domain.repository.ResolvedReelStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

private const val TAG = "ReelMediaCache"
private const val CACHE_DIR_NAME = "reels_media_cache"
private const val MAX_CACHE_BYTES = 96L * 1024L * 1024L
private const val PRECACHE_VIDEO_BYTES = 1024L * 1024L
private const val PRECACHE_AUDIO_BYTES = 160L * 1024L
private const val HEX_RADIX = 16
private const val CACHE_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

@OptIn(UnstableApi::class)
internal class ReelMediaCache private constructor(appContext: Context) {

    private class ActivePrecache(
        val job: Job,
        val writers: CopyOnWriteArrayList<CacheWriter> = CopyOnWriteArrayList(),
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activePrecaches = ConcurrentHashMap<String, ActivePrecache>()

    private val simpleCache = SimpleCache(
        File(appContext.cacheDir, CACHE_DIR_NAME),
        LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES),
        StandaloneDatabaseProvider(appContext),
    )

    private val upstreamFactory = DefaultHttpDataSource.Factory()
        .setUserAgent(CACHE_USER_AGENT)
        .setAllowCrossProtocolRedirects(true)

    val cacheDataSourceFactory: CacheDataSource.Factory = CacheDataSource.Factory()
        .setCache(simpleCache)
        .setUpstreamDataSourceFactory(upstreamFactory)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    fun precache(cacheId: String, stream: ResolvedReelStream) {
        if (stream.expiresAtMs <= System.currentTimeMillis() || activePrecaches.containsKey(cacheId)) {
            return
        }
        startPrecacheJob(cacheId, stream)
    }

    suspend fun precacheAwait(cacheId: String, stream: ResolvedReelStream) {
        if (stream.expiresAtMs <= System.currentTimeMillis()) return
        val existing = activePrecaches[cacheId]
        val targetJob = existing?.job ?: startPrecacheJob(cacheId, stream)
        targetJob.join()
    }

    fun cancelPrecache(cacheId: String) {
        val active = activePrecaches.remove(cacheId) ?: return
        active.job.cancel()
        active.writers.forEach { it.cancel() }
    }

    private fun startPrecacheJob(cacheId: String, stream: ResolvedReelStream): Job {
        val writers = CopyOnWriteArrayList<CacheWriter>()
        lateinit var entry: ActivePrecache
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                cacheSpan(
                    url = stream.videoUrl,
                    cacheKey = buildReelStreamCacheKey(cacheId, "video", stream.videoUrl),
                    lengthBytes = PRECACHE_VIDEO_BYTES,
                    writers = writers,
                    stillActive = { isActive },
                )
                stream.audioUrl?.let { audioUrl ->
                    cacheSpan(
                        url = audioUrl,
                        cacheKey = buildReelStreamCacheKey(cacheId, "audio", audioUrl),
                        lengthBytes = PRECACHE_AUDIO_BYTES,
                        writers = writers,
                        stillActive = { isActive },
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: IOException) {
                Log.d(TAG, "Precache skipped for $cacheId: ${error.message}")
            }
        }
        entry = ActivePrecache(job = job, writers = writers)
        val existing = activePrecaches.putIfAbsent(cacheId, entry)
        if (existing != null) {
            job.cancel()
            return existing.job
        }
        job.invokeOnCompletion { activePrecaches.remove(cacheId, entry) }
        job.start()
        return job
    }

    private fun cacheSpan(
        url: String,
        cacheKey: String,
        lengthBytes: Long,
        writers: CopyOnWriteArrayList<CacheWriter>,
        stillActive: () -> Boolean,
    ) {
        val dataSpec = DataSpec.Builder()
            .setUri(url)
            .setKey(cacheKey)
            .setPosition(0L)
            .setLength(lengthBytes)
            .build()
        val writer = CacheWriter(
            cacheDataSourceFactory.createDataSourceForDownloading(),
            dataSpec,
            null,
            null,
        )
        writers.add(writer)
        if (!stillActive()) return
        writer.cache()
    }

    companion object {
        @Volatile
        private var instance: ReelMediaCache? = null

        fun getInstance(context: Context): ReelMediaCache = instance ?: synchronized(this) {
            instance ?: ReelMediaCache(context.applicationContext).also { instance = it }
        }
    }
}

internal fun buildReelStreamCacheKey(
    videoId: String,
    trackKind: String,
    url: String,
): String {
    val itag = Regex("""[?&]itag=(\d+)""").find(url)?.groupValues?.getOrNull(1)
    val token = itag ?: url.substringBefore('?').hashCode().toUInt().toString(HEX_RADIX)
    return "reel:$videoId:$trackKind:$token"
}

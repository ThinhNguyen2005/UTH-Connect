package com.giathinh.uthconnect.presentation.reels

import android.content.Context
import android.net.ConnectivityManager
import coil3.imageLoader
import coil3.request.ImageRequest
import com.giathinh.uthconnect.domain.repository.ResolvedReelStream
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Injectable platform boundary for Reels warmup operations (connectivity policy, image prefetch,
 * media byte caching, and native player slot prewarming).
 */
interface ReelWarmupPlatform {
    fun isDataSaverEnabled(): Boolean

    fun prefetchAvatar(avatarUrl: String)

    suspend fun precacheMedia(cacheKeyId: String, stream: ResolvedReelStream)

    fun prewarmPlayerSlot(slotIndex: Int, cacheKeyId: String, stream: ResolvedReelStream)

    fun releasePlayers()
}

@Singleton
internal class AndroidReelWarmupPlatform @Inject constructor(
    @ApplicationContext context: Context,
    private val nativePlayerPool: NativeReelPlayerPool,
) : ReelWarmupPlatform {
    private val appContext = context.applicationContext

    override fun isDataSaverEnabled(): Boolean {
        val connectivity = appContext.getSystemService(ConnectivityManager::class.java)
        return connectivity?.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
    }

    override fun prefetchAvatar(avatarUrl: String) {
        appContext.imageLoader.enqueue(ImageRequest.Builder(appContext).data(avatarUrl).build())
    }

    override suspend fun precacheMedia(cacheKeyId: String, stream: ResolvedReelStream) {
        ReelMediaCache.getInstance(appContext).precacheAwait(cacheKeyId, stream)
    }

    override fun prewarmPlayerSlot(slotIndex: Int, cacheKeyId: String, stream: ResolvedReelStream) {
        nativePlayerPool.prewarmSlot(
            slotIndex = slotIndex,
            cacheKeyId = cacheKeyId,
            stream = stream,
        )
    }

    override fun releasePlayers() {
        nativePlayerPool.releaseAll()
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class ReelsWarmupModule {
    @Binds
    abstract fun bindReelWarmupPlatform(impl: AndroidReelWarmupPlatform): ReelWarmupPlatform
}

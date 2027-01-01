package com.giathinh.uthconnect.data.repository

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.Reader
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/** OSRM demo công cộng, không key/billing — dùng chung cho Ghép trọ và Ghép xe. */
internal const val OSRM_BASE_URL = "https://router.project-osrm.org"

/** nginx của OSRM demo trả 403 cho User-Agent mặc định của Android (Dalvik) — phải tự khai báo. */
internal const val OSRM_USER_AGENT = "UTH-Connect/1.0 (student housing app)"

internal const val OSRM_TIMEOUT_MS = 8_000

private const val OSRM_BODY_CHUNK_CHARS = 4096
private const val OSRM_NANOS_PER_MS = 1_000_000L
private const val OSRM_HTTP_OK_MIN = 200
private const val OSRM_HTTP_OK_MAX = 299
private const val OSRM_LOG_TAG = "OsrmHttp"

@Singleton
class OsrmHttp internal constructor(
    private val rawFetcher: (suspend (String) -> String?)?,
) {
    @Inject
    constructor() : this(rawFetcher = null)

    suspend fun getJson(
        url: String,
        timeoutMs: Int = OSRM_TIMEOUT_MS,
    ): String? = if (rawFetcher != null) rawFetcher.invoke(url) else executeGet(url, timeoutMs)

    private suspend fun executeGet(url: String, timeoutMs: Int): String? = withContext(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpURLConnection
        // Hủy coroutine là đóng socket ngay để lần read/connect đang chặn thoát tức thì.
        val onFinished = coroutineContext[Job]?.invokeOnCompletion { connection.disconnect() }
        try {
            connection.connectTimeout = timeoutMs
            connection.readTimeout = timeoutMs
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", OSRM_USER_AGENT)
            if (connection.responseCode !in OSRM_HTTP_OK_MIN..OSRM_HTTP_OK_MAX) {
                runCatching { Log.w(OSRM_LOG_TAG, "OSRM HTTP ${connection.responseCode}") }
                return@withContext null
            }
            connection.inputStream.bufferedReader().use {
                readBodyWithinBudget(it, timeoutMs.toLong()) { System.nanoTime() / OSRM_NANOS_PER_MS }
            }
        } finally {
            onFinished?.dispose()
            connection.disconnect()
        }
    }
}

/**
 * Đọc trọn response nhưng giới hạn TỔNG thời gian đọc chứ không chỉ từng lần
 * read (server nhỏ giọt vẫn bị chặn); quá ngân sách ném IOException để caller
 * giữ khoảng cách fallback. Clock truyền vào được để test giả lập thời gian.
 */
internal fun readBodyWithinBudget(reader: Reader, budgetMs: Long, elapsedMs: () -> Long): String {
    val deadline = elapsedMs() + budgetMs
    val body = StringBuilder()
    val chunk = CharArray(OSRM_BODY_CHUNK_CHARS)
    while (true) {
        if (elapsedMs() >= deadline) throw IOException("OSRM response vượt tổng thời gian đọc")
        val read = reader.read(chunk)
        if (read == -1) return body.toString()
        body.append(chunk, 0, read)
    }
}

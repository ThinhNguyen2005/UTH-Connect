package com.giathinh.uthconnect.data.repository

import com.sun.net.httpserver.HttpServer
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger

class ReelToggleRequestTest {
    @Test fun `retryable HTTP response never resends a reel toggle`() {
        val count = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/rest/v1/rpc/toggle_reel_like") { exchange ->
            exchange.requestBody.use { it.readBytes() }
            count.incrementAndGet()
            exchange.responseHeaders.add("Retry-After", "0")
            exchange.sendResponseHeaders(503, -1)
            exchange.close()
        }
        server.start()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain -> chain.proceed(chain.request().preventReelToggleReplay()) }
            .build()
        try {
            val request = Request.Builder()
                .url("http://127.0.0.1:${server.address.port}/rest/v1/rpc/toggle_reel_like")
                .post("{}".toRequestBody()).build()
            client.newCall(request).execute().use { assertEquals(503, it.code) }
            assertEquals(1, count.get())
        } finally {
            server.stop(0)
            client.connectionPool.evictAll()
            client.dispatcher.executorService.shutdown()
        }
    }

    @Test fun `other API operations keep the original transport behavior`() {
        val request = Request.Builder()
            .url("https://example.invalid/rest/v1/rpc/other")
            .post("{}".toRequestBody()).build()
        assertSame(request, request.preventReelToggleReplay())
    }
}

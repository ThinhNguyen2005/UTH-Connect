package com.giathinh.uthconnect.data.repository

import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink

/** Prevent the transport from replaying a toggle after an uncertain server response. */
internal fun Request.preventReelToggleReplay(): Request {
    val original = body
    if (url.encodedPath != "/rest/v1/rpc/toggle_reel_like" || method != "POST" || original == null) return this
    val singleAttempt = object : RequestBody() {
        override fun contentType() = original.contentType()
        override fun contentLength() = original.contentLength()
        override fun writeTo(sink: BufferedSink) = original.writeTo(sink)
        override fun isOneShot() = true
    }
    return newBuilder().method(method, singleAttempt).build()
}

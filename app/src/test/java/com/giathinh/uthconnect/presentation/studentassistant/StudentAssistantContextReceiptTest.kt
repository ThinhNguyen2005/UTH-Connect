package com.giathinh.uthconnect.presentation.studentassistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StudentAssistantContextReceiptTest {
    @Test
    fun `server expiry is opaque and positive or negative device wall skew does not drop a fresh token`() {
        var elapsed = 100L
        var deviceWall = 1_800_000_000_000L
        val receipt = StudentAssistantContextReceipt { elapsed }
        val ahead = token(deviceWall + 300_000 + 2_000)
        assertEquals(ahead, receipt.receive(ahead))
        deviceWall += 86_400_000
        elapsed += 1_000
        assertEquals(ahead, receipt.activeToken())
        val behind = token(deviceWall - 60_000, version = "v1")
        assertEquals(behind, receipt.receive(behind))
        elapsed += 299_999
        assertEquals(behind, receipt.activeToken())
        elapsed += 1
        assertNull(receipt.activeToken())
        assertNull(receipt.receive(behind))
    }

    @Test
    fun `same token cannot refresh the five minute receipt and a new token can`() {
        var elapsed = 0L
        val receipt = StudentAssistantContextReceipt { elapsed }
        val first = token(1_800_000_300_000L)
        assertEquals(first, receipt.receive(first))
        elapsed = 299_999
        assertEquals(first, receipt.receive(first))
        assertEquals(1L, receipt.remainingMillis())
        elapsed = 300_000
        assertNull(receipt.receive(first))
        val second = token(1_800_000_600_000L)
        assertEquals(second, receipt.receive(second))
        assertEquals(300_000L, receipt.remainingMillis())
        receipt.clear()
        assertNull(receipt.activeToken())
    }

    @Test
    fun `rejects invalid version structure segments and expiry without decoding payload`() {
        val receipt = StudentAssistantContextReceipt { 10L }
        val invalid = listOf(
            "",
            "v3.1.payload.signature",
            "v2.0.payload.signature",
            "v2.-1.payload.signature",
            "v2.+1.payload.signature",
            "v2.9223372036854775808.payload.signature",
            "v2.9007199254740992.payload.signature",
            "v2.1.payload",
            "v2.1..signature",
            "v2.1.payload.",
            "v2.1.payload.signature.extra",
            "v2.1.pay load.signature",
            "v2.1.payload.sig=",
            "v2.1.${"a".repeat(3072)}.signature",
        )
        for (candidate in invalid) {
            assertNull(receipt.receive(candidate))
            assertNull(receipt.activeToken())
        }
        // Positive structural expiry is not a client authorization decision.
        // The actual server verifies expiry, subject, session and HMAC.
        val valid = "v2.1.opaque.signature"
        assertEquals(valid, receipt.receive(valid))
        assertNull(receipt.receive(null))
    }

    @Test
    fun `monotonic rollback fails closed`() {
        var elapsed = 100L
        val receipt = StudentAssistantContextReceipt { elapsed }
        val value = token(1_800_000_300_000L)
        assertEquals(value, receipt.receive(value))
        elapsed = 99L
        assertNull(receipt.activeToken())
        elapsed = 101L
        assertNull(receipt.receive(value))
    }

    private fun token(expiry: Long, version: String = "v2") = "$version.$expiry.opaque.signature"
}

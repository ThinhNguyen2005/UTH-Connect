package com.giathinh.uthconnect.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class QrTokenClassifierTest {
    @Test
    fun `nhận diện đúng mã QR sự kiện EVQR 5 phần`() {
        val token = "EVQR.$EVENT_UUID.$EPOCH.$NONCE.$HMAC"
        assertEquals(ScannedQrKind.EventCheckInQr(token), QrTokenClassifier.classify("  $token  "))
    }

    @Test
    fun `nhận diện đúng mã vé sinh viên 3 phần và bản 5 phần cũ`() {
        val stable = "$EVENT_UUID.$USER_UUID.$HMAC"
        val legacy = "$EVENT_UUID.$USER_UUID.$EPOCH.$NONCE.$HMAC"
        assertEquals(ScannedQrKind.StudentTicketQr(stable), QrTokenClassifier.classify(stable))
        assertEquals(ScannedQrKind.StudentTicketQr(legacy), QrTokenClassifier.classify(legacy))
    }

    @Test
    fun `từ chối mã rỗng, URL, sai prefix hoặc sai độ dài chữ ký`() {
        assertEquals(ScannedQrKind.Unrecognized, QrTokenClassifier.classify("   "))
        assertEquals(ScannedQrKind.Unrecognized, QrTokenClassifier.classify("https://ut.edu.vn"))
        assertEquals(ScannedQrKind.Unrecognized, QrTokenClassifier.classify("OTHER.$EVENT_UUID.$EPOCH.$NONCE.$HMAC"))
        assertEquals(ScannedQrKind.Unrecognized, QrTokenClassifier.classify("EVQR.$EVENT_UUID.$EPOCH.$NONCE.short"))
        assertEquals(ScannedQrKind.Unrecognized, QrTokenClassifier.classify("$EVENT_UUID.$USER_UUID.short"))
    }

    private companion object {
        const val EVENT_UUID = "11111111-1111-1111-1111-111111111111"
        const val USER_UUID = "22222222-2222-2222-2222-222222222222"
        const val EPOCH = "1795840000"
        const val NONCE = "0123456789abcdef0123456789abcdef"
        const val HMAC = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
    }
}

package com.giathinh.uthconnect.presentation.lostfound

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize
import com.giathinh.uthconnect.presentation.lostfound.detail.clampLightboxOffset
import com.giathinh.uthconnect.presentation.lostfound.detail.fittedLightboxImageSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LostFoundSecurityAndLightboxTest {

    private val supabaseBase = "https://example.supabase.co"

    @Test
    fun `isTrustedLostFoundImageUrl accepts valid Supabase public bucket and Unsplash URLs`() {
        assertTrue(
            "https://example.supabase.co/storage/v1/object/public/lost-found/item-1.jpg"
                .isTrustedLostFoundImageUrl(supabaseBase),
        )
        assertTrue(
            "https://example.supabase.co:443/storage/v1/object/public/lost-found/sub/img.png"
                .isTrustedLostFoundImageUrl(supabaseBase),
        )
        assertTrue(
            "https://example.supabase.co/storage/v1/object/public/lost-found/item-1.jpg#a..b"
                .isTrustedLostFoundImageUrl(supabaseBase),
        )
        assertTrue(
            "https://images.unsplash.com/photo-151234567890"
                .isTrustedLostFoundImageUrl(supabaseBase),
        )
    }

    @Test
    fun `isTrustedLostFoundImageUrl rejects path traversal, encoded dots, wrong host, port, and scheme`() {
        val maliciousUrls = listOf(
            null,
            "",
            "   ",
            "https://example.supabase.co/storage/v1/object/public/lost-found/../../private-bucket/secret.png",
            "https://example.supabase.co/storage/v1/object/public/lost-found/%2e%2e/private/secret.png",
            "https://example.supabase.co/storage/v1/object/public/lost-found/%2E%2E/private/secret.png",
            "https://example.supabase.co/storage/v1/object/public/lost-found/%252e%252e/private/secret.png",
            "https://example.supabase.co/storage/v1/object/public/lost-found/%255csecret.png",
            "https://example.supabase.co/storage/v1/object/public/lost-found/..\\..\\secret.png",
            "https://example.supabase.co/storage/v1/object/public/lost-found/%5csecret.png",
            "https://example.supabase.co/storage/v1/object/public/lost-found/",
            "http://example.supabase.co/storage/v1/object/public/lost-found/item-1.jpg",
            "https://example.supabase.co:8443/storage/v1/object/public/lost-found/item-1.jpg",
            "https://example.supabase.co@evil.test/storage/v1/object/public/lost-found/item-1.jpg",
            "https://evil.test/storage/v1/object/public/lost-found/item-1.jpg",
            "http://images.unsplash.com/photo-1",
            "https://images.unsplash.com:8443/photo-1",
            "https://images.unsplash.com/",
        )
        maliciousUrls.forEach { url ->
            assertFalse("Expected URL to be rejected: $url", url.isTrustedLostFoundImageUrl(supabaseBase))
        }
    }

    @Test
    fun `sanitizeDialablePhoneNumber rejects USSD, DTMF, extensions, and Unicode digits while keeping leading plus`() {
        assertEquals("0912345678", sanitizeDialablePhoneNumber("0912 345-678"))
        assertEquals("02838992862", sanitizeDialablePhoneNumber("(028) 3899-2862"))
        assertEquals("+84912345678", sanitizeDialablePhoneNumber("  +84 912-345-678  "))
        assertEquals("", sanitizeDialablePhoneNumber("*101#"))
        assertEquals("", sanitizeDialablePhoneNumber("0912345678 ext 12"))
        assertEquals("", sanitizeDialablePhoneNumber("0912345678,123;456#"))
        assertEquals("", sanitizeDialablePhoneNumber("*#;,  "))
        assertEquals("", sanitizeDialablePhoneNumber("٠١٢٣٤٥٦٧٨٩"))
        assertEquals("", sanitizeDialablePhoneNumber("０１２３４５６７８９"))
        assertEquals("", sanitizeDialablePhoneNumber(""))
    }

    @Test
    fun `lostFoundInitialsOf preserves Vietnamese accents in both NFC and NFD forms`() {
        assertEquals("ÁN", lostFoundInitialsOf("Ánh Nguyễn"))
        assertEquals("ÁN", lostFoundInitialsOf("A\u0301nh Nguyễn"))
        assertEquals("\uD835\uDC9CN", lostFoundInitialsOf("\uD835\uDC9C Nguyễn"))
    }

    @Test
    fun `fittedLightboxImageSize computes ContentScale Fit dimensions accurately`() {
        val (landscapeW, landscapeH) = fittedLightboxImageSize(
            containerSize = IntSize(400, 800),
            intrinsicSize = Size(800f, 600f),
        )
        assertEquals(400f, landscapeW, 0.01f)
        assertEquals(300f, landscapeH, 0.01f)

        val (portraitW, portraitH) = fittedLightboxImageSize(
            containerSize = IntSize(800, 400),
            intrinsicSize = Size(600f, 800f),
        )
        assertEquals(300f, portraitW, 0.01f)
        assertEquals(400f, portraitH, 0.01f)

        val (fallbackW, fallbackH) = fittedLightboxImageSize(
            containerSize = IntSize(400, 800),
            intrinsicSize = Size.Unspecified,
        )
        assertEquals(400f, fallbackW, 0.01f)
        assertEquals(800f, fallbackH, 0.01f)
    }

    @Test
    fun `clampLightboxOffset clamps to fitted bounds and reclamps when intrinsic size arrives`() {
        val container = IntSize(400, 800)
        // Before image loads, fallback uses container bounds: maxY = (800*4 - 800)/2 = 1200.
        val beforeLoad = clampLightboxOffset(
            offset = Offset(1000f, 1500f),
            scale = 4f,
            containerSize = container,
            intrinsicSize = Size.Unspecified,
        )
        assertEquals(600f, beforeLoad.x, 0.01f)
        assertEquals(1200f, beforeLoad.y, 0.01f)

        // Once 800x600 image loads (fitted 400x300), maxX = (400*4 - 400)/2 = 600, maxY = (300*4 - 800)/2 = 200.
        val afterLoad = clampLightboxOffset(
            offset = beforeLoad,
            scale = 4f,
            containerSize = container,
            intrinsicSize = Size(800f, 600f),
        )
        assertEquals(600f, afterLoad.x, 0.01f)
        assertEquals(200f, afterLoad.y, 0.01f)

        // When zoomed only to 2x (fitted height 300*2 = 600 < container 800), vertical pan must be 0.
        val mildZoom = clampLightboxOffset(
            offset = Offset(500f, 500f),
            scale = 2f,
            containerSize = container,
            intrinsicSize = Size(800f, 600f),
        )
        assertEquals(200f, mildZoom.x, 0.01f)
        assertEquals(0f, mildZoom.y, 0.01f)

        // Scale <= 1f always resets offset to Zero.
        assertEquals(
            Offset.Zero,
            clampLightboxOffset(Offset(100f, 100f), 1f, container, Size(800f, 600f)),
        )
    }
}

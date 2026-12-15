package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.BookCondition
import com.giathinh.uthconnect.domain.model.BookDealType
import com.giathinh.uthconnect.domain.model.BookListing
import com.giathinh.uthconnect.domain.model.BookListingStatus
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream

class SupabaseBookListingRepositoryTest {

    @Test
    fun `buildListingPayload for insert includes identity and listing fields`() {
        val payload = SupabaseBookListingRepository.buildListingPayload(
            listing = sampleListing,
            listingId = LISTING_ID,
            userId = USER_ID,
            imagePath = IMAGE_PATH,
            includeIdentity = true,
        )

        assertEquals(LISTING_ID, payload["id"]?.jsonPrimitive?.content)
        assertEquals(USER_ID, payload["owner_user_id"]?.jsonPrimitive?.content)
        assertEquals(IMAGE_PATH, payload["image_path"]?.jsonPrimitive?.content)
        assertEquals("SOLD", payload["status"]?.jsonPrimitive?.content)
    }

    @Test
    fun `buildListingPayload for patch omits identity and keeps listing fields`() {
        val payload = SupabaseBookListingRepository.buildListingPayload(
            listing = sampleListing,
            listingId = LISTING_ID,
            userId = USER_ID,
            imagePath = IMAGE_PATH,
            includeIdentity = false,
        )

        assertFalse(payload.containsKey("id"))
        assertFalse(payload.containsKey("owner_user_id"))
        assertEquals(IMAGE_PATH, payload["image_path"]?.jsonPrimitive?.content)
        assertEquals("SOLD", payload["status"]?.jsonPrimitive?.content)
        assertNotNull(payload["updated_at"])
    }

    @Test
    fun `validateImageBytes accepts valid JPEG magic bytes`() {
        val jpegBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0, 0, 0, 0, 0, 0, 0, 0)

        val (bytes, mime) = SupabaseBookListingRepository.validateImageBytes(jpegBytes)

        assertEquals("image/jpeg", mime)
        assertEquals(12, bytes.size)
    }

    @Test
    fun `validateImageBytes accepts valid PNG magic bytes`() {
        val pngBytes = byteArrayOf(0x89.toByte(), 0x50.toByte(), 0x4E.toByte(), 0x47.toByte(), 0x0D.toByte(), 0x0A.toByte(), 0x1A.toByte(), 0x0A.toByte(), 0, 0, 0, 0)

        val (bytes, mime) = SupabaseBookListingRepository.validateImageBytes(pngBytes)

        assertEquals("image/png", mime)
        assertEquals(12, bytes.size)
    }

    @Test
    fun `validateImageBytes accepts valid WebP magic bytes`() {
        val webpBytes = "RIFF1234WEBP".toByteArray(Charsets.US_ASCII)

        val (bytes, mime) = SupabaseBookListingRepository.validateImageBytes(webpBytes)

        assertEquals("image/webp", mime)
        assertEquals(12, bytes.size)
    }

    @Test
    fun `validateImageBytes rejects plain text and non-image files`() {
        val textBytes = "This is not an image file at all!".toByteArray(Charsets.UTF_8)

        assertThrows(IllegalStateException::class.java) {
            SupabaseBookListingRepository.validateImageBytes(textBytes)
        }
    }

    @Test
    fun `validateImageBytes rejects files exceeding 5MB`() {
        val largeBytes = ByteArray(5 * 1024 * 1024 + 1)
        largeBytes[0] = 0xFF.toByte()
        largeBytes[1] = 0xD8.toByte()
        largeBytes[2] = 0xFF.toByte()

        assertThrows(IllegalArgumentException::class.java) {
            SupabaseBookListingRepository.validateImageBytes(largeBytes)
        }
    }

    @Test
    fun `readAndValidateStream accepts valid stream and parses mime type`() {
        val pngBytes = byteArrayOf(0x89.toByte(), 0x50.toByte(), 0x4E.toByte(), 0x47.toByte(), 0x0D.toByte(), 0x0A.toByte(), 0x1A.toByte(), 0x0A.toByte(), 0, 0, 0, 0)
        val stream = ByteArrayInputStream(pngBytes)

        val (bytes, mime) = SupabaseBookListingRepository.readAndValidateStream(stream)

        assertEquals("image/png", mime)
        assertEquals(12, bytes.size)
    }

    @Test
    fun `readAndValidateStream stops reading and throws early when stream exceeds 5MB`() {
        var totalBytesSupplied = 0L
        val oversizedStream = object : InputStream() {
            override fun read(): Int {
                totalBytesSupplied++
                return 0
            }

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                val toRead = minOf(len, 8192)
                for (i in 0 until toRead) {
                    b[off + i] = 0
                }
                totalBytesSupplied += toRead
                return toRead
            }
        }

        val exception = assertThrows(IllegalArgumentException::class.java) {
            SupabaseBookListingRepository.readAndValidateStream(oversizedStream)
        }

        assertTrue(exception.message?.contains("5 MB") == true)
        // Should have aborted shortly after exceeding 5 MB (e.g. within 1 buffer chunk of 8 KB)
        assertTrue(totalBytesSupplied in (5L * 1024 * 1024)..(5L * 1024 * 1024 + 16384))
    }

    private companion object {
        const val LISTING_ID = "11111111-1111-4111-8111-111111111111"
        const val USER_ID = "22222222-2222-4222-8222-222222222222"
        const val IMAGE_PATH = "$USER_ID/$LISTING_ID/book.jpg"
        val sampleListing = BookListing(
            id = LISTING_ID,
            title = "Textbook",
            subject = "Math",
            condition = BookCondition.GOOD,
            dealType = BookDealType.SALE,
            priceVnd = 100_000L,
            description = "",
            sellerName = "Student",
            contact = "0123456789",
            status = BookListingStatus.SOLD,
        )
    }
}

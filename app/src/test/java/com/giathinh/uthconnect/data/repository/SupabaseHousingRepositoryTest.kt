package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.GenderPreference
import com.giathinh.uthconnect.domain.model.HousingListing
import com.giathinh.uthconnect.domain.model.HousingListingType
import com.giathinh.uthconnect.domain.model.UthCampus
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SupabaseHousingRepositoryTest {

    @Test
    fun `toHousingPostPayload includes empty utility fields on update so DB clears old values`() {
        val listing = sampleListing(
            electricityPrice = "",
            waterPrice = "   ",
            serviceFee = "",
        )

        val payload = listing.toHousingPostPayload(images = emptyList(), authorId = null)

        assertFalse(payload.containsKey("author_id"))
        assertTrue(payload.containsKey("electricity_price"))
        assertTrue(payload.containsKey("water_price"))
        assertTrue(payload.containsKey("service_fee"))
        assertEquals("", payload.getValue("electricity_price").jsonPrimitive.content)
        assertEquals("", payload.getValue("water_price").jsonPrimitive.content)
        assertEquals("", payload.getValue("service_fee").jsonPrimitive.content)
    }

    @Test
    fun `toHousingPostPayload trims utility fields and sets author on create`() {
        val authorId = "11111111-1111-1111-1111-111111111111"
        val listingId = "22222222-2222-2222-2222-222222222222"
        val listing = sampleListing(
            id = listingId,
            electricityPrice = "  3.500đ/kWh  ",
            waterPrice = " 100.000đ/người ",
            serviceFee = " Miễn phí ",
        )

        val payload = listing.toHousingPostPayload(images = listOf("a.jpg"), authorId = authorId)

        assertEquals(authorId, payload.getValue("author_id").jsonPrimitive.content)
        assertEquals(listingId, payload.getValue("id").jsonPrimitive.content)
        assertEquals("3.500đ/kWh", payload.getValue("electricity_price").jsonPrimitive.content)
        assertEquals("100.000đ/người", payload.getValue("water_price").jsonPrimitive.content)
        assertEquals("Miễn phí", payload.getValue("service_fee").jsonPrimitive.content)
    }

    @Test
    fun `sanitizeHousingSearchQuery strips PostgREST delimiters and ILIKE wildcards`() {
        assertEquals("138 Vo Oanh", sanitizeHousingSearchQuery("138,Vo_Oanh%(*)"))
        assertEquals("CS1", sanitizeHousingSearchQuery("_%CS1*()"))
        assertNull(sanitizeHousingSearchQuery("  _,()*%  "))
        assertNull(sanitizeHousingSearchQuery(null))
    }

    private fun sampleListing(
        id: String = "",
        electricityPrice: String = "",
        waterPrice: String = "",
        serviceFee: String = "",
    ): HousingListing = HousingListing(
        id = id,
        type = HousingListingType.ROOM_FOR_RENT,
        campus = UthCampus.CS1_QUANG_TRUNG,
        title = "Phòng trọ gần CS1",
        description = "Thoáng mát",
        hostName = "Nguyen Van A",
        monthlyRentVnd = 2_500_000,
        depositVnd = 2_500_000,
        utilitiesIncluded = true,
        electricityPrice = electricityPrice,
        waterPrice = waterPrice,
        serviceFee = serviceFee,
        availableSlots = 1,
        genderPreference = GenderPreference.ANY,
        scheduleNote = "",
        addressLabel = "138 Võ Oanh",
        latitude = 10.8,
        longitude = 106.7,
    )
}

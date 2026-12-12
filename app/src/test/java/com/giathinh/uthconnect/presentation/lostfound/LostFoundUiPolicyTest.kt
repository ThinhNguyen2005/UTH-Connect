package com.giathinh.uthconnect.presentation.lostfound

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.domain.model.ItemCategory
import com.giathinh.uthconnect.domain.model.ListingKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LostFoundUiPolicyTest {

    @Test
    fun `shouldShowContactAction hides contact button on owner listings`() {
        assertFalse(
            shouldShowContactAction(
                isOwner = true,
                isResolved = false,
                contactPhone = "0912345678",
            ),
        )
        assertFalse(
            shouldShowContactAction(
                isOwner = true,
                isResolved = true,
                contactPhone = "0912345678",
            ),
        )
    }

    @Test
    fun `shouldShowContactAction hides contact button on resolved or blank phone listings`() {
        assertFalse(
            shouldShowContactAction(
                isOwner = false,
                isResolved = true,
                contactPhone = "0912345678",
            ),
        )
        assertFalse(
            shouldShowContactAction(
                isOwner = false,
                isResolved = false,
                contactPhone = "",
            ),
        )
        assertFalse(
            shouldShowContactAction(
                isOwner = false,
                isResolved = false,
                contactPhone = "   ",
            ),
        )
    }

    @Test
    fun `shouldShowContactAction shows contact button for guest on open listing with phone`() {
        assertTrue(
            shouldShowContactAction(
                isOwner = false,
                isResolved = false,
                contactPhone = "0912345678",
            ),
        )
    }

    @Test
    fun `resolveToggleActionLabelRes switches to reopen when listing is resolved`() {
        assertEquals(
            R.string.lostfound_action_reopen,
            resolveToggleActionLabelRes(ListingKind.LOST, isResolved = true),
        )
        assertEquals(
            R.string.lostfound_action_reopen,
            resolveToggleActionLabelRes(ListingKind.FOUND, isResolved = true),
        )
    }

    @Test
    fun `resolveToggleActionLabelRes returns mark label when listing is open`() {
        assertEquals(
            R.string.lostfound_action_mark_lost,
            resolveToggleActionLabelRes(ListingKind.LOST, isResolved = false),
        )
        assertEquals(
            R.string.lostfound_action_mark_found,
            resolveToggleActionLabelRes(ListingKind.FOUND, isResolved = false),
        )
    }

    @Test
    fun `statusBadgeSpec provides non-color icon, tone, and labels for both listing kinds`() {
        val lostSpec = ListingKind.LOST.statusBadgeSpec()
        assertEquals(R.string.lostfound_badge_lost, lostSpec.labelRes)
        assertEquals(R.string.lostfound_status_resolved_lost, lostSpec.resolvedLabelRes)
        assertEquals(Icons.Filled.Warning, lostSpec.icon)
        assertEquals(BadgeTone.Danger, lostSpec.tone)

        val foundSpec = ListingKind.FOUND.statusBadgeSpec()
        assertEquals(R.string.lostfound_badge_found, foundSpec.labelRes)
        assertEquals(R.string.lostfound_status_resolved_found, foundSpec.resolvedLabelRes)
        assertEquals(Icons.Filled.Info, foundSpec.icon)
        assertEquals(BadgeTone.Info, foundSpec.tone)
    }

    @Test
    fun `ItemCategory labelRes maps every category to a distinct string resource`() {
        val expected = mapOf(
            ItemCategory.ALL to R.string.lostfound_filter_all,
            ItemCategory.STUDENT_CARD to R.string.lostfound_filter_student_card,
            ItemCategory.ELECTRONICS to R.string.lostfound_filter_electronics,
            ItemCategory.WALLET_PAPERS to R.string.lostfound_filter_wallet_papers,
            ItemCategory.PERSONAL_ITEMS to R.string.lostfound_filter_personal_items,
            ItemCategory.OTHER to R.string.lostfound_filter_other,
        )
        assertEquals(ItemCategory.entries.size, expected.size)
        val mapped = ItemCategory.entries.map { category ->
            val resId = category.labelRes()
            assertEquals(expected.getValue(category), resId)
            resId
        }
        assertEquals(ItemCategory.entries.size, mapped.toSet().size)
    }

    @Test
    fun `lostFoundInitialsOf handles standard names and supplementary Unicode code points`() {
        assertEquals("AN", lostFoundInitialsOf("An Nguyễn"))
        assertEquals("𝒜N", lostFoundInitialsOf("𝒜 Nguyễn"))
        assertEquals("?", lostFoundInitialsOf("   "))
    }
}

package com.giathinh.uthconnect.presentation.studentassistant

import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.domain.model.StudentAssistantAppliedFilter
import com.giathinh.uthconnect.domain.model.StudentAssistantAppliedFilterField
import com.giathinh.uthconnect.domain.model.StudentAssistantCampus
import com.giathinh.uthconnect.domain.model.StudentAssistantFilterPreference
import com.giathinh.uthconnect.domain.model.StudentAssistantItem
import com.giathinh.uthconnect.domain.model.StudentAssistantMatchType
import com.giathinh.uthconnect.domain.model.StudentAssistantMessageCode
import com.giathinh.uthconnect.domain.model.StudentAssistantPart
import com.giathinh.uthconnect.domain.model.StudentAssistantResponse
import com.giathinh.uthconnect.domain.model.StudentAssistantStatus
import com.giathinh.uthconnect.domain.model.StudentAssistantTopic
import org.junit.Assert.assertEquals
import org.junit.Test

class StudentAssistantResultSummaryTest {
    @Test
    fun `expired context gives explicit guidance instead of generic missing topic`() {
        val expired = response.copy(
            status = StudentAssistantStatus.NEEDS_CLARIFICATION,
            messageCode = StudentAssistantMessageCode.CONTEXT_EXPIRED,
        )
        assertEquals(R.string.student_assistant_status_context_expired, expired.responseLabel())
        assertEquals(emptyList<AssistantRefinementSpec>(), expired.refinementSpecs())
    }

    @Test
    fun `single search counts the displayed event cards including alternatives`() {
        val result = response.copy(
            status = StudentAssistantStatus.ALTERNATIVES,
            items = listOf(event, event.copy(id = "alternative", matchType = StudentAssistantMatchType.ALTERNATIVE)),
        )

        assertEquals(2, result.displayedEventCount())
    }

    @Test
    fun `mixed search counts rendered event parts instead of top level items`() {
        val result = response.copy(
            status = StudentAssistantStatus.PARTIAL,
            messageCode = StudentAssistantMessageCode.SEARCH_MIXED_RESULTS,
            items = listOf(event, event.copy(id = "top-level-only")),
            parts = listOf(
                StudentAssistantPart(
                    topic = StudentAssistantTopic.EVENT_SEARCH,
                    status = StudentAssistantStatus.EXACT_MATCH,
                    messageCode = StudentAssistantMessageCode.SEARCH_MATCHES,
                    items = listOf(event),
                    incomplete = false,
                ),
                StudentAssistantPart(
                    topic = StudentAssistantTopic.BOOK_SEARCH,
                    status = StudentAssistantStatus.EXACT_MATCH,
                    messageCode = StudentAssistantMessageCode.SEARCH_MATCHES,
                    items = listOf(event.copy(id = "book", topic = StudentAssistantTopic.BOOK_SEARCH)),
                    incomplete = false,
                ),
            ),
        )

        assertEquals(1, result.displayedEventCount())
    }

    @Test
    fun `empty and non event results have no event count`() {
        val book = event.copy(id = "book", topic = StudentAssistantTopic.BOOK_SEARCH)

        assertEquals(0, response.displayedEventCount())
        assertEquals(0, response.copy(items = listOf(book)).displayedEventCount())
    }

    @Test
    fun `builds deterministic refinement specs for no match budgets and campus`() {
        val housingNoMatch = response.copy(
            topic = StudentAssistantTopic.HOUSING_SEARCH,
            status = StudentAssistantStatus.NO_MATCH,
            messageCode = StudentAssistantMessageCode.SEARCH_NO_MATCH,
            appliedFilters = listOf(
                StudentAssistantAppliedFilter(
                    field = StudentAssistantAppliedFilterField.MAX_PRICE_VND,
                    value = "2000000",
                    inclusive = false,
                    preference = StudentAssistantFilterPreference.REQUIRED,
                ),
                StudentAssistantAppliedFilter(
                    field = StudentAssistantAppliedFilterField.CAMPUS,
                    value = "CS2_THU_DUC",
                    preference = StudentAssistantFilterPreference.REQUIRED,
                ),
            ),
        )
        val specs = housingNoMatch.refinementSpecs()
        assertEquals(
            listOf(
                AssistantRefinementSpec.RelaxMaxPrice(
                    topic = StudentAssistantTopic.HOUSING_SEARCH,
                    newMaxVnd = 2_500_000L,
                    campus = StudentAssistantCampus.CS2_THU_DUC,
                ),
                AssistantRefinementSpec.BroadenAllCampuses(
                    topic = StudentAssistantTopic.HOUSING_SEARCH,
                    maxPriceVnd = 2_000_000L,
                    maxPriceInclusive = false,
                ),
            ),
            specs,
        )
    }

    @Test
    fun `missing topic only shows relevant server follow ups`() {
        val missingTopic = response.copy(
            topic = StudentAssistantTopic.NEEDS_CLARIFICATION,
            status = StudentAssistantStatus.NEEDS_CLARIFICATION,
            messageCode = StudentAssistantMessageCode.CLARIFY_MISSING_TOPIC,
        )
        assertEquals(
            emptyList<AssistantRefinementSpec>(),
            missingTopic.refinementSpecs(),
        )
        val clarification = missingTopic.copy(
            messageCode = StudentAssistantMessageCode.SEARCH_CLARIFY,
            followUps = listOf("Bạn muốn hỏi về điều kiện đóng học phí?"),
        )
        assertEquals(
            listOf(AssistantRefinementSpec.SuggestedFollowUp("Bạn muốn hỏi về điều kiện đóng học phí?")),
            clarification.refinementSpecs(),
        )
        assertEquals(
            emptyList<AssistantRefinementSpec>(),
            clarification.copy(followUps = emptyList()).refinementSpecs(),
        )
        assertEquals(
            emptyList<AssistantRefinementSpec>(),
            clarification.copy(status = StudentAssistantStatus.BLOCKED).refinementSpecs(),
        )
    }

    @Test
    fun `academic clarification never offers unrelated marketplace starter chips`() {
        val clarification = response.copy(
            topic = StudentAssistantTopic.UTH_REGULATION,
            status = StudentAssistantStatus.NEEDS_CLARIFICATION,
            messageCode = StudentAssistantMessageCode.SEARCH_CLARIFY,
            clarificationText = "Bạn muốn hỏi điều kiện hay thủ tục nghỉ học tạm thời?",
        )
        assertEquals(emptyList<AssistantRefinementSpec>(), clarification.refinementSpecs())
        assertEquals(
            emptyList<AssistantRefinementSpec>(),
            clarification.copy(clarificationText = null).refinementSpecs(),
        )
    }

    @Test
    fun `prefers server supplied followUps over deterministic fallback chips`() {
        val regWithFollowUps = response.copy(
            topic = StudentAssistantTopic.UTH_REGULATION,
            status = StudentAssistantStatus.EXACT_MATCH,
            messageCode = StudentAssistantMessageCode.REGULATION_SOURCE_MATCH,
            followUps = listOf(
                "Điểm F+ có bắt buộc học lại không?",
                "Một học kỳ đăng ký tối đa bao nhiêu tín chỉ?",
            ),
        )
        assertEquals(
            listOf(
                AssistantRefinementSpec.SuggestedFollowUp("Điểm F+ có bắt buộc học lại không?"),
                AssistantRefinementSpec.SuggestedFollowUp("Một học kỳ đăng ký tối đa bao nhiêu tín chỉ?"),
            ),
            regWithFollowUps.refinementSpecs(),
        )
    }

    private val response = StudentAssistantResponse(
        requestId = "fake-request",
        status = StudentAssistantStatus.NO_MATCH,
        topic = StudentAssistantTopic.EVENT_SEARCH,
        messageCode = StudentAssistantMessageCode.SEARCH_NO_MATCH,
        items = emptyList(),
        parts = emptyList(),
        actions = emptyList(),
        incomplete = false,
        degraded = false,
        context = null,
    )

    private val event = StudentAssistantItem(
        id = "fake-event",
        topic = StudentAssistantTopic.EVENT_SEARCH,
        title = "Campus event",
        matchType = StudentAssistantMatchType.EXACT_MATCH,
        differences = emptyList(),
        priceVnd = null,
        campus = null,
        location = null,
        subject = null,
        startAt = null,
        endAt = null,
        dealType = null,
        condition = null,
        category = null,
        registrationOpen = null,
    )
}

package com.giathinh.uthconnect.presentation.studentassistant

import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import androidx.test.platform.app.InstrumentationRegistry
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UTHConnectTheme
import com.giathinh.uthconnect.data.repository.parseStudentAssistantResponse
import com.giathinh.uthconnect.domain.model.StudentAssistantAppliedFilter
import com.giathinh.uthconnect.domain.model.StudentAssistantAppliedFilterField
import com.giathinh.uthconnect.domain.model.StudentAssistantCampus
import com.giathinh.uthconnect.domain.model.StudentAssistantCondition
import com.giathinh.uthconnect.domain.model.StudentAssistantDealType
import com.giathinh.uthconnect.domain.model.StudentAssistantDifference
import com.giathinh.uthconnect.domain.model.StudentAssistantFailure
import com.giathinh.uthconnect.domain.model.StudentAssistantFilterPreference
import com.giathinh.uthconnect.domain.model.StudentAssistantItem
import com.giathinh.uthconnect.domain.model.StudentAssistantMatchType
import com.giathinh.uthconnect.domain.model.StudentAssistantMessageCode
import com.giathinh.uthconnect.domain.model.StudentAssistantPart
import com.giathinh.uthconnect.domain.model.StudentAssistantRegulationHint
import com.giathinh.uthconnect.domain.model.StudentAssistantResponse
import com.giathinh.uthconnect.domain.model.StudentAssistantStatus
import com.giathinh.uthconnect.domain.model.StudentAssistantTopic
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.text.NumberFormat
import java.util.Locale

class StudentAssistantScreenUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun validQuestionCanBeSubmitted() {
        var action: StudentAssistantAction? = null
        composeRule.setContent {
            UTHConnectTheme {
                AssistantQaScreen(
                    state = StudentAssistantUiState(draftQuestion = "Tìm phòng gần CS2"),
                    onAction = { action = it },
                    onBack = {},
                    onOpenItem = { _, _ -> },
                )
            }
        }

        composeRule.onNodeWithTag("student_assistant_search_button").assertHasClickAction().performClick()
        composeRule.onNodeWithText("Tìm phòng gần CS2").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(StudentAssistantAction.Submit, action) }
    }

    @Test
    fun documentAnswerDisplaysTheExactExcerptAndOpensTheApprovedSource() {
        val requestId = "123e4567-e89b-42d3-a456-426614174000"
        val title = "Tài liệu UTH giả lập"
        val excerpt = "Đăng ký tại cổng sinh viên minh họa."
        val sourceUrl = "https://daotao.ut.edu.vn/fixture/"
        val fixture = Json.parseToJsonElement(
            """
            {
                "version": 1,
                "requestId": "$requestId",
                "topic": "UTH_REGULATION",
                "status": "EXACT_MATCH",
                "messageCode": "REGULATION_SOURCE_MATCH",
                "items": [],
                "citations": [{
                    "id": "fixture-only",
                    "title": "$title",
                    "url": "$sourceUrl",
                    "section": "Thủ tục đăng ký",
                    "excerpt": "$excerpt",
                    "verifiedAt": "2026-12-16T04:00:00Z",
                    "effectiveFrom": "2026-12-16",
                    "version": "2026.1"
                }],
                "incomplete": false,
                "degraded": false
            }
            """.trimIndent(),
        )
        val response = parseStudentAssistantResponse(fixture, requestId)
        var openedUrl: String? = null
        composeRule.setContent {
            UTHConnectTheme {
                AssistantQaScreen(
                    state = StudentAssistantUiState(
                        submittedQuestion = "Xin giấy xác nhận sinh viên ở đâu?",
                        response = response,
                    ),
                    onAction = {},
                    onBack = {},
                    onOpenItem = { _, _ -> },
                    onOpenSource = { openedUrl = it },
                )
            }
        }

        composeRule.onNodeWithText(excerpt).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(
            composeRule.activity.getString(R.string.student_assistant_document_version, "2026.1"),
        ).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(title).performScrollTo().assertHasClickAction().performClick()
        composeRule.runOnIdle { assertEquals(sourceUrl, openedUrl) }
    }

    @Test
    fun typingKeepsTheSentBubbleAndMixedEventResultsVisible() {
        val event = qaEvent()
        val part = StudentAssistantPart(
            topic = event.topic,
            status = StudentAssistantStatus.EXACT_MATCH,
            messageCode = StudentAssistantMessageCode.SEARCH_MATCHES,
            items = listOf(event),
            incomplete = false,
        )
        val initial = responseState(
            StudentAssistantStatus.PARTIAL,
            items = listOf(event),
            messageCode = StudentAssistantMessageCode.SEARCH_MIXED_RESULTS,
        )
        val state = mutableStateOf(
            initial.copy(
                submittedQuestion = "Events and books",
                response = requireNotNull(initial.response).copy(
                    parts = listOf(
                        part,
                        part.copy(
                            topic = StudentAssistantTopic.BOOK_SEARCH,
                            items = listOf(event.copy(topic = StudentAssistantTopic.BOOK_SEARCH, title = "QA book")),
                        ),
                    ),
                ),
            ),
        )
        composeRule.setContent {
            UTHConnectTheme {
                AssistantQaScreen(
                    state = state.value,
                    onAction = { action ->
                        if (action is StudentAssistantAction.QuestionChanged) {
                            state.value = state.value.copy(draftQuestion = action.question)
                        }
                    },
                    onBack = {},
                    onOpenItem = { _, _ -> },
                )
            }
        }

        composeRule.onNode(hasSetTextAction()).performTextInput("Next question")
        composeRule.onNodeWithText("Next question").assertIsDisplayed()
        composeRule.onNodeWithText("Events and books").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(event.title).performScrollTo().assertIsDisplayed()
        val resources = composeRule.activity.resources
        val summary = resources.getQuantityString(R.plurals.student_assistant_events_displayed, 1, 1)
        composeRule.onNodeWithText(summary).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(resources.getString(R.string.student_assistant_registration_open))
            .assertDoesNotExist()
    }

    @Test
    fun composerOmitsGroqCheckboxAndRendersAiSummaryWithFollowUpChips() {
        var action: StudentAssistantAction? = null
        val citation = com.giathinh.uthconnect.domain.model.StudentAssistantCitation(
            id = "uth-aca-002",
            title = "Quyết định 750/QĐ-ĐHGTVT",
            url = "https://daotao.ut.edu.vn/qd-750/",
            section = "Điều 4, khoản 1 • Áp dụng khóa K2021–K2025",
            excerpt = "Một tín chỉ được tính tương đương 15 tiết học lý thuyết.",
            verifiedOn = java.time.LocalDate.of(2026, 12, 17),
            effectiveFrom = java.time.LocalDate.of(2021, 10, 1),
            version = "750/QĐ-ĐHGTVT • K2021–K2025",
        )
        val response = StudentAssistantResponse(
            requestId = "00000000-0000-4000-8000-000000000001",
            status = StudentAssistantStatus.EXACT_MATCH,
            topic = StudentAssistantTopic.UTH_REGULATION,
            messageCode = StudentAssistantMessageCode.REGULATION_SOURCE_MATCH,
            items = emptyList(),
            parts = emptyList(),
            actions = emptyList(),
            incomplete = false,
            degraded = false,
            context = "v2.1797530000000.payload.sig",
            usedGroq = true,
            citations = listOf(citation),
            aiSummary = "1 tín chỉ tương đương 15 tiết lý thuyết (áp dụng K2021–K2025).",
            followUps = listOf("Điểm F+ có bắt buộc học lại không?"),
        )
        composeRule.setContent {
            UTHConnectTheme {
                AssistantQaScreen(
                    state = StudentAssistantUiState(
                        submittedQuestion = "1 tín chỉ bằng mấy tiết?",
                        response = response,
                        hasActiveContext = true,
                    ),
                    onAction = { action = it },
                    onBack = {},
                    onOpenItem = { _, _ -> },
                )
            }
        }

        composeRule.onNodeWithTag("student_assistant_groq_consent").assertDoesNotExist()
        composeRule.onNodeWithTag("student_assistant_ai_summary")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Điểm F+ có bắt buộc học lại không?")
            .performScrollTo()
            .assertHasClickAction()
            .performClick()
        composeRule.runOnIdle {
            assertEquals(
                StudentAssistantAction.SelectFollowUp("Điểm F+ có bắt buộc học lại không?", clearContext = false),
                action,
            )
        }
    }

    @Test
    fun tuitionClarificationDisplaysPromptInsteadOfGenericWarning() {
        val prompt = "Bạn học khóa nào và chương trình nào?"
        val response = StudentAssistantResponse(
            requestId = "00000000-0000-4000-8000-000000000001",
            status = StudentAssistantStatus.INSUFFICIENT_EVIDENCE,
            topic = StudentAssistantTopic.UTH_REGULATION,
            messageCode = StudentAssistantMessageCode.REGULATION_INSUFFICIENT_EVIDENCE,
            items = emptyList(),
            parts = emptyList(),
            actions = emptyList(),
            incomplete = false,
            degraded = false,
            context = null,
            regulationHint = StudentAssistantRegulationHint.TUITION_PRICE,
            clarificationText = prompt,
        )
        composeRule.setContent {
            UTHConnectTheme {
                AssistantQaScreen(
                    state = StudentAssistantUiState(
                        submittedQuestion = "Học phí 1 tín chỉ bao nhiêu?",
                        response = response,
                    ),
                    onAction = {},
                    onBack = {},
                    onOpenItem = { _, _ -> },
                )
            }
        }

        composeRule.onNodeWithTag("student_assistant_clarification").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(prompt).assertIsDisplayed()
        composeRule.onNodeWithTag("student_assistant_ai_summary").assertDoesNotExist()
        val warning = composeRule.activity.getString(R.string.student_assistant_credit_price_missing)
        composeRule.onNodeWithText(warning).assertDoesNotExist()
    }

    @Test
    fun mixedPartAlternativeShowsReasonAndOpensOnlyValidatedResult() {
        val item = StudentAssistantItem(
            id = "00000000-0000-4000-8000-000000000001",
            topic = StudentAssistantTopic.BOOK_SEARCH,
            title = "Nhập môn Giải tích",
            matchType = StudentAssistantMatchType.ALTERNATIVE,
            differences = listOf(StudentAssistantDifference.KEYWORDS),
            priceVnd = 120_000,
            campus = null,
            location = null,
            subject = "Giải tích",
            startAt = null,
            endAt = null,
            dealType = null,
            condition = null,
            category = null,
            registrationOpen = null,
        )
        val response = StudentAssistantResponse(
            requestId = "test-request",
            status = StudentAssistantStatus.PARTIAL,
            topic = null,
            messageCode = StudentAssistantMessageCode.SEARCH_MIXED_RESULTS,
            items = emptyList(),
            parts = listOf(
                StudentAssistantPart(
                    topic = StudentAssistantTopic.BOOK_SEARCH,
                    status = StudentAssistantStatus.ALTERNATIVES,
                    messageCode = StudentAssistantMessageCode.SEARCH_ALTERNATIVES,
                    items = listOf(item),
                    incomplete = false,
                    appliedFilters = listOf(
                        StudentAssistantAppliedFilter(
                            StudentAssistantAppliedFilterField.MAX_PRICE_VND,
                            "150000",
                        ),
                    ),
                ),
            ),
            actions = emptyList(),
            incomplete = true,
            degraded = false,
            context = null,
        )
        var openedId: String? = null
        composeRule.setContent {
            UTHConnectTheme {
                AssistantQaScreen(
                    state = StudentAssistantUiState(response = response),
                    onAction = {},
                    onBack = {},
                    onOpenItem = { topic, id -> if (topic == StudentAssistantTopic.BOOK_SEARCH) openedId = id },
                )
            }
        }

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.student_assistant_alternative))
            .assertIsDisplayed()
        composeRule.onNodeWithText(
            composeRule.activity.getString(
                R.string.student_assistant_differences,
                composeRule.activity.getString(R.string.student_assistant_diff_keywords),
            ),
        ).assertIsDisplayed()
        val locale = composeRule.activity.resources.configuration.locales[0]
        val formattedPrice = NumberFormat.getNumberInstance(locale).format(120_000) + " ₫"
        composeRule.onNodeWithText(formattedPrice, substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Giải tích", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.student_assistant_applied_filters))
            .assertIsDisplayed()
        composeRule.onNodeWithText(
            composeRule.activity.getString(
                R.string.student_assistant_filter_max_price_neutral,
                NumberFormat.getNumberInstance(locale).format(150_000),
            ),
        ).assertIsDisplayed()
        composeRule.onNodeWithText(item.title).assertHasClickAction().performClick()
        composeRule.runOnIdle { assertEquals(item.id, openedId) }
        captureQaScreenshot("mixed-alternative")
    }

    @Test
    fun newSearchClearsCurrentContext() {
        var action: StudentAssistantAction? = null
        composeRule.setContent {
            UTHConnectTheme {
                AssistantQaScreen(
                    state = StudentAssistantUiState(draftQuestion = "Find a room"),
                    onAction = { action = it },
                    onBack = {},
                    onOpenItem = { _, _ -> },
                )
            }
        }

        composeRule.onNodeWithContentDescription(
            composeRule.activity.getString(R.string.student_assistant_new_search),
        ).performClick()
        composeRule.runOnIdle { assertEquals(StudentAssistantAction.Clear, action) }
    }

    @Test
    fun oversizedFollowUpDisplaysComposerLimitErrorWhilePreservingPreviousAnswer() {
        var attemptedSubmit = false
        val event = qaEvent()
        val initial = responseState(StudentAssistantStatus.EXACT_MATCH, items = listOf(event))
        val state = mutableStateOf(
            initial.copy(
                submittedQuestion = "Sự kiện sắp tới",
                draftQuestion = "x".repeat(MAX_QUESTION_LENGTH + 1),
                failure = StudentAssistantFailure.InvalidRequest,
            ),
        )

        composeRule.setContent {
            UTHConnectTheme {
                AssistantQaScreen(
                    state = state.value,
                    onAction = { if (it == StudentAssistantAction.Submit) attemptedSubmit = true },
                    onBack = {},
                    onOpenItem = { _, _ -> },
                )
            }
        }

        val invalidLabel = composeRule.activity.getString(R.string.student_assistant_failure_invalid)
        composeRule.onNodeWithText(invalidLabel).assertIsDisplayed()
        composeRule.onNodeWithText("${MAX_QUESTION_LENGTH + 1}/$MAX_QUESTION_LENGTH").assertIsDisplayed()
        composeRule.onNodeWithTag("student_assistant_search_button").assertIsNotEnabled()
        composeRule.onNode(hasSetTextAction()).performClick().performImeAction()
        composeRule.runOnIdle { assertFalse(attemptedSubmit) }
        composeRule.onNodeWithText(event.title).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun submittingDisablesSearchAndShowsLoadingState() {
        composeRule.setContent {
            UTHConnectTheme {
                AssistantQaScreen(
                    state = StudentAssistantUiState(submittedQuestion = "Tìm trọ", isSubmitting = true),
                    onAction = {},
                    onBack = {},
                    onOpenItem = { _, _ -> },
                )
            }
        }

        composeRule.onNodeWithTag("student_assistant_search_button").assertIsNotEnabled()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.student_assistant_loading))
            .assertIsDisplayed()
    }

    @Test
    fun eventRegistrationGuidanceExplainsDetailPage() {
        val response = StudentAssistantResponse(
            requestId = "assistant-qa",
            status = StudentAssistantStatus.EXACT_MATCH,
            topic = StudentAssistantTopic.ASSISTANT_HELP,
            messageCode = StudentAssistantMessageCode.EVENT_DETAILS_REQUIRED,
            items = emptyList(),
            parts = emptyList(),
            actions = emptyList(),
            incomplete = false,
            degraded = false,
            context = null,
        )
        composeRule.setContent {
            UTHConnectTheme {
                AssistantQaScreen(StudentAssistantUiState(response = response), {}, {}, { _, _ -> })
            }
        }

        composeRule.onNodeWithText(
            composeRule.activity.getString(R.string.student_assistant_status_event_details),
        ).assertIsDisplayed()
        captureQaScreenshot("event-details-guidance")
    }

    @Test
    fun booksResultOpensTheSelectedBookThroughProductionNavigation() {
        composeRule.setContent {
            val navController = rememberNavController()
            NavHost(navController, startDestination = StudentAssistantDestination) {
                composable<StudentAssistantDestination> {
                    Button(onClick = {
                        navController.navigateToStudentAssistantItem(StudentAssistantTopic.BOOK_SEARCH, "qa-id")
                    }) { Text("Open QA book") }
                }
                composable<com.giathinh.uthconnect.presentation.books.navigation.BookDetailDestination> { entry ->
                    val listingId = entry
                        .toRoute<com.giathinh.uthconnect.presentation.books.navigation.BookDetailDestination>()
                        .listingId
                    Text("Book $listingId")
                }
            }
        }

        composeRule.onNodeWithText("Open QA book").performClick()
        composeRule.onNodeWithText("Book qa-id").assertIsDisplayed()
    }

    @Test
    fun assistantScreenSurvivesRotationAndActivityRecreation() {
        composeRule.setContent {
            UTHConnectTheme {
                AssistantQaScreen(StudentAssistantUiState(), {}, {}, { _, _ -> })
            }
        }
        composeRule.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        composeRule.waitUntil(5_000) {
            composeRule.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(
            composeRule.activity.getString(R.string.student_assistant_title),
        ).assertIsDisplayed()
        captureQaScreenshot("rotation-landscape")
        composeRule.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        composeRule.waitUntil(5_000) {
            composeRule.activity.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
        }
        composeRule.activityRule.scenario.recreate()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(
            composeRule.activity.getString(R.string.student_assistant_title),
        ).assertIsDisplayed()
        captureQaScreenshot("rotation-portrait-recreated")
    }

    @Test
    fun capturesAssistantQaStatesWithoutUsingRealAppData() {
        val screenState = mutableStateOf(StudentAssistantUiState())
        val darkTheme = mutableStateOf(false)
        val fontScale = mutableStateOf(1f)
        val qaItem = StudentAssistantItem(
            id = "00000000-0000-4000-8000-000000000003",
            topic = StudentAssistantTopic.BOOK_SEARCH,
            title = "UTH QA textbook with a long title that should wrap at larger font sizes",
            matchType = StudentAssistantMatchType.ALTERNATIVE,
            differences = listOf(StudentAssistantDifference.KEYWORDS),
            priceVnd = 120_000,
            campus = null,
            location = null,
            subject = "Calculus",
            startAt = null,
            endAt = null,
            dealType = null,
            condition = null,
            category = null,
            registrationOpen = null,
        )
        val qaExactItem = qaItem.copy(
            id = "00000000-0000-4000-8000-000000000004",
            matchType = StudentAssistantMatchType.EXACT_MATCH,
            differences = emptyList(),
        )
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, density.fontScale * fontScale.value),
            ) {
                UTHConnectTheme(darkTheme = darkTheme.value, dynamicColor = false) {
                    AssistantQaScreen(screenState.value, {}, {}, { _, _ -> })
                }
            }
        }
        val cases = listOf(
            Triple("empty", StudentAssistantUiState(), null),
            Triple(
                "loading",
                StudentAssistantUiState(submittedQuestion = "Tìm trọ", isSubmitting = true),
                R.string.student_assistant_loading,
            ),
            Triple(
                "error",
                StudentAssistantUiState(failure = StudentAssistantFailure.Network),
                R.string.student_assistant_failure_network,
            ),
            Triple(
                "out-of-scope",
                responseState(StudentAssistantStatus.OUT_OF_SCOPE),
                R.string.student_assistant_status_scope,
            ),
            Triple(
                "blocked",
                responseState(StudentAssistantStatus.BLOCKED),
                R.string.student_assistant_status_blocked,
            ),
            Triple(
                "clarification",
                responseState(StudentAssistantStatus.NEEDS_CLARIFICATION),
                R.string.student_assistant_status_clarify,
            ),
            Triple(
                "fallback",
                responseState(StudentAssistantStatus.EXACT_MATCH, degraded = true, items = listOf(qaExactItem)),
                R.string.student_assistant_degraded,
            ),
            Triple(
                "alternatives",
                responseState(StudentAssistantStatus.ALTERNATIVES, items = listOf(qaItem)),
                R.string.student_assistant_status_alternatives,
            ),
        )

        cases.forEach { (name, state, expectedLabel) ->
            screenState.value = state
            composeRule.waitForIdle()
            expectedLabel?.let { label ->
                composeRule.onNodeWithText(composeRule.activity.getString(label)).assertIsDisplayed()
            }
            captureQaScreenshot(name)
        }

        screenState.value = responseState(StudentAssistantStatus.NO_MATCH)
        darkTheme.value = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.student_assistant_status_empty))
            .assertIsDisplayed()
        captureQaScreenshot("dark")

        darkTheme.value = false
        fontScale.value = 2f
        screenState.value = responseState(StudentAssistantStatus.EXACT_MATCH, degraded = true, items = listOf(qaExactItem))
        composeRule.waitForIdle()
        composeRule.onNodeWithText(qaExactItem.title).assertIsDisplayed()
        captureQaScreenshot("large-font")
        val formattedPrice = NumberFormat.getNumberInstance(
            composeRule.activity.resources.configuration.locales[0],
        ).format(120_000) + " ₫"
        composeRule.onNodeWithText(formattedPrice, substring = true).performScrollTo().assertIsDisplayed()
        captureQaScreenshot("large-font-price")
    }

    @Test
    fun capturesVietnameseAndEnglishAndValidatesResultNavigation() {
        val state = mutableStateOf(StudentAssistantUiState())
        val localeConfiguration = mutableStateOf<Configuration?>(null)
        val localeContext = mutableStateOf<Context?>(null)
        var destination: Pair<StudentAssistantTopic, String>? = null
        composeRule.setContent {
            val baseContext = LocalContext.current
            val baseConfiguration = LocalConfiguration.current
            CompositionLocalProvider(
                LocalContext provides (localeContext.value ?: baseContext),
                LocalConfiguration provides (localeConfiguration.value ?: baseConfiguration),
            ) {
                UTHConnectTheme(dynamicColor = false) {
                    AssistantQaScreen(
                        state.value,
                        {},
                        {},
                        { topic, id -> destination = topic to id },
                    )
                }
            }
        }
        val locales = listOf(Locale.forLanguageTag("vi") to "vi", Locale.ENGLISH to "en")
        locales.forEach { (locale, name) ->
            val config = Configuration(composeRule.activity.resources.configuration).apply { setLocale(locale) }
            val localizedContext = composeRule.activity.createConfigurationContext(config)
            localeConfiguration.value = config
            localeContext.value = localizedContext
            state.value = StudentAssistantUiState()
            composeRule.waitForIdle()
            composeRule.onNodeWithText(localizedContext.getString(R.string.student_assistant_scope))
                .assertIsDisplayed()
            captureQaScreenshot(name)

            val event = qaEvent()
            val events = listOf(event, event.copy(id = "another-event", title = "Another QA event"))
            state.value = responseState(StudentAssistantStatus.EXACT_MATCH, items = events)
            val expectedSummary = if (name == "vi") "Đang hiển thị 2 sự kiện." else "Showing 2 events."
            composeRule.onNodeWithText(expectedSummary).assertIsDisplayed()
        }

        val item = qaEvent().copy(registrationOpen = true)
        val navigationItems = listOf(
            item.copy(
                id = "00000000-0000-4000-8000-000000000005",
                topic = StudentAssistantTopic.HOUSING_SEARCH,
                title = "UTH QA housing",
                priceVnd = 1_500_000,
                campus = StudentAssistantCampus.CS2_THU_DUC,
                location = "Thủ Đức",
                registrationOpen = null,
            ),
            item,
            item.copy(
                id = "00000000-0000-4000-8000-000000000006",
                topic = StudentAssistantTopic.BOOK_SEARCH,
                title = "UTH QA book",
                priceVnd = 120_000,
                subject = "Calculus",
                dealType = StudentAssistantDealType.SALE,
                condition = StudentAssistantCondition.GOOD,
                category = "Textbook",
                registrationOpen = null,
            ),
        )
        navigationItems.forEach { navigationItem ->
            state.value = responseState(StudentAssistantStatus.EXACT_MATCH, items = listOf(navigationItem))
            composeRule.waitForIdle()
            composeRule.onNodeWithText(navigationItem.title).performClick()
            composeRule.runOnIdle {
                assertEquals(navigationItem.topic to navigationItem.id, destination)
            }
            val registrationLabel = requireNotNull(localeContext.value)
                .getString(R.string.student_assistant_registration_open)
            if (navigationItem.topic == StudentAssistantTopic.EVENT_SEARCH) {
                composeRule.onNodeWithText(registrationLabel).assertIsDisplayed()
            } else {
                composeRule.onNodeWithText(registrationLabel).assertDoesNotExist()
            }
            captureQaScreenshot("navigation-${navigationItem.topic.name.lowercase(Locale.ROOT)}")
        }
    }

    private fun qaEvent() = StudentAssistantItem(
        id = "00000000-0000-4000-8000-000000000002",
        topic = StudentAssistantTopic.EVENT_SEARCH,
        title = "UTH QA event",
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

    private fun responseState(
        status: StudentAssistantStatus,
        degraded: Boolean = false,
        items: List<StudentAssistantItem> = emptyList(),
        messageCode: StudentAssistantMessageCode = StudentAssistantMessageCode.SEARCH_MATCHES,
    ) = StudentAssistantUiState(
        response = StudentAssistantResponse(
            requestId = "assistant-qa",
            status = status,
            topic = null,
            messageCode = messageCode,
            items = items,
            parts = emptyList(),
            actions = emptyList(),
            incomplete = false,
            degraded = degraded,
            context = null,
        ),
    )

    private fun captureQaScreenshot(name: String) {
        val targetContext: Context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = requireNotNull(targetContext.getExternalFilesDir("assistantqa-screenshots"))
        assertTrue("QA screenshot directory must be available", directory.mkdirs() || directory.isDirectory)
        val bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()
        File(directory, "$name.png").outputStream().use {
            assertTrue("QA screenshot must be written", bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Composable
    private fun AssistantQaScreen(
        state: StudentAssistantUiState,
        onAction: (StudentAssistantAction) -> Unit,
        onBack: () -> Unit,
        onOpenItem: (StudentAssistantTopic, String) -> Unit,
        onOpenSource: (String) -> Unit = {},
    ) {
        Surface(color = MaterialTheme.colorScheme.background) {
            StudentAssistantScreen(
                state = state,
                onAction = onAction,
                onBack = onBack,
                onOpenItem = onOpenItem,
                onOpenSource = onOpenSource,
            )
        }
    }
}

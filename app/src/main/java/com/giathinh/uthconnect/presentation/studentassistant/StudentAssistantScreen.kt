package com.giathinh.uthconnect.presentation.studentassistant

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthBrandTopBar
import com.giathinh.uthconnect.core.designsystem.component.UthSegmentedListItem
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.component.uthCardShadow
import com.giathinh.uthconnect.core.designsystem.component.uthInputFieldColors
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.core.designsystem.theme.tabular
import com.giathinh.uthconnect.domain.model.StudentAssistantFailure
import com.giathinh.uthconnect.domain.model.StudentAssistantMessageCode
import com.giathinh.uthconnect.domain.model.StudentAssistantResponse
import com.giathinh.uthconnect.domain.model.StudentAssistantTopic
import java.util.Locale

@Composable
fun StudentAssistantScreen(
    state: StudentAssistantUiState,
    onAction: (StudentAssistantAction) -> Unit,
    onBack: () -> Unit,
    onOpenItem: (StudentAssistantTopic, String) -> Unit,
    onOpenSource: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val hasConversationFailure = state.failure != null && state.failure != StudentAssistantFailure.InvalidRequest
    val hasActiveConversation = state.history.isNotEmpty() ||
        state.submittedQuestion != null ||
        state.response != null ||
        hasConversationFailure

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
            .navigationBarsPadding(),
    ) {
        UthBrandTopBar(
            title = stringResource(R.string.student_assistant_title),
            subtitle = stringResource(R.string.student_assistant_scope),
            onNavigateBack = onBack,
            leadingBrand = { AssistantAvatarBadge(size = UthDimens.Size.Avatar) },
            trailingAction = {
                IconButton(
                    onClick = { onAction(StudentAssistantAction.Clear) },
                    enabled = !state.isSubmitting,
                    modifier = Modifier.size(UthDimens.Size.MinTouchTarget),
                ) {
                    Surface(
                        modifier = Modifier.size(UthDimens.Size.HeaderAction),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.onPrimary.copy(
                            alpha = UthDimens.Opacity.HeaderActionFill,
                        ),
                        border = BorderStroke(
                            width = UthDimens.Size.Stroke,
                            color = MaterialTheme.colorScheme.onPrimary.copy(
                                alpha = UthDimens.Opacity.HeaderActionBorder,
                            ),
                        ),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = stringResource(R.string.student_assistant_new_search),
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(UthDimens.Size.IconInline),
                            )
                        }
                    }
                }
            },
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Lg),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
        ) {
            if (!hasActiveConversation) {
                AssistantWelcomeContent(
                    onSelectSuggestion = { promptRes ->
                        onAction(StudentAssistantAction.QuestionChanged(context.getString(promptRes)))
                    },
                )
            } else {
                AssistantConversationContent(
                    state = state,
                    locale = context.resources.configuration.locales[0],
                    onAction = onAction,
                    onOpenItem = onOpenItem,
                    onOpenSource = onOpenSource,
                )
            }
            Spacer(Modifier.height(UthDimens.Spacing.Sm))
        }

        if (state.hasActiveContext) {
            AssistantActiveContextBar(
                isSubmitting = state.isSubmitting,
                onDismissContext = { onAction(StudentAssistantAction.DismissContext) },
            )
        }

        AssistantComposerBar(
            question = state.draftQuestion,
            groqConsent = state.groqConsent,
            isSubmitting = state.isSubmitting,
            isInvalidQuestion = state.failure == StudentAssistantFailure.InvalidRequest,
            onQuestionChange = { onAction(StudentAssistantAction.QuestionChanged(it)) },
            onGroqConsentChange = { onAction(StudentAssistantAction.GroqConsentChanged(it)) },
            onSubmit = {
                focusManager.clearFocus()
                onAction(StudentAssistantAction.Submit)
            },
        )
    }
}

@Immutable
private data class AssistantSuggestionPrompt(
    @param:DrawableRes val iconRes: Int,
    @param:StringRes val promptRes: Int,
)

private val DefaultSuggestions = listOf(
    AssistantSuggestionPrompt(
        iconRes = R.drawable.ic_utilities_housing,
        promptRes = R.string.student_assistant_suggestion_housing,
    ),
    AssistantSuggestionPrompt(
        iconRes = R.drawable.ic_utilities_events,
        promptRes = R.string.student_assistant_suggestion_event,
    ),
    AssistantSuggestionPrompt(
        iconRes = R.drawable.ic_utilities_books,
        promptRes = R.string.student_assistant_suggestion_book,
    ),
)

@Composable
private fun AssistantWelcomeContent(
    onSelectSuggestion: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = UthDimens.Spacing.Sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
    ) {
        AssistantAvatarBadge(
            size = UthDimens.Size.AssistantWelcomeAvatar,
            elevated = true,
        )
        Text(
            text = stringResource(R.string.student_assistant_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(UthDimens.Size.Stroke, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Row(
                modifier = Modifier.padding(UthDimens.Spacing.Md),
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(UthDimens.Size.IconInline),
                )
                Text(
                    text = stringResource(R.string.student_assistant_privacy),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    Spacer(Modifier.height(UthDimens.Spacing.Xs))

    Text(
        text = stringResource(R.string.student_assistant_suggestions_title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.semantics { heading() },
    )

    Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xxs)) {
        DefaultSuggestions.forEachIndexed { index, suggestion ->
            UthSegmentedListItem(
                index = index,
                count = DefaultSuggestions.size,
                onClick = { onSelectSuggestion(suggestion.promptRes) },
                leadingContent = {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(UthDimens.Size.UtilityServiceIconContainer)
                            .background(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = UthDimens.Radius.UtilityIconShape,
                            ),
                    ) {
                        Icon(
                            painter = painterResource(suggestion.iconRes),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(UthDimens.Size.Icon),
                        )
                    }
                },
                headlineContent = {
                    Text(
                        text = stringResource(suggestion.promptRes),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                },
                trailingContent = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            )
        }
    }
}

@Composable
private fun AssistantConversationContent(
    state: StudentAssistantUiState,
    locale: Locale,
    onAction: (StudentAssistantAction) -> Unit,
    onOpenItem: (StudentAssistantTopic, String) -> Unit,
    onOpenSource: (String) -> Unit,
) {
    state.history.forEach { turn ->
        UserMessageBubble(question = turn.question)
        AssistantResponseSection(
            response = turn.response,
            locale = locale,
            isSubmitting = state.isSubmitting,
            isInteractiveTurn = false,
            onClear = {},
            onSelectRefinement = { _, _ -> },
            onOpenItem = onOpenItem,
            onOpenSource = onOpenSource,
        )
    }
    state.submittedQuestion?.let { UserMessageBubble(question = it) }
    if (state.isSubmitting) {
        AssistantLoadingBubble()
    }
    state.failure?.takeUnless { it == StudentAssistantFailure.InvalidRequest }?.let { failure ->
        AssistantErrorBubble(
            failure = failure,
            onRetry = { onAction(StudentAssistantAction.Retry) },
        )
    }
    state.response?.let { response ->
        AssistantResponseSection(
            response = response,
            locale = locale,
            isSubmitting = state.isSubmitting,
            isInteractiveTurn = true,
            onClear = { onAction(StudentAssistantAction.Clear) },
            onSelectRefinement = { prompt, clearContext ->
                onAction(StudentAssistantAction.SelectFollowUp(prompt, clearContext))
            },
            onOpenItem = onOpenItem,
            onOpenSource = onOpenSource,
        )
    }
}

@Composable
private fun UserMessageBubble(question: String) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
    ) {
        Text(
            text = stringResource(R.string.student_assistant_user_label),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(
            modifier = Modifier.fillMaxWidth(UthDimens.Layout.ChatBubbleMaxWidthFraction),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Surface(
                shape = UthDimens.Radius.ChatUserBubbleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Text(
                    text = question,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(
                        horizontal = UthDimens.Spacing.Lg,
                        vertical = UthDimens.Spacing.Md,
                    ),
                )
            }
        }
    }
}

@Composable
private fun AssistantAvatarBadge(
    size: Dp = UthDimens.Size.AssistantAvatarSmall,
    elevated: Boolean = false,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .then(if (elevated) Modifier.uthCardShadow(CircleShape) else Modifier)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface, CircleShape),
    ) {
        Image(
            painter = painterResource(R.drawable.ic_uth_assistant_mascot),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(UthDimens.Spacing.Xxs),
        )
    }
}

private const val TYPING_DOT_COUNT = 3
private const val TYPING_DOT_MIN_ALPHA = 0.42f
private const val TYPING_DOT_PEAK_ALPHA = 1.0f
private const val TYPING_DOT_PEAK_MS = 225
private const val TYPING_DOT_SETTLE_MS = 450

@Composable
private fun AssistantLoadingBubble() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AssistantAvatarBadge()
        Surface(
            modifier = Modifier.uthCardShadow(UthDimens.Radius.ChatAssistantBubbleShape),
            shape = UthDimens.Radius.ChatAssistantBubbleShape,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Row(
                modifier = Modifier.padding(
                    horizontal = UthDimens.Spacing.Lg,
                    vertical = UthDimens.Spacing.Md,
                ),
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TypingDotsIndicator()
                Text(
                    text = stringResource(R.string.student_assistant_loading),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TypingDotsIndicator() {
    val transition = rememberInfiniteTransition(label = "assistant_typing_dots")
    val bouncePx = with(LocalDensity.current) { UthDimens.Spacing.Xs.toPx() }
    val dotColor = MaterialTheme.colorScheme.primary

    Row(
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(TYPING_DOT_COUNT) { index ->
            val progress = transition.animateFloat(
                initialValue = 0f,
                targetValue = 0f,
                animationSpec = infiniteRepeatable(
                    animation = keyframes {
                        durationMillis = UthDimens.Motion.TypingDotCycleMillis
                        0f at 0 using FastOutSlowInEasing
                        1f at TYPING_DOT_PEAK_MS using FastOutSlowInEasing
                        0f at TYPING_DOT_SETTLE_MS using FastOutSlowInEasing
                        0f at UthDimens.Motion.TypingDotCycleMillis
                    },
                    repeatMode = RepeatMode.Restart,
                    initialStartOffset = StartOffset(index * UthDimens.Motion.TypingDotStaggerMillis),
                ),
                label = "typing_dot_$index",
            )
            Box(
                modifier = Modifier
                    .size(UthDimens.Size.IndicatorDot)
                    .graphicsLayer {
                        translationY = -bouncePx * progress.value
                        alpha = TYPING_DOT_MIN_ALPHA + (TYPING_DOT_PEAK_ALPHA - TYPING_DOT_MIN_ALPHA) * progress.value
                    }
                    .clip(CircleShape)
                    .background(dotColor),
            )
        }
    }
}

@Composable
private fun AssistantErrorBubble(
    failure: StudentAssistantFailure,
    onRetry: () -> Unit,
) {
    val ext = UthTheme.extendedColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        verticalAlignment = Alignment.Top,
    ) {
        AssistantAvatarBadge()
        Surface(
            modifier = Modifier.weight(1f),
            shape = UthDimens.Radius.ChatAssistantBubbleShape,
            color = ext.dangerContainer,
            contentColor = ext.onDangerContainer,
        ) {
            Column(
                modifier = Modifier.padding(UthDimens.Spacing.Lg),
                verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = ext.onDangerContainer,
                        modifier = Modifier.size(UthDimens.Size.IconInline),
                    )
                    Text(
                        text = stringResource(failureLabel(failure)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ext.onDangerContainer,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (failure.isRetryable) {
                    TextButton(
                        onClick = onRetry,
                        modifier = Modifier.heightIn(min = UthDimens.Size.MinTouchTarget),
                    ) {
                        Text(stringResource(R.string.common_retry))
                    }
                }
            }
        }
    }
}

@Composable
private fun AssistantResponseSection(
    response: StudentAssistantResponse,
    locale: Locale,
    isSubmitting: Boolean,
    isInteractiveTurn: Boolean,
    onClear: () -> Unit,
    onSelectRefinement: (String, Boolean) -> Unit,
    onOpenItem: (StudentAssistantTopic, String) -> Unit,
    onOpenSource: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AssistantAvatarBadge()
        Text(
            text = stringResource(R.string.student_assistant_assistant_label),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        if (response.usedGroq) {
            UthStatusBadge(
                text = stringResource(R.string.student_assistant_source_groq),
                tone = BadgeTone.Accent,
                icon = null,
            )
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .uthCardShadow(UthDimens.Radius.ChatAssistantBubbleShape)
            .then(if (isInteractiveTurn) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier),
        shape = UthDimens.Radius.ChatAssistantBubbleShape,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier.padding(UthDimens.Spacing.Lg),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            Text(
                text = stringResource(statusLabel(response.status, response.messageCode)),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            val eventCount = response.displayedEventCount()
            if (eventCount > 0) {
                Text(
                    text = pluralStringResource(R.plurals.student_assistant_events_displayed, eventCount, eventCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            smartResponseSummary(response)?.let { summary ->
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            val topCitations = response.citations.takeIf { response.parts.isEmpty() }.orEmpty()
            topCitations.forEach { citation ->
                AssistantCitationContent(
                    citation = citation,
                    locale = locale,
                    onOpenSource = onOpenSource,
                )
            }
            if (response.degraded && response.topic != StudentAssistantTopic.UTH_REGULATION) {
                Text(
                    text = stringResource(R.string.student_assistant_degraded),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    response.parts.forEach { part ->
        Text(
            text = stringResource(statusLabel(part.status, part.messageCode)),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        AppliedFilters(part.appliedFilters, part.topic)
        val showPartCitations = part.topic == StudentAssistantTopic.UTH_REGULATION &&
            part.messageCode == StudentAssistantMessageCode.REGULATION_SOURCE_MATCH
        if (showPartCitations) {
            response.citations.forEach { citation ->
                AssistantCitationContent(
                    citation = citation,
                    locale = locale,
                    onOpenSource = onOpenSource,
                )
            }
        }
        part.items.forEach { item ->
            AssistantResultCard(item = item, locale = locale, onOpenItem = onOpenItem)
        }
    }
    if (response.parts.isEmpty()) {
        response.topic?.let { AppliedFilters(response.appliedFilters, it) }
        response.items.forEach { item ->
            AssistantResultCard(item = item, locale = locale, onOpenItem = onOpenItem)
        }
    }

    if (isInteractiveTurn) {
        val refinements = response.refinementSpecs()
        AssistantRefinementChips(
            specs = refinements,
            locale = locale,
            isSubmitting = isSubmitting,
            onSelect = onSelectRefinement,
        )
        val hasEmptyResults = response.items.isEmpty() && response.parts.all { it.items.isEmpty() }
        if (response.actions.isNotEmpty() && hasEmptyResults) {
            TextButton(
                onClick = onClear,
                modifier = Modifier.heightIn(min = UthDimens.Size.MinTouchTarget),
            ) {
                Text(stringResource(R.string.student_assistant_change_filters))
            }
        }
    }
}

@Composable
private fun AssistantComposerBar(
    question: String,
    groqConsent: Boolean,
    isSubmitting: Boolean,
    isInvalidQuestion: Boolean,
    onQuestionChange: (String) -> Unit,
    onGroqConsentChange: (Boolean) -> Unit,
    onSubmit: () -> Unit,
) {
    val trimmedLength = question.trim().length
    val canSubmit = !isSubmitting && trimmedLength in 1..MAX_QUESTION_LENGTH
    val showInvalidError = trimmedLength > MAX_QUESTION_LENGTH || isInvalidQuestion
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = UthDimens.Spacing.Lg,
                        end = UthDimens.Spacing.Lg,
                        top = UthDimens.Spacing.Sm,
                        bottom = UthDimens.Spacing.Xl,
                    ),
                verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = UthDimens.Size.MinTouchTarget)
                        .toggleable(
                            value = groqConsent,
                            role = Role.Checkbox,
                            enabled = !isSubmitting,
                            onValueChange = onGroqConsentChange,
                        )
                        .testTag("student_assistant_groq_consent"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
                ) {
                    Checkbox(checked = groqConsent, onCheckedChange = null)
                    Text(
                        text = stringResource(R.string.student_assistant_groq_consent),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    OutlinedTextField(
                        value = question,
                        onValueChange = onQuestionChange,
                        modifier = Modifier.weight(1f),
                        isError = showInvalidError,
                        shape = UthDimens.Radius.ChatComposerInputShape,
                        colors = uthInputFieldColors(),
                        placeholder = {
                            Text(
                                text = stringResource(R.string.student_assistant_question_label),
                                color = UthTheme.extendedColors.textTertiary,
                            )
                        },
                        minLines = 1,
                        maxLines = 4,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Search,
                        ),
                        keyboardActions = KeyboardActions(onSearch = {
                            if (canSubmit) onSubmit()
                        }),
                    )
                    FilledIconButton(
                        onClick = onSubmit,
                        enabled = canSubmit,
                        shape = UthDimens.Radius.ChatComposerInputShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        modifier = Modifier
                            .size(UthDimens.Size.AssistantSendButton)
                            .testTag("student_assistant_search_button"),
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(UthDimens.Size.ProgressInline),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                strokeWidth = UthDimens.Size.ProgressInlineStroke,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = stringResource(R.string.student_assistant_search),
                                modifier = Modifier.size(UthDimens.Size.IconInline),
                            )
                        }
                    }
                }
                if (showInvalidError) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.student_assistant_failure_invalid),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .weight(1f)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                        )
                        if (trimmedLength > 0) {
                            Text(
                                text = "$trimmedLength/$MAX_QUESTION_LENGTH",
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }
}

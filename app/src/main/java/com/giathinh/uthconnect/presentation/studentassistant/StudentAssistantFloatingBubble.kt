package com.giathinh.uthconnect.presentation.studentassistant

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val BUBBLE_DEFAULT_SCALE = 1.0f
private const val BUBBLE_PRESSED_SCALE = 0.92f
private const val BUBBLE_HALF_FACTOR = 0.5f
private const val HORIZONTAL_MARGINS_COUNT = 2f

/**
 * Bong bóng nổi tròn duy nhất để mở **UTH Buddy** từ các tab chính.
 *
 * Neo gốc bằng `Alignment.BottomEnd` ngay góc phải phía trên thanh điều hướng đáy (offset 0,0),
 * hỗ trợ kéo thả tự do trong vùng an toàn và tự hút mượt về cạnh trái/phải gần nhất khi thả tay.
 */
@Composable
fun StudentAssistantFloatingBubble(
    onClick: () -> Unit,
    bottomClearance: Dp,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val ext = UthTheme.extendedColors
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) BUBBLE_PRESSED_SCALE else BUBBLE_DEFAULT_SCALE,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "assistant_bubble_scale",
    )

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomPadding = bottomClearance + UthDimens.Spacing.Md
    val bubbleSizePx = with(density) { UthDimens.Size.AssistantBubble.toPx() }
    val marginPx = with(density) { UthDimens.Spacing.Lg.toPx() }
    val topBoundPx = with(density) { (statusBarTop + UthDimens.Spacing.Lg).toPx() }
    val bottomBoundPx = with(density) { bottomPadding.toPx() }

    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    val dragOffsetX = remember { Animatable(0f) }
    val dragOffsetY = remember { Animatable(0f) }

    val maxLeftShift = (containerSize.width - bubbleSizePx - marginPx * HORIZONTAL_MARGINS_COUNT).coerceAtLeast(0f)
    val maxUpShift = (containerSize.height - bubbleSizePx - topBoundPx - bottomBoundPx).coerceAtLeast(0f)

    LaunchedEffect(maxLeftShift, maxUpShift) {
        if (containerSize.width <= 0 || containerSize.height <= 0) return@LaunchedEffect
        val snappedX = if (dragOffsetX.value < -maxLeftShift * BUBBLE_HALF_FACTOR) -maxLeftShift else 0f
        dragOffsetX.snapTo(snappedX)
        dragOffsetY.snapTo(dragOffsetY.value.coerceIn(-maxUpShift, 0f))
    }

    val shadowColor = if (ext.isLight) {
        ext.brandInk.copy(alpha = UthDimens.Opacity.GlassShadowLight)
    } else {
        Color.Black.copy(alpha = UthDimens.Opacity.GlassShadowDark)
    }
    val bubbleLabel = stringResource(R.string.student_assistant_title)

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = UthDimens.Spacing.Lg, bottom = bottomPadding)
                .offset { IntOffset(dragOffsetX.value.roundToInt(), dragOffsetY.value.roundToInt()) }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .size(UthDimens.Size.AssistantBubble)
                .shadow(
                    elevation = UthDimens.Elevation.QrFab,
                    shape = CircleShape,
                    ambientColor = shadowColor,
                    spotColor = shadowColor,
                )
                .clip(CircleShape)
                .background(color = MaterialTheme.colorScheme.surface, shape = CircleShape)
                .border(
                    width = UthDimens.Size.StrokeFocused,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = CircleShape,
                )
                .pointerInput(maxLeftShift, maxUpShift) {
                    detectDragGestures(
                        onDragEnd = {
                            val targetX = if (dragOffsetX.value < -maxLeftShift * BUBBLE_HALF_FACTOR) {
                                -maxLeftShift
                            } else {
                                0f
                            }
                            scope.launch {
                                dragOffsetX.animateTo(
                                    targetValue = targetX,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                )
                            }
                        },
                        onDragCancel = {
                            val targetX = if (dragOffsetX.value < -maxLeftShift * BUBBLE_HALF_FACTOR) {
                                -maxLeftShift
                            } else {
                                0f
                            }
                            scope.launch { dragOffsetX.animateTo(targetX) }
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            scope.launch {
                                dragOffsetX.snapTo((dragOffsetX.value + dragAmount.x).coerceIn(-maxLeftShift, 0f))
                                dragOffsetY.snapTo((dragOffsetY.value + dragAmount.y).coerceIn(-maxUpShift, 0f))
                            }
                        },
                    )
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true, color = MaterialTheme.colorScheme.primary),
                    role = Role.Button,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick()
                    },
                )
                .semantics { contentDescription = bubbleLabel }
                .testTag("student_assistant_floating_bubble"),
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
}

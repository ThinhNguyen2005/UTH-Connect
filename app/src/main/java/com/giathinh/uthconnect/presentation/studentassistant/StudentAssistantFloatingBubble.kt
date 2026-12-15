package com.giathinh.uthconnect.presentation.studentassistant

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import kotlin.math.roundToInt

private const val BUBBLE_DEFAULT_SCALE = 1.0f
private const val BUBBLE_PRESSED_SCALE = 0.92f
private val BubblePlacementSaver = listSaver<AssistantBubblePlacement, Any>(
    save = { listOf(it.dockOnLeft, it.heightFraction) },
    restore = { AssistantBubblePlacement(dockOnLeft = it[0] as Boolean, heightFraction = it[1] as Float) },
)

@Composable
internal fun rememberAssistantBubblePlacement(): MutableState<AssistantBubblePlacement> {
    return rememberSaveable(stateSaver = BubblePlacementSaver) {
        mutableStateOf(AssistantBubblePlacement())
    }
}

/**
 * Bong bóng nổi tròn duy nhất để mở **UTH Buddy** từ các tab chính.
 *
 * Placement belongs to the signed-in shell, which may temporarily hide this bubble.
 * Pixel offsets and drag state are local to the current safe area.
 */
@Composable
internal fun StudentAssistantFloatingBubble(
    placement: AssistantBubblePlacement,
    onPlacementChange: (AssistantBubblePlacement) -> Unit,
    onClick: () -> Unit,
    bottomClearance: Dp,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val ext = UthTheme.extendedColors
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) BUBBLE_PRESSED_SCALE else BUBBLE_DEFAULT_SCALE,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "assistant_bubble_scale",
    )

    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val direction = LocalLayoutDirection.current
    val margin = UthDimens.Spacing.Lg
    val bubbleSize = UthDimens.Size.AssistantBubble

    val shadowColor = if (ext.isLight) {
        ext.brandInk.copy(alpha = UthDimens.Opacity.GlassShadowLight)
    } else {
        Color.Black.copy(alpha = UthDimens.Opacity.GlassShadowDark)
    }
    val bubbleLabel = stringResource(R.string.student_assistant_title)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .absolutePadding(
                left = insets.calculateLeftPadding(direction) + margin,
                top = insets.calculateTopPadding() + margin,
                right = insets.calculateRightPadding(direction) + margin,
                bottom = maxOf(bottomClearance, insets.calculateBottomPadding()) + UthDimens.Spacing.Md,
            ),
    ) {
        val width = with(density) { (maxWidth - bubbleSize).coerceAtLeast(0.dp).toPx() }
        val height = with(density) { (maxHeight - bubbleSize).coerceAtLeast(0.dp).toPx() }
        val area = AssistantBubbleArea(width, height)
        val currentPlacement by rememberUpdatedState(placement)
        val commitPlacement by rememberUpdatedState(onPlacementChange)
        var dragPosition by remember(area) { mutableStateOf<Offset?>(null) }
        val x by animateFloatAsState(
            targetValue = dragPosition?.x ?: area.xFor(placement),
            animationSpec = if (dragPosition != null) snap() else spring(stiffness = Spring.StiffnessMedium),
            label = "assistant_bubble_dock",
        )

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(AbsoluteAlignment.TopLeft)
                .absoluteOffset {
                    IntOffset(
                        (dragPosition?.x ?: x).coerceIn(0f, width).roundToInt(),
                        (dragPosition?.y ?: area.yFor(placement)).roundToInt(),
                    )
                }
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
                .pointerInput(area) {
                    detectDragGestures(
                        onDragStart = {
                            dragPosition = Offset(x.coerceIn(0f, width), area.yFor(currentPlacement))
                        },
                        onDragEnd = {
                            dragPosition?.let { position ->
                                commitPlacement(area.dock(position.x, position.y, currentPlacement))
                            }
                            dragPosition = null
                        },
                        onDragCancel = { dragPosition = null },
                        onDrag = { change, amount ->
                            change.consume()
                            dragPosition = dragPosition?.let {
                                Offset((it.x + amount.x).coerceIn(0f, width), (it.y + amount.y).coerceIn(0f, height))
                            }
                        },
                    )
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true, color = MaterialTheme.colorScheme.primary),
                    role = Role.Button,
                    onClick = onClick,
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

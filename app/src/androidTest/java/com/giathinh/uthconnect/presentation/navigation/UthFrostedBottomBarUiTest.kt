package com.giathinh.uthconnect.presentation.navigation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.giathinh.uthconnect.core.designsystem.theme.UTHConnectTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class UthFrostedBottomBarUiTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun standardDockKeepsLabelsAlignedAndRoutesClicks() {
        val selections = mutableListOf<UthDestination>()
        showDock(fontScale = 1f, selections = selections)

        val sideTabs = listOf(UthDestination.HOME, UthDestination.REELS, UthDestination.UTILITIES, UthDestination.PROFILE)
        val labels = sideTabs.map { rule.onNodeWithText(label(it)) }
        labels.forEach { it.assertIsDisplayed().assertHasClickAction() }
        rule.onNodeWithText(label(UthDestination.HOME)).assertIsSelected()

        val bounds = sideTabs.map { destination ->
            rule.onNodeWithText(label(destination), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        }
        val centers = bounds.map { (it.left + it.right) / 2f }
        assertTrue(centers.zipWithNext().all { (left, right) -> left < right })
        val qr = rule.onNodeWithText(label(UthDestination.SCANNER))
            .assertIsDisplayed().assertHasClickAction()
        val qrBounds = rule.onNodeWithText(label(UthDestination.SCANNER), useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val qrCenter = (qrBounds.left + qrBounds.right) / 2f
        assertTrue(qrCenter > centers[1] && qrCenter < centers[2])
        val labelTops = bounds.map { it.top } + qrBounds.top
        assertTrue(labelTops.max() - labelTops.min() < with(rule.density) { 1.dp.toPx() })

        labels[1].performClick()
        qr.performClick()
        assertEquals(listOf(UthDestination.REELS, UthDestination.SCANNER), selections)
    }

    @Test
    fun largeTextDockScrollsToLastTabAndKeepsQrReachable() {
        val selections = mutableListOf<UthDestination>()
        showDock(fontScale = 2f, selections = selections)

        val qr = rule.onNodeWithText(label(UthDestination.SCANNER))
        qr.performScrollTo().assertIsDisplayed().assertHasClickAction().performClick()
        assertEquals(UthDestination.SCANNER, selections.last())

        val scrollable = rule.onNode(hasScrollAction())
        scrollable.performTouchInput { swipeLeft() }
        rule.onNodeWithText(label(UthDestination.PROFILE))
            .performScrollTo().assertIsDisplayed().assertHasClickAction().performClick()
        assertEquals(UthDestination.PROFILE, selections.last())
    }

    private fun showDock(fontScale: Float, selections: MutableList<UthDestination>) {
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                UTHConnectTheme {
                    Box(Modifier.width(360.dp)) {
                        UthFrostedBottomBar(
                            selected = UthDestination.HOME,
                            onSelect = selections::add,
                        )
                    }
                }
            }
        }
    }

    private fun label(destination: UthDestination): String = rule.activity.getString(destination.labelRes)
}

package com.giathinh.uthconnect.presentation.studentassistant

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.giathinh.uthconnect.core.designsystem.theme.UTHConnectTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class StudentAssistantFloatingBubbleUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun dragDoesNotOpenBuddyAndPlacementSurvivesNavigationBack() {
        composeRule.setContent {
            UTHConnectTheme {
                val navController = rememberNavController()
                val entry by navController.currentBackStackEntryAsState()
                var placement by rememberAssistantBubblePlacement()
                Box(Modifier.fillMaxSize()) {
                    NavHost(navController, startDestination = "tab") {
                        composable("tab") { Text("Home") }
                        composable("buddy") {
                            TextButton(onClick = { navController.popBackStack() }) { Text("Back from Buddy") }
                        }
                    }
                    if (entry?.destination?.route == "tab") {
                        StudentAssistantFloatingBubble(
                            placement = placement,
                            onPlacementChange = { placement = it },
                            onClick = { navController.navigate("buddy") },
                            bottomClearance = 64.dp,
                        )
                    }
                }
            }
        }

        val bubble = composeRule.onNodeWithTag("student_assistant_floating_bubble")
        val initial = bubble.getUnclippedBoundsInRoot()
        val root = composeRule.onRoot().getUnclippedBoundsInRoot()
        val rootWidth = root.right - root.left
        val rootHeight = root.bottom - root.top
        val drag = with(composeRule.density) {
            Offset(-rootWidth.toPx() * 0.7f, -rootHeight.toPx() * 0.25f)
        }
        bubble.performTouchInput { swipe(center, center + drag) }

        val moved = bubble.getUnclippedBoundsInRoot()
        assertTrue(moved.left < root.left + rootWidth / 2)
        assertTrue(moved.top < initial.top)
        composeRule.onNodeWithText("Back from Buddy").assertDoesNotExist()

        bubble.performTouchInput { click() }
        bubble.assertDoesNotExist()
        composeRule.onNodeWithText("Back from Buddy").performClick()

        assertEquals(moved, bubble.getUnclippedBoundsInRoot())
    }
}

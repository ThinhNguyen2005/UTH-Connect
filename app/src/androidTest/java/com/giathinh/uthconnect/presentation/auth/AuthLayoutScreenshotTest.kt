package com.giathinh.uthconnect.presentation.auth

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.giathinh.uthconnect.core.designsystem.theme.UTHConnectTheme
import com.giathinh.uthconnect.presentation.auth.contract.AuthScreenStep
import com.giathinh.uthconnect.presentation.auth.contract.AuthUiState
import com.giathinh.uthconnect.presentation.auth.ui.AuthScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class AuthLayoutScreenshotTest {
    @get:Rule val rule = createComposeRule()

    @Test fun captureAuthLayoutMatrixWithoutAccountData() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val screenshots = File(context.getExternalFilesDir(null) ?: context.cacheDir, "auth-layout-v3")
            .apply { mkdirs() }
        val scenarios = listOf(
            AuthLayoutCase("vi-light-default", "vi", dark = false),
            AuthLayoutCase("en-dark-default", "en", dark = true),
            AuthLayoutCase("vi-light-compact", "vi", dark = false, widthDp = 320),
            AuthLayoutCase("en-dark-compact", "en", dark = true, widthDp = 320),
            AuthLayoutCase("vi-light-200-percent", "vi", dark = false, fontScale = 2f),
            AuthLayoutCase("en-dark-200-percent", "en", dark = true, fontScale = 2f),
        )
        lateinit var changeCase: (AuthLayoutCase) -> Unit

        rule.setContent {
            var currentCase by remember { mutableStateOf(scenarios.first()) }
            changeCase = { currentCase = it }
            val baseDensity = LocalDensity.current
            val localizedConfiguration = Configuration(LocalConfiguration.current).apply {
                setLocale(Locale.forLanguageTag(currentCase.locale))
            }
            CompositionLocalProvider(
                LocalConfiguration provides localizedConfiguration,
                LocalDensity provides Density(baseDensity.density, currentCase.fontScale),
            ) {
                UTHConnectTheme(darkTheme = currentCase.dark) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(currentCase.widthDp.dp)
                                .fillMaxHeight(),
                        ) {
                            AuthScreen(
                                uiState = AuthUiState(
                                    isRestoring = false,
                                    screenStep = AuthScreenStep.Password,
                                    googleSignInAvailable = true,
                                    identifier = "demo@example.edu",
                                ),
                                onAction = {},
                            )
                        }
                    }
                }
            }
        }

        for (scenario in scenarios) {
            rule.runOnIdle { changeCase(scenario) }
            rule.waitForIdle()
            val screenshot = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
            val file = File(screenshots, "${scenario.name}.png")
            file.outputStream().use {
                assertTrue("Could not write ${file.name}", screenshot.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
            screenshot.recycle()
        }

        changeCase(scenarios.first())
        rule.waitForIdle()
        rule.onNodeWithTag("auth_identifier").performClick().performTextInput("demo@example.edu")
        rule.waitUntil(timeoutMillis = 5_000) {
            rule.onAllNodesWithText("demo@example.edu").fetchSemanticsNodes().isNotEmpty()
        }
        val keyboardScreenshot = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        val keyboardFile = File(screenshots, "vi-light-keyboard.png")
        keyboardFile.outputStream().use {
            assertTrue(
                "Could not write ${keyboardFile.name}",
                keyboardScreenshot.compress(Bitmap.CompressFormat.PNG, 100, it),
            )
        }
        keyboardScreenshot.recycle()
    }
}

private data class AuthLayoutCase(
    val name: String,
    val locale: String,
    val dark: Boolean,
    val widthDp: Int = 393,
    val fontScale: Float = 1f,
)

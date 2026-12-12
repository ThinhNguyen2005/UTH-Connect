package com.giathinh.uthconnect.presentation.navigation

import com.giathinh.uthconnect.domain.analytics.AnalyticsScreen
import com.giathinh.uthconnect.presentation.utilities.UtilitiesDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalyticsScreenMappingTest {

    @Test
    fun `registered destinations cover every analytics screen`() {
        val authScreens = AnalyticsScreen.entries.filter { it.name.startsWith("AUTH_") }.toSet()
        val routeScreens = registeredAnalyticsRoutes.map { it.screen }.toSet()

        assertEquals(AnalyticsScreen.entries.toSet(), authScreens + routeScreens)
        assertEquals(
            registeredAnalyticsRoutes.size,
            registeredAnalyticsRoutes.map { it.routeClass }.toSet().size,
        )
    }

    @Test
    fun `screen names are stable and unique`() {
        val names = AnalyticsScreen.entries.map { it.screenName }

        assertTrue(names.all { it.matches(Regex("[a-z][a-z0-9_]*")) })
        assertEquals(names.size, names.toSet().size)
    }

    @Test
    fun `reporter deduplicates the same logical screen and reports back navigation`() {
        val screens = mutableListOf<AnalyticsScreen>()
        val reporter = AnalyticsScreenReporter { screens += it }
        reporter.onResumed()

        reporter.report(AnalyticsScreen.HOME)
        reporter.report(AnalyticsScreen.HOME)
        reporter.report(AnalyticsScreen.NOTIFICATION)
        reporter.report(AnalyticsScreen.HOME)

        assertEquals(
            listOf(AnalyticsScreen.HOME, AnalyticsScreen.NOTIFICATION, AnalyticsScreen.HOME),
            screens,
        )
    }

    @Test
    fun `screen reported in background is deferred until resume`() {
        val screens = mutableListOf<AnalyticsScreen>()
        val reporter = AnalyticsScreenReporter { screens += it }

        reporter.report(AnalyticsScreen.AUTH_IDENTIFIER)
        assertTrue(screens.isEmpty())

        reporter.onResumed()

        assertEquals(listOf(AnalyticsScreen.AUTH_IDENTIFIER), screens)
    }

    @Test
    fun `resume emits latest background screen without repeating previous screen`() {
        val screens = mutableListOf<AnalyticsScreen>()
        val reporter = AnalyticsScreenReporter { screens += it }
        reporter.onResumed()
        reporter.report(AnalyticsScreen.HOME)

        reporter.onPaused()
        reporter.report(AnalyticsScreen.NOTIFICATION)
        reporter.report(AnalyticsScreen.SETTINGS)
        assertEquals(listOf(AnalyticsScreen.HOME), screens)

        reporter.onResumed()

        assertEquals(listOf(AnalyticsScreen.HOME, AnalyticsScreen.SETTINGS), screens)
        reporter.onPaused()
        reporter.onResumed()
        assertEquals(listOf(AnalyticsScreen.HOME, AnalyticsScreen.SETTINGS), screens)
    }

    @Test
    fun `root utilities destination is delegated to nested restored destination`() {
        val restoredNestedDestination = registeredAnalyticsRoutes.single {
            it.routeClass == UtilitiesDestination.Settings::class
        }.screen

        assertEquals(null, filterRootAnalyticsScreen(AnalyticsScreen.UTILITIES, isUtilitiesRoot = true))
        assertEquals(AnalyticsScreen.SETTINGS, restoredNestedDestination)
        assertEquals(
            AnalyticsScreen.SETTINGS,
            filterRootAnalyticsScreen(restoredNestedDestination, isUtilitiesRoot = false),
        )
    }
}

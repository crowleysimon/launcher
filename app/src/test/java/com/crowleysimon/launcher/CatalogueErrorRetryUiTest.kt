package com.crowleysimon.launcher

import com.crowleysimon.launcher.testing.robots.ScreenTestHarness
import com.crowleysimon.launcher.testing.robots.storage.CatalogueErrorRetryRobot
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CatalogueErrorRetryUiTest {
    @get:Rule
    val compose = ScreenTestHarness()

    private val robot = CatalogueErrorRetryRobot(compose)

    @Test
    fun `home exposes usable retry after initial failure`() {
        var retries = 0
        robot.showHome(onRetry = { retries++ })
        robot.clickHomeRetry()
        robot.runOnIdle { assertEquals(1, retries) }
    }

    @Test
    fun `all apps exposes usable retry after initial failure`() {
        var retries = 0
        robot.showAllApps(onRetry = { retries++ })
        robot.clickAllAppsRetry()
        robot.runOnIdle { assertEquals(1, retries) }
    }
}

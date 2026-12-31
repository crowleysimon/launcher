package com.crowleysimon.launcher

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.crowleysimon.launcher.apps.CatalogueStatus
import com.crowleysimon.launcher.ui.screens.allapps.AllAppsContent
import com.crowleysimon.launcher.ui.screens.allapps.AllAppsUiState
import com.crowleysimon.launcher.ui.screens.home.HomeContent
import com.crowleysimon.launcher.ui.screens.home.HomeUiState
import com.crowleysimon.launcher.ui.theme.LauncherTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CatalogueErrorRetryUiTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `home exposes usable retry after initial failure`() {
        var retries = 0
        compose.setContent {
            LauncherTheme {
                HomeContent(
                    state = HomeUiState(catalogueStatus = CatalogueStatus.ErrorNoCache),
                    focusedIndex = 0, iconLoader = { null }, onFocusChange = {},
                    onActivate = {}, onLongPress = {}, onOpenAllApps = {},
                    onOpenSettings = {}, onOpenDialer = {}, onOpenLog = {},
                    onRetry = { retries++ },
                )
            }
        }
        compose.onNodeWithText("Retry catalogue").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, retries) }
    }

    @Test
    fun `all apps exposes usable retry after initial failure`() {
        var retries = 0
        compose.setContent {
            LauncherTheme {
                AllAppsContent(
                    state = AllAppsUiState(catalogueStatus = CatalogueStatus.ErrorNoCache),
                    iconLoader = { null }, onConfirm = {}, onErase = {},
                    onFocusChange = {}, onActions = {}, onRetry = { retries++ },
                )
            }
        }
        compose.onNodeWithText("Apps unavailable", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Retry catalogue").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, retries) }
    }
}

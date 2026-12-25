package com.crowleysimon.launcher.ui.screens.settings

import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.testing.robots.settings.SettingsContentRobot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class SettingsContentTest {
    @get:Rule val content = SettingsContentRobot()

    private fun setContent(state: SettingsUiState) {
        content.render(state)
    }

    @Test
    fun `every row keeps its own number`() {
        setContent(SettingsUiState())

        content.assertEveryRowKeepsOwnNumber()
    }

    @Test
    fun `rows show their values`() {
        setContent(
            SettingsUiState(
                roleHeld = true,
                hiddenCount = 2,
                filteredCount = 2,
                notificationAccessGranted = true,
                hintBarStyle = HintBarStyle.COMPACT,
                wallpaperDim = 0.2f,
            ),
        )

        content.assertRowsShowTheirValues()
    }

    @Test
    fun unheldHomeRoleShowsNotSet() {
        setContent(SettingsUiState(roleHeld = false))

        content.assertUnheldHomeRoleShowsNotSet()
    }

    @Test
    fun `the filter row shows access needed without the grant`() {
        setContent(SettingsUiState(notificationAccessGranted = false, filteredCount = 3))

        content.assertFilterAccessNeeded()
    }

    @Test
    fun `the adjust hint is gone`() {
        setContent(SettingsUiState())

        content.assertAdjustHintGone()
    }
}

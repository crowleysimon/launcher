package com.crowleysimon.launcher.ui.screens.hidden

import android.content.Intent
import androidx.compose.ui.unit.dp
import com.crowleysimon.launcher.apps.AppEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HiddenAppsContentTest {
    @get:Rule val hiddenApps = HiddenAppsRobot()

    private fun app(packageName: String, label: String) = AppEntry(
        packageName = packageName,
        activityName = "$packageName.Main",
        label = label,
        versionCode = 1L,
        isSystem = false,
        launchIntent = Intent().setClassName(packageName, "$packageName.Main"),
    )

    private fun setContent(state: HiddenAppsUiState, onUnhide: (AppEntry) -> Unit = {}) =
        hiddenApps.showContent(state, onUnhide)

    @Test
    fun `rows show the hidden app labels`() {
        setContent(HiddenAppsUiState(apps = listOf(app("com.a.maps", "Maps"))))

        hiddenApps.assertTextExists("Maps")
    }

    @Test
    fun `the empty state appears when nothing is hidden`() {
        setContent(HiddenAppsUiState(apps = emptyList()))

        hiddenApps.assertTextExists("No hidden apps")
    }

    @Test
    fun emptyStateHidesHintBarAndInsetsTheMessage() {
        setContent(HiddenAppsUiState(apps = emptyList()))

        hiddenApps.assertTextDoesNotExist("Unhide")
        hiddenApps.assertTextDoesNotExist("Close")
        val message = hiddenApps.emptyMessageBounds()
        assertTrue("the empty message started at ${message.left}", message.left >= 12.dp)
    }

    @Test
    fun unhidingTheLastAppHidesTheHintBar() {
        val apps = listOf(app("com.a.maps", "Maps"))
        hiddenApps.showUnhidingLastAppContent(apps)

        hiddenApps.assertTextExists("OK")
        hiddenApps.assertTextExists("Unhide")
        hiddenApps.clickText("Unhide")

        hiddenApps.assertTextDoesNotExist("OK")
        hiddenApps.assertTextDoesNotExist("Unhide")
        hiddenApps.assertTextDoesNotExist("Close")
    }

    @Test
    fun `confirming a row reports the app`() {
        var unhidden: String? = null
        setContent(
            state = HiddenAppsUiState(apps = listOf(app("com.a.maps", "Maps"))),
            onUnhide = { unhidden = it.packageName },
        )

        hiddenApps.clickText("Maps")
        hiddenApps.runOnIdle { assertEquals("com.a.maps", unhidden) }
    }

    @Test
    fun `the selection clamps when the list shrinks`() {
        hiddenApps.showSelectionClampContent(
            listOf(app("com.a.maps", "Maps"), app("com.a.camera", "Camera")),
        )

        hiddenApps.pressDownOnRoot()
        hiddenApps.shrinkSelectionTo(listOf(app("com.a.maps", "Maps")))

        hiddenApps.assertTextSelected("Maps")
    }
}

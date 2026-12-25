package com.crowleysimon.launcher.ui.screens.allapps

import android.content.Intent
import com.crowleysimon.launcher.apps.AppEntry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AllAppsContentTest {
    @get:Rule val allApps = AllAppsRobot()

    private fun app(packageName: String, label: String) = AppEntry(
        packageName = packageName,
        activityName = "$packageName.Main",
        label = label,
        versionCode = 1L,
        isSystem = false,
        launchIntent = Intent().setClassName(packageName, "$packageName.Main"),
    )

    private val launcher = app("com.a.launcher", "Launcher")
    private val maps = app("com.a.maps", "Google Maps")

    private fun setContent(state: AllAppsUiState, onConfirm: (AppEntry) -> Unit = {}) =
        allApps.showContent(state, onConfirm)

    @Test
    fun `renders the results with the assigned slot badge`() {
        setContent(
            AllAppsUiState(
                results = listOf(launcher, maps),
                pinnedSlots = mapOf("com.a.maps" to 4),
            ),
        )

        allApps.assertTextExists("Launcher")
        allApps.assertTextExists("Google Maps")
        allApps.assertTextExists("4")
    }

    @Test
    fun `the query strip shows zero as a space`() {
        setContent(AllAppsUiState(query = "460627", results = listOf(maps)))

        allApps.assertTextExists("46 627")
    }

    @Test
    fun `the empty state appears when nothing matches`() {
        setContent(AllAppsUiState(query = "999", results = emptyList()))

        allApps.assertTextExists("No apps match")
    }

    @Test
    fun `the assign header names the slot`() {
        setContent(AllAppsUiState(assignSlot = 3, results = listOf(launcher)))

        allApps.assertTextExists("Slot 3 · Choose an app")
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp")
    fun `assign mode uses the full title at 320dp`() {
        setContent(AllAppsUiState(assignSlot = 3, results = listOf(launcher)))

        val title = "Slot 3 · Choose an app"
        allApps.assertTitleHasNoVisualOverflow(title)
        allApps.assertTextDoesNotExist("Open")
        allApps.assertTextDoesNotExist("1 app", substring = true)
    }

    @Test
    @Config(qualifiers = "w200dp-h640dp")
    fun `assign mode uses the full title at 200dp`() {
        setContent(AllAppsUiState(assignSlot = 3, results = listOf(launcher)))

        allApps.assertTitleHasNoVisualOverflow("Slot 3 · Choose an app")
    }

    @Test
    fun `confirm reports the focused row`() {
        var confirmed: AppEntry? = null
        setContent(
            state = AllAppsUiState(results = listOf(launcher, maps)),
            onConfirm = { confirmed = it },
        )

        allApps.clickText("Google Maps")
        allApps.runOnIdle { assertEquals("com.a.maps", confirmed?.packageName) }
    }

    @Test
    fun `a failed launch is shown as a message`() {
        setContent(
            AllAppsUiState(
                results = listOf(launcher),
                launchError = com.crowleysimon.launcher.ui.LaunchError("Launcher"),
            ),
        )

        allApps.assertTextExists("Couldn't open Launcher")
    }

    @Test
    fun `the empty query omits back hint`() {
        setContent(AllAppsUiState(results = listOf(launcher)))

        allApps.assertTextDoesNotExist("Close")
        allApps.assertTextDoesNotExist("Erase")
    }

    @Test
    fun `the hint bar shows actions and erase once a query is typed`() {
        setContent(AllAppsUiState(query = "46", results = listOf(maps)))

        allApps.assertTextDoesNotExist("Open")
        allApps.assertTextExists("Actions")
        allApps.assertTextExists("Erase")
    }

    @Test
    fun noResultsHidesOpenAndActionsHintsButKeepsErase() {
        setContent(AllAppsUiState(query = "999", results = emptyList()))

        allApps.assertTextDoesNotExist("Open")
        allApps.assertTextDoesNotExist("Actions")
        allApps.assertTextExists("Erase")
    }
}

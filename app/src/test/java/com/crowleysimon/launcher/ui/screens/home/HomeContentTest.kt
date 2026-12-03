package com.crowleysimon.launcher.ui.screens.home

import android.content.Intent
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import androidx.compose.runtime.CompositionLocalProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w480dp-h640dp")
class HomeContentTest {
    @get:Rule val compose = createComposeRule()

    private fun app(packageName: String, label: String) = AppEntry(
        packageName = packageName,
        activityName = "$packageName.Main",
        label = label,
        versionCode = 1L,
        isSystem = false,
        launchIntent = Intent().setClassName(packageName, "$packageName.Main"),
    )

    private val phone = app("com.android.dialer", "Phone")

    private fun slots(vararg pairs: Pair<Int, AppEntry?>): List<HomeSlot> =
        List(9) { index ->
            val entry = pairs.firstOrNull { it.first == index }?.second
            HomeSlot(index = index, assignedPackage = entry?.packageName, entry = entry)
        }

    private fun setContent(
        state: HomeUiState,
        focusedIndex: Int = 0,
        onActivate: (Int) -> Unit = {},
        onOpenLog: () -> Unit = {},
    ) {
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    HomeContent(
                        state = state,
                        focusedIndex = focusedIndex,
                        iconLoader = { null },
                        onFocusChange = {},
                        onActivate = onActivate,
                        onLongPress = {},
                        onOpenAllApps = {},
                        onOpenSettings = {},
                        onOpenDialer = {},
                        onOpenLog = onOpenLog,
                    )
                }
            }
        }
    }

    @Test
    fun `renders populated tiles and an assign placeholder for empty ones`() {
        setContent(HomeUiState(slots = slots(0 to phone)))

        compose.onNodeWithText("1. Phone").assertExists()
        compose.onNodeWithText("2. Assign").assertExists()
    }

    @Test
    fun `every slot shows its number`() {
        setContent(HomeUiState(slots = slots(0 to phone)))

        compose.onNodeWithText("1. Phone").assertExists()
        (2..9).forEach { number ->
            compose.onNodeWithText("$number. Assign").assertExists()
        }
    }

    @Test
    fun `tile icons are bigger than the old 44dp`() {
        setContent(HomeUiState(slots = slots(0 to phone)))

        compose.onNodeWithTag("tile-icon-0", useUnmergedTree = true)
            .assertHeightIsAtLeast(50.dp)
    }

    @Test
    fun `tile icons fill about three quarters of the tile width`() {
        setContent(HomeUiState(slots = slots(0 to phone)))

        val icon = compose.onNodeWithTag("tile-icon-0", useUnmergedTree = true)
            .fetchSemanticsNode().size
        val tile = compose.onNodeWithTag("tile-0").fetchSemanticsNode().size

        // The icon asks for 75% of the tile's inner width; allow for the padding.
        assertTrue("icon=${icon.width} tile=${tile.width}", icon.width >= tile.width * 0.65f)
    }

    @Test
    fun `the label sits directly under its icon`() {
        setContent(HomeUiState(slots = slots(0 to phone)))

        val icon = compose.onNodeWithTag("tile-icon-0", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val label = compose.onNodeWithTag("tile-label-0", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val maxGap = with(compose.density) { 8.dp.toPx() }

        assertTrue("gap=${label.top - icon.bottom} max=$maxGap", label.top - icon.bottom <= maxGap)
    }

    @Test
    fun `a wrapped label does not move the icon or the first line`() {
        setContent(
            HomeUiState(
                slots = slots(
                    0 to app("com.a.notes", "A very long app name that wraps"),
                    1 to app("com.a.maps", "Maps"),
                ),
            ),
        )

        val longIcon = compose.onNodeWithTag("tile-icon-0", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val shortIcon = compose.onNodeWithTag("tile-icon-1", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val longLabel = compose.onNodeWithTag("tile-label-0", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val shortLabel = compose.onNodeWithTag("tile-label-1", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot

        assertEquals(longIcon.top, shortIcon.top, 1f)
        assertEquals(longLabel.top, shortLabel.top, 1f)
    }

    @Test
    fun `the focused tile is marked selected`() {
        setContent(HomeUiState(slots = slots(0 to phone, 1 to app("com.a.maps", "Maps"))), focusedIndex = 1)

        compose.onNodeWithTag("tile-1").assertIsSelected()
    }

    @Test
    fun `tapping a tile reports its index`() {
        var activated = -1
        setContent(HomeUiState(slots = slots(0 to phone)), onActivate = { activated = it })

        compose.onNodeWithText("1. Phone").performClick()
        compose.runOnIdle { assertEquals(0, activated) }
    }

    @Test
    fun `the hint bar offers all apps`() {
        setContent(HomeUiState(slots = slots(0 to phone)))

        compose.onNodeWithText("All apps").assertExists()
        compose.onNodeWithText("Dialer").assertExists()
    }

    @Test
    fun `the filtered hint appears only with entries and reports`() {
        var opened = false
        setContent(
            HomeUiState(slots = slots(0 to phone), filteredCount = 3),
            onOpenLog = { opened = true },
        )

        compose.onNodeWithText("Filtered (3)").assertExists()
        compose.onNodeWithText("Filtered (3)").performClick()
        compose.runOnIdle { assertEquals(true, opened) }
    }

    @Test
    fun `an empty log still offers the notification log hint`() {
        var opened = false
        setContent(
            HomeUiState(slots = slots(0 to phone), filteredCount = 0),
            onOpenLog = { opened = true },
        )

        // Without a catch the label cannot name a count, but the log — and
        // the access grant it explains — must stay one press away.
        compose.onNodeWithText("Filtered (0)").assertDoesNotExist()
        compose.onNode(hasText("0") and hasText("Notifications")).assertExists()
        compose.onNode(hasText("0") and hasText("Notifications")).performClick()
        compose.runOnIdle { assertEquals(true, opened) }
    }

    @Test
    fun `a dialer failure is shown`() {
        setContent(HomeUiState(slots = slots(0 to phone), dialerFailed = true))

        compose.onNodeWithText("Couldn't open the dialer").assertExists()
    }

    @Test
    fun `a launch error is shown`() {
        setContent(
            HomeUiState(
                slots = slots(0 to phone),
                launchError = com.crowleysimon.launcher.ui.LaunchError("Phone"),
            ),
        )

        compose.onNodeWithText("Couldn't open Phone").assertExists()
    }
}

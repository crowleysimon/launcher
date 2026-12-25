package com.crowleysimon.launcher.ui.screens.home

import android.content.Intent
import androidx.compose.ui.unit.dp
import com.crowleysimon.launcher.apps.AppEntry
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
    @get:Rule val home = HomeRobot()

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
    ) = home.showContent(state, focusedIndex, onActivate, onOpenLog)

    @Test
    fun `renders populated tiles and an assign placeholder for empty ones`() {
        setContent(HomeUiState(slots = slots(0 to phone)))

        home.assertTextExists("1. Phone")
        home.assertTextExists("2. Assign")
    }

    @Test
    fun `every slot shows its number`() {
        setContent(HomeUiState(slots = slots(0 to phone)))

        home.assertTextExists("1. Phone")
        (2..9).forEach { number ->
            home.assertTextExists("$number. Assign")
        }
    }

    @Test
    fun `tile icons are bigger than the old 44dp`() {
        setContent(HomeUiState(slots = slots(0 to phone)))

        home.assertTileIconHeightAtLeast(0, 50.dp)
    }

    @Test
    fun `tile icons fill about three quarters of the tile width`() {
        setContent(HomeUiState(slots = slots(0 to phone)))

        val (icon, tile) = home.tileAndIconSize(0)

        // The icon asks for 75% of the tile's inner width; allow for the padding.
        assertTrue("icon=${icon.width} tile=${tile.width}", icon.width >= tile.width * 0.65f)
    }

    @Test
    fun `the label sits directly under its icon`() {
        setContent(HomeUiState(slots = slots(0 to phone)))

        val (icon, label) = home.tileAndLabelBounds(0)
        val maxGap = home.pixelWidth(8.dp)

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

        val (longIcon, longLabel) = home.tileAndLabelBounds(0)
        val (shortIcon, shortLabel) = home.tileAndLabelBounds(1)

        assertEquals(longIcon.top, shortIcon.top, 1f)
        assertEquals(longLabel.top, shortLabel.top, 1f)
    }

    @Test
    fun `the focused tile is marked selected`() {
        setContent(HomeUiState(slots = slots(0 to phone, 1 to app("com.a.maps", "Maps"))), focusedIndex = 1)

        home.assertTileSelected(1)
    }

    @Test
    fun `tapping a tile reports its index`() {
        var activated = -1
        setContent(HomeUiState(slots = slots(0 to phone)), onActivate = { activated = it })

        home.clickText("1. Phone")
        home.runOnIdle { assertEquals(0, activated) }
    }

    @Test
    fun `the hint bar offers all apps`() {
        setContent(HomeUiState(slots = slots(0 to phone)))

        home.assertTextExists("All apps")
        home.assertTextExists("Dialer")
    }

    @Test
    fun `the filtered hint appears only with entries and reports`() {
        var opened = false
        setContent(
            HomeUiState(slots = slots(0 to phone), filteredCount = 3),
            onOpenLog = { opened = true },
        )

        home.assertTextExists("Filtered (3)")
        home.clickText("Filtered (3)")
        home.runOnIdle { assertEquals(true, opened) }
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
        home.assertTextDoesNotExist("Filtered (0)")
        home.assertEmptyNotificationHintExists()
        home.clickEmptyNotificationHint()
        home.runOnIdle { assertEquals(true, opened) }
    }

    @Test
    fun `a dialer failure is shown`() {
        setContent(HomeUiState(slots = slots(0 to phone), dialerFailed = true))

        home.assertTextExists("Couldn't open the dialer")
    }

    @Test
    fun `a launch error is shown`() {
        setContent(
            HomeUiState(
                slots = slots(0 to phone),
                launchError = com.crowleysimon.launcher.ui.LaunchError("Phone"),
            ),
        )

        home.assertTextExists("Couldn't open Phone")
    }
}

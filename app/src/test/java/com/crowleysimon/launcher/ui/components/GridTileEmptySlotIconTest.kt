package com.crowleysimon.launcher.ui.components

import android.content.Intent
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.testing.robots.ScreenTestHarness
import com.crowleysimon.launcher.testing.robots.components.GridTileEmptySlotRobot
import com.crowleysimon.launcher.ui.screens.home.HomeSlot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Empty home-grid slots render the shared vector [com.crowleysimon.family.ui.icons.FamilyIcons.Add]
 * icon instead of a text "+" glyph.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w480dp-h640dp")
class GridTileEmptySlotIconTest {
    @get:Rule
    val harness = ScreenTestHarness()

    private val gridTile = GridTileEmptySlotRobot(harness)

    @Test
    fun `empty slot renders vector add icon instead of plus text`() {
        val emptySlot = HomeSlot(index = 3, assignedPackage = null, entry = null)

        gridTile.render(emptySlot)

        gridTile.assertEmptySlotUsesVectorAddIcon(index = 3)
    }

    @Test
    fun `populated slot renders app icon and omits add icon`() {
        val entry = AppEntry(
            packageName = "com.example.calendar",
            activityName = "com.example.calendar.Main",
            label = "Calendar",
            versionCode = 1L,
            isSystem = false,
            launchIntent = Intent().setClassName("com.example.calendar", "com.example.calendar.Main"),
        )
        val slot = HomeSlot(index = 1, assignedPackage = entry.packageName, entry = entry)

        gridTile.render(slot)

        gridTile.assertPopulatedSlotUsesAppIcon(index = 1)
    }

    @Test
    fun `grid tile uses FamilyIcons Add instead of text plus`() {
        gridTile.assertGridTileUsesFamilyIconsAdd()
    }
}

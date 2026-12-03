package com.crowleysimon.launcher.ui.components

import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.ui.screens.home.HomeSlot
import com.crowleysimon.launcher.ui.theme.LauncherTheme
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
    @get:Rule val compose = createComposeRule()

    @Test
    fun `empty slot renders vector add icon instead of plus text`() {
        val emptySlot = HomeSlot(index = 3, assignedPackage = null, entry = null)

        compose.setContent {
            LauncherTheme {
                Box(modifier = Modifier.size(140.dp)) {
                    GridTile(
                        slot = emptySlot,
                        focused = false,
                        icon = null,
                        onClick = {},
                        onLongClick = {},
                    )
                }
            }
        }

        compose.onNodeWithTag("tile-add-3", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("tile-icon-3", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("+", useUnmergedTree = true).assertDoesNotExist()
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

        compose.setContent {
            LauncherTheme {
                Box(modifier = Modifier.size(140.dp)) {
                    GridTile(
                        slot = slot,
                        focused = false,
                        icon = null,
                        onClick = {},
                        onLongClick = {},
                    )
                }
            }
        }

        compose.onNodeWithTag("tile-icon-1", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("tile-add-1", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `grid tile uses FamilyIcons Add instead of text plus`() {
        val gridTile = repoFile("app/src/main/java/com/crowleysimon/launcher/ui/components/GridTile.kt").readText()

        assertTrue(
            "GridTile must render empty slots with FamilyIcons.Add",
            gridTile.contains("imageVector = FamilyIcons.Add"),
        )
        assertFalse(
            "GridTile must not hardcode the \"+\" glyph",
            gridTile.contains("text = \"+\""),
        )
        assertFalse(
            "GridTile must not reference removed home_slot_add string",
            gridTile.contains("home_slot_add"),
        )
    }

    private fun repoFile(relativePath: String): File {
        val start = File("").absoluteFile
        var dir: File? = start
        while (dir != null) {
            val candidate = File(dir, relativePath)
            if (candidate.isFile) return candidate
            dir = dir.parentFile
        }
        throw AssertionError("Could not find $relativePath above $start")
    }
}

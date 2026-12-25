package com.crowleysimon.launcher.testing.robots.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.crowleysimon.launcher.testing.robots.ScreenRobot
import com.crowleysimon.launcher.testing.robots.ScreenTestHarness
import com.crowleysimon.launcher.ui.components.GridTile
import com.crowleysimon.launcher.ui.screens.home.HomeSlot
import com.crowleysimon.launcher.ui.theme.LauncherTheme
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/** Owns empty/populated tile semantics and the shared-vector source identity check. */
class GridTileEmptySlotRobot(
    driver: ScreenTestHarness,
) : ScreenRobot<ScreenTestHarness>(driver) {
    fun render(slot: HomeSlot) {
        driver.setContent {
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
    }

    fun assertEmptySlotUsesVectorAddIcon(index: Int) {
        driver.withCompose { onNodeWithTag("tile-add-$index", useUnmergedTree = true).assertExists() }
        driver.withCompose { onNodeWithTag("tile-icon-$index", useUnmergedTree = true).assertDoesNotExist() }
        driver.withCompose { onNodeWithText("+", useUnmergedTree = true).assertDoesNotExist() }
    }

    fun assertPopulatedSlotUsesAppIcon(index: Int) {
        driver.withCompose { onNodeWithTag("tile-icon-$index", useUnmergedTree = true).assertExists() }
        driver.withCompose { onNodeWithTag("tile-add-$index", useUnmergedTree = true).assertDoesNotExist() }
    }

    fun assertGridTileUsesFamilyIconsAdd() {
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

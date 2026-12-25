package com.crowleysimon.launcher.testing.robots.components

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.crowleysimon.family.ui.components.DpadList
import com.crowleysimon.launcher.testing.robots.ScreenRobot
import com.crowleysimon.launcher.testing.robots.ScreenTestHarness

/** Owns list composition while delivering the original root key events and callbacks. */
class DpadListRobot(
    driver: ScreenTestHarness,
) : ScreenRobot<ScreenTestHarness>(driver) {
    fun render(
        items: List<String>,
        numberedItems: Int,
        onSelectedIndexChange: (Int) -> Unit,
        onConfirm: (String) -> Unit,
    ) {
        driver.setContent {
            var index by remember { mutableIntStateOf(0) }
            DpadList(
                items = items,
                keyOf = { it },
                selectedIndex = index,
                onSelectedIndexChange = {
                    index = it
                    onSelectedIndexChange(it)
                },
                onConfirm = onConfirm,
                numberedItems = numberedItems,
            ) { item, focused ->
                Text(if (focused) "$item>" else item)
            }
        }
    }

    fun pressKey(key: Key) {
        driver.withCompose { onRoot().performKeyInput { pressKey(key) } }
    }
}

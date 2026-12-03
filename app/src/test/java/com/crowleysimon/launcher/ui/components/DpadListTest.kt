package com.crowleysimon.launcher.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.crowleysimon.family.ui.components.DpadList
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DpadListTest {
    @get:Rule val compose = createComposeRule()

    private var selected = -1
    private var confirmed: String? = null

    private fun setList(
        items: List<String> = listOf("Alpha", "Beta", "Gamma"),
        numberedItems: Int = 0,
    ) {
        compose.setContent {
            var index by remember { mutableIntStateOf(0) }
            DpadList(
                items = items,
                keyOf = { it },
                selectedIndex = index,
                onSelectedIndexChange = {
                    index = it
                    selected = it
                },
                onConfirm = { confirmed = it },
                numberedItems = numberedItems,
            ) { item, focused ->
                Text(if (focused) "$item>" else item)
            }
        }
    }

    private fun pressKey(key: Key) {
        compose.onRoot().performKeyInput { pressKey(key) }
    }

    @Test
    fun `down moves the selection`() {
        setList()
        pressKey(Key.DirectionDown)
        compose.runOnIdle { assertEquals(1, selected) }
    }

    @Test
    fun `down on the last row wraps to the first`() {
        setList()
        repeat(3) { pressKey(Key.DirectionDown) }
        compose.runOnIdle { assertEquals(0, selected) }
    }

    @Test
    fun `up on the first row wraps to the last`() {
        setList()
        pressKey(Key.DirectionUp)
        compose.runOnIdle { assertEquals(2, selected) }
    }

    @Test
    fun `a number key confirms its numbered row`() {
        setList(numberedItems = 3)
        pressKey(Key.Two)
        compose.runOnIdle {
            assertEquals(1, selected)
            assertEquals("Beta", confirmed)
        }
    }

    @Test
    fun `numbers beyond the numbered rows are ignored`() {
        setList(numberedItems = 2)
        pressKey(Key.Three)
        compose.runOnIdle {
            assertEquals(-1, selected)
            assertEquals(null, confirmed)
        }
    }
}

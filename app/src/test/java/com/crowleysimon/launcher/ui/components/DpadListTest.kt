package com.crowleysimon.launcher.ui.components

import androidx.compose.ui.input.key.Key
import com.crowleysimon.launcher.testing.robots.ScreenTestHarness
import com.crowleysimon.launcher.testing.robots.components.DpadListRobot
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DpadListTest {
    @get:Rule
    val harness = ScreenTestHarness()

    private val dpadList = DpadListRobot(harness)
    private var selected = -1
    private var confirmed: String? = null

    private fun setList(
        items: List<String> = listOf("Alpha", "Beta", "Gamma"),
        numberedItems: Int = 0,
    ) {
        dpadList.render(
            items = items,
            numberedItems = numberedItems,
            onSelectedIndexChange = { selected = it },
            onConfirm = { confirmed = it },
        )
    }

    @Test
    fun `down moves the selection`() {
        setList()
        dpadList.pressKey(Key.DirectionDown)
        dpadList.runOnIdle { assertEquals(1, selected) }
    }

    @Test
    fun `down on the last row wraps to the first`() {
        setList()
        repeat(3) { dpadList.pressKey(Key.DirectionDown) }
        dpadList.runOnIdle { assertEquals(0, selected) }
    }

    @Test
    fun `up on the first row wraps to the last`() {
        setList()
        dpadList.pressKey(Key.DirectionUp)
        dpadList.runOnIdle { assertEquals(2, selected) }
    }

    @Test
    fun `a number key confirms its numbered row`() {
        setList(numberedItems = 3)
        dpadList.pressKey(Key.Two)
        dpadList.runOnIdle {
            assertEquals(1, selected)
            assertEquals("Beta", confirmed)
        }
    }

    @Test
    fun `numbers beyond the numbered rows are ignored`() {
        setList(numberedItems = 2)
        dpadList.pressKey(Key.Three)
        dpadList.runOnIdle {
            assertEquals(-1, selected)
            assertEquals(null, confirmed)
        }
    }
}

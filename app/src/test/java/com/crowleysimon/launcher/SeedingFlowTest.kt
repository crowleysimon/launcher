package com.crowleysimon.launcher

import android.content.Intent
import android.view.KeyEvent
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.robots.storage.SeedingFlowRobot
import com.crowleysimon.launcher.testing.onStore
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The first launch of a fresh install: the nine pins are seeded from whatever
 * the phone actually has, and the grid the user sees is backed by the real
 * settings file rather than by a view-model local.
 *
 * `DefaultSeedsTest` proves the pure fill function and `HomeViewModelTest` proves
 * the view model's copy of it against a fake store. Neither proves the write
 * escaped into `DataStore`, which is the part that would be lost on a restart.
 * `SeedingRestartTest` covers the restart half.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class SeedingFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = SeedingFlowRobot()

    @Inject
    lateinit var settings: SettingsStore

    private val pump = { composeRule.waitForIdle() }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            app("com.android.dialer", "Phone"),
            app("com.android.messaging", "Messages"),
            app("com.android.contacts", "Contacts"),
        )
        TestDoubles.packageSource.notifyChange()
        composeRule.waitForIdle()
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    private fun app(packageName: String, label: String) = AppEntry(
        packageName = packageName,
        activityName = "$packageName.Main",
        label = label,
        versionCode = 1L,
        isSystem = false,
        launchIntent = Intent().setClassName(packageName, "$packageName.Main"),
    )

    private fun slot(index: Int): String? = onStore(pump) { settings.slots.first()[index] }

    @Test
    fun `a fresh start fills the first slots from the installed candidates in order`() {
        composeRule.awaitText("1. Phone")
        composeRule.awaitText("2. Messages")
        composeRule.awaitText("3. Contacts")
        // Slot 4 has no candidate installed, so it stays a placeholder.
        composeRule.awaitText("4. Assign")

        // The grid is not merely recomposed: the pins are in the real file.
        assertEquals("com.android.dialer", slot(0))
        assertEquals("com.android.messaging", slot(1))
        assertEquals("com.android.contacts", slot(2))
        assertEquals(null, slot(3))
    }

    @Test
    fun `a seed pin launches on its digit and takes the focus with it`() {
        composeRule.awaitText("1. Phone")

        composeRule.press(KeyEvent.KEYCODE_1)

        composeRule.waitUntil(5_000) { TestDoubles.appLauncher.launched.isNotEmpty() }
        assertEquals(
            "com.android.dialer",
            TestDoubles.appLauncher.launched.single().component?.packageName,
        )
        composeRule.assertTagSelected("tile-0")
    }

    @Test
    fun `an app the user already pinned to a later slot moves rather than duplicating`() {
        // The store's own rule: an app holds exactly one slot. This is the flow in
        // which a seed candidate would otherwise collide with a pin the user made
        // before the first launch finished.
        composeRule.awaitText("1. Phone")
        onStore(pump) { settings.assignSlot(4, "com.android.dialer") }
        composeRule.awaitText("5. Phone")

        onStore(pump) { settings.assignSlot(0, "com.android.dialer") }

        composeRule.awaitText("1. Phone")
        assertEquals("com.android.dialer", slot(0))
        assertEquals("the app must not hold two slots", null, slot(4))
        composeRule.awaitText("5. Assign")
    }

    @Test
    fun `the seed order is by the candidate list, not by the catalogue's sort`() {
        // The catalogue sorts by label (Contacts, Messages, Phone); the seed
        // priority is dialer, messaging, contacts. Slot 1 is the difference.
        composeRule.awaitText("1. Phone")
        assertEquals("com.android.dialer", slot(0))
    }
}

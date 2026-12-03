package com.crowleysimon.launcher

import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.dispatchKey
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
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Seeding happens once, ever.
 *
 * The seeding coroutine lives in `HomeViewModel.init`, and an
 * `ActivityScenario.recreate()` keeps the `ViewModelStore`, so a recreate never
 * re-runs it — which makes it useless for pinning this. What the user actually
 * experiences is the *next launch*: a new view model over the same real settings
 * file, which is what [relaunch] builds here.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class SeedingRestartTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var settings: SettingsStore

    private val access = FakeNotificationAccess(initialGranted = true).also {
        TestDoubles.notificationAccess = it
    }

    private val pump = { composeRule.waitForIdle() }

    private fun dispatch(keyCode: Int) {
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(keyCode) }
        composeRule.waitForIdle()
    }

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

    /**
     * A second `MainActivity` over the same graph and the same real file. Each
     * activity has its own `ViewModelStore`, so this builds a second
     * `HomeViewModel` and re-runs its `init`: a relaunch, not a recreate.
     */
    private fun relaunch() {
        val second = Robolectric.buildActivity(MainActivity::class.java).setup()
        settle()
        second.destroy()
    }

    private fun settle() {
        repeat(40) {
            composeRule.waitForIdle()
            Thread.sleep(25)
        }
    }

    /**
     * The first launch's grid is on screen, and the store has been marked seeded.
     * The mark lands in the same coroutine as the last pin write, so it is polled
     * for rather than read once — otherwise a relaunch could race it and reseed.
     */
    private fun awaitFirstLaunchSeeded() {
        composeRule.waitUntilExactlyOneExists(hasText("1. Phone"), 5_000)
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            if (onStore(pump) { settings.seeded.first() }) return
            Thread.sleep(25)
            composeRule.waitForIdle()
        }
        assertEquals("the first launch must mark the store seeded", true, onStore(pump) { settings.seeded.first() })
    }

    @Test
    fun `the first launch marks the store seeded`() {
        awaitFirstLaunchSeeded()
    }

    @Test
    fun `a relaunch does not refill a slot the user cleared`() {
        awaitFirstLaunchSeeded()
        onStore(pump) { settings.clearSlot(0) }
        composeRule.waitUntilExactlyOneExists(hasText("1. Assign"), 5_000)

        relaunch()

        // Two candidates are still installed and eight slots are still free, so a
        // second seeding pass would put the Phone straight back.
        assertEquals("seeding must not run twice", null, slot(0))
        composeRule.waitUntilExactlyOneExists(hasText("1. Assign"), 5_000)
        composeRule.onAllNodesWithText("1. Phone").assertCountEquals(0)
    }

    @Test
    fun `a relaunch keeps the order the user chose`() {
        awaitFirstLaunchSeeded()
        onStore(pump) { settings.assignSlot(0, "com.android.contacts") }
        onStore(pump) { settings.assignSlot(1, "com.android.dialer") }
        composeRule.waitUntilExactlyOneExists(hasText("1. Contacts"), 5_000)

        relaunch()

        composeRule.waitUntilExactlyOneExists(hasText("1. Contacts"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("2. Phone"), 5_000)
        // The candidate that lost its slot is not dragged into the next free one.
        assertEquals(null, slot(2))
    }

    @Test
    fun `a relaunch after a catalogue change does not add apps the user never pinned`() {
        awaitFirstLaunchSeeded()

        // The phone gains an app after the first launch. The catalogue updates, but
        // the grid does not: only seeding fills slots, and it has already run.
        TestDoubles.packageSource.entries = TestDoubles.packageSource.entries +
            app("com.android.calculator2", "Calculator")
        TestDoubles.packageSource.notifyChange()
        relaunch()

        assertEquals("the grid must not gain a pin the user never chose", null, slot(3))
        composeRule.onAllNodesWithText("4. Assign").assertCountEquals(1)
        composeRule.onAllNodesWithText("4. Calculator").assertCountEquals(0)
    }

    @Test
    fun `a relaunch keeps hidden apps hidden`() {
        awaitFirstLaunchSeeded()
        onStore(pump) { settings.hide("com.android.contacts") }

        relaunch()

        dispatch(KeyEvent.KEYCODE_POUND)
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
        composeRule.onAllNodesWithText("Contacts").assertCountEquals(0)
        assertEquals(setOf("com.android.contacts"), onStore(pump) { settings.hidden.first() })
    }

    @Test
    fun `a relaunch keeps the notification filter set`() {
        awaitFirstLaunchSeeded()
        onStore(pump) { settings.filter("com.android.dialer") }

        relaunch()

        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("Launcher settings", substring = true), 5_000)
        dispatch(KeyEvent.KEYCODE_DPAD_DOWN)
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.waitUntilExactlyOneExists(hasText("Settings"), 5_000)
        // The filter row's live value: one filtered app, still set after restart.
        composeRule.waitUntilExactlyOneExists(hasText("1 app"), 5_000)
        assertEquals(setOf("com.android.dialer"), onStore(pump) { settings.filtered.first() })
    }

    @Test
    fun `a relaunch keeps custom labels`() {
        awaitFirstLaunchSeeded()
        onStore(pump) { settings.setLabel("com.android.contacts", "People") }

        relaunch()

        dispatch(KeyEvent.KEYCODE_POUND)
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("People"), 5_000)
        composeRule.onAllNodesWithText("Contacts").assertCountEquals(0)
    }
}

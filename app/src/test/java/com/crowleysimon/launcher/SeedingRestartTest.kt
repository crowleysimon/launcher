package com.crowleysimon.launcher

import android.view.KeyEvent
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.onStore
import com.crowleysimon.launcher.testing.robots.HomeActivityRobot
import com.crowleysimon.launcher.testing.robots.testApp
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
    val launcher = HomeActivityRobot()

    @Inject
    lateinit var settings: SettingsStore

    private val access = FakeNotificationAccess(initialGranted = true).also {
        TestDoubles.notificationAccess = it
    }

    private val pump = { launcher.waitForIdle() }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            testApp("com.android.dialer", "Phone"),
            testApp("com.android.messaging", "Messages"),
            testApp("com.android.contacts", "Contacts"),
        )
        TestDoubles.packageSource.notifyChange()
        launcher.waitForIdle()
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    private fun slot(index: Int): String? = onStore(pump) { settings.slots.first()[index] }

    /**
     * A second `MainActivity` over the same graph and the same real file. Each
     * activity has its own `ViewModelStore`, so this builds a second
     * `HomeViewModel` and re-runs its `init`: a relaunch, not a recreate.
     */
    private fun relaunch() {
        val second = Robolectric.buildActivity(MainActivity::class.java).setup()
        launcher.settle(turns = 40)
        second.destroy()
    }

    /**
     * The first launch's grid is on screen, and the store has been marked seeded.
     * The mark lands in the same coroutine as the last pin write, so it is polled
     * for rather than read once — otherwise a relaunch could race it and reseed.
     */
    private fun awaitFirstLaunchSeeded() {
        launcher.home.awaitPinned(1, "Phone")
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            if (onStore(pump) { settings.seeded.first() }) return
            Thread.sleep(25)
            launcher.waitForIdle()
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
        launcher.home.awaitUnassigned(1)

        relaunch()

        // Two candidates are still installed and eight slots are still free, so a
        // second seeding pass would put the Phone straight back.
        assertEquals("seeding must not run twice", null, slot(0))
        launcher.home.awaitUnassigned(1)
        launcher.home.assertPinnedAbsent(1, "Phone")
    }

    @Test
    fun `a relaunch keeps the order the user chose`() {
        awaitFirstLaunchSeeded()
        onStore(pump) { settings.assignSlot(0, "com.android.contacts") }
        onStore(pump) { settings.assignSlot(1, "com.android.dialer") }
        launcher.home.awaitPinned(1, "Contacts")

        relaunch()

        launcher.home.awaitPinned(1, "Contacts")
        launcher.home.awaitPinned(2, "Phone")
        // The candidate that lost its slot is not dragged into the next free one.
        assertEquals(null, slot(2))
    }

    @Test
    fun `a relaunch after a catalogue change does not add apps the user never pinned`() {
        awaitFirstLaunchSeeded()

        // The phone gains an app after the first launch. The catalogue updates, but
        // the grid does not: only seeding fills slots, and it has already run.
        TestDoubles.packageSource.entries = TestDoubles.packageSource.entries +
            testApp("com.android.calculator2", "Calculator")
        TestDoubles.packageSource.notifyChange()
        relaunch()

        assertEquals("the grid must not gain a pin the user never chose", null, slot(3))
        launcher.home.awaitUnassigned(4)
        launcher.home.assertPinnedAbsent(4, "Calculator")
    }

    @Test
    fun `a relaunch keeps hidden apps hidden`() {
        awaitFirstLaunchSeeded()
        onStore(pump) { settings.hide("com.android.contacts") }

        relaunch()

        launcher.allApps.open()
        launcher.allApps.assertAppAbsent("Contacts")
        assertEquals(setOf("com.android.contacts"), onStore(pump) { settings.hidden.first() })
    }

    @Test
    fun `a relaunch keeps the notification filter set`() {
        awaitFirstLaunchSeeded()
        onStore(pump) { settings.filter("com.android.dialer") }

        relaunch()

        launcher.settings.openFromHomeMenu()
        launcher.settings.awaitHeader()
        // The filter row's live value: one filtered app, still set after restart.
        launcher.settings.awaitNotificationFilterSummary("1 app")
        assertEquals(setOf("com.android.dialer"), onStore(pump) { settings.filtered.first() })
    }

    @Test
    fun `a relaunch keeps custom labels`() {
        awaitFirstLaunchSeeded()
        onStore(pump) { settings.setLabel("com.android.contacts", "People") }

        relaunch()

        launcher.allApps.open()
        launcher.allApps.awaitApp("People")
        launcher.allApps.assertAppAbsent("Contacts")
    }
}

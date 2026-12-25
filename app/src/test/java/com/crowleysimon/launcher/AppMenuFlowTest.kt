package com.crowleysimon.launcher

import android.content.Intent
import android.view.KeyEvent
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.onStore
import com.crowleysimon.launcher.testing.robots.actions.AppMenuFlowRobot
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The corners of the per-app menu that `AppActionsFlowTest` does not reach: what
 * the menu looks like for a *system* app, what it does once the app is gone, and
 * the two-way behaviour of the custom name.
 *
 * All of it is driven with the keypad and a numbered row, and every "it changed"
 * is read back out of the real `SettingsStore`.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class AppMenuFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val appMenu = AppMenuFlowRobot()

    @Inject
    lateinit var settings: SettingsStore

    private val pump = { appMenu.waitForIdle() }

    @Before
    fun setUp() {
        hiltRule.inject()
        appMenu.setInstalledApps(
            listOf(
                app("com.example.camera", "Camera", isSystem = false),
                app(SYSTEM_PACKAGE, "Settings", isSystem = true),
            ),
        )
        // Camera is pinned in every test here: it makes "Remove from slot 3" the
        // first menu row, which is how the tests tell the two apps apart.
        onStore(pump) { settings.assignSlot(2, "com.example.camera") }
        appMenu.awaitTag("tile-0")
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    private fun app(
        packageName: String,
        label: String,
        isSystem: Boolean,
    ) = AppEntry(
        packageName = packageName,
        activityName = "$packageName.Main",
        label = label,
        versionCode = 1L,
        isSystem = isSystem,
        launchIntent = Intent().setClassName(packageName, "$packageName.Main"),
    )

    private fun dispatch(keyCode: Int) = appMenu.press(keyCode)

    private fun openMenuFor(query: String, firstRow: String) = appMenu.openMenuFor(query, firstRow)

    private fun slot(index: Int): String? = onStore(pump) { settings.slots.first()[index] }

    private fun labels(): Map<String, String> = onStore(pump) { settings.labels.first() }

    private companion object {
        const val CAMERA_QUERY = AppMenuFlowRobot.CAMERA_QUERY
        const val SETTINGS_QUERY = AppMenuFlowRobot.SETTINGS_QUERY

        /** Deliberately avoids a DefaultSeeds candidate that would pin before typing. */
        const val SYSTEM_PACKAGE = AppMenuFlowRobot.SYSTEM_PACKAGE
    }

    @Test
    fun `a system app's menu stops at five rows so 6 does nothing`() {
        openMenuFor(SETTINGS_QUERY, "Assign to slot")

        // Positive control: digit 2 addresses the existing rename row, so the
        // number shortcuts really do reach the menu. The 6 below is inert
        // because there is no sixth row, not because the digits are dead.
        dispatch(KeyEvent.KEYCODE_2)
        appMenu.awaitText("Rename app")
        dispatch(KeyEvent.KEYCODE_BACK)
        appMenu.awaitText("App actions")

        // Five rows: assign, rename, hide, filter, app info. Uninstall is absent
        // because a system app cannot be removed by the user, so the sixth digit
        // addresses nothing and must be inert.
        dispatch(KeyEvent.KEYCODE_6)

        appMenu.waitForIdle()
        appMenu.assertTextCount("Uninstall?", 0)
        assertTrue("6 must not reach a row", TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `a user's app's menu does have a sixth row that asks before uninstalling`() {
        openMenuFor(CAMERA_QUERY, "Remove from slot 3")

        // Pinned user app has 7 rows: Move to slot, Remove from slot, Rename,
        // Hide, Filter notifications, App info, Uninstall.
        dispatch(KeyEvent.KEYCODE_7)

        appMenu.awaitText("Uninstall?")
        assertTrue("the confirm must come before any launch", TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `a system app's fifth row is app info and it does launch`() {
        openMenuFor(SETTINGS_QUERY, "Assign to slot")

        dispatch(KeyEvent.KEYCODE_5)

        appMenu.awaitAppLaunch()
        assertEquals(
            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            TestDoubles.appLauncher.launched.single().action,
        )
    }

    @Test
    fun `resetting the name brings the installed one back`() {
        openMenuFor(CAMERA_QUERY, "Remove from slot 3")

        dispatch(KeyEvent.KEYCODE_3)
        appMenu.awaitText("Rename app")
        appMenu.replaceRenameText("Photo")
        appMenu.clickSaveHint()
        appMenu.awaitText("Reset name", substring = true)
        assertEquals("Photo", labels()["com.example.camera"])

        // Row 3 is still Rename and row 4 is Reset name, but the digit must
        // only ask: the label survives the first press and the dialog has to
        // be confirmed.
        dispatch(KeyEvent.KEYCODE_4)

        appMenu.awaitText("Reset name?")
        assertEquals("the label must survive the first press", "Photo", labels()["com.example.camera"])

        // The dialog's confirm is the unnumbered "Reset name"; row 3 is numbered.
        appMenu.clickDialogAction("Reset name")

        // The menu reflows to six rows and scrolls to keep row 3 in view, so
        // Rename's row can sit above the fold on this compact screen. The row
        // disappearing is what proves the reset landed; the store and the grid
        // below prove the installed name came back.
        appMenu.awaitNoText("Reset name", substring = true)
        assertNull("the custom label must be gone", labels()["com.example.camera"])
        dispatch(KeyEvent.KEYCODE_BACK)
        appMenu.awaitText("Camera")
        appMenu.assertTextCount("Photo", 0)
    }

    @Test
    fun `saving the installed name is the same as resetting it`() {
        openMenuFor(CAMERA_QUERY, "Remove from slot 3")
        dispatch(KeyEvent.KEYCODE_3)
        appMenu.awaitText("Rename app")
        appMenu.replaceRenameText("Camera")
        appMenu.clickSaveHint()

        // Typing the installed name is not a rename, so the label goes away.
        appMenu.awaitText("3 Rename")
        assertNull(labels()["com.example.camera"])
    }

    @Test
    fun `clearing the field empties the custom name`() {
        openMenuFor(CAMERA_QUERY, "Remove from slot 3")
        dispatch(KeyEvent.KEYCODE_3)
        appMenu.awaitText("Rename app")
        appMenu.replaceRenameText("")
        appMenu.clickSaveHint()

        appMenu.awaitText("3 Rename")
        assertNull(labels()["com.example.camera"])
    }

    @Test
    fun `cancelling the rename leaves the name alone`() {
        openMenuFor(CAMERA_QUERY, "Remove from slot 3")

        dispatch(KeyEvent.KEYCODE_3)
        appMenu.awaitText("Rename app")
        appMenu.replaceRenameText("Photo")
        dispatch(KeyEvent.KEYCODE_BACK)

        appMenu.awaitText("3 Rename")
        assertNull("Back must not save the field", labels()["com.example.camera"])
    }

    @Test
    fun `an app that disappears while its menu is open says so instead of acting`() {
        openMenuFor(CAMERA_QUERY, "Remove from slot 3")

        TestDoubles.packageSource.entries = TestDoubles.packageSource.entries
            .filterNot { it.packageName == "com.example.camera" }
        TestDoubles.packageSource.notifyChange()

        appMenu.awaitText("This app is no longer installed.")
        // Nothing to act on, so no numbered rows at all.
        appMenu.assertTextCount("Uninstall", 0, substring = true)
        assertTrue(TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `the slot picker replaces the app already in the chosen slot`() {
        appMenu.awaitText("3. Camera")

        // Pin the system Settings app to slot 3 through the picker: Camera must
        // leave rather than be pinned twice.
        openMenuFor(SETTINGS_QUERY, "Assign to slot")
        dispatch(KeyEvent.KEYCODE_1)
        appMenu.awaitText("1 Empty")
        dispatch(KeyEvent.KEYCODE_3)

        // The picker returns to All apps with the search still typed, and Back
        // erases a digit before it pops, so walk it all the way out.
        repeat(12) { dispatch(KeyEvent.KEYCODE_BACK) }
        appMenu.awaitText("3. Settings")
        assertEquals(SYSTEM_PACKAGE, slot(2))
        assertNull("the replaced app must leave its slot", slot(0))
    }
}

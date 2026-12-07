package com.crowleysimon.launcher

import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.settings.SettingsStore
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
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var settings: SettingsStore

    private val pump = { composeRule.waitForIdle() }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            app("com.example.camera", "Camera", isSystem = false),
            app(SYSTEM_PACKAGE, "Settings", isSystem = true),
        )
        TestDoubles.packageSource.notifyChange()
        // Camera is pinned in every test here: it makes "Remove from slot 3" the
        // first menu row, which is how the tests tell the two apps apart.
        onStore(pump) { settings.assignSlot(2, "com.example.camera") }
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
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

    private fun dispatch(keyCode: Int) {
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(keyCode) }
        composeRule.waitForIdle()
    }

    /**
     * `#`, then the T9 digits of the label, then `*` for the focused app's menu.
     * [firstRow] is the menu's row 1, which differs between a pinned and an
     * unpinned app and so proves which app the menu is about.
     */
    private fun openMenuFor(query: String, firstRow: String) {
        dispatch(KeyEvent.KEYCODE_POUND)
        composeRule.waitUntilExactlyOneExists(hasText("Type digits to search"), 5_000)
        query.forEach { dispatch(KeyEvent.KEYCODE_0 + it.digitToInt()) }
        composeRule.waitUntilExactlyOneExists(hasText(queryLabel(query)), 5_000)
        dispatch(KeyEvent.KEYCODE_STAR)
        composeRule.waitUntilExactlyOneExists(hasText("App actions"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText(firstRow, substring = true), 5_000)
    }

    private fun queryLabel(query: String): String = when (query) {
        CAMERA_QUERY -> "Camera"
        SETTINGS_QUERY -> "Settings"
        else -> error("no expectation for $query")
    }

    private fun slot(index: Int): String? = onStore(pump) { settings.slots.first()[index] }

    private fun labels(): Map<String, String> = onStore(pump) { settings.labels.first() }

    private companion object {
        /** T9 of "Camera" and of "Settings" (S=7 E=3 T=8 T=8 I=4 N=6 G=4 S=7). */
        const val CAMERA_QUERY = "226372"
        const val SETTINGS_QUERY = "73884647"


        /**
         * Deliberately *not* `com.android.settings`: that is a `DefaultSeeds`
         * candidate, so the grid would pin it before the test could type.
         */
        const val SYSTEM_PACKAGE = "com.example.syssettings"
    }

    @Test
    fun `a system app's menu stops at five rows so 6 does nothing`() {
        openMenuFor(SETTINGS_QUERY, "Assign to slot")

        // Positive control: digit 2 addresses the existing rename row, so the
        // number shortcuts really do reach the menu. The 6 below is inert
        // because there is no sixth row, not because the digits are dead.
        dispatch(KeyEvent.KEYCODE_2)
        composeRule.waitUntilExactlyOneExists(hasText("Rename app"), 5_000)
        dispatch(KeyEvent.KEYCODE_BACK)
        composeRule.waitUntilExactlyOneExists(hasText("App actions"), 5_000)

        // Five rows: assign, rename, hide, filter, app info. Uninstall is absent
        // because a system app cannot be removed by the user, so the sixth digit
        // addresses nothing and must be inert.
        dispatch(KeyEvent.KEYCODE_6)

        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("Uninstall?").assertCountEquals(0)
        assertTrue("6 must not reach a row", TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `a user's app's menu does have a sixth row that asks before uninstalling`() {
        openMenuFor(CAMERA_QUERY, "Remove from slot 3")

        // Pinned user app has 7 rows: Move to slot, Remove from slot, Rename,
        // Hide, Filter notifications, App info, Uninstall.
        dispatch(KeyEvent.KEYCODE_7)

        composeRule.waitUntilExactlyOneExists(hasText("Uninstall?"), 5_000)
        assertTrue("the confirm must come before any launch", TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `a system app's fifth row is app info and it does launch`() {
        openMenuFor(SETTINGS_QUERY, "Assign to slot")

        dispatch(KeyEvent.KEYCODE_5)

        composeRule.waitUntil(5_000) { TestDoubles.appLauncher.launched.isNotEmpty() }
        assertEquals(
            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            TestDoubles.appLauncher.launched.single().action,
        )
    }

    @Test
    fun `resetting the name brings the installed one back`() {
        openMenuFor(CAMERA_QUERY, "Remove from slot 3")

        dispatch(KeyEvent.KEYCODE_3)
        composeRule.waitUntilExactlyOneExists(hasText("Rename app"), 5_000)
        composeRule.onNode(hasSetTextAction()).performTextReplacement("Photo")
        composeRule.onNodeWithTag("hint-OK").performClick()
        composeRule.waitUntilExactlyOneExists(hasText("Reset name", substring = true), 5_000)
        assertEquals("Photo", labels()["com.example.camera"])

        // Row 3 is still Rename and row 4 is Reset name, but the digit must
        // only ask: the label survives the first press and the dialog has to
        // be confirmed.
        dispatch(KeyEvent.KEYCODE_4)

        composeRule.waitUntilExactlyOneExists(hasText("Reset name?"), 5_000)
        assertEquals("the label must survive the first press", "Photo", labels()["com.example.camera"])

        // The dialog's confirm is the unnumbered "Reset name"; row 3 is numbered.
        composeRule.onNode(hasText("Reset name") and hasAnyAncestor(isDialog())).performClick()

        // The menu reflows to six rows and scrolls to keep row 3 in view, so
        // Rename's row can sit above the fold on this compact screen. The row
        // disappearing is what proves the reset landed; the store and the grid
        // below prove the installed name came back.
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Reset name", substring = true)
                .fetchSemanticsNodes()
                .isEmpty()
        }
        assertNull("the custom label must be gone", labels()["com.example.camera"])
        dispatch(KeyEvent.KEYCODE_BACK)
        composeRule.waitUntilExactlyOneExists(hasText("Camera"), 5_000)
        composeRule.onAllNodesWithText("Photo").assertCountEquals(0)
    }

    @Test
    fun `saving the installed name is the same as resetting it`() {
        openMenuFor(CAMERA_QUERY, "Remove from slot 3")
        dispatch(KeyEvent.KEYCODE_3)
        composeRule.waitUntilExactlyOneExists(hasText("Rename app"), 5_000)
        composeRule.onNode(hasSetTextAction()).performTextReplacement("Camera")
        composeRule.onNodeWithTag("hint-OK").performClick()

        // Typing the installed name is not a rename, so the label goes away.
        composeRule.waitUntilExactlyOneExists(hasText("3 Rename"), 5_000)
        assertNull(labels()["com.example.camera"])
    }

    @Test
    fun `clearing the field empties the custom name`() {
        openMenuFor(CAMERA_QUERY, "Remove from slot 3")
        dispatch(KeyEvent.KEYCODE_3)
        composeRule.waitUntilExactlyOneExists(hasText("Rename app"), 5_000)
        composeRule.onNode(hasSetTextAction()).performTextReplacement("")
        composeRule.onNodeWithTag("hint-OK").performClick()

        composeRule.waitUntilExactlyOneExists(hasText("3 Rename"), 5_000)
        assertNull(labels()["com.example.camera"])
    }

    @Test
    fun `cancelling the rename leaves the name alone`() {
        openMenuFor(CAMERA_QUERY, "Remove from slot 3")

        dispatch(KeyEvent.KEYCODE_3)
        composeRule.waitUntilExactlyOneExists(hasText("Rename app"), 5_000)
        composeRule.onNode(hasSetTextAction()).performTextReplacement("Photo")
        dispatch(KeyEvent.KEYCODE_BACK)

        composeRule.waitUntilExactlyOneExists(hasText("3 Rename"), 5_000)
        assertNull("Back must not save the field", labels()["com.example.camera"])
    }

    @Test
    fun `an app that disappears while its menu is open says so instead of acting`() {
        openMenuFor(CAMERA_QUERY, "Remove from slot 3")

        TestDoubles.packageSource.entries = TestDoubles.packageSource.entries
            .filterNot { it.packageName == "com.example.camera" }
        TestDoubles.packageSource.notifyChange()

        composeRule.waitUntilExactlyOneExists(
            hasText("This app is no longer installed."),
            5_000,
        )
        // Nothing to act on, so no numbered rows at all.
        composeRule.onAllNodesWithText("Uninstall", substring = true).assertCountEquals(0)
        assertTrue(TestDoubles.appLauncher.launched.isEmpty())
    }

    @Test
    fun `the slot picker replaces the app already in the chosen slot`() {
        composeRule.waitUntilExactlyOneExists(hasText("3. Camera"), 5_000)

        // Pin the system Settings app to slot 3 through the picker: Camera must
        // leave rather than be pinned twice.
        openMenuFor(SETTINGS_QUERY, "Assign to slot")
        dispatch(KeyEvent.KEYCODE_1)
        composeRule.waitUntilExactlyOneExists(hasText("1 Empty"), 5_000)
        dispatch(KeyEvent.KEYCODE_3)

        // The picker returns to All apps with the search still typed, and Back
        // erases a digit before it pops, so walk it all the way out.
        repeat(12) { dispatch(KeyEvent.KEYCODE_BACK) }
        composeRule.waitUntilExactlyOneExists(hasText("3. Settings"), 5_000)
        assertEquals(SYSTEM_PACKAGE, slot(2))
        assertNull("the replaced app must leave its slot", slot(0))
    }
}

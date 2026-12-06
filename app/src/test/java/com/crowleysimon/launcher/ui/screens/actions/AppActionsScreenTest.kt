package com.crowleysimon.launcher.ui.screens.actions

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.R
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeAppLauncher
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.FakePackageSource
import com.crowleysimon.launcher.testing.MainDispatcherRule
import com.crowleysimon.launcher.testing.testSettingsStore
import com.crowleysimon.launcher.ui.NotificationAccess
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import com.crowleysimon.launcher.ui.nav.AppController
import com.crowleysimon.launcher.ui.nav.Navigator
import com.crowleysimon.launcher.ui.nav.Screen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The real [AppActionsScreen] over the real view model: the menu it renders is
 * the one the catalogue, the pins and the notification filter decide.
 */
@RunWith(RobolectricTestRunner::class)
// Tall enough for the whole six-row menu; the screen scrolls in the real app.
@Config(qualifiers = "w480dp-h960dp")
class AppActionsScreenTest {
    @get:Rule val mainRule = MainDispatcherRule()
    @get:Rule val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val source = FakePackageSource()
    private val launcher = FakeAppLauncher()
    private val scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
    private lateinit var settings: SettingsStore
    private lateinit var viewModel: AppActionsViewModel
    private lateinit var navigator: Navigator
    private lateinit var controller: AppController

    @Before
    fun setUp() {
        settings = testSettingsStore(context, scope)
        source.entries = listOf(
            app(CAMERA, "Camera"),
            app(SYSTEM, "System Settings", isSystem = true),
        )
        viewModel = newViewModel()
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    /**
     * Builds the view model with the access seam when it exists. Reflecting on
     * the constructor keeps this test source compiling against the tree before
     * the fix, where there is no seam to pass.
     */
    private fun newViewModel(
        access: NotificationAccess = FakeNotificationAccess(initialGranted = true),
    ): AppActionsViewModel {
        val repository = InstalledAppsRepository(source, settings, UnconfinedTestDispatcher(), scope)
        val constructor = AppActionsViewModel::class.java.constructors.single()
        return if (constructor.parameterCount == 4) {
            constructor.newInstance(repository, settings, access, launcher) as AppActionsViewModel
        } else {
            constructor.newInstance(repository, settings, launcher) as AppActionsViewModel
        }
    }

    private fun app(packageName: String, label: String, isSystem: Boolean = false) = AppEntry(
        packageName = packageName,
        activityName = "$packageName.Main",
        label = label,
        versionCode = 1L,
        isSystem = isSystem,
        launchIntent = Intent().setClassName(packageName, "$packageName.Main"),
    )

    private fun str(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun setContent(
        packageName: String = CAMERA,
        // An uninstalled package has no actions to wait for, so the caller
        // decides what "the screen has its data" means.
        settled: (AppActionsUiState) -> Boolean = { it.actions.isNotEmpty() },
    ) {
        navigator = Navigator().apply { push(Screen.AppActions(packageName)) }
        controller = AppController(navigator)
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    AppActionsScreen(
                        navigator = navigator,
                        controller = controller,
                        viewModel = viewModel,
                    )
                }
            }
        }
        compose.waitUntil(TIMEOUT) { settled(viewModel.state.value) }
        compose.waitForIdle()
    }

    /** The header renders "  <subtitle>"; nothing else on the screen repeats it. */
    private fun assertSubtitleOnly(subtitle: String) {
        compose.onAllNodesWithText(subtitle, substring = true).assertCountEquals(1)
    }

    @Test
    fun `the menu is numbered and names the app`() {
        setContent()

        compose.onNodeWithText(str(R.string.title_app_actions)).assertExists()
        assertSubtitleOnly("Camera")
        compose.onNodeWithText("1 ${str(R.string.action_assign_slot)}").assertExists()
        compose.onNodeWithText("2 ${str(R.string.action_rename)}").assertExists()
        compose.onNodeWithText("3 ${str(R.string.action_hide)}").assertExists()
        compose.onNodeWithText("4 ${str(R.string.action_filter_notifications)}").assertExists()
        compose.onNodeWithText("5 ${str(R.string.action_app_info)}").assertExists()
        compose.onNodeWithText("6 ${str(R.string.action_uninstall)}").assertExists()
    }

    @Test
    fun `without notification access the filter is queued and the screen says so`() {
        viewModel = newViewModel(FakeNotificationAccess(initialGranted = false))
        setContent()

        // Spelled out, not read from R.string: this covering test must compile
        // against the tree without the fix (the proof's red run).
        compose.onNodeWithText("Filtering is queued until notification access is granted.")
            .assertExists()
        val row = "4 Filter notifications - access needed"
        compose.onNodeWithText(row).assertExists()
        compose.onNodeWithText("4 ${str(R.string.action_filter_notifications)}").assertDoesNotExist()

        compose.onNodeWithText(row).performClick()

        compose.waitUntil(TIMEOUT) {
            viewModel.state.value.actions.getOrNull(3) == AppAction.AllowNotifications
        }
        compose.runOnIdle {
            // The toggle still stores the filter even though no notification
            // will be dismissed until the grant arrives.
            assertEquals(setOf(CAMERA), runBlocking { settings.filtered.first() })
            assertTrue(launcher.launched.isEmpty())
        }
        compose.onNodeWithText("4 ${str(R.string.action_allow_notifications)}").assertExists()
        compose.onNodeWithText("Filtering is queued until notification access is granted.")
            .assertExists()
    }

    @Test
    fun `with notification access the filter row is plain and has no caveat`() {
        viewModel = newViewModel(FakeNotificationAccess(initialGranted = true))
        setContent()

        compose.onNodeWithText("4 ${str(R.string.action_filter_notifications)}").assertExists()
        compose.onNodeWithText("Filtering is queued until notification access is granted.")
            .assertDoesNotExist()
    }

    @Test
    fun `a pinned renamed and filtered app gets the opposite rows`() {
        write {
            settings.assignSlot(2, CAMERA)
            settings.setLabel(CAMERA, "Snap")
            settings.filter(CAMERA)
        }
        setContent()

        compose.onNodeWithText("1 ${str(R.string.action_move_to_slot)}").assertExists()
        compose.onNodeWithText("2 ${str(R.string.action_remove_slot, 3)}").assertExists()
        // Rename stays; Reset name is added after it for the custom label.
        compose.onNodeWithText("3 ${str(R.string.action_rename)}").assertExists()
        compose.onNodeWithText("4 ${str(R.string.action_reset_name)}").assertExists()
        compose.onNodeWithText("6 ${str(R.string.action_allow_notifications)}").assertExists()
        // The unpinned "Assign to slot" label must be gone, not merely reordered.
        compose.onNodeWithText(str(R.string.action_assign_slot)).assertDoesNotExist()
    }

    @Test
    fun `a system app is never offered for uninstall`() {
        setContent(SYSTEM)

        compose.onNodeWithText(str(R.string.action_uninstall)).assertDoesNotExist()
        // Five rows, so App info is last and Uninstall is gone entirely.
        compose.onNodeWithText("5 ${str(R.string.action_app_info)}").assertExists()
        compose.onNodeWithText("6 ${str(R.string.action_uninstall)}").assertDoesNotExist()
        compose.onNodeWithText(str(R.string.title_app_actions)).assertExists()
    }

    @Test
    fun `an app that left the catalogue says so instead of listing actions`() {
        setContent("com.a.gone", settled = { it.label == "com.a.gone" })

        compose.onNodeWithText(str(R.string.actions_gone)).assertExists()
        compose.onNodeWithText(str(R.string.action_hide)).assertDoesNotExist()
    }

    @Test
    fun `hide asks first and only the confirm hides and leaves the screen`() {
        setContent()

        compose.onNodeWithText("3 ${str(R.string.action_hide)}").performClick()

        // One press must only ask: the app is not hidden and the menu is still
        // there underneath. The title and message are spelled out, not read
        // from R.string: this covering test must compile against the tree
        // without the fix (the proof's red run).
        compose.waitUntil(TIMEOUT) {
            compose.onAllNodesWithText("Hide?").fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
        compose.onNodeWithText("Hide?").assertExists()
        compose.onNodeWithText(
            "Camera will be removed from All apps. To bring it back, open Settings, then Hidden apps.",
        ).assertExists()
        compose.onNodeWithText("Cancel").assertIsFocused()
        compose.runOnIdle {
            assertEquals(emptySet<String>(), runBlocking { settings.hidden.first() })
            assertEquals(Screen.AppActions(CAMERA), navigator.current)
        }

        // Cancel leaves both the app and the menu alone.
        compose.onNodeWithText("Cancel").performClick()
        compose.waitUntil(TIMEOUT) {
            compose.onAllNodesWithText("Hide?").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithText("3 ${str(R.string.action_hide)}").assertExists()
        compose.runOnIdle {
            assertEquals(emptySet<String>(), runBlocking { settings.hidden.first() })
            assertEquals(Screen.AppActions(CAMERA), navigator.current)
        }

        // Call is swallowed: it neither confirms nor dismisses the dialog.
        compose.onNodeWithText("3 ${str(R.string.action_hide)}").performClick()
        compose.waitUntil(TIMEOUT) {
            compose.onAllNodesWithText("Hide?").fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
        compose.onNodeWithText("Cancel").assertIsFocused()
        compose.onNodeWithText("Cancel").performKeyInput { pressKey(Key.Call) }
        compose.waitForIdle()
        compose.onNodeWithText("Hide?").assertExists()
        compose.onNodeWithText("Cancel").assertIsFocused()
        compose.runOnIdle {
            assertEquals(emptySet<String>(), runBlocking { settings.hidden.first() })
            assertEquals(Screen.AppActions(CAMERA), navigator.current)
        }

        // OK on the focused confirm hides it and leaves the menu.
        compose.onNodeWithText("Cancel").performKeyInput { pressKey(Key.DirectionRight) }
        compose.onNodeWithText(str(R.string.action_hide)).assertIsFocused()
        compose.onNodeWithText(str(R.string.action_hide))
            .performKeyInput { pressKey(Key.DirectionCenter) }

        compose.waitUntil(TIMEOUT) { navigator.current == Screen.Home }
        compose.runOnIdle {
            assertEquals(setOf(CAMERA), runBlocking { settings.hidden.first() })
        }
    }

    @Test
    fun `assign to slot opens the picker for the same app`() {
        setContent()

        compose.onNodeWithText("1 ${str(R.string.action_assign_slot)}").performClick()

        compose.runOnIdle { assertEquals(Screen.SlotPicker(CAMERA), navigator.current) }
    }

    @Test
    fun `rename opens the rename screen for the same app`() {
        setContent()

        compose.onNodeWithText("2 ${str(R.string.action_rename)}").performClick()

        compose.runOnIdle { assertEquals(Screen.Rename(CAMERA), navigator.current) }
    }

    @Test
    fun `reset name asks first and only the confirm clears the label`() {
        write { settings.setLabel(CAMERA, "Snap") }
        setContent()

        compose.onNodeWithText("3 ${str(R.string.action_reset_name)}").performClick()

        // One press must only ask: the custom label survives it.
        compose.runOnIdle {
            assertEquals(mapOf(CAMERA to "Snap"), runBlocking { settings.labels.first() })
        }

        // The dialog names the installed label that will come back. Its text
        // is spelled out, not read from R.string: this covering test must
        // compile against the tree without the fix (the proof's red run).
        compose.waitUntil(TIMEOUT) {
            compose.onAllNodesWithText("Reset name?").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Reset name?").assertExists()
        compose.onNodeWithText("The name will return to Camera.").assertExists()

        // The dialog's confirm is the unnumbered "Reset name"; row 3 is numbered.
        compose.onNodeWithText(str(R.string.action_reset_name)).performClick()

        compose.runOnIdle {
            assertEquals(emptyMap<String, String>(), runBlocking { settings.labels.first() })
        }
    }

    @Test
    fun `app info opens the system details screen for the app`() {
        setContent()

        compose.onNodeWithText("5 ${str(R.string.action_app_info)}").performClick()

        compose.runOnIdle {
            val intent = launcher.launched.single()
            assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, intent.action)
            assertEquals("package:$CAMERA", intent.data.toString())
        }
    }

    @Test
    fun `uninstall asks first and only the confirm sends the delete intent`() {
        setContent()

        compose.onNodeWithText("6 ${str(R.string.action_uninstall)}").performClick()
        compose.waitUntil(TIMEOUT) {
            compose.onAllNodesWithText(str(R.string.confirm_uninstall_title))
                .fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithText(str(R.string.confirm_uninstall_title)).assertExists()
        compose.onNodeWithText(
            str(R.string.confirm_uninstall_message, "Camera"),
        ).assertExists()
        compose.runOnIdle { assertTrue(launcher.launched.isEmpty()) }

        // The confirm button is the unnumbered "Uninstall"; row 6 is numbered.
        compose.onNodeWithText(str(R.string.action_uninstall)).performClick()

        compose.runOnIdle {
            assertEquals(Intent.ACTION_DELETE, launcher.launched.single().action)
            assertEquals("package:$CAMERA", launcher.launched.single().data.toString())
        }
    }

    @Test
    fun `the hint bar stays hidden when only obvious actions exist`() {
        setContent()

        compose.onNodeWithText("Select").assertDoesNotExist()
        compose.onNodeWithText("Close").assertDoesNotExist()
    }

    /** Settings writes are suspend; the store is a real DataStore on real IO. */
    private fun write(block: suspend () -> Unit) = runBlocking { block() }

    private companion object {
        const val CAMERA = "com.a.camera"
        const val SYSTEM = "com.a.settings"
        const val TIMEOUT = 5_000L
    }
}

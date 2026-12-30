package com.crowleysimon.launcher.ui.screens.home

import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.R
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeAppLauncher
import com.crowleysimon.launcher.testing.FakeIconLoader
import com.crowleysimon.launcher.testing.FakeNotificationLog
import com.crowleysimon.launcher.testing.FakePackageSource
import com.crowleysimon.launcher.testing.MainDispatcherRule
import com.crowleysimon.launcher.testing.testSettingsStore
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import com.crowleysimon.launcher.ui.nav.AppController
import com.crowleysimon.launcher.ui.nav.HardwareKey
import com.crowleysimon.launcher.ui.nav.Navigator
import com.crowleysimon.launcher.ui.nav.Screen
import com.crowleysimon.launcher.ui.nav.saveKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The real [HomeScreen] over the real view model. The nine tiles, the focus ring
 * and the hint bar are the whole product here, so most of these are render
 * assertions; the digit and Call routes exist because the screen owns them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w480dp-h640dp")
class HomeScreenTest {
    @get:Rule val mainRule = MainDispatcherRule()
    @get:Rule val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val source = FakePackageSource()
    private val launcher = FakeAppLauncher()
    private val log = FakeNotificationLog()
    private val scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
    private lateinit var settings: SettingsStore
    private lateinit var viewModel: HomeViewModel
    private lateinit var navigator: Navigator
    private lateinit var controller: AppController

    @Before
    fun setUp() {
        settings = testSettingsStore(context, scope)
        source.entries = listOf(app(PHONE, "Phone"), app(CAMERA, "Camera"))
        viewModel = HomeViewModel(
            repository = InstalledAppsRepository(source, settings, UnconfinedTestDispatcher(), scope),
            settings = settings,
            launcher = launcher,
            iconLoader = FakeIconLoader(),
            log = log,
        )
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun app(packageName: String, label: String) = AppEntry(
        packageName = packageName,
        activityName = "$packageName.Main",
        label = label,
        versionCode = 1L,
        isSystem = false,
        launchIntent = Intent().setClassName(packageName, "$packageName.Main"),
    )

    private fun str(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    /** The grid numbers its tiles "3. Camera", unlike the menus' "3 Camera". */
    private fun slotLabel(number: Int, label: String) = str(R.string.home_slot_label, number, label)

    private fun setContent() {
        navigator = Navigator()
        controller = AppController(navigator)
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    HomeScreen(
                        navigator = navigator,
                        controller = controller,
                        viewModel = viewModel,
                    )
                }
            }
        }
        // The default seed pins slot 1 from the real catalogue.
        compose.waitUntil(TIMEOUT) { viewModel.state.value.slots.firstOrNull()?.entry != null }
        compose.waitForIdle()
    }

    @Test
    fun `the nine tiles are numbered from one to nine`() {
        setContent()

        // Nine distinct tags, no more and no fewer: the grid is 3x3.
        (0..8).forEach { index -> compose.onNodeWithTag("tile-$index").assertExists() }
        assertEquals(9, viewModel.state.value.slots.size)
    }

    @Test
    fun `a pin shows the app name and a free tile shows assign`() {
        setContent()

        compose.onNodeWithText(slotLabel(1, "Phone")).assertExists()
        compose.onNodeWithText(slotLabel(2, str(R.string.home_assign))).assertExists()
    }

    @Test
    fun `a custom label wins over the installed name on its tile`() {
        write { settings.setLabel(CAMERA, "Snap") }
        write { settings.assignSlot(1, CAMERA) }
        setContent()

        compose.onNodeWithText(slotLabel(2, "Snap")).assertExists()
        compose.onNodeWithText(slotLabel(2, "Camera")).assertDoesNotExist()
    }

    @Test
    fun `only the first tile carries the focus ring`() {
        setContent()

        compose.onNodeWithTag("tile-0").assertIsSelected()
        (1..8).forEach { index ->
            compose.onNodeWithTag("tile-$index").assertIsNotSelected()
        }
    }

    @Test
    fun `the hint bar offers more, all apps and the dialer`() {
        setContent()

        compose.onNodeWithText("Open").assertDoesNotExist()
        compose.onNodeWithText("More").assertExists()
        compose.onNodeWithText(str(R.string.hint_all_apps)).assertExists()
        compose.onNodeWithText(str(R.string.hint_dialer)).assertExists()
    }

    @Test
    fun `the more hint opens the home menu for the focused tile`() {
        setContent()

        compose.onNodeWithText("More").performClick()

        assertEquals("home-menu:com.android.dialer", navigator.current.saveKey())
    }

    @Test
    fun `the all-apps hint opens the search list`() {
        setContent()

        compose.onNodeWithText(str(R.string.hint_all_apps)).performClick()

        assertEquals(Screen.AllApps(), navigator.current)
    }

    @Test
    fun `a populated tile launches its app`() {
        setContent()

        compose.onNodeWithText(slotLabel(1, "Phone")).performClick()
        compose.waitUntil(TIMEOUT) { launcher.launched.isNotEmpty() }

        assertEquals(PHONE, launcher.launched.single().component?.packageName)
    }

    @Test
    fun `a free tile opens the assign flow for that slot`() {
        setContent()

        compose.onNodeWithText(slotLabel(2, str(R.string.home_assign))).performClick()

        assertEquals(Screen.AllApps(assignSlot = 2), navigator.current)
    }

    @Test
    fun `a digit jumps to that tile and opens it`() {
        write { settings.assignSlot(1, CAMERA) }
        setContent()

        compose.runOnIdle { controller.handleDigit(2) }
        compose.waitUntil(TIMEOUT) { launcher.launched.isNotEmpty() }

        assertEquals(CAMERA, launcher.launched.single().component?.packageName)
        compose.onNodeWithTag("tile-1").assertIsSelected()
    }

    @Test
    fun `zero opens the notification log`() {
        setContent()

        assertEquals(true, controller.handleDigit(0))

        assertEquals(Screen.NotificationLog, navigator.current)
    }

    @Test
    fun `a filtered notification adds the log hint`() {
        setContent()
        compose.onAllNodesWithText(str(R.string.home_filtered_hint, 0)).assertCountEquals(0)

        log.seed(
            FilteredNotification("k1", CAMERA, "Ada", "Lunch?", 0L),
            FilteredNotification("k2", PHONE, "Bo", "Tea?", 0L),
        )
        compose.waitUntil(TIMEOUT) {
            compose.onAllNodesWithText(str(R.string.home_filtered_hint, 2))
                .fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithText(str(R.string.home_filtered_hint, 2)).assertExists()
    }

    @Test
    fun `the call key opens the dialer and a refusal is shown on the grid`() {
        launcher.succeed = false
        setContent()

        assertEquals(true, controller.handleKey(HardwareKey.Call))
        compose.waitUntil(TIMEOUT) { viewModel.state.value.dialerFailed }

        compose.onNodeWithText(str(R.string.error_dialer_failed)).assertExists()
    }

    @Test
    fun `a failed launch names the app on the grid`() {
        launcher.succeed = false
        setContent()

        compose.onNodeWithText(slotLabel(1, "Phone")).performClick()
        compose.waitUntil(TIMEOUT) { viewModel.state.value.launchError != null }

        compose.onNodeWithText(str(R.string.error_launch_failed, "Phone")).assertExists()
    }

    @Test
    fun `a pin to an app that was uninstalled stays a placeholder`() {
        setContent()
        // The stale pin is written after seeding, so nothing refills the slot.
        write { settings.assignSlot(1, "com.a.vanished") }
        compose.waitUntil(TIMEOUT) {
            viewModel.state.value.slots[1].assignedPackage == "com.a.vanished"
        }
        compose.waitForIdle()

        // Assigned but uninstalled: the tile falls back to the assign prompt.
        assertEquals("com.a.vanished", runBlocking { settings.slots.first() }[1])
        compose.onNodeWithText(slotLabel(2, str(R.string.home_assign))).assertExists()
    }

    private fun write(block: suspend () -> Unit) = runBlocking { block() }

    private companion object {
        const val PHONE = "com.android.dialer"
        const val CAMERA = "com.a.camera"
        const val TIMEOUT = 5_000L
    }
}

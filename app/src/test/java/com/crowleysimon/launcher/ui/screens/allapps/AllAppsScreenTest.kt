package com.crowleysimon.launcher.ui.screens.allapps

import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.R
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeAppLauncher
import com.crowleysimon.launcher.testing.FakeIconLoader
import com.crowleysimon.launcher.testing.FakePackageSource
import com.crowleysimon.launcher.testing.MainDispatcherRule
import com.crowleysimon.launcher.testing.testSettingsStore
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import com.crowleysimon.launcher.ui.nav.AppController
import com.crowleysimon.launcher.ui.nav.HardwareKey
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
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The real [AllAppsScreen] over the real view model. The content composable
 * already has a test; this one covers the wiring the screen itself owns: the
 * digits it feeds the query, the assign header, and the star route to actions.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w480dp-h960dp")
class AllAppsScreenTest {
    @get:Rule val mainRule = MainDispatcherRule()
    @get:Rule val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val source = FakePackageSource()
    private val launcher = FakeAppLauncher()
    private val scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
    private lateinit var settings: SettingsStore
    private lateinit var viewModel: AllAppsViewModel
    private lateinit var navigator: Navigator
    private lateinit var controller: AppController

    @Before
    fun setUp() {
        settings = testSettingsStore(context, scope)
        source.entries = listOf(
            app(CAMERA, "Camera"),
            app(MAPS, "Google Maps"),
            app(LAUNCHER, "Launcher"),
        )
        viewModel = AllAppsViewModel(
            repository = InstalledAppsRepository(source, settings, UnconfinedTestDispatcher(), scope),
            settings = settings,
            launcher = launcher,
            iconLoader = FakeIconLoader(),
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

    private fun setContent(assignSlot: Int? = null) {
        navigator = Navigator().apply { push(Screen.AllApps(assignSlot)) }
        controller = AppController(navigator)
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    AllAppsScreen(
                        navigator = navigator,
                        controller = controller,
                        viewModel = viewModel,
                    )
                }
            }
        }
        compose.waitUntil(TIMEOUT) { viewModel.state.value.results.isNotEmpty() }
        compose.waitForIdle()
    }

    @Test
    fun `the whole catalogue is listed with the plain header`() {
        setContent()

        compose.onNodeWithText(str(R.string.title_all_apps)).assertExists()
        compose.onNodeWithText("Camera").assertExists()
        compose.onNodeWithText("Google Maps").assertExists()
        compose.onNodeWithText("Launcher").assertExists()
    }

    @Test
    fun `a hidden app is kept out of the list`() {
        write { settings.hide(MAPS) }
        setContent()

        compose.onNodeWithText("Camera").assertExists()
        compose.onNodeWithText("Google Maps").assertDoesNotExist()
    }

    @Test
    fun `the digits the screen routes filter the real list`() {
        setContent()

        compose.runOnIdle {
            controller.handleDigit(5)
            controller.handleDigit(2)
        }
        compose.waitUntil(TIMEOUT) { viewModel.state.value.query == "52" }
        compose.waitForIdle()

        // 52 is T9 for "Launcher"; the other two labels start 22 and 46.
        compose.onNodeWithText("52").assertExists()
        compose.onNodeWithText("Launcher").assertExists()
        compose.onNodeWithText("Camera").assertDoesNotExist()
        compose.onNodeWithText("Google Maps").assertDoesNotExist()
    }

    @Test
    fun `an assign header replaces the title and a zero reads as a space`() {
        setContent(assignSlot = 3)

        compose.onNodeWithText(str(R.string.allapps_assign_header, 3)).assertExists()
        compose.onNodeWithText(str(R.string.title_all_apps)).assertDoesNotExist()

        compose.runOnIdle { controller.handleDigit(4); controller.handleDigit(6) }
        compose.waitUntil(TIMEOUT) { viewModel.state.value.query == "46" }
        compose.waitForIdle()
        compose.onNodeWithText("46").assertExists()
        compose.onNodeWithText("Google Maps").assertExists()

        // 0 is the T9 word separator, so the strip reads "46 627", not "460627".
        compose.runOnIdle {
            controller.handleDigit(0)
            controller.handleDigit(6)
            controller.handleDigit(2)
            controller.handleDigit(7)
        }
        compose.waitUntil(TIMEOUT) { viewModel.state.value.query == "460627" }
        compose.waitForIdle()
        compose.onNodeWithText("46 627").assertExists()
        compose.onNodeWithText("460627").assertDoesNotExist()
    }

    @Test
    fun `confirming a row launches that app`() {
        setContent()

        compose.onNodeWithText("Google Maps").performClick()
        compose.waitUntil(TIMEOUT) { launcher.launched.isNotEmpty() }

        assertEquals(MAPS, launcher.launched.single().component?.packageName)
    }

    @Test
    fun `confirming in assign mode pins the app and returns home`() {
        setContent(assignSlot = 2)

        compose.onNodeWithText("Camera").performClick()
        compose.waitUntil(TIMEOUT) { navigator.current == Screen.Home }
        compose.waitForIdle()

        // The pin landed in slot 2, and the screen popped the whole stack.
        assertEquals(CAMERA, runBlocking { settings.slots.first() }[1])
    }

    @Test
    fun `a pin badge shows the slot number on its row`() {
        write { settings.assignSlot(4, MAPS) }
        setContent()

        compose.onNodeWithText("5").assertExists()
    }

    @Test
    fun `a failed launch is reported on the screen`() {
        launcher.succeed = false
        setContent()

        compose.onNodeWithText("Camera").performClick()
        compose.waitUntil(TIMEOUT) { viewModel.state.value.launchError != null }

        compose.onNodeWithText(str(R.string.error_launch_failed, "Camera")).assertExists()
    }

    @Test
    fun `the hint bar offers only actions before a query`() {
        setContent()

        compose.onNodeWithText("Open").assertDoesNotExist()
        compose.onNodeWithText(str(R.string.hint_actions)).assertExists()
        compose.onNodeWithText("Close").assertDoesNotExist()
    }

    @Test
    fun backHintAppearsOnlyAsEraseWhenTheQueryHasDigits() {
        setContent()

        // Nothing to erase, so no Back hint is shown.
        compose.onNodeWithText(str(R.string.hint_erase)).assertDoesNotExist()

        compose.runOnIdle { controller.handleDigit(5) }
        compose.waitUntil(TIMEOUT) { viewModel.state.value.query == "5" }
        compose.waitForIdle()

        // With a digit typed the hint becomes Erase, and tapping it removes
        // that digit instead of leaving All apps.
        compose.onNodeWithText(str(R.string.hint_erase)).assertExists()
        compose.onNodeWithText(str(R.string.hint_erase)).performClick()
        compose.waitUntil(TIMEOUT) { viewModel.state.value.query.isEmpty() }
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(Screen.AllApps(), navigator.current) }

        // Empty again: Erase disappears.
        compose.onNodeWithText(str(R.string.hint_erase)).assertDoesNotExist()
    }

    @Test
    fun `the star key opens the actions screen for the focused row`() {
        setContent()

        // The focused row is the first result, sorted by label: Camera.
        assertEquals(true, controller.handleKey(HardwareKey.Star))
        assertEquals(Screen.AppActions(CAMERA), navigator.current)
    }

    @Test
    fun `an empty result set explains itself and how to clear the query`() {
        setContent()

        compose.runOnIdle { controller.handleDigit(9); controller.handleDigit(9) }
        compose.waitUntil(TIMEOUT) { viewModel.state.value.results.isEmpty() }

        compose.onNodeWithText(str(R.string.allapps_empty)).assertExists()
        compose.onNodeWithText(str(R.string.allapps_empty_hint)).assertExists()
    }

    private fun write(block: suspend () -> Unit) = runBlocking { block() }

    private companion object {
        const val CAMERA = "com.a.camera"
        const val MAPS = "com.a.maps"
        const val LAUNCHER = "com.a.launcher"
        const val TIMEOUT = 5_000L
    }
}

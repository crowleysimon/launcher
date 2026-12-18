package com.crowleysimon.launcher.ui.screens.slots

import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.R
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.settings.Slots
import com.crowleysimon.launcher.testing.FakePackageSource
import com.crowleysimon.launcher.testing.MainDispatcherRule
import com.crowleysimon.launcher.testing.testSettingsStore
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
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The real [SlotPickerScreen] over the real view model: nine rows whose labels
 * come from the live pins.
 */
@RunWith(RobolectricTestRunner::class)
// Tall enough that all nine rows are composed, so an absent row is a real absence.
@Config(qualifiers = "w480dp-h1400dp")
class SlotPickerScreenTest {
    @get:Rule val mainRule = MainDispatcherRule()
    @get:Rule val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val source = FakePackageSource()
    private val scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
    private lateinit var settings: SettingsStore
    private lateinit var viewModel: SlotPickerViewModel
    private lateinit var navigator: Navigator

    @Before
    fun setUp() {
        settings = testSettingsStore(context, scope)
        source.entries = listOf(app(CAMERA, "Camera"), app(MAPS, "Maps"))
        viewModel = SlotPickerViewModel(
            repository = InstalledAppsRepository(source, settings, UnconfinedTestDispatcher(), scope),
            settings = settings,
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

    /** The screen only binds when the navigator is already on the picker. */
    private fun setContent(packageName: String = CAMERA, assignSlot: Int? = null) {
        navigator = Navigator().apply {
            push(Screen.AllApps(assignSlot = assignSlot))
            push(Screen.SlotPicker(packageName))
        }
        val controller = AppController(navigator)
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    SlotPickerScreen(
                        navigator = navigator,
                        controller = controller,
                        viewModel = viewModel,
                    )
                }
            }
        }
        compose.waitUntil(TIMEOUT) { viewModel.state.value.appLabel.isNotEmpty() }
        compose.waitForIdle()
    }

    @Test
    fun `all nine slots are listed, free ones read empty`() {
        setContent()

        compose.onNodeWithText(str(R.string.action_assign_slot)).assertExists()
        for (number in 1..9) {
            compose.onNodeWithText("$number ${str(R.string.slot_empty)}").assertExists()
        }
    }

    @Test
    fun `the current pins label their rows`() {
        write { settings.assignSlot(0, CAMERA) }
        setContent()

        // The header names the app too, so the numbered row is the exact target.
        compose.onNodeWithText("1 Camera").assertExists()
        compose.onNodeWithText("1 ${str(R.string.slot_empty)}").assertDoesNotExist()
        compose.onNodeWithText("2 ${str(R.string.slot_empty)}").assertExists()
    }

    @Test
    fun `a pin to an uninstalled app keeps the placeholder name out of the row`() {
        write {
            settings.assignSlot(0, CAMERA)
            settings.assignSlot(1, "com.a.vanished")
        }
        setContent()

        // The vanished pin has no label to show, so the row falls back to Empty.
        compose.onNodeWithText("1 Camera").assertExists()
        compose.onNodeWithText("2 ${str(R.string.slot_empty)}").assertExists()
    }

    @Test
    fun `choosing a slot pins the app and shows it there`() {
        setContent()

        compose.onNodeWithText("5 ${str(R.string.slot_empty)}").performClick()

        compose.waitUntil(TIMEOUT) {
            runBlocking { settings.slots.first() }[4] == CAMERA
        }
        compose.waitForIdle()
        compose.onNodeWithText("5 Camera").assertExists()
        // Assignment pops back to the all-apps list that sent us here.
        compose.runOnIdle { assertEquals(Screen.AllApps(), navigator.current) }
    }

    @Test
    fun `choosing a slot from assign mode exits to home`() {
        setContent(assignSlot = 8)

        compose.onNodeWithText("5 ${str(R.string.slot_empty)}").performClick()

        compose.waitUntil(TIMEOUT) {
            runBlocking { settings.slots.first() }[4] == CAMERA
        }
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(Screen.Home, navigator.current) }
    }

    @Test
    fun `choosing a second slot moves the pin instead of duplicating it`() {
        write { settings.assignSlot(0, CAMERA) }
        setContent()

        compose.onNodeWithText("7 ${str(R.string.slot_empty)}").performClick()

        compose.waitUntil(TIMEOUT) {
            val slots = runBlocking { settings.slots.first() }
            slots[0] == null && slots[6] == CAMERA
        }
        compose.waitForIdle()
        compose.onNodeWithText("1 ${str(R.string.slot_empty)}").assertExists()
        compose.onNodeWithText("7 Camera").assertExists()
    }

    @Test
    fun `the subtitle names the app being placed`() {
        setContent()

        // Every slot is free, so "Camera" can only be the header subtitle.
        compose.onAllNodesWithText("Camera", substring = true).assertCountEquals(1)
        compose.onAllNodesWithText("Maps", substring = true).assertCountEquals(0)
    }

    @Test
    fun `the hint bar stays hidden when only obvious actions exist`() {
        setContent()

        compose.onNodeWithText("Select").assertDoesNotExist()
        compose.onNodeWithText("Close").assertDoesNotExist()
    }

    @Test
    fun `the picker always offers exactly nine rows`() {
        setContent()

        val state = viewModel.state.value
        assertEquals(Slots.COUNT, state.slots.size)
        assertEquals("Camera", state.appLabel)
    }

    private fun write(block: suspend () -> Unit) = runBlocking { block() }

    private companion object {
        const val CAMERA = "com.a.camera"
        const val MAPS = "com.a.maps"
        const val TIMEOUT = 5_000L
    }
}

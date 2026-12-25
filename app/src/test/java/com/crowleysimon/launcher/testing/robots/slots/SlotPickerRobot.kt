package com.crowleysimon.launcher.testing.robots.slots

import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import com.crowleysimon.launcher.R
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakePackageSource
import com.crowleysimon.launcher.testing.robots.ScreenTestHarness
import com.crowleysimon.launcher.testing.testSettingsStore
import com.crowleysimon.launcher.ui.nav.AppController
import com.crowleysimon.launcher.ui.nav.Navigator
import com.crowleysimon.launcher.ui.nav.Screen
import com.crowleysimon.launcher.ui.screens.slots.SlotPickerScreen
import com.crowleysimon.launcher.ui.screens.slots.SlotPickerViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals

class SlotPickerRobot : ScreenTestHarness() {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val source = FakePackageSource()
    private val scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
    private lateinit var settings: SettingsStore
    private lateinit var viewModel: SlotPickerViewModel
    private lateinit var navigator: Navigator

    fun setUp() {
        settings = testSettingsStore(context, scope)
        source.entries = listOf(app(CAMERA, "Camera"), app(MAPS, "Maps"))
        viewModel = SlotPickerViewModel(
            repository = InstalledAppsRepository(source, settings, UnconfinedTestDispatcher(), scope),
            settings = settings,
        )
    }

    fun tearDown() {
        scope.cancel()
    }

    /** The original navigator already sits on the picker when the screen binds. */
    fun showPicker(packageName: String = CAMERA, assignSlot: Int? = null) {
        navigator = Navigator().apply {
            push(Screen.AllApps(assignSlot = assignSlot))
            push(Screen.SlotPicker(packageName))
        }
        val controller = AppController(navigator)
        setContent {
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
        waitUntil(TIMEOUT) { viewModel.state.value.appLabel.isNotEmpty() }
        waitForIdle()
    }

    fun pin(slot: Int, packageName: String) = write { settings.assignSlot(slot, packageName) }

    fun pinOccupiedAndVanished() = write {
        settings.assignSlot(0, CAMERA)
        settings.assignSlot(1, "com.a.vanished")
    }

    fun assertTitle() = assertTextExists(str(R.string.action_assign_slot))

    fun assertEmptySlot(number: Int) = assertTextExists("$number ${str(R.string.slot_empty)}")

    fun assertNoEmptySlot(number: Int) = withCompose {
        onNodeWithText("$number ${str(R.string.slot_empty)}").assertDoesNotExist()
    }

    fun assertSlotLabel(number: Int, label: String) = assertTextExists("$number $label")

    fun clickEmptySlot(number: Int) = withCompose {
        onNodeWithText("$number ${str(R.string.slot_empty)}").performClick()
    }

    fun awaitSlots(predicate: (List<String?>) -> Boolean) {
        waitUntil(TIMEOUT) { predicate(runBlocking { settings.slots.first() }) }
    }

    fun assertReturnedToAllApps() = runOnIdle { assertEquals(Screen.AllApps(), navigator.current) }

    fun assertReturnedHome() = runOnIdle { assertEquals(Screen.Home, navigator.current) }

    fun assertTextCount(text: String, count: Int, substring: Boolean = false) = withCompose {
        onAllNodesWithText(text, substring = substring).assertCountEquals(count)
    }

    fun assertTextAbsent(text: String) = withCompose { onNodeWithText(text).assertDoesNotExist() }

    fun slotCount(): Int = viewModel.state.value.slots.size

    fun appLabel(): String = viewModel.state.value.appLabel

    private fun assertTextExists(text: String) = withCompose { onNodeWithText(text).assertExists() }

    private fun app(packageName: String, label: String) = AppEntry(
        packageName = packageName,
        activityName = "$packageName.Main",
        label = label,
        versionCode = 1L,
        isSystem = false,
        launchIntent = Intent().setClassName(packageName, "$packageName.Main"),
    )

    private fun str(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun write(block: suspend () -> Unit) = runBlocking { block() }

    companion object {
        const val CAMERA = "com.a.camera"
        const val MAPS = "com.a.maps"
        private const val TIMEOUT = 5_000L
    }
}

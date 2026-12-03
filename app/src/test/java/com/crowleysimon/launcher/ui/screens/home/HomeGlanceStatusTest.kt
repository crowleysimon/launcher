package com.crowleysimon.launcher.ui.screens.home

import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeAppLauncher
import com.crowleysimon.launcher.testing.FakeGlanceStatusRepository
import com.crowleysimon.launcher.testing.FakeIconLoader
import com.crowleysimon.launcher.testing.FakeNotificationLog
import com.crowleysimon.launcher.testing.FakePackageSource
import com.crowleysimon.launcher.testing.MainDispatcherRule
import com.crowleysimon.launcher.testing.testSettingsStore
import com.crowleysimon.launcher.ui.nav.AppController
import com.crowleysimon.launcher.ui.nav.Navigator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w480dp-h640dp")
class HomeGlanceStatusTest {
    @get:Rule val mainRule = MainDispatcherRule()
    @get:Rule val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val source = FakePackageSource()
    private val launcher = FakeAppLauncher()
    private val log = FakeNotificationLog()
    private val glance = FakeGlanceStatusRepository()
    private val scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
    private lateinit var settings: SettingsStore
    private lateinit var viewModel: HomeViewModel
    private lateinit var navigator: Navigator
    private lateinit var controller: AppController

    @Before
    fun setUp() {
        settings = testSettingsStore(context, scope)
        source.entries = listOf(
            AppEntry(
                packageName = "com.android.dialer",
                activityName = "com.android.dialer.Main",
                label = "Phone",
                versionCode = 1L,
                isSystem = false,
                launchIntent = Intent().setClassName("com.android.dialer", "com.android.dialer.Main"),
            ),
        )
        viewModel = HomeViewModel(
            repository = InstalledAppsRepository(source, settings, UnconfinedTestDispatcher(), scope),
            settings = settings,
            launcher = launcher,
            iconLoader = FakeIconLoader(),
            log = log,
            glanceStatus = glance,
        )
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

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
        compose.waitUntil(5_000L) { viewModel.state.value.slots.firstOrNull()?.entry != null }
        compose.waitForIdle()
    }

    @Test
    fun `status strip is hidden when empty and shown when populated without stealing focus`() {
        setContent()

        compose.onNodeWithTag("home-glance-status").assertDoesNotExist()
        compose.onNodeWithTag("tile-0").assertIsSelected()

        glance.flow.value = "18° · Timer 04:30 · Call vet"
        compose.waitUntil(5_000L) { viewModel.state.value.glanceStatus != null }
        compose.waitForIdle()

        compose.onNodeWithTag("home-glance-status").assertExists()
        compose.onNodeWithText("18° · Timer 04:30 · Call vet").assertExists()
        compose.onNodeWithTag("tile-0").assertIsSelected()

        // D-pad movement still operates on the 9 home slots without losing focus to the strip.
        compose.runOnIdle {
            controller.handleDpad(KeyEvent.KEYCODE_DPAD_RIGHT, firstPress = true)
        }
        compose.waitForIdle()
        compose.onNodeWithTag("tile-1").assertIsSelected()

        glance.flow.value = null
        compose.waitUntil(5_000L) { viewModel.state.value.glanceStatus == null }
        compose.waitForIdle()
        compose.onNodeWithTag("home-glance-status").assertDoesNotExist()
    }
}

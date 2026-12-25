package com.crowleysimon.launcher.ui.screens.home

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.InstalledAppsRepository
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
    @get:Rule val home = HomeRobot()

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
        home.showScreen(navigator, controller, viewModel, 5_000L)
    }

    @Test
    fun `status strip is hidden when empty and shown when populated without stealing focus`() {
        setContent()

        home.assertGlanceStatusDoesNotExist()
        home.assertTileSelected(0)

        glance.flow.value = "18° · Timer 04:30 · Call vet"
        home.waitUntil(5_000L) { viewModel.state.value.glanceStatus != null }
        home.waitForIdle()

        home.assertGlanceStatusExists()
        home.assertTextExists("18° · Timer 04:30 · Call vet")
        home.assertTileSelected(0)

        // D-pad movement still operates on the 9 home slots without losing focus to the strip.
        home.moveFocusRight(controller)
        home.assertTileSelected(1)

        glance.flow.value = null
        home.waitUntil(5_000L) { viewModel.state.value.glanceStatus == null }
        home.waitForIdle()
        home.assertGlanceStatusDoesNotExist()
    }
}

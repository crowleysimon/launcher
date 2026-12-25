package com.crowleysimon.launcher.ui.screens.hidden

import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.R
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeIconLoader
import com.crowleysimon.launcher.testing.FakePackageSource
import com.crowleysimon.launcher.testing.MainDispatcherRule
import com.crowleysimon.launcher.testing.testSettingsStore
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
 * The real [HiddenAppsScreen]: the row list is the intersection of the stored
 * hidden set and the live catalogue, and unhiding has to update both.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w480dp-h960dp")
class HiddenAppsScreenTest {
    @get:Rule val mainRule = MainDispatcherRule()
    @get:Rule val hiddenApps = HiddenAppsRobot()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val source = FakePackageSource()
    private val scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
    private lateinit var settings: SettingsStore
    private lateinit var viewModel: HiddenAppsViewModel
    private lateinit var navigator: Navigator

    @Before
    fun setUp() {
        settings = testSettingsStore(context, scope)
        source.entries = listOf(app(MAPS, "Maps"), app(CAMERA, "Camera"), app(MAIL, "Mail"))
        viewModel = HiddenAppsViewModel(
            repository = InstalledAppsRepository(source, settings, UnconfinedTestDispatcher(), scope),
            settings = settings,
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

    /** ScreenHeader renders the subtitle as "  <text>"; match it exactly. */
    private fun headerSubtitle(count: Int) = "  " +
        context.resources.getQuantityString(R.plurals.hidden_apps_count, count, count)

    private fun setContent() {
        navigator = Navigator().apply { push(Screen.HiddenApps) }
        hiddenApps.showScreen(navigator, viewModel, source, TIMEOUT)
    }

    @Test
    fun `nothing hidden shows the empty state, not a stale row`() {
        setContent()

        hiddenApps.assertTextExists(str(R.string.title_hidden_apps))
        hiddenApps.assertTextExists(str(R.string.hidden_empty))
        hiddenApps.assertTextDoesNotExist("Maps")
    }

    @Test
    fun `only the hidden apps are listed, with their count`() {
        write { settings.hide(MAPS); settings.hide(MAIL) }
        setContent()

        hiddenApps.assertTextExists("Maps")
        hiddenApps.assertTextExists("Mail")
        hiddenApps.assertTextDoesNotExist("Camera")
        hiddenApps.assertTextDoesNotExist(str(R.string.hidden_empty))
        hiddenApps.assertTextExists(headerSubtitle(count = 2))
    }

    @Test
    fun `a single hidden app is counted in the singular`() {
        write { settings.hide(MAPS) }
        setContent()

        hiddenApps.assertTextExists(headerSubtitle(count = 1))
    }

    @Test
    fun `unhiding a row drops it from the store and from the list`() {
        write { settings.hide(MAPS); settings.hide(MAIL) }
        setContent()

        hiddenApps.clickText("Maps")
        hiddenApps.waitUntil(TIMEOUT) { runBlocking { settings.hidden.first() } == setOf(MAIL) }
        hiddenApps.waitForIdle()

        hiddenApps.assertTextDoesNotExist("Maps")
        hiddenApps.assertTextExists("Mail")
    }

    @Test
    fun `unhiding the last app brings the empty state back`() {
        write { settings.hide(MAPS) }
        setContent()

        hiddenApps.clickText("Maps")
        hiddenApps.waitForText(str(R.string.hidden_empty), TIMEOUT)

        hiddenApps.assertTextExists(str(R.string.hidden_empty))
        assertEquals(emptySet<String>(), runBlocking { settings.hidden.first() })
    }

    @Test
    fun `a hidden app that was uninstalled drops out of the list`() {
        write { settings.hide(MAPS) }
        setContent()
        hiddenApps.assertTextExists("Maps")

        source.entries = listOf(app(CAMERA, "Camera"))
        source.notifyChange()
        hiddenApps.waitForText(str(R.string.hidden_empty), TIMEOUT)

        // The pin stays in settings; only the row goes.
        assertEquals(setOf(MAPS), runBlocking { settings.hidden.first() })
        hiddenApps.assertTextDoesNotExist("Maps")
    }

    @Test
    fun `the hint bar offers unhide when apps exist`() {
        write { settings.hide(MAPS) }
        setContent()

        hiddenApps.assertTextExists(str(R.string.hint_unhide))
        hiddenApps.assertTextDoesNotExist("Close")
    }

    private fun write(block: suspend () -> Unit) = runBlocking { block() }

    private companion object {
        const val MAPS = "com.a.maps"
        const val CAMERA = "com.a.camera"
        const val MAIL = "com.a.mail"
        const val TIMEOUT = 5_000L
    }
}

package com.crowleysimon.launcher.ui.screens.hidden

import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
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
import com.crowleysimon.launcher.testing.FakeIconLoader
import com.crowleysimon.launcher.testing.FakePackageSource
import com.crowleysimon.launcher.testing.MainDispatcherRule
import com.crowleysimon.launcher.testing.testSettingsStore
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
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
    @get:Rule val compose = createComposeRule()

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
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    HiddenAppsScreen(navigator = navigator, viewModel = viewModel)
                }
            }
        }
        // The catalogue has to be in before "empty" means anything.
        compose.waitUntil(TIMEOUT) { source.entries.isNotEmpty() }
        compose.waitForIdle()
    }

    @Test
    fun `nothing hidden shows the empty state, not a stale row`() {
        setContent()

        compose.onNodeWithText(str(R.string.title_hidden_apps)).assertExists()
        compose.onNodeWithText(str(R.string.hidden_empty)).assertExists()
        compose.onNodeWithText("Maps").assertDoesNotExist()
    }

    @Test
    fun `only the hidden apps are listed, with their count`() {
        write { settings.hide(MAPS); settings.hide(MAIL) }
        setContent()

        compose.onNodeWithText("Maps").assertExists()
        compose.onNodeWithText("Mail").assertExists()
        compose.onNodeWithText("Camera").assertDoesNotExist()
        compose.onNodeWithText(str(R.string.hidden_empty)).assertDoesNotExist()
        compose.onNodeWithText(headerSubtitle(count = 2)).assertExists()
    }

    @Test
    fun `a single hidden app is counted in the singular`() {
        write { settings.hide(MAPS) }
        setContent()

        compose.onNodeWithText(headerSubtitle(count = 1)).assertExists()
    }

    @Test
    fun `unhiding a row drops it from the store and from the list`() {
        write { settings.hide(MAPS); settings.hide(MAIL) }
        setContent()

        compose.onNodeWithText("Maps").performClick()
        compose.waitUntil(TIMEOUT) { runBlocking { settings.hidden.first() } == setOf(MAIL) }
        compose.waitForIdle()

        compose.onNodeWithText("Maps").assertDoesNotExist()
        compose.onNodeWithText("Mail").assertExists()
    }

    @Test
    fun `unhiding the last app brings the empty state back`() {
        write { settings.hide(MAPS) }
        setContent()

        compose.onNodeWithText("Maps").performClick()
        compose.waitUntil(TIMEOUT) {
            compose.onAllNodesWithText(str(R.string.hidden_empty)).fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithText(str(R.string.hidden_empty)).assertExists()
        assertEquals(emptySet<String>(), runBlocking { settings.hidden.first() })
    }

    @Test
    fun `a hidden app that was uninstalled drops out of the list`() {
        write { settings.hide(MAPS) }
        setContent()
        compose.onNodeWithText("Maps").assertExists()

        source.entries = listOf(app(CAMERA, "Camera"))
        source.notifyChange()
        compose.waitUntil(TIMEOUT) {
            compose.onAllNodesWithText(str(R.string.hidden_empty)).fetchSemanticsNodes().isNotEmpty()
        }

        // The pin stays in settings; only the row goes.
        assertEquals(setOf(MAPS), runBlocking { settings.hidden.first() })
        compose.onNodeWithText("Maps").assertDoesNotExist()
    }

    @Test
    fun `the hint bar offers unhide when apps exist`() {
        write { settings.hide(MAPS) }
        setContent()

        compose.onNodeWithText(str(R.string.hint_unhide)).assertExists()
        compose.onNodeWithText("Close").assertDoesNotExist()
    }

    private fun write(block: suspend () -> Unit) = runBlocking { block() }

    private companion object {
        const val MAPS = "com.a.maps"
        const val CAMERA = "com.a.camera"
        const val MAIL = "com.a.mail"
        const val TIMEOUT = 5_000L
    }
}

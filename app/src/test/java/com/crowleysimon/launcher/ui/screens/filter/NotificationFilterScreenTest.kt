package com.crowleysimon.launcher.ui.screens.filter

import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.R
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.AppKey
import com.crowleysimon.launcher.apps.PackageIconLoader
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeAppLauncher
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.IdentityIconSource
import com.crowleysimon.launcher.testing.color
import com.crowleysimon.launcher.testing.identityColors
import com.crowleysimon.launcher.testing.identityEntry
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
 * The real [NotificationFilterScreen]: the access row's wording is the screen's
 * whole job, and the per-app state labels must follow the stored filter.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w480dp-h960dp")
class NotificationFilterScreenTest {
    @get:Rule val mainRule = MainDispatcherRule()
    @get:Rule val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val source = FakePackageSource()
    private val launcher = FakeAppLauncher()
    private val access = FakeNotificationAccess()
    private val scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
    private lateinit var iconSource: IdentityIconSource
    private lateinit var settings: SettingsStore
    private lateinit var viewModel: NotificationFilterViewModel
    private lateinit var navigator: Navigator

    @Before
    fun setUp() {
        iconSource = IdentityIconSource()
        settings = testSettingsStore(context, scope)
        source.entries = listOf(app(CAMERA, "Camera"), app(MAIL, "Mail"))
        viewModel = NotificationFilterViewModel(
            repository = InstalledAppsRepository(source, settings, UnconfinedTestDispatcher(), scope),
            settings = settings,
            access = access,
            launcher = launcher,
            iconLoader = PackageIconLoader(iconSource, UnconfinedTestDispatcher()),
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

    private fun setContent(expectedApps: Int = 2) {
        navigator = Navigator().apply { push(Screen.NotificationFilter) }
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    NotificationFilterScreen(
                        navigator = navigator,
                        viewModel = viewModel,
                    )
                }
            }
        }
        compose.waitUntil(TIMEOUT) { viewModel.state.value.apps.size == expectedApps }
        compose.waitForIdle()
    }

    @Test
    fun `the access row is first and explains a missing grant`() {
        setContent()

        compose.onNodeWithText(str(R.string.title_notification_filter)).assertExists()
        compose.onNodeWithText(str(R.string.filter_access_title)).assertExists()
        compose.onNodeWithText(str(R.string.filter_access_needed)).assertExists()
        compose.onNodeWithText(str(R.string.filter_access_body)).assertExists()
    }

    @Test
    fun `a granted access is stated and the body is gone`() {
        access.setGranted(true)
        setContent()

        compose.onNodeWithText(str(R.string.filter_access_granted)).assertExists()
        compose.onNodeWithText(str(R.string.filter_access_body)).assertDoesNotExist()
    }

    @Test
    fun onlyFilteredAppsCarryStateLabelAndHeaderCountsThem() {
        source.entries = listOf(
            app(CAMERA, "Camera"),
            app(MAIL, "Mail"),
            app(MAPS, "Maps"),
        )
        source.notifyChange()
        write {
            settings.filter(CAMERA)
            settings.filter(MAIL)
        }
        setContent(expectedApps = 3)

        compose.onNodeWithText("2 filtered", substring = true).assertExists()
        compose.onAllNodesWithText(str(R.string.filter_state_filtered)).assertCountEquals(2)
        compose.onNode(hasText("Camera") and hasText(str(R.string.filter_state_filtered))).assertExists()
        compose.onNode(hasText("Mail") and hasText(str(R.string.filter_state_filtered))).assertExists()
        compose.onNode(hasText("Maps") and hasText(str(R.string.filter_state_filtered))).assertDoesNotExist()
        compose.onAllNodesWithText("Allowed").assertCountEquals(0)
    }

    @Test
    fun `every app is listed and only the filtered one carries a state label`() {
        write { settings.filter(MAIL) }
        setContent()

        compose.onNodeWithText("Camera").assertExists()
        compose.onNodeWithText("Mail").assertExists()
        compose.onAllNodesWithText(str(R.string.filter_state_filtered)).assertCountEquals(1)
        compose.onAllNodesWithText("Allowed").assertCountEquals(0)
    }

    @Test
    fun `screen requests profile aliases and shortcut through the real cache then replaces same version`() = runBlocking {
        val entries = listOf(
            identityEntry(10, ".PersonalChat"),
            identityEntry(11, ".PersonalChat"),
            identityEntry(11, ".ChatAlias"),
            identityEntry(11, ".PersonalChat", shortcutId = "inbox"),
        )
        entries.zip(identityColors).forEach { (entry, color) -> iconSource.put(entry, color) }
        source.entries = entries.takeLast(3)
        source.notifyChange()
        setContent(expectedApps = 3)

        compose.waitUntil(TIMEOUT) {
            entries.drop(1).all { it.stableId in iconSource.requests }
        }
        assertEquals(entries.drop(1).map { it.key }.toSet(), iconSource.requests.map { request ->
            entries.first { it.stableId == request }.key
        }.toSet())
        val shortcut = viewModel.state.value.apps.single {
            it.entry.key.shortcutId == "inbox"
        }.entry
        assertEquals(identityColors.last(), viewModel.icon(shortcut)!!.color())
        assertEquals(1, iconSource.requests.count { it == shortcut.stableId })

        source.entries = entries.map { entry ->
            if (entry == shortcut) entry.copy(lastUpdateTime = 99) else entry
        }
        source.notifyChange()
        compose.waitUntil(TIMEOUT) { iconSource.requests.count { it == shortcut.stableId } == 2 }

        iconSource.put(shortcut, identityColors[1])
        source.entries = entries.map { entry ->
            if (entry == shortcut) entry.copy(lastUpdateTime = 100) else entry
        }
        source.notifyChange()
        compose.waitUntil(TIMEOUT) { iconSource.requests.count { it == shortcut.stableId } == 3 }
        val refreshed = viewModel.state.value.apps.single { it.entry.stableId == shortcut.stableId }.entry
        assertEquals(identityColors[1], viewModel.icon(refreshed)!!.color())
    }
    @Test
    fun `confirming a row toggles its stored filter state`() {
        setContent()

        compose.onNodeWithText("Camera").performClick()
        compose.waitUntil(TIMEOUT) { runBlocking { settings.filtered.first() } == setOf(CAMERA) }

        compose.waitForIdle()
        compose.onNodeWithText("Camera").assertExists()
        assertEquals(setOf(CAMERA), runBlocking { settings.filtered.first() })
    }

    @Test
    fun `a filtered app can be allowed again`() {
        write { settings.filter(CAMERA) }
        setContent()

        compose.onNodeWithText("Camera").performClick()
        compose.waitUntil(TIMEOUT) { runBlocking { settings.filtered.first() }.isEmpty() }
        compose.waitForIdle()

        compose.onAllNodesWithText(str(R.string.filter_state_filtered)).assertCountEquals(0)
        compose.onNodeWithText("2 apps", substring = true).assertExists()
    }

    @Test
    fun `the access row opens the notification access settings`() {
        setContent()

        // The access row itself is the tappable target; its OK hint is a label only.
        compose.onNodeWithText(str(R.string.filter_access_title)).performClick()
        compose.waitUntil(TIMEOUT) { launcher.launched.isNotEmpty() }

        assertEquals(
            FakeNotificationAccess.REQUEST_ACTION,
            launcher.launched.single().action,
        )
    }

    @Test
    fun `toggling a non-first app twice flips the same app back`() {
        source.entries = listOf(
            app(CAMERA, "Camera"),
            app(MAIL, "Mail"),
            app(MAPS, "Maps"),
            app(MUSIC, "Music"),
        )
        source.notifyChange()
        setContent(expectedApps = 4)

        // Rows are Access, Camera, Mail, Maps, Music: move to the last app.
        repeat(4) { compose.onRoot().performKeyInput { pressKey(Key.DirectionDown) } }
        compose.waitForIdle()
        compose.onNodeWithText("Music").assertIsSelected()

        compose.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.waitUntil(TIMEOUT) { runBlocking { settings.filtered.first() } == setOf(MUSIC) }
        compose.waitForIdle()

        // Filtering re-sorts Music to the first app row. Focus must follow the
        // package instead of staying on the old index (now a different app).
        compose.onNodeWithText("Music").assertIsSelected()

        compose.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.waitUntil(TIMEOUT) { runBlocking { settings.filtered.first() }.isEmpty() }

        assertEquals(emptySet<String>(), runBlocking { settings.filtered.first() })
    }

    private fun write(block: suspend () -> Unit) = runBlocking { block() }

    private companion object {
        const val CAMERA = "com.a.camera"
        const val MAIL = "com.a.mail"
        const val MAPS = "com.a.maps"
        const val MUSIC = "com.a.music"
        const val TIMEOUT = 5_000L
    }
}

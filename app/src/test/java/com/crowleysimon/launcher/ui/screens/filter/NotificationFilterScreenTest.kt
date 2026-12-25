package com.crowleysimon.launcher.ui.screens.filter

import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.R
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.AppKey
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.apps.PackageIconLoader
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.FakeAppLauncher
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.FakePackageSource
import com.crowleysimon.launcher.testing.IdentityIconSource
import com.crowleysimon.launcher.testing.MainDispatcherRule
import com.crowleysimon.launcher.testing.color
import com.crowleysimon.launcher.testing.identityColors
import com.crowleysimon.launcher.testing.identityEntry
import com.crowleysimon.launcher.testing.robots.ScreenTestHarness
import com.crowleysimon.launcher.testing.robots.notifications.NotificationFilterScreenRobot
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
 * The real [NotificationFilterScreen]: the access row's wording is the screen's
 * whole job, and the per-app state labels must follow the stored filter.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w480dp-h960dp")
class NotificationFilterScreenTest {
    @get:Rule val mainRule = MainDispatcherRule()
    @get:Rule val screen = ScreenTestHarness()

    private val filter = NotificationFilterScreenRobot(screen)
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
        filter.show(navigator, viewModel, expectedApps)
    }

    @Test
    fun `the access row is first and explains a missing grant`() {
        setContent()

        filter.assertTextExists(str(R.string.title_notification_filter))
        filter.assertTextExists(str(R.string.filter_access_title))
        filter.assertTextExists(str(R.string.filter_access_needed))
        filter.assertTextExists(str(R.string.filter_access_body))
    }

    @Test
    fun `a granted access is stated and the body is gone`() {
        access.setGranted(true)
        setContent()

        filter.assertTextExists(str(R.string.filter_access_granted))
        filter.assertTextAbsent(str(R.string.filter_access_body))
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

        filter.assertTextExists("2 filtered", substring = true)
        filter.assertTextCount(str(R.string.filter_state_filtered), expected = 2)
        filter.assertTextCombinationExists("Camera", str(R.string.filter_state_filtered))
        filter.assertTextCombinationExists("Mail", str(R.string.filter_state_filtered))
        filter.assertTextCombinationAbsent("Maps", str(R.string.filter_state_filtered))
        filter.assertTextCount("Allowed", expected = 0)
    }

    @Test
    fun `every app is listed and only the filtered one carries a state label`() {
        write { settings.filter(MAIL) }
        setContent()

        filter.assertTextExists("Camera")
        filter.assertTextExists("Mail")
        filter.assertTextCount(str(R.string.filter_state_filtered), expected = 1)
        filter.assertTextCount("Allowed", expected = 0)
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

        filter.waitUntil(TIMEOUT) {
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
        filter.waitUntil(TIMEOUT) { iconSource.requests.count { it == shortcut.stableId } == 2 }

        iconSource.put(shortcut, identityColors[1])
        source.entries = entries.map { entry ->
            if (entry == shortcut) entry.copy(lastUpdateTime = 100) else entry
        }
        source.notifyChange()
        filter.waitUntil(TIMEOUT) { iconSource.requests.count { it == shortcut.stableId } == 3 }
        val refreshed = viewModel.state.value.apps.single { it.entry.stableId == shortcut.stableId }.entry
        assertEquals(identityColors[1], viewModel.icon(refreshed)!!.color())
    }

    @Test
    fun `confirming a row toggles its stored filter state`() {
        setContent()

        filter.clickApp("Camera")
        filter.waitUntil(TIMEOUT) { runBlocking { settings.filtered.first() } == setOf(CAMERA) }

        filter.waitForIdle()
        filter.assertTextExists("Camera")
        assertEquals(setOf(CAMERA), runBlocking { settings.filtered.first() })
    }

    @Test
    fun `a filtered app can be allowed again`() {
        write { settings.filter(CAMERA) }
        setContent()

        filter.clickApp("Camera")
        filter.waitUntil(TIMEOUT) { runBlocking { settings.filtered.first() }.isEmpty() }
        filter.waitForIdle()

        filter.assertTextCount(str(R.string.filter_state_filtered), expected = 0)
        filter.assertTextExists("2 apps", substring = true)
    }

    @Test
    fun `the access row opens the notification access settings`() {
        setContent()

        // The access row itself is the tappable target; its OK hint is a label only.
        filter.clickAccessRow(str(R.string.filter_access_title))
        filter.waitUntil(TIMEOUT) { launcher.launched.isNotEmpty() }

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
        repeat(4) { filter.pressDown() }
        filter.waitForIdle()
        filter.assertTextSelected("Music")

        filter.pressCenter()
        filter.waitUntil(TIMEOUT) { runBlocking { settings.filtered.first() } == setOf(MUSIC) }
        filter.waitForIdle()

        // Filtering re-sorts Music to the first app row. Focus must follow the
        // package instead of staying on the old index (now a different app).
        filter.assertTextSelected("Music")

        filter.pressCenter()
        filter.waitUntil(TIMEOUT) { runBlocking { settings.filtered.first() }.isEmpty() }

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

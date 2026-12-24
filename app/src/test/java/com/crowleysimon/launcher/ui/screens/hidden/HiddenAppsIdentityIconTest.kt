package com.crowleysimon.launcher.ui.screens.hidden

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.apps.PackageIconLoader
import com.crowleysimon.launcher.settings.HintBarStyle
import com.crowleysimon.launcher.testing.FakePackageSource
import com.crowleysimon.launcher.testing.IdentityIconSource
import com.crowleysimon.launcher.testing.MainDispatcherRule
import com.crowleysimon.launcher.testing.color
import com.crowleysimon.launcher.testing.identityColors
import com.crowleysimon.launcher.testing.identityEntry
import com.crowleysimon.launcher.testing.testSettingsStore
import com.crowleysimon.launcher.ui.nav.Navigator
import com.crowleysimon.launcher.ui.nav.Screen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w480dp-h960dp")
class HiddenAppsIdentityIconTest {
    @get:Rule val mainRule = MainDispatcherRule()
    @get:Rule val compose = createComposeRule()

    private val source = FakePackageSource()
    private val iconSource = IdentityIconSource()
    private val scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
    private val icons = PackageIconLoader(iconSource, UnconfinedTestDispatcher())
    private val work = identityEntry(10, ".WorkChat")
    private val alias = identityEntry(10, ".ChatAlias")
    private lateinit var viewModel: HiddenAppsViewModel

    @Before
    fun setUp() = runBlocking {
        val settings = testSettingsStore(ApplicationProvider.getApplicationContext<Context>(), scope)
        settings.hide(work.packageName)
        source.entries = listOf(work, alias)
        iconSource.put(work, identityColors[0])
        iconSource.put(alias, identityColors[1])
        viewModel = HiddenAppsViewModel(
            repository = InstalledAppsRepository(source, settings, UnconfinedTestDispatcher(), scope),
            settings = settings,
            iconLoader = icons,
        )
        val navigator = Navigator().apply { push(Screen.HiddenApps) }
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalFamilyHintBarStyle provides HintBarStyle.DEFAULT.toFamily()) {
                    HiddenAppsScreen(navigator, viewModel)
                }
            }
        }
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun `real screen loads profile aliases and replaces their cached icons after a same version refresh`() {
        compose.waitUntil(TIMEOUT) {
            listOf(work, alias).all { it.stableId in iconSource.requests }
        }
        compose.onNodeWithText("WorkChat").assertExists()
        compose.onNodeWithText("ChatAlias").assertExists()
        val workEntry = viewModel.state.value.apps.single { it.activityName == ".WorkChat" }
        val aliasEntry = viewModel.state.value.apps.single { it.activityName == ".ChatAlias" }
        assertEquals(identityColors[0], runBlocking { viewModel.icon(workEntry) }!!.color())
        assertEquals(identityColors[1], runBlocking { viewModel.icon(aliasEntry) }!!.color())
        assertEquals(1, iconSource.requests.count { it == aliasEntry.stableId })

        // The production repository invalidates package icons across its unchanged identity.
        iconSource.put(alias, identityColors[2])
        source.entries = listOf(work, alias.copy(lastUpdateTime = 22))
        source.notifyChange()

        compose.waitUntil(TIMEOUT) {
            iconSource.requests.count { it == alias.stableId } == 2
        }
        val refreshedAlias = viewModel.state.value.apps.single { it.activityName == ".ChatAlias" }
        assertEquals(identityColors[2], runBlocking { viewModel.icon(refreshedAlias) }!!.color())
    }

    @Test
    fun `profile and component remain distinct even when filters keep a package global`() = runBlocking {
        val workShortcut = identityEntry(11, ".WorkChat", shortcutId = "inbox")
        val personalAlias = identityEntry(0, ".ChatAlias")
        iconSource.put(workShortcut, identityColors[3])
        iconSource.put(personalAlias, identityColors[2])

        assertEquals(identityColors[3], viewModel.icon(workShortcut)!!.color())
        assertEquals(identityColors[2], viewModel.icon(personalAlias)!!.color())
        assertEquals(1, iconSource.requests.count { it == workShortcut.stableId })
    }

    private companion object {
        const val TIMEOUT = 10_000L
    }
}

package com.crowleysimon.launcher

import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.CorruptLogStoreRule
import com.crowleysimon.launcher.testing.CorruptSettingsStoreRule
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.dispatchKey
import com.crowleysimon.launcher.testing.onStore
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * LOG-13: a corrupt DataStore file at startup is replaced with defaults, never
 * thrown — the log feeds HomeViewModel's startup combine, so a throw would
 * crash-loop a default-home launcher.
 *
 * Both stores are pointed at corrupt throwaway files through the **production**
 * `DataStoreModule` factories, so the real `ReplaceFileCorruptionHandler` is the
 * code under test. Tier 2 built the factory by hand; this boots the activity on
 * top of the corrupt files.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class CorruptStoreStartupFlowTest {

    @get:Rule(order = 0)
    val corruptLog = CorruptLogStoreRule()

    @get:Rule(order = 1)
    val corruptSettings = CorruptSettingsStoreRule()

    @get:Rule(order = 2)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 3)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var settings: SettingsStore

    init {
        TestDoubles.notificationAccess = FakeNotificationAccess(initialGranted = true)
    }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(app("com.example.camera", "Camera"))
        TestDoubles.packageSource.notifyChange()
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    private fun app(packageName: String, label: String) = AppEntry(
        packageName = packageName,
        activityName = "$packageName.Main",
        label = label,
        versionCode = 1L,
        isSystem = false,
        launchIntent = Intent().setClassName(packageName, "$packageName.Main"),
    )

    private val pump = { composeRule.waitForIdle() }

    private fun dispatch(keyCode: Int) {
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(keyCode) }
        composeRule.waitForIdle()
    }

    @Test
    fun `a corrupt log store is replaced at startup and the log opens empty`() {
        // The grid booting at all is the no-crash-loop half.
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)

        dispatch(KeyEvent.KEYCODE_0)
        composeRule.waitUntilExactlyOneExists(hasText("No filtered notifications"), 5_000)
    }

    @Test
    fun `a corrupt settings store falls back to defaults at startup`() {
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)

        assertEquals(List(9) { null }, onStore(pump) { settings.slots.first() })
        assertEquals(emptySet<String>(), onStore(pump) { settings.hidden.first() })
        composeRule.waitUntilExactlyOneExists(hasText("1. Assign"), 5_000)
    }
}

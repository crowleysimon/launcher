package com.crowleysimon.launcher

import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.notifications.FilteredNotification
import com.crowleysimon.launcher.testing.FakeNotificationAccess
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.dispatchKey
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The log's open-failure path and its timestamp rendering, both through the
 * real activity: LOG-07 had only tier 2/3 and LOG-12's screen wiring was tier 3.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class LogEdgesFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    init {
        TestDoubles.notificationAccess = FakeNotificationAccess(initialGranted = true)
    }

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(app(CAMERA, "Camera"))
        TestDoubles.packageSource.notifyChange()
        composeRule.waitUntilExactlyOneExists(hasText("1. Assign"), 5_000)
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

    private fun dispatch(keyCode: Int) {
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(keyCode) }
        composeRule.waitForIdle()
    }

    private fun openLog() {
        dispatch(KeyEvent.KEYCODE_0)
    }

    /** The merged row's own text entries (title, text, metadata). */
    private fun rowTexts(title: String): List<String> {
        val node = composeRule.onAllNodes(hasText(title)).fetchSemanticsNodes().single()
        return node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
    }

    private fun metadataOf(title: String): String =
        rowTexts(title).single { it.startsWith("Camera · ") }

    @Test
    fun `opening an uninstalled app's row reports the failure and keeps the entry`() {
        TestDoubles.notificationLog.seed(
            FilteredNotification("k1", "com.a.ghost", "Ada", "Lunch?", 1L),
        )
        composeRule.waitUntilExactlyOneExists(hasText("Filtered (1)"), 5_000)

        openLog()
        composeRule.waitUntilExactlyOneExists(hasText("Ada"), 5_000)
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)

        // The row has neither a remembered PendingIntent nor an installed app,
        // so it reports and stays.
        composeRule.waitUntilExactlyOneExists(hasText("Couldn't open com.a.ghost"), 5_000)
        composeRule.waitUntilExactlyOneExists(hasText("Ada"), 5_000)
    }

    @Test
    fun `timestamps render a time today and a day for older entries`() {
        val now = System.currentTimeMillis()
        TestDoubles.notificationLog.seed(
            FilteredNotification("now", CAMERA, "Now", null, now),
            FilteredNotification("old", CAMERA, "Old", null, now - Duration.ofDays(90).toMillis()),
        )
        composeRule.waitUntilExactlyOneExists(hasText("Filtered (2)"), 5_000)

        openLog()
        composeRule.waitUntilExactlyOneExists(hasText("Now"), 5_000)

        val today = metadataOf("Now")
        val older = metadataOf("Old")
        assertTrue(
            "today's entry must render a clock time, was '$today'",
            Regex("""\d{1,2}:\d{2}""").containsMatchIn(today),
        )
        assertTrue(
            "an older entry must render a day, was '$older'",
            Regex("""\d{1,2} \p{L}{3,}""").containsMatchIn(older),
        )
    }

    private companion object {
        const val CAMERA = "com.example.camera"
    }
}

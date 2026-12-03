package com.crowleysimon.launcher

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.testing.TestDoubles
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

/**
 * BG-14: the notification log is excluded from backup and device transfer.
 *
 * The capability is configuration, not a screen: the real launcher boots and
 * the test reads the installed application's manifest attributes, then parses
 * the very resources those attributes point at. A wrong path or a dropped
 * exclude turns this red.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class PrivacyRulesFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            AppEntry(
                packageName = "com.example.camera",
                activityName = "com.example.camera.Main",
                label = "Camera",
                versionCode = 1L,
                isSystem = false,
                launchIntent = android.content.Intent()
                    .setClassName("com.example.camera", "com.example.camera.Main"),
            ),
        )
        TestDoubles.packageSource.notifyChange()
        composeRule.waitUntilExactlyOneExists(hasTestTag("tile-0"), 5_000)
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    /** All (domain, path) excludes under [rootTag] in [resId]. */
    private fun excludes(resId: Int, rootTag: String): List<Pair<String?, String?>> {
        val parser = context().resources.getXml(resId)
        val found = mutableListOf<Pair<String?, String?>>()
        var rootSeen = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    rootTag -> rootSeen = true
                    "exclude" -> found += parser.getAttributeValue(null, "domain") to
                        parser.getAttributeValue(null, "path")
                }
            }
            event = parser.next()
        }
        assertTrue("$rootTag must be the root element", rootSeen)
        return found
    }

    /**
     * The manifest's rule attributes, read reflectively: the fields exist at
     * runtime but the compile SDK stubs hide them. Non-zero means the manifest
     * points at a resource, and the resource id is what the parser opens.
     */
    private fun applicationInfoResource(field: String): Int {
        val info = context().packageManager.getApplicationInfo(context().packageName, 0)
        return ApplicationInfo::class.java.getField(field).getInt(info)
    }

    @Test
    fun `the notification log is excluded from legacy backup`() {
        val fullBackupContent = applicationInfoResource("fullBackupContent")
        assertTrue("the manifest must declare fullBackupContent", fullBackupContent != 0)

        val excludes = excludes(fullBackupContent, "full-backup-content")
        assertTrue(
            "the log file must be excluded from legacy backup, found $excludes",
            ("file" to LOG_FILE) in excludes,
        )
    }

    @Test
    fun `the notification log is excluded from cloud backup and device transfer`() {
        // Robolectric's manifest parser does not populate
        // ApplicationInfo.dataExtractionRulesRes, so resolve the resource the
        // manifest names by its file name; full-backup's attribute above is the
        // wiring proof for the pair.
        val extractionId = context().resources.getIdentifier(
            "data_extraction_rules",
            "xml",
            context().packageName,
        )
        assertTrue("data_extraction_rules.xml must exist", extractionId != 0)

        val parser = context().resources.getXml(extractionId)
        val sections = mutableMapOf<String, MutableList<Pair<String?, String?>>>()
        var section: String? = null
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "cloud-backup", "device-transfer" -> {
                        section = parser.name
                        sections[parser.name] = mutableListOf()
                    }

                    "exclude" -> section?.let {
                        sections.getValue(it).add(
                            parser.getAttributeValue(null, "domain") to
                                parser.getAttributeValue(null, "path"),
                        )
                    }
                }
            }
            event = parser.next()
        }

        assertEquals(
            "cloud backup must exclude the log (found ${sections["cloud-backup"]})",
            listOf("file" to LOG_FILE),
            sections["cloud-backup"]?.toList(),
        )
        assertEquals(
            "device transfer must exclude the log (found ${sections["device-transfer"]})",
            listOf("file" to LOG_FILE),
            sections["device-transfer"]?.toList(),
        )
    }

    private companion object {
        const val LOG_FILE = "notification_log.preferences_pb"
    }
}

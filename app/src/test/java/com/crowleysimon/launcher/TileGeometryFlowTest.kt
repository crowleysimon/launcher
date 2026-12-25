package com.crowleysimon.launcher

import android.content.Intent
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.onStore
import com.crowleysimon.launcher.testing.robots.TileGeometryFlowRobot
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * HOME-19: the tile's render geometry, measured on the real grid at the target
 * size. The icon asks for three quarters of the tile, the label sits directly
 * under it, and a wrapped label extends downwards without moving the icons.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w480dp-h640dp")
class TileGeometryFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val geometry = TileGeometryFlowRobot()

    @Inject
    lateinit var settings: SettingsStore

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            app(CAMERA, "Camera"),
            app(MAPS, "Maps"),
        )
        TestDoubles.packageSource.notifyChange()
        onStore(pump) {
            settings.assignSlot(0, CAMERA)
            // A name long enough to wrap to the second line.
            settings.setLabel(MAPS, "Maps With A Very Long Name")
            settings.assignSlot(1, MAPS)
        }
        geometry.awaitCamera()
    }

    @After
    fun tearDown() {
        TestDoubles.reset()
    }

    private val pump = geometry.pump

    private fun app(packageName: String, label: String) = AppEntry(
        packageName = packageName,
        activityName = "$packageName.Main",
        label = label,
        versionCode = 1L,
        isSystem = false,
        launchIntent = Intent().setClassName(packageName, "$packageName.Main"),
    )

    @Test
    fun `the icon is about three quarters of the tile and the label sits under it`() {
        geometry.assertIconAndLabelGeometry()
    }

    @Test
    fun `a wrapped label does not move the icons of the row`() {
        geometry.assertWrappedLabelDoesNotMoveIcons()
    }

    private companion object {
        const val CAMERA = "com.example.camera"
        const val MAPS = "com.example.maps"
    }
}

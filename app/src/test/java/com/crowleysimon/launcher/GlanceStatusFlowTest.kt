package com.crowleysimon.launcher

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.view.KeyEvent
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.family.ui.status.FamilyStatusContract
import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.status.ContentProviderGlanceStatusRepository
import com.crowleysimon.launcher.testing.TestDoubles
import com.crowleysimon.launcher.testing.onStore
import com.crowleysimon.launcher.testing.robots.GlanceStatusFlowRobot
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * End-to-end integration of the production [ContentProviderGlanceStatusRepository]
 * through Hilt, [MainActivity], `HomeViewModel` and `HomeScreen`: status rows from
 * sibling family ContentProviders render on Home, update live via ContentObserver,
 * do not steal keypad focus from the grid, and hide on non-Home screens.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w270dp-h360dp")
class GlanceStatusFlowTest {

    @get:Rule(order = 0)
    val glanceRule = RealGlanceStatusRule()

    @get:Rule(order = 1)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 2)
    val glances = GlanceStatusFlowRobot()

    @Inject
    lateinit var settings: SettingsStore

    private val pump = glances.pump

    @Before
    fun setUp() {
        hiltRule.inject()
        TestDoubles.packageSource.entries = listOf(
            app(CAMERA, "Camera"),
            app(NOTES, "Notes"),
        )
        TestDoubles.packageSource.notifyChange()
        onStore(pump) {
            settings.assignSlot(0, CAMERA)
            settings.assignSlot(1, NOTES)
        }
        glances.awaitText("1. Camera")
        glances.awaitText("2. Notes")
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

    private fun dispatch(keyCode: Int) = glances.dispatch(keyCode)

    private fun pressBack() = glances.pressBack()

    private fun notifyStatusChange(uri: Uri) = glances.notifyStatusChange(uri)

    @Test
    fun `real status providers render on Home and update live on ContentObserver`() {
        glances.awaitTag("home-glance-status")
        glances.awaitText("19° · Buy milk")

        FakeWeatherProvider.row = arrayOf("22° · Clear", "22°", null, 11_000L)
        notifyStatusChange(FamilyStatusContract.Weather.CONTENT_URI)

        glances.awaitText("22° · Clear · Buy milk")

        FakeWeatherProvider.row = null
        FakeNotesProvider.row = null
        notifyStatusChange(FamilyStatusContract.Weather.CONTENT_URI)

        glances.awaitNoTag("home-glance-status")
    }

    @Test
    fun `glance status strip does not steal focus from keypad grid navigation or digit launch`() {
        glances.awaitText("19° · Buy milk")

        // Focus starts on tile 0 (Camera); Right moves to tile 1 (Notes) and OK launches it.
        dispatch(KeyEvent.KEYCODE_DPAD_RIGHT)
        dispatch(KeyEvent.KEYCODE_DPAD_CENTER)

        glances.awaitLaunchCount(1)
        assertEquals(
            NOTES,
            TestDoubles.appLauncher.launched[0].component?.packageName,
        )

        // Digit 1 launches slot 0 (Camera) directly while the glance strip is still visible.
        dispatch(KeyEvent.KEYCODE_1)

        glances.awaitLaunchCount(2)
        assertEquals(
            CAMERA,
            TestDoubles.appLauncher.launched[1].component?.packageName,
        )
    }

    @Test
    fun `glance status strip only shows on Home and returns after Back`() {
        glances.awaitText("19° · Buy milk")

        // Open All apps (#): destination-unique text confirms navigation completed.
        dispatch(KeyEvent.KEYCODE_POUND)
        glances.awaitText("Type digits to search")
        glances.awaitNoTag("home-glance-status")

        // Back unwinds to Home and the glance strip reappears.
        pressBack()
        glances.awaitTag("tile-0")
        glances.awaitText("19° · Buy milk")
    }

    class RealGlanceStatusRule : TestRule {
        override fun apply(base: Statement, description: Description) = object : Statement() {
            override fun evaluate() {
                val context = ApplicationProvider.getApplicationContext<Context>()
                FakeWeatherProvider.row = arrayOf("19°", "19°", null, 9_000L)
                FakeNotesProvider.row = arrayOf("Buy milk", 20_000L, "Buy milk")
                Robolectric.buildContentProvider(FakeWeatherProvider::class.java)
                    .create(FamilyStatusContract.Weather.AUTHORITY)
                Robolectric.buildContentProvider(FakeNotesProvider::class.java)
                    .create(FamilyStatusContract.Notes.AUTHORITY)
                val fixedClock = Clock.fixed(Instant.ofEpochMilli(10_000L), ZoneOffset.UTC)
                TestDoubles.glanceStatusOverride = ContentProviderGlanceStatusRepository(
                    context = context,
                    clock = fixedClock,
                    ioDispatcher = Dispatchers.IO,
                )
                try {
                    base.evaluate()
                } finally {
                    TestDoubles.glanceStatusOverride = null
                    FakeWeatherProvider.row = null
                    FakeNotesProvider.row = null
                }
            }
        }
    }

    abstract class BaseFakeStatusProvider(
        private val projection: Array<String>,
    ) : ContentProvider() {
        protected abstract fun currentRow(): Array<Any?>?
        override fun onCreate(): Boolean = true
        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor {
            val cursor = MatrixCursor(this.projection)
            currentRow()?.let { cursor.addRow(it) }
            return cursor
        }

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int = 0
    }

    class FakeWeatherProvider : BaseFakeStatusProvider(FamilyStatusContract.Weather.PROJECTION) {
        override fun currentRow(): Array<Any?>? = row

        companion object {
            @Volatile
            var row: Array<Any?>? = null
        }
    }

    class FakeNotesProvider : BaseFakeStatusProvider(FamilyStatusContract.Notes.PROJECTION) {
        override fun currentRow(): Array<Any?>? = row

        companion object {
            @Volatile
            var row: Array<Any?>? = null
        }
    }

    private companion object {
        const val CAMERA = "com.example.camera"
        const val NOTES = "com.example.notes"
    }
}

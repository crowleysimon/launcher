package com.crowleysimon.launcher.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class IconShapeTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun stepWrapsForwardAndBackward() {
        assertEquals(IconShape.CIRCLE, IconShape.ROUNDED_SQUARE.step(1))
        assertEquals(IconShape.TEARDROP, IconShape.ROUNDED_SQUARE.step(-1))
        assertEquals(IconShape.ROUNDED_SQUARE, IconShape.TEARDROP.step(1))
        assertEquals(IconShape.SQUIRCLE, IconShape.parseOrNull("SQUIRCLE"))
        assertNull(IconShape.parseOrNull("UNKNOWN"))
    }

    @Test
    fun settingsStoreDefaultsAndPersistsIconShape() = runTest {
        val ds = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            File(tempFolder.root, "icon-shape-${UUID.randomUUID()}.preferences_pb")
        }
        val store = SettingsStore(ds)
        assertEquals(IconShape.ROUNDED_SQUARE, store.iconShape.first())

        store.setIconShape(IconShape.CIRCLE)
        assertEquals(IconShape.CIRCLE, store.iconShape.first())

        store.setIconShape(IconShape.TEARDROP)
        assertEquals(IconShape.TEARDROP, store.iconShape.first())
    }
}

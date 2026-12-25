package com.crowleysimon.launcher.testing.robots.homeactivity

import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.testing.onStore
import com.crowleysimon.launcher.testing.robots.LauncherAppRobot
import kotlinx.coroutines.flow.first

/** DataStore operations retain the original background call plus main-looper pump. */
class LauncherSettingsStoreRobot(driver: LauncherAppRobot) : LauncherScreenRobot(driver) {
    fun assignSlot(settings: SettingsStore, slot: Int, packageName: String) = onStore(
        { waitForIdle() },
    ) { settings.assignSlot(slot, packageName) }

    fun setLabel(settings: SettingsStore, packageName: String, label: String) = onStore(
        { waitForIdle() },
    ) { settings.setLabel(packageName, label) }

    fun hide(settings: SettingsStore, vararg packageNames: String) = onStore(
        { waitForIdle() },
    ) {
        packageNames.forEach { settings.hide(it) }
    }

    fun slot(settings: SettingsStore, index: Int): String? = onStore(
        { waitForIdle() },
    ) { settings.slots.first()[index] }

    fun label(settings: SettingsStore, packageName: String): String? = onStore(
        { waitForIdle() },
    ) { settings.labels.first()[packageName] }

    fun hidden(settings: SettingsStore): Set<String> = onStore(
        { waitForIdle() },
    ) { settings.hidden.first() }
}

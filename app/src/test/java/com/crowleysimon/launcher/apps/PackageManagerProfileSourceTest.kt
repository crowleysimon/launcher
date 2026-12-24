package com.crowleysimon.launcher.apps

import android.content.ComponentName
import android.content.Context
import android.os.Process
import android.os.UserHandle
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
class PackageManagerProfileSourceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val personal = Process.myUserHandle()
    private val work: UserHandle = ReflectionHelpers.callStaticMethod(
        UserHandle::class.java,
        "of",
        ReflectionHelpers.ClassParameter.from(Int::class.javaPrimitiveType!!, 10),
    )

    private class Gateway : ProfileAppsGateway {
        override val available = true
        var profiles = emptyList<UserHandle>()
        val enabled = mutableMapOf<UserHandle, Boolean>()
        val serials = mutableMapOf<UserHandle, Long>()
        val activities = mutableMapOf<UserHandle, List<ProfileActivity>>()
        val shortcuts = mutableMapOf<Pair<UserHandle, String>, List<ProfileShortcut>>()
        val activityQueries = mutableListOf<UserHandle>()

        override fun profiles() = profiles
        override fun isProfileEnabled(user: UserHandle) = enabled[user] == true
        override fun profileSerial(user: UserHandle) = serials[user]
        override fun activities(user: UserHandle): List<ProfileActivity> {
            activityQueries += user
            return activities[user].orEmpty()
        }
        override fun shortcuts(packageName: String, user: UserHandle) =
            shortcuts[user to packageName].orEmpty()
    }

    private fun activity(packageName: String, name: String, label: String) = ProfileActivity(
        ComponentName(packageName, name), label, true,
    )

    private fun shortcut(
        packageName: String,
        id: String,
        rank: Int = 0,
        enabled: Boolean = true,
        dynamic: Boolean = false,
        manifest: Boolean = false,
        pinned: Boolean = false,
    ) = ProfileShortcut(
        id, "$packageName.Main", "Shortcut $id", rank, 5L,
        enabled, manifest, dynamic, pinned,
    )

    private fun gateway(): Gateway = Gateway().apply {
        profiles = listOf(personal, work)
        enabled[personal] = true
        enabled[work] = true
        serials[personal] = 0
        serials[work] = 10
    }

    @Test
    fun `retains all activity entrypoints duplicate profile packages and shortcut IDs`() = runTest {
        val gateway = gateway()
        gateway.activities[personal] = listOf(
            activity("com.mail", "com.mail.Inbox", "Inbox"),
            activity("com.mail", "com.mail.Compose", "Compose mail"),
        )
        gateway.activities[work] = listOf(activity("com.mail", "com.mail.Inbox", "Work mail"))
        gateway.shortcuts[personal to "com.mail"] = listOf(
            shortcut("com.mail", "dynamic", dynamic = true),
            shortcut("com.mail", "static", manifest = true),
            shortcut("com.mail", "pinned", pinned = true),
            shortcut("com.mail", "disabled", enabled = false),
        )
        gateway.shortcuts[work to "com.mail"] = listOf(shortcut("com.mail", "dynamic", dynamic = true))

        val entries = PackageManagerSource(context, gateway).query()
        val byProfile = entries.groupBy { it.key.profileSerial }

        val personalActivities = byProfile[0].orEmpty().filterNot { it.isShortcut }
        assertEquals(
            setOf("com.mail.Inbox", "com.mail.Compose"),
            personalActivities.map { it.activityName }.toSet(),
        )
        // ComponentName.className is fully qualified; assert exact entrypoint labels.
        assertEquals(listOf("Compose mail", "Inbox"),
            byProfile[0]?.filterNot { it.isShortcut }?.sortedBy { it.label }?.map { it.label })
        assertEquals(5, byProfile[0]?.size)
        assertEquals(2, byProfile[10]?.size)
        assertFalse(entries.any { it.key.shortcutId == "disabled" })
        assertEquals(2, entries.filter { it.key.shortcutId == "dynamic" }.size)
        assertEquals(2, entries.filter { it.key.shortcutId == "dynamic" }.map { it.stableId }.toSet().size)
        assertNotNull("dynamic shortcut retained", byProfile[0]?.find { it.key.shortcutId == "dynamic" })
        assertNotNull("static shortcut retained", byProfile[0]?.find { it.key.shortcutId == "static" })
    }

    @Test
    fun `unavailable profile is not queried and disappears from the snapshot source`() = runTest {
        val gateway = gateway()
        gateway.enabled[work] = false
        gateway.activities[personal] = listOf(activity("com.a", "com.a.Main", "Personal"))
        gateway.activities[work] = listOf(activity("com.a", "com.a.Main", "Work"))

        val entries = PackageManagerSource(context, gateway).query()

        assertEquals(listOf(0L), entries.map { it.key.profileSerial })
        assertEquals(listOf(personal), gateway.activityQueries)
    }

    @Test
    fun `static dynamic pinned discovery is bounded per package and profile`() = runTest {
        val gateway = gateway().apply { profiles = listOf(personal) }
        gateway.activities[personal] = listOf(
            activity("com.a", "com.a.Main", "A"),
            activity("com.b", "com.b.Main", "B"),
        )
        gateway.activities[personal] = List(20) { index ->
            activity("com.$index", "com.$index.Main", "$index")
        }
        for (packageName in gateway.activities.getValue(personal).map { it.component.packageName }) {
            gateway.shortcuts[personal to packageName] = List(100) { index ->
                shortcut(
                    packageName,
                    id = "id-$index",
                    rank = 100 - index,
                    dynamic = index % 3 == 0,
                    manifest = index % 3 == 1,
                    pinned = index % 3 == 2,
                )
            }
        }

        val entries = PackageManagerSource(context, gateway).query()
        val shortcuts = entries.filter { it.isShortcut }
        assertEquals(PackageManagerSource.MAX_SHORTCUTS_PER_PROFILE, shortcuts.size)
        assertTrue(shortcuts.groupBy { it.packageName }
            .all { it.value.size <= PackageManagerSource.MAX_SHORTCUTS_PER_PACKAGE })
        assertTrue(shortcuts.none { it.key.shortcutId == "disabled" })
    }
}

package com.crowleysimon.launcher.apps

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertNotNull
import org.junit.Test

class PackageChangeMonitorTest {
    @Test
    fun `latest signal survives until a catalogue collector starts`() = runTest {
        // Repository construction and its background collector are not synchronous.
        PackageChangeMonitor.notifyChange()

        val received = withTimeoutOrNull(1_000) { PackageChangeMonitor.events.first() }

        assertNotNull("A refresh arriving before collection must not be lost", received)
    }
}

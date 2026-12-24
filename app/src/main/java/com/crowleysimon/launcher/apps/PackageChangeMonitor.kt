package com.crowleysimon.launcher.apps

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Broadcast receiver and repository meet here; one process-wide signal. */
object PackageChangeMonitor {
    // Keep the latest coalescable startup signal until a catalogue collector is ready.
    // Without replay, extraBufferCapacity alone drops broadcasts with no subscribers.
    private val _events = MutableSharedFlow<Unit>(replay = 1, extraBufferCapacity = 8)
    val events: Flow<Unit> = _events.asSharedFlow()

    fun notifyChange() {
        _events.tryEmit(Unit)
    }
}

package com.crowleysimon.launcher.apps

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Broadcast receiver and repository meet here; one process-wide signal. */
object PackageChangeMonitor {
    private val _events = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    val events: Flow<Unit> = _events.asSharedFlow()

    fun notifyChange() {
        _events.tryEmit(Unit)
    }
}

package com.crowleysimon.launcher.testing

import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.PackageSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** A package source a test drives directly: set [entries], then [notifyChange]. */
class FakePackageSource : PackageSource {
    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    override val changes: Flow<Unit> = _changes.asSharedFlow()

    var entries: List<AppEntry> = emptyList()
    var failNextQuery = false

    override suspend fun query(): List<AppEntry> {
        if (failNextQuery) {
            failNextQuery = false
            throw SecurityException("package query failed")
        }
        return entries
    }

    fun notifyChange() {
        _changes.tryEmit(Unit)
    }
}

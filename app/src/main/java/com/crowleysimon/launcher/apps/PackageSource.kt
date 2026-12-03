package com.crowleysimon.launcher.apps

import kotlinx.coroutines.flow.Flow

/** The app catalogue seam: real PackageManager in production, a fake in tests. */
interface PackageSource {
    suspend fun query(): List<AppEntry>
    val changes: Flow<Unit>
}

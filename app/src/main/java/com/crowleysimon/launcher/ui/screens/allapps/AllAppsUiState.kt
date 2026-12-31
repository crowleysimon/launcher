package com.crowleysimon.launcher.ui.screens.allapps

import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.CatalogueStatus
import com.crowleysimon.launcher.ui.LaunchError

data class AllAppsUiState(
    val query: String = "",
    val results: List<AppEntry> = emptyList(),
    val hiddenCount: Int = 0,
    val pinnedSlots: Map<String, Int> = emptyMap(),
    val focusedPackage: String? = null,
    val assignSlot: Int? = null,
    val assignedSlot: Int? = null,
    val launchError: LaunchError? = null,
    val catalogueStatus: CatalogueStatus = CatalogueStatus.Loading,
)

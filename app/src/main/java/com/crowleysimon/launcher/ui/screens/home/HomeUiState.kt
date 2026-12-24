package com.crowleysimon.launcher.ui.screens.home

import com.crowleysimon.launcher.apps.AppEntry
import com.crowleysimon.launcher.apps.CatalogueStatus
import com.crowleysimon.launcher.settings.Slots
import com.crowleysimon.launcher.ui.LaunchError

data class HomeSlot(
    val index: Int,
    val assignedPackage: String?,
    val entry: AppEntry?,
)

data class HomeUiState(
    val slots: List<HomeSlot> = List(Slots.COUNT) { index -> HomeSlot(index, null, null) },
    val launchError: LaunchError? = null,
    val dialerFailed: Boolean = false,
    val filteredCount: Int = 0,
    val seedingComplete: Boolean = true,
    val glanceStatus: String? = null,
    val catalogueStatus: CatalogueStatus = CatalogueStatus.Loading,
)

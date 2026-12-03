package com.crowleysimon.launcher.ui

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.crowleysimon.launcher.apps.AppLauncher
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The home-role seam; a fake drives it in tests. */
interface HomeRole {
    val held: StateFlow<Boolean>

    fun isHeld(): Boolean = held.value

    /** True when this device actually has the home role and a request flow. */
    fun canRequest(): Boolean

    /** Re-read the live role state (call on resume). */
    fun refresh()

    fun requestIntent(): Intent?
}

@Singleton
class AndroidHomeRole @Inject constructor(
    @ApplicationContext private val context: Context,
) : HomeRole {
    private val _held = MutableStateFlow(false)
    override val held: StateFlow<Boolean> = _held.asStateFlow()

    private fun manager(): RoleManager? = context.getSystemService(RoleManager::class.java)

    override fun canRequest(): Boolean = manager()?.isRoleAvailable(RoleManager.ROLE_HOME) == true

    override fun refresh() {
        _held.value = manager()?.isRoleHeld(RoleManager.ROLE_HOME) == true
    }

    override fun requestIntent(): Intent? =
        manager()?.createRequestRoleIntent(RoleManager.ROLE_HOME)
}

/**
 * Opens the system screen that can make this app the home app. If even that
 * screen cannot open, the main Settings app is still a real screen the user
 * can act in.
 */
fun AppLauncher.openHomeSettings(): Boolean =
    launchIntent(Intent(Settings.ACTION_HOME_SETTINGS)) ||
        launchIntent(Intent(Settings.ACTION_SETTINGS))

package com.crowleysimon.launcher

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import com.crowleysimon.family.ui.prefs.FamilyThemeMode
import com.crowleysimon.launcher.apps.AppLauncher
import com.crowleysimon.launcher.apps.InstalledAppsRepository
import com.crowleysimon.launcher.settings.FamilyPreferencesSource
import com.crowleysimon.launcher.settings.IconShape
import com.crowleysimon.launcher.settings.LocalIconShape
import com.crowleysimon.launcher.settings.SettingsStore
import com.crowleysimon.launcher.settings.WallpaperDims
import com.crowleysimon.launcher.settings.resolveHintBarStyle
import com.crowleysimon.launcher.settings.resolveThemeMode
import com.crowleysimon.launcher.ui.HomeRole
import com.crowleysimon.launcher.ui.LauncherRoot
import com.crowleysimon.launcher.ui.LocalAppController
import com.crowleysimon.launcher.ui.NotificationAccess
import com.crowleysimon.launcher.ui.openHomeSettings
import com.crowleysimon.launcher.ui.nav.AppController
import com.crowleysimon.launcher.ui.nav.HardwareKey
import com.crowleysimon.launcher.ui.nav.Navigator
import com.crowleysimon.launcher.ui.nav.Screen
import com.crowleysimon.launcher.ui.theme.LauncherTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var navigator: Navigator
    @Inject lateinit var homeRole: HomeRole
    @Inject lateinit var notificationAccess: NotificationAccess
    @Inject lateinit var repository: InstalledAppsRepository
    @Inject lateinit var settings: SettingsStore
    @Inject lateinit var familyPreferences: FamilyPreferencesSource
    @Inject lateinit var appLauncher: AppLauncher

    private val controller: AppController by lazy {
        AppController(navigator) {
            appLauncher.launchIntent(Intent(Intent.ACTION_DIAL))
        }
    }

    /**
     * The role request must come from this activity, without NEW_TASK: the
     * permission controller otherwise cannot identify the requesting package.
     * A cancelled or failed request leaves the user on a real settings screen.
     */
    private val roleRequest = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) {
            appLauncher.openHomeSettings()
        }
    }

    private fun requestHomeRole(intent: Intent): Boolean =
        runCatching { roleRequest.launch(intent) }.isSuccess

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appLauncher.setRoleRequestLauncher(::requestHomeRole)
        homeRole.refresh()
        notificationAccess.refresh()
        // Restore before the role check so the explainer is only pushed on a
        // genuinely fresh launch, not on top of the user's restored screen.
        val restoredNavigation = savedInstanceState
            ?.getStringArrayList(NAVIGATOR_STATE)
            ?.let(navigator::restore)
            ?: false
        if (!homeRole.isHeld() && !restoredNavigation) {
            navigator.push(Screen.DefaultHome)
        }
        enableEdgeToEdge()
        setContent {
            val familyPrefs by familyPreferences.preferences
                .collectAsStateWithLifecycle(initialValue = null)
            val localThemeMode by settings.themeModeOverride
                .collectAsStateWithLifecycle(initialValue = null)
            val localHintBarStyle by settings.hintBarStyleOverride
                .collectAsStateWithLifecycle(initialValue = null)
            val wallpaperDim by settings.wallpaperDim
                .collectAsStateWithLifecycle(initialValue = WallpaperDims.DEFAULT)
            val iconShape by settings.iconShape
                .collectAsStateWithLifecycle(initialValue = IconShape.DEFAULT)

            val darkTheme = when (resolveThemeMode(localThemeMode, familyPrefs)) {
                FamilyThemeMode.SYSTEM -> isSystemInDarkTheme()
                FamilyThemeMode.LIGHT -> false
                FamilyThemeMode.DARK -> true
            }
            val effectiveHintBarStyle = resolveHintBarStyle(localHintBarStyle, familyPrefs)

            LauncherTheme(darkTheme = darkTheme) {
                CompositionLocalProvider(
                    LocalAppController provides controller,
                    LocalFamilyHintBarStyle provides effectiveHintBarStyle.toFamily(),
                    LocalIconShape provides iconShape,
                ) {
                    LauncherRoot(
                        navigator = navigator,
                        controller = controller,
                        role = homeRole,
                        wallpaperDim = wallpaperDim,
                        darkTheme = darkTheme,
                    )
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putStringArrayList(NAVIGATOR_STATE, navigator.snapshot())
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        homeRole.refresh()
        notificationAccess.refresh()
        // Some ROMs skip package broadcasts for a backgrounded launcher (this
        // device does), so reconcile the catalogue whenever we come back.
        lifecycleScope.launch { repository.refresh() }
    }

    override fun onDestroy() {
        // The singleton launcher must not retain a destroyed activity.
        appLauncher.setRoleRequestLauncher(null)
        super.onDestroy()
    }

    /** Pressing Home while we are already home resets to the grid. */
    public override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            navigator.popToRoot()
        }
    }

    /**
     * Dispatch is the reliable interception point for keypad events. While a
     * text screen owns the keyboard, Call is swallowed on both edges because
     * the IME has no Call action and the platform otherwise opens the Phone
     * chooser. With shortcuts on, Call/`*`/`#` follow the family pattern (first
     * press only); D-pad and digits are offered to the current screen's handler
     * and otherwise fall through to the Compose focus system.
     */
    @Suppress("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_CALL &&
            !controller.hardwareShortcutsEnabled
        ) {
            return true
        }
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_CALL -> {
                    if (controller.hardwareShortcutsEnabled) {
                        if (event.repeatCount == 0) controller.handleKey(HardwareKey.Call)
                        return true
                    }
                }

                KeyEvent.KEYCODE_STAR -> {
                    if (event.repeatCount == 0 && controller.hardwareShortcutsEnabled) {
                        controller.handleKey(HardwareKey.Star)
                        return true
                    }
                }

                KeyEvent.KEYCODE_POUND -> {
                    if (event.repeatCount == 0 && controller.hardwareShortcutsEnabled) {
                        controller.handleKey(HardwareKey.Pound)
                        return true
                    }
                }

                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
                -> {
                    if (controller.handleDpad(event.keyCode, event.repeatCount == 0)) return true
                }

                in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> {
                    if (event.repeatCount == 0 &&
                        controller.handleDigit(event.keyCode - KeyEvent.KEYCODE_0)
                    ) {
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private companion object {
        const val NAVIGATOR_STATE = "navigator.stack"
    }
}

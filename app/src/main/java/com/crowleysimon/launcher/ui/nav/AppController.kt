package com.crowleysimon.launcher.ui.nav

enum class HardwareKey { Call, Star, Pound }

/**
 * Routes the keypad's hardware keys. Screens register owner-keyed handlers so a
 * stale screen can never clear the live one while navigation is in flight.
 */
class AppController(
    private val navigator: Navigator,
) {
    var hardwareShortcutsEnabled: Boolean = true

    private var keyOverrideOwner: Any? = null
    private var keyOverride: ((HardwareKey) -> Boolean)? = null

    private var dpadOwner: Any? = null
    private var dpadHandler: ((keyCode: Int, firstPress: Boolean) -> Boolean)? = null

    private var digitOwner: Any? = null
    private var digitHandler: ((digit: Int) -> Boolean)? = null

    fun setKeyOverride(owner: Any, handler: (HardwareKey) -> Boolean) {
        keyOverrideOwner = owner
        keyOverride = handler
    }

    fun clearKeyOverride(owner: Any) {
        if (keyOverrideOwner === owner) {
            keyOverrideOwner = null
            keyOverride = null
        }
    }

    fun setDpadHandler(owner: Any, handler: (keyCode: Int, firstPress: Boolean) -> Boolean) {
        dpadOwner = owner
        dpadHandler = handler
    }

    fun clearDpadHandler(owner: Any) {
        if (dpadOwner === owner) {
            dpadOwner = null
            dpadHandler = null
        }
    }

    fun setDigitHandler(owner: Any, handler: (digit: Int) -> Boolean) {
        digitOwner = owner
        digitHandler = handler
    }

    fun clearDigitHandler(owner: Any) {
        if (digitOwner === owner) {
            digitOwner = null
            digitHandler = null
        }
    }

    fun handleDigit(digit: Int): Boolean =
        if (hardwareShortcutsEnabled) digitHandler?.invoke(digit) == true else false

    fun handleDpad(keyCode: Int, firstPress: Boolean): Boolean =
        if (hardwareShortcutsEnabled) dpadHandler?.invoke(keyCode, firstPress) == true else false

    fun handleKey(key: HardwareKey): Boolean {
        if (!hardwareShortcutsEnabled) return false
        if (keyOverride?.invoke(key) == true) return true

        // Phone-wide defaults: `#` on Home opens the all-apps list (secondary),
        // `*` opens Settings (the family's "more" key). HomeScreen overrides
        // `*` with its two-row menu when a filled tile is focused.
        return when (navigator.current) {
            Screen.Home -> when (key) {
                HardwareKey.Star -> {
                    navigator.push(Screen.Settings)
                    true
                }

                HardwareKey.Pound -> {
                    navigator.push(Screen.AllApps())
                    true
                }

                else -> false
            }

            else -> false
        }
    }
}

package com.crowleysimon.launcher.testing.robots.storage

import android.view.KeyEvent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.performClick

open class LogFlowRobot : LauncherFlowRobot() {
    fun openLog() {
        press(KeyEvent.KEYCODE_0)
    }
}

class LogCapFlowRobot : LogFlowRobot()

class LogRestartFlowRobot : LogFlowRobot()

class LogEdgesFlowRobot : LogFlowRobot() {
    /** The merged row's own text entries (title, text, metadata). */
    private fun rowTexts(title: String): List<String> = withCompose {
        val node = onAllNodes(hasText(title)).fetchSemanticsNodes().single()
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
    }

    fun metadataOf(title: String, appLabel: String): String =
        rowTexts(title).single { it.startsWith("$appLabel · ") }
}

class LogFailureContainmentFlowRobot : LogFlowRobot() {
    fun openLogAndFocusAda() {
        openLog()
        awaitText("Ada")
    }

    fun failNextRemove() {
        press(KeyEvent.KEYCODE_DPAD_CENTER)
    }

    fun requestClear() {
        press(KeyEvent.KEYCODE_STAR)
        awaitText("Clear notifications?")
    }

    fun confirmClear() {
        withCompose {
            onNode(hasText("Clear") and hasAnyAncestor(isDialog())).performClick()
        }
    }
}

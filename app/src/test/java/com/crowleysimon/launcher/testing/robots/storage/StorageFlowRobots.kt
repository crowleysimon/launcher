package com.crowleysimon.launcher.testing.robots.storage

class CorruptStoreStartupFlowRobot : LauncherFlowRobot()

class SeedingFlowRobot : LauncherFlowRobot()

class SeedingRestartRobot : LauncherFlowRobot() {
    /** The same forty idle/sleep turns used after launching the second activity. */
    fun settleSecondActivity() {
        repeat(40) {
            waitForIdle()
            Thread.sleep(25)
        }
    }
}

class IconPipelineFlowRobot : LauncherFlowRobot()

class PrivacyRulesFlowRobot : LauncherFlowRobot()

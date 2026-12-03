package com.crowleysimon.launcher

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Family §9 asks each app to decide explicitly whether its data rides along in
 * cloud backup; §10 asks the README to explain the decisions a reader would not
 * otherwise expect. The manifest keeps `allowBackup` on deliberately, so the
 * README must say so and say what backup carries — recording it only in the
 * design spec leaves the release checklist clause unsatisfied.
 */
class BackupDecisionDocumentedTest {
    @Test
    fun allowBackupDecisionIsRecordedInTheReadme() {
        val manifest = repoFile("app/src/main/AndroidManifest.xml").readText()
        val allowBackup = Regex("""android:allowBackup="(true|false)"""")
            .find(manifest)?.groupValues?.get(1)

        assertEquals(
            "the manifest must keep the deliberate allowBackup decision",
            "true",
            allowBackup,
        )

        val readme = repoFile("README.md").readText()
            .replace(Regex("\\s+"), " ")
            .lowercase()

        assertTrue(
            "the README must record the allowBackup decision, not only the spec",
            "allowbackup" in readme,
        )
        assertTrue(
            "the README must say what cloud backup carries (preferences)",
            Regex("""allowbackup[^.]*preferences""").containsMatchIn(readme),
        )
    }

    private fun repoFile(relativePath: String): File {
        val start = File("").absoluteFile
        var dir: File? = start
        while (dir != null) {
            val candidate = File(dir, relativePath)
            if (candidate.isFile) return candidate
            dir = dir.parentFile
        }
        throw AssertionError("Could not find $relativePath above $start")
    }
}

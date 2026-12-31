package de.balkantv.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class AppUpdaterTest {

    @Test
    fun comparesSemanticVersionsCorrectly() {
        assertTrue(AppUpdater.isNewerVersion("1.2.0", "1.1.1"))
        assertTrue(AppUpdater.isNewerVersion("2.0.0", "1.9.9"))
        assertTrue(AppUpdater.isNewerVersion("1.1.2", "1.1.1"))
        assertFalse(AppUpdater.isNewerVersion("1.1.1", "1.1.1"))
        assertFalse(AppUpdater.isNewerVersion("1.1.0", "1.1.1"))
    }

    @Test
    fun cleanupUpdatesDirectoryDeletesCachedApk() {
        val tempDir = createTempDirectory("balkan_tv_update_test").toFile()
        val updatesDir = File(tempDir, "updates").apply { mkdirs() }
        val apk = File(updatesDir, "Balkan-TV.apk").apply { writeText("dummy apk") }

        assertTrue(apk.exists())
        assertTrue(AppUpdater.cleanupUpdatesDirectory(updatesDir))
        assertFalse(apk.exists())
        assertFalse(updatesDir.exists())
        tempDir.deleteRecursively()
    }
}

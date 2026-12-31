package de.balkantv.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {

    @Test
    fun comparesSemanticVersionsCorrectly() {
        assertTrue(AppUpdater.isNewerVersion("1.2.0", "1.1.1"))
        assertTrue(AppUpdater.isNewerVersion("2.0.0", "1.9.9"))
        assertTrue(AppUpdater.isNewerVersion("1.1.2", "1.1.1"))
        assertFalse(AppUpdater.isNewerVersion("1.1.1", "1.1.1"))
        assertFalse(AppUpdater.isNewerVersion("1.1.0", "1.1.1"))
    }
}

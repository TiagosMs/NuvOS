package com.decklauncher

import com.decklauncher.data.UpdateManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateManagerTest {

    @Test
    fun testIsNewerVersion() {
        // Versões maiores
        assertTrue(UpdateManager.isNewerVersion("v1.1.3", "1.1.2"))
        assertTrue(UpdateManager.isNewerVersion("1.2.0", "1.1.2"))
        assertTrue(UpdateManager.isNewerVersion("v2.0.0", "1.1.2"))
        assertTrue(UpdateManager.isNewerVersion("1.1.2.1", "1.1.2"))

        // Versões iguais
        assertFalse(UpdateManager.isNewerVersion("v1.1.2", "1.1.2"))
        assertFalse(UpdateManager.isNewerVersion("1.1.2", "1.1.2"))
        assertFalse(UpdateManager.isNewerVersion("v1.1.2", "v1.1.2"))

        // Versões menores
        assertFalse(UpdateManager.isNewerVersion("v1.1.1", "1.1.2"))
        assertFalse(UpdateManager.isNewerVersion("1.0.0", "1.1.2"))
        assertFalse(UpdateManager.isNewerVersion("v0.9.5", "1.1.2"))

        // Versão em branco
        assertFalse(UpdateManager.isNewerVersion("", "1.1.2"))
    }
}

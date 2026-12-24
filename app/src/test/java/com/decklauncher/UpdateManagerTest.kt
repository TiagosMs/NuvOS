package com.decklauncher

import com.decklauncher.data.UpdateManager
import org.junit.Assert.*
import org.junit.Test

class UpdateManagerTest {
    @Test
    fun semverAndPrereleaseComparison() {
        assertTrue(UpdateManager.isNewerVersion("v2.0.0", "1.1.2"))
        assertTrue(UpdateManager.isNewerVersion("2.0.0", "2.0.0-beta"))
        assertFalse(UpdateManager.isNewerVersion("2.0.0-beta", "2.0.0"))
        assertFalse(UpdateManager.isNewerVersion("v1.1.2", "1.1.2"))
        assertFalse(UpdateManager.isNewerVersion("v1.0.9", "1.1.2"))
        assertTrue(UpdateManager.isNewerVersion("2.0.1-rc1", "2.0.0"))
        assertFalse(UpdateManager.isNewerVersion("", "2.0.0"))
    }

    @Test
    fun releaseUrlValidationBlocksForeignDomains() {
        assertTrue(UpdateManager.isAllowedReleaseUrl("https://github.com/TiagosMs/NuvOS/releases/download/v2.0.0/nuvos.apk"))
        assertFalse(UpdateManager.isAllowedReleaseUrl("https://evil.example.com/nuvos.apk"))
        assertFalse(UpdateManager.isAllowedReleaseUrl("http://github.com/TiagosMs/NuvOS/releases"))
        assertFalse(UpdateManager.isAllowedReleaseUrl("javascript:alert(1)"))
    }
}

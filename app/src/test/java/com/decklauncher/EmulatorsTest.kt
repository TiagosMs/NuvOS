package com.decklauncher

import com.decklauncher.data.Emulators
import com.decklauncher.data.PlatformRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class EmulatorsTest {

    @get:Rule val tmp = TemporaryFolder()

    @Test
    fun bundledEmulatorsJsonParsesCleanlyWithoutEmptyOptStrings() {
        val file = File("src/main/assets/emulators.json")
        assertTrue("emulators.json should exist", file.exists())
        val configs = Emulators.parseConfigsJson(file.readText(), isExternal = false)
        assertTrue("Expected >= 35 emulators, got ${configs.size}", configs.size >= 35)

        val ppsspp = configs.first { it.packageName == "org.ppsspp.ppsspp" }
        assertEquals("android.intent.action.VIEW", ppsspp.action)
        assertEquals("application/octet-stream", ppsspp.mimeType)
        assertEquals("{uri}", ppsspp.dataPattern)
        assertNull("component must be null, not empty string", ppsspp.component)
        assertTrue("extras must be empty for PPSSPP", ppsspp.extras.isEmpty())

        val ra64 = configs.first { it.packageName == "com.retroarch.aarch64" }
        assertTrue(ra64.isRetroArch)
        assertTrue(ra64.extras.containsKey("LIBRETRO"))
        assertTrue(ra64.extras.containsKey("ROM"))
        assertEquals("com.retroarch.aarch64/com.retroarch.browser.retroactivity.RetroActivityFuture", ra64.component)

        val dolphin = configs.first { it.packageName == "org.dolphinemu.dolphinemu" }
        assertEquals("{uri}", dolphin.extras["AutoStartFile"])

        val pizzaGba = configs.first { it.packageName == "it.dbtecno.pizzaboygba" }
        assertEquals("{uri}", pizzaGba.extras["rom_uri"])

        val lime = configs.first { it.packageName == "io.github.lime3ds.android" }
        assertEquals("application/octet-stream", lime.mimeType)

        assertTrue(configs.any { it.packageName == "com.armsx2" })
        assertTrue(configs.any { it.packageName == "dev.dfd.fractal" })
        assertTrue(configs.any { it.packageName == "com.orion.emu" })
        assertTrue(configs.any { it.packageName == "dev.eden.eden_emulator" })
        assertTrue(configs.any { it.packageName == "io.github.azahar_emu.azahar" })
        assertTrue(configs.any { it.packageName == "info.cemu.cemu" })
    }

    @Test
    fun externalEmulatorsJsonRejectsMaliciousEntries() {
        val malicious = """
            [
              {"package":"com.android.settings","name":"Evil","systems":["ps1"],"extensions":["iso"],"launch":{"action":"android.intent.action.VIEW"}},
              {"package":"org.fake.emu","name":"BadAction","systems":["ps1"],"extensions":["iso"],"launch":{"action":"android.intent.action.DELETE"}},
              {"package":"org.fake.emu","name":"BadComp","systems":["ps1"],"extensions":["iso"],"launch":{"action":"android.intent.action.MAIN","component":"com.other.pkg/com.other.Act"}},
              {"package":"org.good.emu","name":"GoodEmu","systems":["snes"],"extensions":["sfc"],"launch":{"action":"android.intent.action.VIEW","data":"{uri}"}}
            ]
        """
        val parsed = Emulators.parseConfigsJson(malicious, isExternal = true)
        assertEquals(1, parsed.size)
        assertEquals("org.good.emu", parsed.first().packageName)
    }

    @Test
    fun cueAndM3uAndMultiDiscParsingWorks() {
        val cue = """
            FILE "Final Fantasy VII (Disc 1) (Track 01).bin" BINARY
              TRACK 01 MODE2/2352
            FILE "Final Fantasy VII (Disc 1) (Track 02).bin" BINARY
              TRACK 02 AUDIO
        """
        val bins = Emulators.parseCueReferencedBins(cue)
        assertEquals(setOf("final fantasy vii (disc 1) (track 01).bin", "final fantasy vii (disc 1) (track 02).bin"), bins)

        val m3u = "# comment\nDisc1.chd\nDisc2.chd\n"
        assertEquals(setOf("disc1.chd", "disc2.chd"), Emulators.parseM3uEntries(m3u))

        val (group1, num1) = Emulators.extractDiscInfo("Metal Gear Solid (USA) (Disc 1).chd")
        val (group2, num2) = Emulators.extractDiscInfo("Metal Gear Solid (USA) (Disc 2).chd")
        assertEquals("metal gear solid", group1)
        assertEquals(group1, group2)
        assertEquals(1, num1)
        assertEquals(2, num2)
    }

    @Test
    fun cleanTitleAndSystemDetectionCoverModernAndRetro() {
        assertEquals("The Legend of Zelda", Emulators.cleanRomTitle("001 - Legend of Zelda, The (USA) (Rev 1) [!].sfc"))
        assertEquals("wiiu", Emulators.detectSystem("Mario Kart 8.wua", null))
        assertEquals("switch", Emulators.detectSystem("Metroid Dread.nsp", null))
        assertEquals("nes", Emulators.detectSystem("Super Mario Bros.nes", null))
        assertEquals("genesis", Emulators.detectSystem("Sonic 2.md", null))
        assertEquals("wii", Emulators.detectSystem("Super Mario Galaxy.rvz", "/sdcard/ROMs/wii"))
        assertEquals("gamecube", Emulators.detectSystem("Wind Waker.rvz", "/sdcard/ROMs/gc"))
        assertTrue(PlatformRegistry.coresForSystem("snes").any { it.soName.contains("snes9x") })
    }

    @Test
    fun romOrganizerKeepsCueBinPairedAndNeverOverwritesExisting() {
        val root = tmp.newFolder("roms")
        val existingDir = File(root, "snes").apply { mkdirs() }
        val existingFile = File(existingDir, "Chrono Trigger.sfc").apply { writeText("OLD_SAVE_ROM") }
        val newSnes = File(root, "Chrono Trigger.sfc").apply { writeText("NEW_ROM") }
        val cue = File(root, "Castlevania.cue").apply { writeText("FILE \"Track01.bin\" BINARY") }
        val bin = File(root, "Track01.bin").apply { writeText("AUDIO_DATA") }

        val plan = Emulators.planRomOrganization(root)
        val (moved, skipped) = Emulators.executeRomOrganization(plan)
        assertEquals(3, moved)
        assertEquals(0, skipped)

        // Existing file untouched (no silent overwrite!), new one renamed _2
        assertEquals("OLD_SAVE_ROM", existingFile.readText())
        assertTrue(File(existingDir, "Chrono Trigger_2.sfc").exists())
        assertFalse(newSnes.exists())

        // .cue and .bin moved together into ps1/
        assertTrue(File(root, "ps1/Castlevania.cue").exists())
        assertTrue(File(root, "ps1/Track01.bin").exists())
        assertFalse(cue.exists())
        assertFalse(bin.exists())
    }
}

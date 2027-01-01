package com.vybe.audio

import com.vybe.audio.core.media.M3uExporter
import com.vybe.audio.core.model.*
import org.junit.Assert.*
import org.junit.Test

class VybeExpansionTests {

    @Test
    fun m3uExporter_formatsValidExtendedM3u8() {
        val track = Track(
            id = 1L, contentUri = "content://1", filePath = "/music/song.flac",
            title = "Midnight", artist = "Vybe", album = "Obsidian", albumId = 1L,
            durationMs = 185_000L, sizeBytes = 10_000L, bitrateKbps = 900,
            sampleRateHz = 48000, format = AudioFormat.FLAC, artworkUri = null,
            folderPath = "/music", dateAddedSec = 1L
        )
        val out = M3uExporter.formatM3u8("Night Mix", listOf(track))
        assertTrue(out.startsWith("#EXTM3U"))
        assertTrue(out.contains("#PLAYLIST:Night Mix"))
        assertTrue(out.contains("#EXTINF:185,Vybe - Midnight"))
        assertTrue(out.contains("/music/song.flac"))
    }

    @Test
    fun automationCurve_interpolatesLinearly() {
        val curve = AutomationCurve(
            name = "Fade Reverb",
            target = AutomationTarget.REVERB_WET,
            points = listOf(AutomationPoint(0f, 0.1f), AutomationPoint(1f, 0.9f))
        )
        assertEquals(0.5f, curve.evaluateAt(0.5f), 0.001f)
        assertEquals(0.1f, curve.evaluateAt(0f), 0.001f)
        assertEquals(0.9f, curve.evaluateAt(1f), 0.001f)
    }

    @Test
    fun builtInSoundLabPresets_allHaveTenEqBands() {
        assertTrue(SoundLabPreset.BUILT_IN.size >= 7)
        SoundLabPreset.BUILT_IN.forEach { preset ->
            assertEquals("Preset ${preset.name} must have 10 bands", 10, preset.eqBandGainsDb.size)
        }
    }
}

package com.vybe.audio

import com.vybe.audio.core.media.DuplicateDetector
import com.vybe.audio.core.media.DspOfflineExporter
import com.vybe.audio.core.model.AudioFormat
import com.vybe.audio.core.model.DspChainState
import com.vybe.audio.core.model.DuplicateCategory
import com.vybe.audio.core.model.Track
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.sin

class VybeMediaManagementTests {

    private fun sampleTrack(id: Long, title: String, artist: String, path: String, format: AudioFormat, dur: Long = 180_000L) = Track(
        id = id, contentUri = "content://media/$id", filePath = path, title = title,
        artist = artist, album = "Test Album", albumId = 1L, durationMs = dur,
        sizeBytes = 4_000_000L, bitrateKbps = 320, sampleRateHz = 48000,
        format = format, artworkUri = null, folderPath = "/music", dateAddedSec = 100L
    )

    @Test
    fun duplicateDetector_separatesExactHashAndSameFilename() {
        val t1 = sampleTrack(1, "Echo", "Artist A", "/a/track.mp3", AudioFormat.MP3)
        val t2 = sampleTrack(2, "Echo", "Artist A", "/b/copy.mp3", AudioFormat.MP3)
        val t3 = sampleTrack(3, "Different", "Artist B", "/c/track.mp3", AudioFormat.FLAC, dur = 240_000L)
        val hashes = mapOf(1L to "abc123", 2L to "abc123", 3L to "zzz999")

        val groups = DuplicateDetector.detectAll(listOf(t1, t2, t3), hashes)
        assertTrue(groups.any { it.category == DuplicateCategory.EXACT_FILE && it.tracks.size == 2 })
        assertTrue(groups.any { it.category == DuplicateCategory.SAME_FILENAME && it.tracks.size == 2 })
    }

    @Test
    fun offlineDspExporter_modifiesAudioAndStaysBounded() {
        val sr = 48000
        val frames = 1024
        val input = ShortArray(frames * 2) { idx ->
            (sin(2.0 * Math.PI * 80.0 * (idx / 2) / sr) * 12000.0).toInt().toShort()
        }
        val dsp = DspChainState(
            eqEnabled = true,
            eqBandGainsDb = listOf(6f, 6f, 3f, 0f, 0f, 0f, 0f, 0f, 2f, 2f),
            bass = DspChainState().bass.copy(enabled = true, boostDb = 6f, intensity = 1f)
        )
        val output = DspOfflineExporter.processPcmChain(input, sr, 2, dsp)
        assertEquals(input.size, output.size)
        val diffCount = input.indices.count { input[it] != output[it] }
        assertTrue("Processed audio must differ from input", diffCount > frames / 2)
    }
}

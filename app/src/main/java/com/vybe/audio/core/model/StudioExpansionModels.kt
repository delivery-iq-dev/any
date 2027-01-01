package com.vybe.audio.core.model

import java.util.UUID

enum class HeadphoneAction(val displayName: String) {
    PLAY_PAUSE("Play / Pause"),
    NEXT("Next Track"),
    PREVIOUS("Previous Track"),
    VOLUME_UP("Volume Up"),
    VOLUME_DOWN("Volume Down"),
    TOGGLE_FAVORITE("Toggle Favorite"),
    NONE("Disabled")
}

data class HeadphoneDeviceProfile(
    val singlePress: HeadphoneAction = HeadphoneAction.PLAY_PAUSE,
    val doublePress: HeadphoneAction = HeadphoneAction.NEXT,
    val triplePress: HeadphoneAction = HeadphoneAction.PREVIOUS,
    val longPress: HeadphoneAction = HeadphoneAction.TOGGLE_FAVORITE,
    val autoPauseOnDisconnect: Boolean = true,
    val autoResumeOnReconnect: Boolean = false
)

data class HeadphoneSettings(
    val wired: HeadphoneDeviceProfile = HeadphoneDeviceProfile(),
    val bluetooth: HeadphoneDeviceProfile = HeadphoneDeviceProfile(autoResumeOnReconnect = true)
)

enum class VisualizerStyle(val displayName: String) {
    SPECTRUM_BARS("Spectrum Bars"),
    CIRCULAR_SPECTRUM("Circular Spectrum"),
    WAVEFORM("Waveform"),
    OSCILLOSCOPE("Oscilloscope"),
    FREQUENCY_ANALYZER("Frequency Analyzer"),
    PARTICLES("Particles"),
    RADIAL_WAVE("Radial Wave"),
    AUDIO_RINGS("Audio Rings"),
    MIRROR_SPECTRUM("Mirror Spectrum"),
    FLUID_WAVE("Fluid Wave"),
    FREQUENCY_TUNNEL("Frequency Tunnel"),
    ARTWORK_REACTIVE("Artwork Reactive")
}

data class VisualizerConfig(
    val style: VisualizerStyle = VisualizerStyle.SPECTRUM_BARS,
    val sensitivity: Float = 1.2f,      // 0.3..3.0
    val smoothness: Float = 0.65f,      // 0.1..0.95
    val barCount: Int = 32,             // 12..48
    val barWidthRatio: Float = 0.68f,   // 0.25..0.95
    val heightScale: Float = 0.85f,     // 0.3..1.2
    val rotationSpeed: Float = 0.25f,   // 0..1.5
    val opacity: Float = 0.92f,         // 0.2..1.0
    val glowEnabled: Boolean = true,
    val reflectionEnabled: Boolean = false,
    val particleDensity: Float = 0.6f,  // 0.1..1.0
    val animationSpeed: Float = 1.0f,   // 0.3..2.0
    val colorHex: Long = 0xFFF5F5F5
)

data class AutomationPoint(
    val timeRatio: Float,  // 0.0..1.0 of track duration
    val value: Float       // normalized 0.0..1.0
)

enum class AutomationTarget(val displayName: String) {
    REVERB_WET("Reverb Mix"),
    SPATIAL_SPEED("8D Orbit Speed"),
    BASS_BOOST("Bass Boost"),
    LOWPASS_FREQ("Low-Pass Filter"),
    DELAY_WET("Delay Mix")
}

data class AutomationCurve(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val target: AutomationTarget,
    val points: List<AutomationPoint>,
    val enabled: Boolean = true
) {
    fun evaluateAt(timeRatio: Float): Float {
        if (points.isEmpty()) return 0f
        val sorted = points.sortedBy { it.timeRatio }
        val t = timeRatio.coerceIn(0f, 1f)
        if (t <= sorted.first().timeRatio) return sorted.first().value
        if (t >= sorted.last().timeRatio) return sorted.last().value
        for (i in 0 until sorted.lastIndex) {
            val a = sorted[i]
            val b = sorted[i + 1]
            if (t in a.timeRatio..b.timeRatio) {
                val span = (b.timeRatio - a.timeRatio).coerceAtLeast(1e-5f)
                val f = (t - a.timeRatio) / span
                return a.value + (b.value - a.value) * f
            }
        }
        return sorted.last().value
    }
}

data class SoundLabPreset(
    val id: String,
    val name: String,
    val description: String,
    val eqBandGainsDb: List<Float>,
    val bassBoostDb: Float = 0f,
    val spatialEnabled: Boolean = false,
    val reverbWet: Float = 0f,
    val isBuiltIn: Boolean = false
) {
    companion object {
        val BUILT_IN: List<SoundLabPreset> = listOf(
            SoundLabPreset("studio_neutral", "Studio Neutral", "Reference flat response", List(10) { 0f }, 0f, false, 0f, true),
            SoundLabPreset("deep_bass", "Deep Bass", "Controlled sub-bass & punch", listOf(6.5f, 5.5f, 3.0f, 0.5f, -0.5f, 0f, 0.5f, 1.0f, 1.5f, 1.0f), 5.5f, false, 0.08f, true),
            SoundLabPreset("vocal_focus", "Vocal Focus", "Forward presence & clarity", listOf(-2f, -1.5f, -0.5f, 1f, 3f, 4f, 2.5f, 1.5f, 0.5f, 0f), 0f, false, 0.14f, true),
            SoundLabPreset("wide_stereo", "Wide Stereo", "Expansive headphone width", listOf(1.5f, 1f, 0f, 0f, 0.5f, 1f, 1.5f, 2f, 2.5f, 2f), 1.5f, true, 0.18f, true),
            SoundLabPreset("warm_sound", "Warm Sound", "Smooth low-mids & relaxed top", listOf(3.5f, 3f, 2f, 1.5f, 0.5f, -0.5f, -1f, -1.5f, -1f, -1.5f), 2.5f, false, 0.15f, true),
            SoundLabPreset("clear_highs", "Clear Highs", "Airy sparkle & detail", listOf(0f, 0f, 0f, 0f, 0.5f, 1.5f, 3f, 4f, 5f, 5.5f), 0f, false, 0.10f, true),
            SoundLabPreset("cinematic", "Cinematic", "Deep hall space & wide low end", listOf(5f, 4f, 2f, 0f, -1f, 0.5f, 2f, 3f, 4f, 3.5f), 4f, true, 0.30f, true)
        )
    }
}

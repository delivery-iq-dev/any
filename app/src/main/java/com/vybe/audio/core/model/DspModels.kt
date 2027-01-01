package com.vybe.audio.core.model

import java.util.UUID

enum class DspModuleType(val displayName: String, val category: String, val description: String) {
    EQUALIZER("10-Band EQ", "Tone", "Graphic equalizer from 31 Hz to 16 kHz"),
    BASS("Bass Engineering", "Tone", "Sub-bass enhancement, saturation & safety limiter"),
    VOCAL("Vocal Studio", "Tone", "Presence, warmth, brightness, compression & de-esser"),
    SPATIAL("Spatial & 8D", "Space", "Headphone-oriented stereo orbit, width & crossfeed"),
    REVERB("Reverb Studio", "Space", "Algorithmic comb/allpass room, hall & plate reverb"),
    DELAY("Delay & Echo", "Space", "Stereo, ping-pong, tape echo & slapback"),
    DYNAMICS("Dynamics", "Dynamics", "Compressor, limiter, expander & noise gate"),
    FILTER_RACK("Filters & Tone", "Effects", "High-pass, low-pass, notch & harmonic exciter"),
    MODULATION("Modulation", "Effects", "Tremolo, vibrato, chorus, flanger, phaser & auto-pan"),
    LOFI_TEXTURE("Lo-Fi & Texture", "Effects", "Saturation, soft clip, bit crusher & tape warmth")
}

enum class SpatialPreset(
    val displayName: String,
    val rotationSpeedHz: Float,
    val orbitDepth: Float,
    val stereoWidth: Float,
    val crossfeed: Float,
    val mode: SpatialMode
) {
    SLOW_ORBIT("Slow Orbit", 0.08f, 0.72f, 1.25f, 0.15f, SpatialMode.CIRCULAR_8D),
    FAST_ORBIT("Fast Orbit", 0.25f, 0.85f, 1.35f, 0.10f, SpatialMode.CIRCULAR_8D),
    WIDE_SPACE("Wide Space", 0.0f, 0.0f, 1.55f, 0.12f, SpatialMode.STATIC_WIDE),
    DEEP_SPACE("Deep Space", 0.04f, 0.45f, 1.45f, 0.22f, SpatialMode.CIRCULAR_8D),
    CINEMATIC_SURROUND("Cinematic Surround", 0.06f, 0.6f, 1.50f, 0.25f, SpatialMode.CIRCULAR_8D),
    GENTLE_ROTATION("Gentle Rotation", 0.05f, 0.35f, 1.15f, 0.20f, SpatialMode.LEFT_RIGHT),
    IMMERSIVE_HEADPHONES("Immersive Headphones", 0.0f, 0.0f, 1.28f, 0.32f, SpatialMode.STATIC_WIDE)
}

enum class SpatialMode(val displayName: String) {
    STATIC_WIDE("Stereo Width"),
    LEFT_RIGHT("Left ↔ Right Sweep"),
    RIGHT_LEFT("Right ↔ Left Sweep"),
    CIRCULAR_8D("8D Circular Orbit")
}

enum class ReverbPreset(
    val displayName: String,
    val roomSize: Float,
    val damping: Float,
    val preDelayMs: Float,
    val wetMix: Float
) {
    ROOM("Room", 0.42f, 0.55f, 12f, 0.20f),
    HALL("Hall", 0.78f, 0.35f, 38f, 0.30f),
    CATHEDRAL("Cathedral", 0.94f, 0.20f, 65f, 0.38f),
    STUDIO("Studio", 0.30f, 0.68f, 8f, 0.16f),
    PLATE("Plate", 0.62f, 0.15f, 18f, 0.25f),
    SPRING("Spring", 0.48f, 0.72f, 25f, 0.22f)
}

enum class DelayMode(val displayName: String) {
    DIGITAL("Digital"),
    STEREO("Stereo"),
    PING_PONG("Ping Pong"),
    TAPE_ECHO("Tape Echo"),
    SLAPBACK("Slapback")
}

data class EqBandConfig(
    val frequencyHz: Int,
    val label: String,
    val gainDb: Float = 0f // -12f .. +12f
)

data class EqPreset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val bandGainsDb: List<Float>, // length 10
    val isBuiltIn: Boolean = false
)

object BuiltInEqPresets {
    val FREQUENCIES = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
    val LABELS = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

    val ALL: List<EqPreset> = listOf(
        EqPreset("flat", "Flat", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f), true),
        EqPreset("bass_boost", "Bass Boost", listOf(5.5f, 4.5f, 3.0f, 1.5f, 0f, 0f, 0f, 0f, 0.5f, 0.5f), true),
        EqPreset("deep_bass", "Deep Bass", listOf(7.0f, 6.0f, 3.5f, 0.5f, -1.0f, -0.5f, 0.5f, 1.0f, 1.5f, 1.0f), true),
        EqPreset("electronic", "Electronic", listOf(4.5f, 4.0f, 1.5f, 0f, -1.5f, 1.0f, 2.5f, 3.5f, 4.0f, 3.0f), true),
        EqPreset("hip_hop", "Hip-Hop", listOf(5.0f, 4.5f, 2.0f, 1.0f, -1.0f, -0.5f, 1.0f, 1.5f, 2.5f, 3.0f), true),
        EqPreset("rock", "Rock", listOf(4.0f, 3.0f, 1.5f, -0.5f, -1.5f, 0.5f, 2.5f, 3.5f, 3.0f, 2.5f), true),
        EqPreset("classical", "Classical", listOf(2.5f, 2.0f, 1.0f, 0.5f, -0.5f, -0.5f, 0.5f, 1.5f, 2.5f, 3.0f), true),
        EqPreset("jazz", "Jazz", listOf(3.0f, 2.0f, 1.0f, 1.5f, -1.0f, -1.0f, 0.5f, 1.5f, 2.5f, 3.0f), true),
        EqPreset("vocal", "Vocal", listOf(-2.0f, -1.5f, -0.5f, 1.0f, 3.0f, 3.5f, 2.5f, 1.5f, 0.5f, -0.5f), true),
        EqPreset("acoustic", "Acoustic", listOf(3.0f, 2.5f, 1.0f, 0.5f, 1.5f, 1.5f, 2.0f, 2.5f, 2.0f, 1.5f), true),
        EqPreset("pop", "Pop", listOf(-1.0f, 1.0f, 3.0f, 3.5f, 2.0f, 0f, -0.5f, 1.0f, 2.0f, 2.5f), true),
        EqPreset("cinematic", "Cinematic", listOf(5.0f, 4.0f, 2.0f, 0f, -1.0f, 0.5f, 2.0f, 3.0f, 4.0f, 3.5f), true),
        EqPreset("treble_boost", "Treble Boost", listOf(0f, 0f, 0f, 0f, 0.5f, 1.5f, 3.0f, 4.5f, 5.5f, 6.0f), true)
    )
}

data class BassSettings(
    val enabled: Boolean = false,
    val boostDb: Float = 0f,         // 0..12
    val subBassAmount: Float = 0f,   // 0..1
    val clarityAmount: Float = 0f,   // 0..1
    val saturation: Float = 0f,      // 0..1
    val dynamicsPunch: Float = 0f,   // 0..1
    val intensity: Float = 1f,       // 0..1
    val limiterEnabled: Boolean = true
)

data class SpatialSettings(
    val enabled: Boolean = false,
    val presetName: String = SpatialPreset.SLOW_ORBIT.displayName,
    val mode: SpatialMode = SpatialMode.CIRCULAR_8D,
    val rotationSpeedHz: Float = 0.08f, // 0..0.6
    val orbitDepth: Float = 0.7f,       // 0..1
    val stereoWidth: Float = 1.25f,     // 0..2
    val crossfeed: Float = 0.15f,       // 0..0.6
    val channelBalance: Float = 0f,     // -1..1
    val spatialDepth: Float = 0.35f     // 0..1
)

data class ReverbSettings(
    val enabled: Boolean = false,
    val preset: ReverbPreset = ReverbPreset.STUDIO,
    val roomSize: Float = 0.4f,      // 0.1..0.98
    val decay: Float = 0.5f,         // 0.1..0.95
    val damping: Float = 0.5f,       // 0.0..1.0
    val preDelayMs: Float = 15f,     // 0..120
    val wetMix: Float = 0.20f        // 0..1
)

data class DelaySettings(
    val enabled: Boolean = false,
    val mode: DelayMode = DelayMode.PING_PONG,
    val delayTimeMs: Float = 320f,   // 20..1000
    val feedback: Float = 0.35f,     // 0..0.85
    val wetMix: Float = 0.22f,       // 0..1
    val tapeTone: Float = 0.5f       // 0..1 lowpass warmth
)

data class VocalSettings(
    val enabled: Boolean = false,
    val clarity: Float = 0.3f,       // 0..1
    val presence: Float = 0.25f,     // 0..1
    val warmth: Float = 0.2f,        // 0..1
    val brightness: Float = 0.2f,    // 0..1
    val compression: Float = 0.25f,  // 0..1
    val deEsser: Float = 0.2f        // 0..1
)

data class DynamicsSettings(
    val enabled: Boolean = false,
    val compressorEnabled: Boolean = true,
    val thresholdDb: Float = -18f,   // -48..0
    val ratio: Float = 3.0f,         // 1..16
    val attackMs: Float = 15f,       // 1..150
    val releaseMs: Float = 120f,     // 10..600
    val makeupGainDb: Float = 2f,    // 0..18
    val limiterCeilingDb: Float = -0.5f, // -12..0
    val noiseGateThresholdDb: Float = -60f, // -80..-20
    val noiseGateEnabled: Boolean = false,
    val expanderAmount: Float = 0f   // 0..1
)

data class FilterRackSettings(
    val enabled: Boolean = false,
    val highPassHz: Float = 20f,     // 20..500
    val lowPassHz: Float = 20000f,   // 1000..20000
    val notchEnabled: Boolean = false,
    val notchFreqHz: Float = 1000f,  // 60..12000
    val exciterAmount: Float = 0f    // 0..1
)

data class ModulationSettings(
    val enabled: Boolean = false,
    val tremoloDepth: Float = 0f,    // 0..1
    val tremoloRateHz: Float = 4f,   // 0.5..16
    val chorusDepth: Float = 0f,     // 0..1
    val flangerDepth: Float = 0f,    // 0..1
    val phaserDepth: Float = 0f,     // 0..1
    val autoPanDepth: Float = 0f,    // 0..1
    val autoPanRateHz: Float = 0.5f  // 0.05..4
)

data class LoFiTextureSettings(
    val enabled: Boolean = false,
    val saturationDrive: Float = 0f, // 0..1
    val softClip: Float = 0f,        // 0..1
    val bitCrushMix: Float = 0f,     // 0..1
    val bitDepth: Int = 16,          // 4..16
    val tapeWarmth: Float = 0f,      // 0..1
    val normalizeGainDb: Float = 0f  // -6..12
)

data class DspChainState(
    val globalBypass: Boolean = false,
    val abCompareOriginal: Boolean = false, // true = audition unprocessed signal
    val moduleOrder: List<DspModuleType> = listOf(
        DspModuleType.FILTER_RACK,
        DspModuleType.EQUALIZER,
        DspModuleType.BASS,
        DspModuleType.VOCAL,
        DspModuleType.LOFI_TEXTURE,
        DspModuleType.MODULATION,
        DspModuleType.DYNAMICS,
        DspModuleType.SPATIAL,
        DspModuleType.DELAY,
        DspModuleType.REVERB
    ),
    val eqEnabled: Boolean = true,
    val eqPresetName: String = "Flat",
    val eqPreampDb: Float = 0f,
    val eqBandGainsDb: List<Float> = List(10) { 0f },
    val bass: BassSettings = BassSettings(),
    val spatial: SpatialSettings = SpatialSettings(),
    val reverb: ReverbSettings = ReverbSettings(),
    val delay: DelaySettings = DelaySettings(),
    val vocal: VocalSettings = VocalSettings(),
    val dynamics: DynamicsSettings = DynamicsSettings(),
    val filters: FilterRackSettings = FilterRackSettings(),
    val modulation: ModulationSettings = ModulationSettings(),
    val lofi: LoFiTextureSettings = LoFiTextureSettings(),
    val outputPeakDb: Float = -60f,
    val inputPeakDb: Float = -60f
) {
    val activeModuleCount: Int
        get() = listOf(
            eqEnabled && eqBandGainsDb.any { it != 0f },
            bass.enabled,
            spatial.enabled,
            reverb.enabled,
            delay.enabled,
            vocal.enabled,
            dynamics.enabled,
            filters.enabled,
            modulation.enabled,
            lofi.enabled
        ).count { it }
}

data class ExtractionJob(
    val id: String = UUID.randomUUID().toString(),
    val sourceUri: String,
    val sourceName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val audioCodecInfo: String,
    val outputFormat: AudioFormat = AudioFormat.M4A,
    val outputBitrateKbps: Int = 256,
    val outputSampleRateHz: Int = 48000,
    val channels: Int = 2,
    val outputFileName: String,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L, // 0 means full duration
    val saveToLibrary: Boolean = true,
    val status: ExtractionStatus = ExtractionStatus.PENDING,
    val progress: Float = 0f,
    val outputPath: String? = null,
    val errorMessage: String? = null
)

enum class ExtractionStatus { PENDING, RUNNING, COMPLETED, CANCELLED, FAILED }

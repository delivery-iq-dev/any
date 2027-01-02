package com.vybe.audio.core.model

enum class VybeThemeMode(val displayName: String, val subtitle: String) {
    OBSIDIAN("Obsidian", "Deep pure black with subtle silver details"),
    GRAPHITE("Graphite", "Charcoal and graphite with soft contrast"),
    TITANIUM("Titanium", "Metallic silver accents on dark titanium"),
    MIDNIGHT("Midnight", "Ultra-dark cinematic monochrome"),
    DYNAMIC_ARTWORK("Dynamic Artwork", "Coordinated ambient tint from album art"),
    CUSTOM("Custom", "User-defined surface, text, and accent")
}

enum class ArtworkBackgroundMode(val displayName: String) {
    PURE_MONOCHROME("Pure Monochrome"),
    ARTWORK_AMBIENT("Artwork Ambient"),
    CINEMATIC_DYNAMIC("Cinematic Dynamic"),
    MINIMAL_STATIC("Minimal Static")
}

enum class AnimationIntensity(val displayName: String, val durationScale: Float) {
    FULL("Full Motion", 1f),
    BALANCED("Balanced", 0.7f),
    REDUCED("Reduced Motion", 0.15f)
}

enum class AudioFormat(val extension: String, val mimeType: String, val lossy: Boolean) {
    MP3("mp3", "audio/mpeg", true),
    FLAC("flac", "audio/flac", false),
    WAV("wav", "audio/wav", false),
    AAC("aac", "audio/aac", true),
    M4A("m4a", "audio/mp4", true),
    OGG("ogg", "audio/ogg", true),
    OPUS("opus", "audio/opus", true),
    AIFF("aiff", "audio/aiff", false),
    ALAC("m4a", "audio/alac", false),
    UNKNOWN("", "audio/*", true);

    companion object {
        fun fromMimeOrPath(mime: String?, path: String?): AudioFormat {
            val ext = path?.substringAfterLast('.', "")?.lowercase().orEmpty()
            return when {
                ext == "flac" || mime?.contains("flac", true) == true -> FLAC
                ext == "wav" || mime?.contains("wav", true) == true -> WAV
                ext == "opus" || mime?.contains("opus", true) == true -> OPUS
                ext == "ogg" || mime?.contains("ogg", true) == true -> OGG
                ext == "aac" || mime?.contains("aac", true) == true -> AAC
                ext == "aiff" || ext == "aif" -> AIFF
                mime?.contains("alac", true) == true -> ALAC
                ext == "m4a" || mime?.contains("mp4", true) == true -> M4A
                ext == "mp3" || mime?.contains("mpeg", true) == true -> MP3
                else -> UNKNOWN
            }
        }
    }
}

data class Track(
    val id: Long,
    val contentUri: String,
    val filePath: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val sizeBytes: Long,
    val bitrateKbps: Int,
    val sampleRateHz: Int,
    val format: AudioFormat,
    val artworkUri: String?,
    val folderPath: String,
    val dateAddedSec: Long,
    val playCount: Int = 0,
    val lastPlayedMs: Long = 0L,
    val isFavorite: Boolean = false,
    val isHidden: Boolean = false,
    val trackNumber: Int = 0,
    val year: Int = 0,
    val genre: String = "",
    val sourceType: String = "LOCAL" // LOCAL, EXTRACTED, CONVERTED, STREAM
) {
    val technicalLabel: String
        get() = buildString {
            append(if (format == AudioFormat.UNKNOWN) "AUDIO" else format.name)
            if (sampleRateHz > 0) append(" · ${"%.1f".format(sampleRateHz / 1000.0)} kHz")
            if (bitrateKbps > 0) append(" · ${bitrateKbps} kbps")
        }
}

data class Album(
    val id: Long,
    val title: String,
    val artist: String,
    val artworkUri: String?,
    val trackCount: Int,
    val year: Int
)

data class Artist(
    val name: String,
    val albumCount: Int,
    val trackCount: Int,
    val sampleArtworkUri: String?
)

data class Playlist(
    val id: Long,
    val name: String,
    val description: String,
    val artworkUri: String?,
    val isSmart: Boolean,
    val smartRule: SmartRuleType? = null,
    val trackCount: Int = 0,
    val createdAtMs: Long = System.currentTimeMillis()
)

enum class SmartRuleType(val displayName: String) {
    FAVORITES("Favorites"),
    RECENTLY_ADDED("Recently Added"),
    RECENTLY_PLAYED("Recently Played"),
    MOST_PLAYED("Most Played"),
    RECENTLY_EXTRACTED("Recently Extracted"),
    LOSSLESS("Lossless Audio"),
    HIGH_BITRATE("High Bitrate (320k+)")
}

data class LyricLine(
    val timestampMs: Long?,
    val text: String
)

enum class LyricsStatus {
    AVAILABLE_SYNCED,
    AVAILABLE_PLAIN,
    UNAVAILABLE,
    FAILED
}

data class LyricsPayload(
    val status: LyricsStatus,
    val lines: List<LyricLine> = emptyList(),
    val source: String = "",
    val message: String? = null
)

data class ScanProgress(
    val isScanning: Boolean = false,
    val scannedCount: Int = 0,
    val totalCount: Int = 0,
    val addedCount: Int = 0,
    val removedCount: Int = 0,
    val duplicateCount: Int = 0,
    val currentFile: String = "",
    val error: String? = null
)

data class CustomThemeConfig(
    val backgroundHex: Long = 0xFF050505,
    val surfaceHex: Long = 0xFF191919,
    val textHex: Long = 0xFFF5F5F5,
    val accentHex: Long = 0xFFC7C7C7,
    val visualIntensity: Float = 1.0f
)

data class HomeSectionVisibility(
    val showRecentlyPlayed: Boolean = true,
    val showContinueListening: Boolean = true,
    val showFeaturedAlbums: Boolean = true,
    val showPlaylists: Boolean = true,
    val showRecentlyAdded: Boolean = true,
    val showPopularArtists: Boolean = true,
    val showDiscovery: Boolean = true
)

data class UserPreferences(
    val themeMode: VybeThemeMode = VybeThemeMode.OBSIDIAN,
    val artworkBackgroundMode: ArtworkBackgroundMode = ArtworkBackgroundMode.PURE_MONOCHROME,
    val animationIntensity: AnimationIntensity = AnimationIntensity.BALANCED,
    val customTheme: CustomThemeConfig = CustomThemeConfig(),
    val gaplessPlayback: Boolean = true,
    val keepPlayingOnSwipe: Boolean = true,
    val resumePlaybackOnStart: Boolean = true,
    val crossfadeSeconds: Int = 0,
    val defaultSleepTimerMinutes: Int = 0,
    val normalizeAudio: Boolean = false,
    val defaultEqPreset: String = "Flat",
    val autoScanOnLaunch: Boolean = true,
    val lastTrackId: Long = -1L,
    val lastPositionMs: Long = 0L,
    val homeVisibility: HomeSectionVisibility = HomeSectionVisibility()
)

sealed interface AppError {
    val userMessage: String
    data class PermissionDenied(override val userMessage: String) : AppError
    data class MissingFile(override val userMessage: String) : AppError
    data class UnsupportedFormat(override val userMessage: String) : AppError
    data class ExtractionFailed(override val userMessage: String) : AppError
    data class PlaybackFailed(override val userMessage: String) : AppError
    data class StorageInsufficient(override val userMessage: String) : AppError
    data class Generic(override val userMessage: String) : AppError
}

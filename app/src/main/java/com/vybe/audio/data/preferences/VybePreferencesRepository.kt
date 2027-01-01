package com.vybe.audio.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.vybe.audio.core.model.*
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.vybeDataStore: DataStore<Preferences> by preferencesDataStore(name = "vybe_settings")

@Singleton
class VybePreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ARTWORK_BG_MODE = stringPreferencesKey("artwork_bg_mode")
        val ANIMATION_INTENSITY = stringPreferencesKey("animation_intensity")
        val CUSTOM_BG = longPreferencesKey("custom_bg")
        val CUSTOM_SURFACE = longPreferencesKey("custom_surface")
        val CUSTOM_TEXT = longPreferencesKey("custom_text")
        val CUSTOM_ACCENT = longPreferencesKey("custom_accent")
        val CUSTOM_INTENSITY = floatPreferencesKey("custom_intensity")
        val GAPLESS = booleanPreferencesKey("gapless")
        val RESUME = booleanPreferencesKey("resume")
        val CROSSFADE = intPreferencesKey("crossfade")
        val SLEEP_TIMER = intPreferencesKey("sleep_timer")
        val NORMALIZE = booleanPreferencesKey("normalize")
        val DEFAULT_EQ = stringPreferencesKey("default_eq")
        val AUTO_SCAN = booleanPreferencesKey("auto_scan")
        val LAST_TRACK_ID = longPreferencesKey("last_track_id")
        val LAST_POS_MS = longPreferencesKey("last_pos_ms")
    }

    val preferences: Flow<UserPreferences> = context.vybeDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { p ->
            UserPreferences(
                themeMode = p[Keys.THEME_MODE]?.let { runCatching { VybeThemeMode.valueOf(it) }.getOrNull() }
                    ?: VybeThemeMode.OBSIDIAN,
                artworkBackgroundMode = p[Keys.ARTWORK_BG_MODE]?.let {
                    runCatching { ArtworkBackgroundMode.valueOf(it) }.getOrNull()
                } ?: ArtworkBackgroundMode.PURE_MONOCHROME,
                animationIntensity = p[Keys.ANIMATION_INTENSITY]?.let {
                    runCatching { AnimationIntensity.valueOf(it) }.getOrNull()
                } ?: AnimationIntensity.BALANCED,
                customTheme = CustomThemeConfig(
                    backgroundHex = p[Keys.CUSTOM_BG] ?: 0xFF050505,
                    surfaceHex = p[Keys.CUSTOM_SURFACE] ?: 0xFF191919,
                    textHex = p[Keys.CUSTOM_TEXT] ?: 0xFFF5F5F5,
                    accentHex = p[Keys.CUSTOM_ACCENT] ?: 0xFFC7C7C7,
                    visualIntensity = p[Keys.CUSTOM_INTENSITY] ?: 1.0f
                ),
                gaplessPlayback = p[Keys.GAPLESS] ?: true,
                resumePlaybackOnStart = p[Keys.RESUME] ?: true,
                crossfadeSeconds = p[Keys.CROSSFADE] ?: 0,
                defaultSleepTimerMinutes = p[Keys.SLEEP_TIMER] ?: 0,
                normalizeAudio = p[Keys.NORMALIZE] ?: false,
                defaultEqPreset = p[Keys.DEFAULT_EQ] ?: "Flat",
                autoScanOnLaunch = p[Keys.AUTO_SCAN] ?: true,
                lastTrackId = p[Keys.LAST_TRACK_ID] ?: -1L,
                lastPositionMs = p[Keys.LAST_POS_MS] ?: 0L
            )
        }

    suspend fun setThemeMode(mode: VybeThemeMode) {
        context.vybeDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setArtworkBackgroundMode(mode: ArtworkBackgroundMode) {
        context.vybeDataStore.edit { it[Keys.ARTWORK_BG_MODE] = mode.name }
    }

    suspend fun setAnimationIntensity(intensity: AnimationIntensity) {
        context.vybeDataStore.edit { it[Keys.ANIMATION_INTENSITY] = intensity.name }
    }

    suspend fun setCustomTheme(config: CustomThemeConfig) {
        context.vybeDataStore.edit {
            it[Keys.CUSTOM_BG] = config.backgroundHex
            it[Keys.CUSTOM_SURFACE] = config.surfaceHex
            it[Keys.CUSTOM_TEXT] = config.textHex
            it[Keys.CUSTOM_ACCENT] = config.accentHex
            it[Keys.CUSTOM_INTENSITY] = config.visualIntensity
        }
    }

    suspend fun setGapless(enabled: Boolean) {
        context.vybeDataStore.edit { it[Keys.GAPLESS] = enabled }
    }

    suspend fun setNormalize(enabled: Boolean) {
        context.vybeDataStore.edit { it[Keys.NORMALIZE] = enabled }
    }

    suspend fun setAutoScan(enabled: Boolean) {
        context.vybeDataStore.edit { it[Keys.AUTO_SCAN] = enabled }
    }

    suspend fun setCrossfade(seconds: Int) {
        context.vybeDataStore.edit { it[Keys.CROSSFADE] = seconds.coerceIn(0, 12) }
    }

    suspend fun savePlaybackAnchor(trackId: Long, positionMs: Long) {
        context.vybeDataStore.edit {
            it[Keys.LAST_TRACK_ID] = trackId
            it[Keys.LAST_POS_MS] = positionMs
        }
    }
}

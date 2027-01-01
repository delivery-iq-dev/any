package com.vybe.audio.core.media

import com.vybe.audio.core.model.LyricLine
import com.vybe.audio.core.model.LyricsPayload
import com.vybe.audio.core.model.LyricsStatus

object LyricsParser {
    private val LRC_REGEX = Regex("^\\[(\\d{2}):(\\d{2})(?:\\.(\\d{2,3}))?](.*)$")

    fun parse(raw: String?, source: String = "Local Cache"): LyricsPayload {
        if (raw.isNullOrBlank()) {
            return LyricsPayload(
                status = LyricsStatus.UNAVAILABLE,
                message = "No lyrics available for this track yet."
            )
        }
        val lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val parsed = mutableListOf<LyricLine>()
        var hasTimestamp = false

        for (line in lines) {
            val match = LRC_REGEX.find(line)
            if (match != null) {
                hasTimestamp = true
                val mins = match.groupValues[1].toLong()
                val secs = match.groupValues[2].toLong()
                val fracStr = match.groupValues[3]
                val ms = when (fracStr.length) {
                    2 -> fracStr.toLong() * 10
                    3 -> fracStr.toLong()
                    else -> 0L
                }
                val text = match.groupValues[4].trim()
                if (text.isNotEmpty()) {
                    parsed.add(LyricLine(mins * 60_000L + secs * 1000L + ms, text))
                }
            } else if (!line.startsWith("[")) {
                parsed.add(LyricLine(null, line))
            }
        }

        return if (parsed.isEmpty()) {
            LyricsPayload(LyricsStatus.UNAVAILABLE, message = "Lyrics file contained no readable lines.")
        } else {
            LyricsPayload(
                status = if (hasTimestamp) LyricsStatus.AVAILABLE_SYNCED else LyricsStatus.AVAILABLE_PLAIN,
                lines = if (hasTimestamp) parsed.sortedBy { it.timestampMs ?: Long.MAX_VALUE } else parsed,
                source = source
            )
        }
    }
}

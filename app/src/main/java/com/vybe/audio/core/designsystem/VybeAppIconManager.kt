package com.vybe.audio.core.designsystem

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

enum class VybeAppIcon(val displayName: String, val aliasClass: String) {
    CLASSIC("Obsidian V", "com.vybe.audio.VybeIconClassic"),
    MINIMAL("Minimal Ring", "com.vybe.audio.VybeIconMinimal"),
    WAVEFORM("Black Waveform", "com.vybe.audio.VybeIconWaveform"),
    TITANIUM("Titanium Hex", "com.vybe.audio.VybeIconTitanium"),
    PULSE("Echo Pulse", "com.vybe.audio.VybeIconPulse"),
    MONOLITH("Monolith Bars", "com.vybe.audio.VybeIconMonolith"),
    VINYL("Studio Vinyl", "com.vybe.audio.VybeIconVinyl"),
    PRISM("Split Prism", "com.vybe.audio.VybeIconPrism")
}

object VybeAppIconManager {
    fun getActiveIcon(context: Context): VybeAppIcon {
        val pm = context.packageManager
        return VybeAppIcon.entries.firstOrNull { icon ->
            val state = pm.getComponentEnabledSetting(ComponentName(context, icon.aliasClass))
            state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && icon == VybeAppIcon.CLASSIC)
        } ?: VybeAppIcon.CLASSIC
    }

    fun setActiveIcon(context: Context, selected: VybeAppIcon) {
        val pm = context.packageManager
        VybeAppIcon.entries.forEach { icon ->
            val newState = if (icon == selected) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            pm.setComponentEnabledSetting(
                ComponentName(context, icon.aliasClass),
                newState,
                PackageManager.DONT_KILL_APP
            )
        }
    }
}

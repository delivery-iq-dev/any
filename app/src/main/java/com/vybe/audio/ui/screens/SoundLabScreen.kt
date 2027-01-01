package com.vybe.audio.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.vybe.audio.core.designsystem.*
import com.vybe.audio.core.model.*
import com.vybe.audio.ui.VybeViewModel

@Composable
fun SoundLabScreen(viewModel: VybeViewModel) {
    val colors = VybeThemeAccess.colors
    val context = LocalContext.current
    val dsp by viewModel.dspState.collectAsState()
    val lastExported by viewModel.lastExportedPath.collectAsState()
    val customPresets by viewModel.customEqPresets.collectAsState()
    var activeModule by remember { mutableStateOf<DspModuleType?>(null) }
    var presetNameInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = activeModule?.displayName ?: "Sound Lab",
                        style = MaterialTheme.typography.headlineLarge,
                        color = colors.textPrimary
                    )
                    Text(
                        text = activeModule?.description ?: "Real-time PCM Audio Processing Studio",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textTertiary
                    )
                }
                if (activeModule != null) {
                    IconButton(onClick = { activeModule = null }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to overview", tint = colors.accent)
                    }
                }
            }
        }

        // Master Bypass + A/B Comparison + Peak Metering
        item {
            VybeSurfaceCard(elevated = true) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    VybePillButton(
                        label = if (dsp.globalBypass) "Bypassed" else "Active",
                        active = !dsp.globalBypass,
                        onClick = { viewModel.updateDsp { it.copy(globalBypass = !it.globalBypass) } },
                        modifier = Modifier.weight(1f)
                    )
                    VybePillButton(
                        label = if (dsp.abCompareOriginal) "A · Original" else "B · Processed",
                        active = !dsp.abCompareOriginal,
                        onClick = { viewModel.updateDsp { it.copy(abCompareOriginal = !it.abCompareOriginal) } },
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    VybePeakMeter("INPUT", dsp.inputPeakDb, Modifier.weight(1f))
                    VybePeakMeter("OUTPUT", dsp.outputPeakDb, Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    VybePillButton(
                        label = "Export Processed",
                        active = true,
                        onClick = { viewModel.exportProcessedCurrentTrack() },
                        modifier = Modifier.weight(1f)
                    )
                    if (lastExported != null) {
                        VybePillButton(
                            label = "Share WAV",
                            active = false,
                            onClick = { viewModel.shareFileByPath(context, lastExported!!, "audio/wav") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

            }
        }


        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SoundLabPreset.BUILT_IN, key = { it.id }) { preset ->
                    VybePillButton(
                        label = preset.name,
                        active = dsp.eqPresetName == preset.name,
                        onClick = { viewModel.applySoundLabPreset(preset) }
                    )
                }
            }
        }

        if (activeModule == null) {
            // Studio Overview: Module cards with progressive disclosure
            items(dsp.moduleOrder.indices.toList()) { idx ->
                val module = dsp.moduleOrder[idx]
                val isEnabled = isModuleEnabled(dsp, module)
                VybeSurfaceCard(onClick = { activeModule = module }) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(module.category.uppercase(), style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
                            Text(module.displayName, style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                            Text(module.description, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                        }
                        IconButton(onClick = { if (idx > 0) viewModel.moveDspModule(idx, idx - 1) }) {
                            Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Move up", tint = colors.textTertiary)
                        }
                        Switch(
                            checked = isEnabled,
                            onCheckedChange = { checked -> viewModel.updateDsp { toggleModule(it, module, checked) } }
                        )
                    }
                }
            }
        } else {
            // Dedicated Effect Workspace
            item {
                when (activeModule) {
                    DspModuleType.EQUALIZER -> {
                        VybeSurfaceCard {
                            Text("PRESETS", style = MaterialTheme.typography.labelLarge, color = colors.textTertiary)
                            Spacer(Modifier.height(8.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(BuiltInEqPresets.ALL + customPresets, key = { it.id }) { preset ->
                                    VybePillButton(
                                        label = preset.name,
                                        active = dsp.eqPresetName == preset.name,
                                        onClick = { viewModel.applyEqPreset(preset) }
                                    )
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            VybePrecisionSlider(
                                label = "Preamp",
                                value = dsp.eqPreampDb,
                                valueRange = -12f..12f,
                                onValueChange = { v -> viewModel.updateDsp { it.copy(eqPreampDb = v) } },
                                valueText = "${"%.1f".format(dsp.eqPreampDb)} dB"
                            )
                            Spacer(Modifier.height(8.dp))
                            BuiltInEqPresets.LABELS.forEachIndexed { idx, label ->
                                val g = dsp.eqBandGainsDb.getOrElse(idx) { 0f }
                                VybePrecisionSlider(
                                    label = "$label Hz",
                                    value = g,
                                    valueRange = -12f..12f,
                                    onValueChange = { v ->
                                        viewModel.updateDsp { s ->
                                            val next = s.eqBandGainsDb.toMutableList()
                                            next[idx] = v
                                            s.copy(eqEnabled = true, eqPresetName = "Custom", eqBandGainsDb = next)
                                        }
                                    },
                                    valueText = "${"%.1f".format(g)} dB"
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = presetNameInput,
                                    onValueChange = { presetNameInput = it },
                                    modifier = Modifier.weight(1f),
                                    placeholder = { Text("Preset name") },
                                    singleLine = true
                                )
                                Button(onClick = {
                                    viewModel.saveCustomEqPreset(presetNameInput)
                                    presetNameInput = ""
                                }) { Text("Save") }
                                TextButton(onClick = { viewModel.applyEqPreset(BuiltInEqPresets.ALL.first()) }) { Text("Reset") }
                            }
                        }
                    }
                    DspModuleType.BASS -> {
                        val b = dsp.bass
                        VybeSurfaceCard {
                            VybePrecisionSlider("Bass Boost", b.boostDb, 0f..12f, { v -> viewModel.updateDsp { it.copy(bass = it.bass.copy(enabled = true, boostDb = v)) } }, "+${"%.1f".format(b.boostDb)} dB")
                            VybePrecisionSlider("Sub-Bass (48 Hz)", b.subBassAmount, 0f..1f, { v -> viewModel.updateDsp { it.copy(bass = it.bass.copy(enabled = true, subBassAmount = v)) } }, "${(b.subBassAmount * 100).toInt()}%")
                            VybePrecisionSlider("Bass Clarity", b.clarityAmount, 0f..1f, { v -> viewModel.updateDsp { it.copy(bass = it.bass.copy(enabled = true, clarityAmount = v)) } }, "${(b.clarityAmount * 100).toInt()}%")
                            VybePrecisionSlider("Saturation", b.saturation, 0f..1f, { v -> viewModel.updateDsp { it.copy(bass = it.bass.copy(enabled = true, saturation = v)) } }, "${(b.saturation * 100).toInt()}%")
                            VybePrecisionSlider("Intensity", b.intensity, 0f..1f, { v -> viewModel.updateDsp { it.copy(bass = it.bass.copy(intensity = v)) } }, "${(b.intensity * 100).toInt()}%")
                        }
                    }
                    DspModuleType.SPATIAL -> {
                        val sp = dsp.spatial
                        VybeSurfaceCard {
                            Text(
                                "Note: 8D effects use stereo panning, M/S width, and crossfeed processing best experienced with headphones. They are not true object-based 3D audio.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textTertiary
                            )
                            Spacer(Modifier.height(10.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(SpatialPreset.entries) { p ->
                                    VybePillButton(p.displayName, sp.presetName == p.displayName, {
                                        viewModel.updateDsp {
                                            it.copy(spatial = sp.copy(
                                                enabled = true, presetName = p.displayName, mode = p.mode,
                                                rotationSpeedHz = p.rotationSpeedHz, orbitDepth = p.orbitDepth,
                                                stereoWidth = p.stereoWidth, crossfeed = p.crossfeed
                                            ))
                                        }
                                    })
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            VybePrecisionSlider("Rotation Speed", sp.rotationSpeedHz, 0f..0.6f, { v -> viewModel.updateDsp { it.copy(spatial = sp.copy(enabled = true, rotationSpeedHz = v)) } }, "${"%.2f".format(sp.rotationSpeedHz)} Hz")
                            VybePrecisionSlider("Orbit Depth", sp.orbitDepth, 0f..1f, { v -> viewModel.updateDsp { it.copy(spatial = sp.copy(enabled = true, orbitDepth = v)) } }, "${(sp.orbitDepth * 100).toInt()}%")
                            VybePrecisionSlider("Stereo Width", sp.stereoWidth, 0f..2f, { v -> viewModel.updateDsp { it.copy(spatial = sp.copy(enabled = true, stereoWidth = v)) } }, "${(sp.stereoWidth * 100).toInt()}%")
                            VybePrecisionSlider("Crossfeed", sp.crossfeed, 0f..0.6f, { v -> viewModel.updateDsp { it.copy(spatial = sp.copy(enabled = true, crossfeed = v)) } }, "${(sp.crossfeed * 100).toInt()}%")
                            VybePrecisionSlider("Balance", sp.channelBalance, -1f..1f, { v -> viewModel.updateDsp { it.copy(spatial = sp.copy(channelBalance = v)) } }, "${"%.2f".format(sp.channelBalance)}")
                        }
                    }
                    DspModuleType.REVERB -> {
                        val r = dsp.reverb
                        VybeSurfaceCard {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(ReverbPreset.entries) { p ->
                                    VybePillButton(p.displayName, r.preset == p, {
                                        viewModel.updateDsp {
                                            it.copy(reverb = r.copy(enabled = true, preset = p, roomSize = p.roomSize, damping = p.damping, preDelayMs = p.preDelayMs, wetMix = p.wetMix))
                                        }
                                    })
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            VybePrecisionSlider("Room Size", r.roomSize, 0.1f..0.98f, { v -> viewModel.updateDsp { it.copy(reverb = r.copy(enabled = true, roomSize = v)) } }, "${(r.roomSize * 100).toInt()}%")
                            VybePrecisionSlider("Decay", r.decay, 0.1f..0.95f, { v -> viewModel.updateDsp { it.copy(reverb = r.copy(enabled = true, decay = v)) } }, "${(r.decay * 100).toInt()}%")
                            VybePrecisionSlider("Pre-Delay", r.preDelayMs, 0f..120f, { v -> viewModel.updateDsp { it.copy(reverb = r.copy(enabled = true, preDelayMs = v)) } }, "${r.preDelayMs.toInt()} ms")
                            VybePrecisionSlider("Wet Mix", r.wetMix, 0f..1f, { v -> viewModel.updateDsp { it.copy(reverb = r.copy(enabled = true, wetMix = v)) } }, "${(r.wetMix * 100).toInt()}%")
                        }
                    }
                    DspModuleType.DELAY -> {
                        val d = dsp.delay
                        VybeSurfaceCard {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(DelayMode.entries) { m ->
                                    VybePillButton(m.displayName, d.mode == m, {
                                        viewModel.updateDsp { it.copy(delay = d.copy(enabled = true, mode = m)) }
                                    })
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            VybePrecisionSlider("Delay Time", d.delayTimeMs, 20f..1000f, { v -> viewModel.updateDsp { it.copy(delay = d.copy(enabled = true, delayTimeMs = v)) } }, "${d.delayTimeMs.toInt()} ms")
                            VybePrecisionSlider("Feedback", d.feedback, 0f..0.85f, { v -> viewModel.updateDsp { it.copy(delay = d.copy(enabled = true, feedback = v)) } }, "${(d.feedback * 100).toInt()}%")
                            VybePrecisionSlider("Wet Mix", d.wetMix, 0f..1f, { v -> viewModel.updateDsp { it.copy(delay = d.copy(enabled = true, wetMix = v)) } }, "${(d.wetMix * 100).toInt()}%")
                        }
                    }
                    DspModuleType.VOCAL -> {
                        val v = dsp.vocal
                        VybeSurfaceCard {
                            VybePrecisionSlider("Clarity", v.clarity, 0f..1f, { x -> viewModel.updateDsp { it.copy(vocal = v.copy(enabled = true, clarity = x)) } }, "${(v.clarity * 100).toInt()}%")
                            VybePrecisionSlider("Presence", v.presence, 0f..1f, { x -> viewModel.updateDsp { it.copy(vocal = v.copy(enabled = true, presence = x)) } }, "${(v.presence * 100).toInt()}%")
                            VybePrecisionSlider("Warmth", v.warmth, 0f..1f, { x -> viewModel.updateDsp { it.copy(vocal = v.copy(enabled = true, warmth = x)) } }, "${(v.warmth * 100).toInt()}%")
                            VybePrecisionSlider("Brightness", v.brightness, 0f..1f, { x -> viewModel.updateDsp { it.copy(vocal = v.copy(enabled = true, brightness = x)) } }, "${(v.brightness * 100).toInt()}%")
                            VybePrecisionSlider("Compression", v.compression, 0f..1f, { x -> viewModel.updateDsp { it.copy(vocal = v.copy(enabled = true, compression = x)) } }, "${(v.compression * 100).toInt()}%")
                            VybePrecisionSlider("De-Esser", v.deEsser, 0f..1f, { x -> viewModel.updateDsp { it.copy(vocal = v.copy(enabled = true, deEsser = x)) } }, "${(v.deEsser * 100).toInt()}%")
                        }
                    }
                    DspModuleType.DYNAMICS -> {
                        val d = dsp.dynamics
                        VybeSurfaceCard {
                            VybePrecisionSlider("Threshold", d.thresholdDb, -48f..0f, { x -> viewModel.updateDsp { it.copy(dynamics = d.copy(enabled = true, thresholdDb = x)) } }, "${"%.1f".format(d.thresholdDb)} dB")
                            VybePrecisionSlider("Ratio", d.ratio, 1f..16f, { x -> viewModel.updateDsp { it.copy(dynamics = d.copy(enabled = true, ratio = x)) } }, "${"%.1f".format(d.ratio)}:1")
                            VybePrecisionSlider("Attack", d.attackMs, 1f..150f, { x -> viewModel.updateDsp { it.copy(dynamics = d.copy(enabled = true, attackMs = x)) } }, "${d.attackMs.toInt()} ms")
                            VybePrecisionSlider("Release", d.releaseMs, 10f..600f, { x -> viewModel.updateDsp { it.copy(dynamics = d.copy(enabled = true, releaseMs = x)) } }, "${d.releaseMs.toInt()} ms")
                            VybePrecisionSlider("Makeup Gain", d.makeupGainDb, 0f..18f, { x -> viewModel.updateDsp { it.copy(dynamics = d.copy(enabled = true, makeupGainDb = x)) } }, "+${"%.1f".format(d.makeupGainDb)} dB")
                            VybePrecisionSlider("Limiter Ceiling", d.limiterCeilingDb, -12f..0f, { x -> viewModel.updateDsp { it.copy(dynamics = d.copy(enabled = true, limiterCeilingDb = x)) } }, "${"%.1f".format(d.limiterCeilingDb)} dB")
                        }
                    }
                    DspModuleType.FILTER_RACK -> {
                        val f = dsp.filters
                        VybeSurfaceCard {
                            VybePrecisionSlider("High-Pass", f.highPassHz, 20f..500f, { x -> viewModel.updateDsp { it.copy(filters = f.copy(enabled = true, highPassHz = x)) } }, "${f.highPassHz.toInt()} Hz")
                            VybePrecisionSlider("Low-Pass", f.lowPassHz, 1000f..20000f, { x -> viewModel.updateDsp { it.copy(filters = f.copy(enabled = true, lowPassHz = x)) } }, "${f.lowPassHz.toInt()} Hz")
                            VybePrecisionSlider("Harmonic Exciter", f.exciterAmount, 0f..1f, { x -> viewModel.updateDsp { it.copy(filters = f.copy(enabled = true, exciterAmount = x)) } }, "${(f.exciterAmount * 100).toInt()}%")
                        }
                    }
                    DspModuleType.MODULATION -> {
                        val m = dsp.modulation
                        VybeSurfaceCard {
                            VybePrecisionSlider("Tremolo Depth", m.tremoloDepth, 0f..1f, { x -> viewModel.updateDsp { it.copy(modulation = m.copy(enabled = true, tremoloDepth = x)) } }, "${(m.tremoloDepth * 100).toInt()}%")
                            VybePrecisionSlider("Chorus Depth", m.chorusDepth, 0f..1f, { x -> viewModel.updateDsp { it.copy(modulation = m.copy(enabled = true, chorusDepth = x)) } }, "${(m.chorusDepth * 100).toInt()}%")
                            VybePrecisionSlider("Flanger Depth", m.flangerDepth, 0f..1f, { x -> viewModel.updateDsp { it.copy(modulation = m.copy(enabled = true, flangerDepth = x)) } }, "${(m.flangerDepth * 100).toInt()}%")
                            VybePrecisionSlider("Auto-Pan Depth", m.autoPanDepth, 0f..1f, { x -> viewModel.updateDsp { it.copy(modulation = m.copy(enabled = true, autoPanDepth = x)) } }, "${(m.autoPanDepth * 100).toInt()}%")
                        }
                    }
                    DspModuleType.LOFI_TEXTURE -> {
                        val l = dsp.lofi
                        VybeSurfaceCard {
                            VybePrecisionSlider("Saturation", l.saturationDrive, 0f..1f, { x -> viewModel.updateDsp { it.copy(lofi = l.copy(enabled = true, saturationDrive = x)) } }, "${(l.saturationDrive * 100).toInt()}%")
                            VybePrecisionSlider("Soft Clip", l.softClip, 0f..1f, { x -> viewModel.updateDsp { it.copy(lofi = l.copy(enabled = true, softClip = x)) } }, "${(l.softClip * 100).toInt()}%")
                            VybePrecisionSlider("Bit Crush Mix", l.bitCrushMix, 0f..1f, { x -> viewModel.updateDsp { it.copy(lofi = l.copy(enabled = true, bitCrushMix = x)) } }, "${(l.bitCrushMix * 100).toInt()}%")
                            VybePrecisionSlider("Bit Depth", l.bitDepth.toFloat(), 4f..16f, { x -> viewModel.updateDsp { it.copy(lofi = l.copy(enabled = true, bitDepth = x.toInt())) } }, "${l.bitDepth} bit")
                            VybePrecisionSlider("Normalize Gain", l.normalizeGainDb, -6f..12f, { x -> viewModel.updateDsp { it.copy(lofi = l.copy(enabled = true, normalizeGainDb = x)) } }, "${"%.1f".format(l.normalizeGainDb)} dB")
                        }
                    }
                    null -> Unit
                }
            }
        }

        item { Spacer(Modifier.height(80.dp)) }
    }
}

private fun isModuleEnabled(s: DspChainState, m: DspModuleType): Boolean = when (m) {
    DspModuleType.EQUALIZER -> s.eqEnabled
    DspModuleType.BASS -> s.bass.enabled
    DspModuleType.VOCAL -> s.vocal.enabled
    DspModuleType.SPATIAL -> s.spatial.enabled
    DspModuleType.REVERB -> s.reverb.enabled
    DspModuleType.DELAY -> s.delay.enabled
    DspModuleType.DYNAMICS -> s.dynamics.enabled
    DspModuleType.FILTER_RACK -> s.filters.enabled
    DspModuleType.MODULATION -> s.modulation.enabled
    DspModuleType.LOFI_TEXTURE -> s.lofi.enabled
}

private fun toggleModule(s: DspChainState, m: DspModuleType, enabled: Boolean): DspChainState = when (m) {
    DspModuleType.EQUALIZER -> s.copy(eqEnabled = enabled)
    DspModuleType.BASS -> s.copy(bass = s.bass.copy(enabled = enabled))
    DspModuleType.VOCAL -> s.copy(vocal = s.vocal.copy(enabled = enabled))
    DspModuleType.SPATIAL -> s.copy(spatial = s.spatial.copy(enabled = enabled))
    DspModuleType.REVERB -> s.copy(reverb = s.reverb.copy(enabled = enabled))
    DspModuleType.DELAY -> s.copy(delay = s.delay.copy(enabled = enabled))
    DspModuleType.DYNAMICS -> s.copy(dynamics = s.dynamics.copy(enabled = enabled))
    DspModuleType.FILTER_RACK -> s.copy(filters = s.filters.copy(enabled = enabled))
    DspModuleType.MODULATION -> s.copy(modulation = s.modulation.copy(enabled = enabled))
    DspModuleType.LOFI_TEXTURE -> s.copy(lofi = s.lofi.copy(enabled = enabled))
}

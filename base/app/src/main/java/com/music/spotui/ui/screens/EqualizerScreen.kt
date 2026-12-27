package com.music.spotui.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import app.myspoti.engine.R
import com.music.spotui.data.preferences.EqPreset
import com.music.spotui.data.preferences.EqualizerPref
import com.music.spotui.di.EqBands
import com.music.spotui.di.Spatial
import com.music.spotui.ui.theme.AppAccent
import com.music.spotui.ui.theme.AppBackground
import com.music.spotui.ui.theme.AppMuted
import com.music.spotui.ui.theme.AppText
import com.music.spotui.ui.theme.tone

/**
 * Settings > Playback > Equalizer (Classic): the local player's equalizer (on/off, a preset, ten
 * bands and the preamp), its spatial audio, speed and silence skipping (see [EqualizerPref]). Says
 * first what it applies to: never Spotify's own songs, whose sound the app does not get.
 */
@Composable
fun EqualizerScreen(navController: NavController) {
    val ctx = LocalContext.current
    val pref = EqualizerPref
    Column(Modifier.fillMaxSize().background(com.music.spotui.ui.theme.PageFill).statusBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(4.dp)) {
            IconButton(onClick = { navController.popBackStack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.accessibility_navigate_back), tint = AppText)
            }
            Text(stringResource(R.string.equalizer_title), color = AppText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            Text(stringResource(R.string.equalizer_scope), color = AppMuted, fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            OptionRow(
                label = stringResource(R.string.equalizer_enable),
                detail = stringResource(R.string.equalizer_enable_detail),
                checked = pref.enabled,
                onChecked = { pref.setEnabled(ctx, it) },
            )
            Section(R.string.equalizer_preset)
            Chips(EqPreset.entries.filter { it != EqPreset.CUSTOM || pref.preset == EqPreset.CUSTOM }, { it == pref.preset },
                { stringResource(eqPresetLabel(it)) }, enabled = pref.enabled) { pref.setPreset(ctx, it) }
            Section(R.string.equalizer_bands)
            val gains = pref.gains
            for (band in 0 until EqBands.COUNT) {
                DbSlider(eqBandLabel(band), gains[band], EqBands.MIN_DB..EqBands.MAX_DB, pref.enabled,
                    onChange = { pref.setGain(ctx, band, it, save = false) }, onDone = { pref.save(ctx) })
            }
            DbSlider(stringResource(R.string.equalizer_preamp), pref.preamp, EqBands.PREAMP_MIN_DB..EqBands.PREAMP_MAX_DB, pref.enabled,
                onChange = { pref.setPreamp(ctx, it, save = false) }, onDone = { pref.save(ctx) })
            Text(stringResource(R.string.equalizer_preamp_detail), color = AppMuted, fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 20.dp))
            Text(stringResource(R.string.equalizer_reset), color = if (pref.enabled) AppAccent else AppMuted, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp).clip(RoundedCornerShape(50))
                    .clickable(enabled = pref.enabled) { pref.setPreset(ctx, EqPreset.FLAT) }.padding(horizontal = 12.dp, vertical = 8.dp))

            Section(R.string.spatial_title)
            OptionRow(
                label = stringResource(R.string.spatial_enable),
                detail = stringResource(R.string.spatial_detail),
                checked = pref.spatial,
                onChecked = { pref.setSpatial(ctx, it) },
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Text(stringResource(R.string.spatial_width), color = if (pref.spatial) AppText else AppMuted, fontSize = 13.sp, modifier = Modifier.width(64.dp))
                Slider(
                    value = pref.spatialWidth, onValueChange = { pref.setSpatialWidth(ctx, widthStep(it), save = false) },
                    onValueChangeFinished = { pref.setSpatialWidth(ctx, pref.spatialWidth) },
                    valueRange = Spatial.MIN_WIDTH..Spatial.MAX_WIDTH, enabled = pref.spatial, modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(thumbColor = AppAccent, activeTrackColor = AppAccent, inactiveTrackColor = tone(0xFF3A3A3A)),
                )
                Text(widthText(pref.spatialWidth), color = AppMuted, fontSize = 12.sp,
                    modifier = Modifier.width(64.dp).padding(start = 8.dp))
            }

            Section(R.string.equalizer_section_playback)
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)) {
                Text(stringResource(R.string.equalizer_speed), color = AppText, fontSize = 16.sp)
                Text(stringResource(R.string.equalizer_speed_detail), color = AppMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
            }
            Chips(EqualizerPref.SPEEDS, { it == pref.speed }, { speedText(it) }) { pref.setSpeed(ctx, it) }
            OptionRow(
                label = stringResource(R.string.equalizer_skip_silence),
                detail = stringResource(R.string.equalizer_skip_silence_detail),
                checked = pref.skipSilence,
                onChecked = { pref.setSkipSilence(ctx, it) },
            )

            // ── Dolby Atmos 3D Spatial Audio (Binaural Virtualizer + Android Spatializer) ──
            val atmosHw = androidx.compose.runtime.remember { com.music.spotui.di.DolbyAtmos.inspectHardware(ctx) }
            val atmosDetail = when {
                pref.dolbyAtmos && atmosHw.active -> "${pref.dolbyAtmosMode.detail} · Hardware Spatializer active"
                pref.dolbyAtmos -> pref.dolbyAtmosMode.detail
                atmosHw.available -> "3D Atmos surround virtualizer + Android Spatializer ready."
                else -> "Studio 3D binaural virtualizer with early room reflections, height air & warm sub-bass."
            }
            OptionRow(
                label = "Dolby Atmos 3D Spatial Audio",
                detail = atmosDetail,
                checked = pref.dolbyAtmos,
                onChecked = { pref.setDolbyAtmos(ctx, it) },
            )
            if (pref.dolbyAtmos) {
                Chips(
                    com.music.spotui.di.DolbyAtmosMode.entries,
                    { it == pref.dolbyAtmosMode },
                    { it.label },
                ) { pref.setDolbyAtmosMode(ctx, it) }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    Text("Depth", color = AppText, fontSize = 13.sp, modifier = Modifier.width(64.dp))
                    Slider(
                        value = pref.dolbyAtmosDepth,
                        onValueChange = { pref.setDolbyAtmosDepth(ctx, it, save = false) },
                        onValueChangeFinished = { pref.setDolbyAtmosDepth(ctx, pref.dolbyAtmosDepth, save = true) },
                        valueRange = com.music.spotui.di.DolbyAtmos.MIN_DEPTH..com.music.spotui.di.DolbyAtmos.MAX_DEPTH,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = AppAccent, activeTrackColor = AppAccent, inactiveTrackColor = tone(0xFF3A3A3A)),
                    )
                    Text("${(pref.dolbyAtmosDepth * 100).toInt()}%", color = AppMuted, fontSize = 12.sp, modifier = Modifier.width(52.dp).padding(start = 8.dp))
                }
            }

            // ── BitChord-inspired Karaoke Vocal Reducer (live center-band DSP, 0–100%) ──
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text("Karaoke Mode (Vocal Reducer)", color = AppText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("Attenuates center-panned lead vocals live while preserving bass & stereo instruments.", color = AppMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Text("Vocals", color = AppText, fontSize = 13.sp, modifier = Modifier.width(64.dp))
                    Slider(
                        value = pref.vocalReduction,
                        onValueChange = { pref.setVocalReduction(ctx, it, save = false) },
                        onValueChangeFinished = { pref.setVocalReduction(ctx, pref.vocalReduction, save = true) },
                        valueRange = 0f..1f,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = AppAccent, activeTrackColor = AppAccent, inactiveTrackColor = tone(0xFF3A3A3A)),
                    )
                    Text("${(pref.vocalReduction * 100).toInt()}%", color = AppMuted, fontSize = 12.sp, modifier = Modifier.width(52.dp).padding(start = 8.dp))
                }
            }
            Chips(listOf(0f, 0.5f, 0.85f, 1f), { kotlin.math.abs(it - pref.vocalReduction) < 0.04f }, { v -> if (v == 0f) "Off" else "${(v * 100).toInt()}%" }) {
                pref.setVocalReduction(ctx, it, save = true)
            }

            // ── BitChord-inspired Bit-Perfect USB DAC Output (Android 14+) ──
            val bp = com.music.spotui.di.BitPerfectUsbAudio.status
            val bpDetail = when {
                bp.active -> "Active on ${bp.deviceName.ifBlank { "USB DAC" }} (${bp.sampleRateHz / 1000} kHz · ${bp.bitDepth}-bit) — DSP bypassed"
                !bp.supportedByOs -> "Requires Android 14+ (API 34) for hardware Bit-Perfect USB mixer bypass."
                bp.usbConnected -> "USB DAC detected (${bp.deviceName.ifBlank { "USB Audio" }}). Enable to send bit-exact Hi-Res audio."
                else -> "Sends lossless FLAC/ALAC directly to an external USB DAC at native sample rate (bypasses EQ & Android mixer)."
            }
            OptionRow(
                label = "Bit-Perfect USB DAC Output",
                detail = bpDetail,
                checked = pref.bitPerfectUsb,
                enabled = bp.supportedByOs,
                onChecked = { pref.setBitPerfectUsb(ctx, it) },
            )
        }
    }
}

/** A row of choices as the crossfade's, scrolling sideways when they do not fit. */
@Composable
private fun <T> Chips(items: List<T>, selected: (T) -> Boolean, label: @Composable (T) -> String, enabled: Boolean = true, onPick: (T) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        for (item in items) {
            val on = selected(item)
            Text(
                label(item),
                color = if (on) Color.Black else if (enabled) AppText else AppMuted, fontSize = 14.sp,
                modifier = Modifier.clip(RoundedCornerShape(50))
                    .background(if (on && enabled) AppAccent else if (on) AppMuted else tone(0xFF2A2A2A))
                    .clickable(enabled = enabled) { onPick(item) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

/** One band (or the preamp): its name, a slider in 0.5 dB steps and its gain. */
@Composable
private fun DbSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, enabled: Boolean,
    onChange: (Float) -> Unit, onDone: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Text(label, color = if (enabled) AppText else AppMuted, fontSize = 13.sp, modifier = Modifier.width(64.dp))
        Slider(
            value = value, onValueChange = { onChange((it * 2).let(Math::round) / 2f) }, onValueChangeFinished = onDone,
            valueRange = range, enabled = enabled, modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(thumbColor = AppAccent, activeTrackColor = AppAccent, inactiveTrackColor = tone(0xFF3A3A3A)),
        )
        Text(stringResource(R.string.equalizer_db, dbText(value)), color = AppMuted, fontSize = 12.sp,
            modifier = Modifier.width(64.dp).padding(start = 8.dp))
    }
}

/** "+3", "0", "-1.5": a gain as both looks show it. */
internal fun dbText(db: Float): String {
    val v = Math.round(db * 2) / 2f
    val s = if (v == Math.floor(v.toDouble()).toFloat()) v.toInt().toString() else String.format(java.util.Locale.getDefault(), "%.1f", v)
    return if (v > 0) "+$s" else s
}

/** The spatial width in steps of 5 %. */
internal fun widthStep(width: Float): Float = Math.round(width * 20) / 20f

/** "160 %", "160%": the spatial width as a percentage, in the phone's language. */
internal fun widthText(width: Float): String =
    java.text.NumberFormat.getPercentInstance(java.util.Locale.getDefault()).format(widthStep(width).toDouble())

/** "1×", "1,25×" in the phone's language. */
internal fun speedText(speed: Float): String = com.music.spotui.ui.components.speedLabel(speed.toDouble()) + "×"

/** "31 Hz", "1 kHz", "16 kHz". */
@Composable
internal fun eqBandLabel(band: Int): String {
    val hz = EqBands.FREQUENCIES[band]
    return if (hz >= 1000f) stringResource(R.string.equalizer_khz, com.music.spotui.ui.components.speedLabel(hz / 1000.0))
    else stringResource(R.string.equalizer_hz, hz.toInt().toString())
}

internal fun eqPresetLabel(p: EqPreset): Int = when (p) {
    EqPreset.FLAT -> R.string.eq_preset_flat
    EqPreset.BASS_BOOST -> R.string.eq_preset_bass_boost
    EqPreset.BASS_CUT -> R.string.eq_preset_bass_cut
    EqPreset.TREBLE_BOOST -> R.string.eq_preset_treble_boost
    EqPreset.TREBLE_CUT -> R.string.eq_preset_treble_cut
    EqPreset.VOCAL -> R.string.eq_preset_vocal
    EqPreset.ROCK -> R.string.eq_preset_rock
    EqPreset.POP -> R.string.eq_preset_pop
    EqPreset.JAZZ -> R.string.eq_preset_jazz
    EqPreset.CLASSICAL -> R.string.eq_preset_classical
    EqPreset.ELECTRONIC -> R.string.eq_preset_electronic
    EqPreset.HIP_HOP -> R.string.eq_preset_hip_hop
    EqPreset.ACOUSTIC -> R.string.eq_preset_acoustic
    EqPreset.SPOKEN_WORD -> R.string.eq_preset_spoken_word
    EqPreset.CUSTOM -> R.string.eq_preset_custom
}

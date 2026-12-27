package com.music.spotui.di

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.Format
import app.myspoti.host.android.AppLog
import com.music.spotui.data.preferences.EqualizerPref

/**
 * Hardware **Bit-Perfect USB DAC Output** controller (Android 14 / API 34+, inspired by BitChord).
 *
 * When enabled and a USB DAC is attached, negotiates `MIXER_BEHAVIOR_BIT_PERFECT` with Android's
 * [AudioManager.setPreferredMixerAttributes] matching each track's native sample rate and bit depth
 * so Hi-Res FLAC/ALAC reaches the external DAC bit-for-bit without Android mixer resampling.
 * Automatically bypasses in-app DSP stages (EQ / Spatial / Karaoke) while engaged, and restores
 * them the moment the USB DAC is unplugged or Bit-Perfect mode is turned off.
 */
object BitPerfectUsbAudio {
    data class Status(
        val usbConnected: Boolean = false,
        val active: Boolean = false,
        val deviceName: String = "",
        val sampleRateHz: Int = 0,
        val bitDepth: Int = 0,
        val supportedByOs: Boolean = Build.VERSION.SDK_INT >= 34,
    )

    var status by mutableStateOf(Status())
        private set

    /** True when Bit-Perfect USB mode is enabled AND a USB DAC is actively connected. */
    val isBypassingDsp: Boolean
        get() = EqualizerPref.bitPerfectUsb && status.usbConnected

    @Volatile private var callbackRegistered = false
    @Volatile private var lastRate = 0
    @Volatile private var lastEncoding = Format.NO_VALUE

    private val mediaAttributes: AudioAttributes by lazy {
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
    }

    fun ensureWatching(context: Context) {
        if (callbackRegistered) return
        callbackRegistered = true
        runCatching {
            val app = context.applicationContext
            val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.registerAudioDeviceCallback(
                object : AudioDeviceCallback() {
                    override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) = refresh(app)
                    override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) = refresh(app)
                },
                null,
            )
            refresh(app)
        }
    }

    /** Called by [LocalPlayer] whenever a track format changes or playback becomes ready. */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun syncForFormat(context: Context, format: Format?) {
        ensureWatching(context)
        if (format != null) {
            if (format.sampleRate > 0) lastRate = format.sampleRate
            if (format.pcmEncoding != Format.NO_VALUE) lastEncoding = format.pcmEncoding
        }
        refresh(context.applicationContext)
    }

    fun refresh(context: Context) {
        val app = context.applicationContext
        val am = runCatching { app.getSystemService(Context.AUDIO_SERVICE) as AudioManager }.getOrNull() ?: return
        val usb = findUsbDac(am)
        val enabled = EqualizerPref.bitPerfectUsb
        if (usb == null) {
            val wasBypassing = status.usbConnected
            status = Status(usbConnected = false, active = false)
            if (wasBypassing) EqualizerPref.refreshDsp()
            return
        }
        val devName = runCatching { usb.productName?.toString().orEmpty() }.getOrDefault("")
        if (!enabled || Build.VERSION.SDK_INT < 34) {
            if (Build.VERSION.SDK_INT >= 34) {
                runCatching { am.clearPreferredMixerAttributes(mediaAttributes, usb) }
            }
            status = Status(usbConnected = true, active = false, deviceName = devName)
            EqualizerPref.refreshDsp()
            return
        }

        // Negotiate Android 14+ MIXER_BEHAVIOR_BIT_PERFECT matching the active track's rate & bit depth.
        val applied = runCatching { applyBitPerfectApi34(am, usb, lastRate, lastEncoding) }.getOrNull()
        if (applied != null) {
            status = Status(
                usbConnected = true,
                active = true,
                deviceName = devName,
                sampleRateHz = applied.first,
                bitDepth = applied.second,
            )
            AppLog.d("usb-bitperfect: engaged on $devName (${applied.first} Hz, ${applied.second}-bit)")
        } else {
            status = Status(usbConnected = true, active = false, deviceName = devName)
        }
        EqualizerPref.refreshDsp()
    }

    private fun findUsbDac(am: AudioManager): AudioDeviceInfo? = runCatching {
        am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull {
            it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_USB_ACCESSORY
        }
    }.getOrNull()

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun applyBitPerfectApi34(
        am: AudioManager,
        usb: AudioDeviceInfo,
        targetRate: Int,
        targetEncoding: Int,
    ): Pair<Int, Int>? {
        if (Build.VERSION.SDK_INT < 34) return null
        val supported = am.getSupportedMixerAttributes(usb)
            .filter { it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT }
        if (supported.isEmpty()) return null

        val desiredRate = if (targetRate > 0) targetRate else 48_000
        val desiredBits = bitsOf(targetEncoding)

        // Score each bit-perfect profile: exact sample rate match first, then closest rate >= desired, then best bit depth.
        val best = supported.maxByOrNull { attr ->
            val fmt = attr.format
            val rate = fmt.sampleRate
            val bits = bitsOfAudioFormat(fmt.encoding)
            val rateScore = when {
                rate == desiredRate -> 10_000
                rate > desiredRate -> 5_000 - kotlin.math.abs(rate - desiredRate) / 100
                else -> 2_000 - kotlin.math.abs(rate - desiredRate) / 100
            }
            val bitScore = when {
                desiredBits > 0 && bits == desiredBits -> 1_000
                bits >= desiredBits -> 500 + bits * 10
                else -> bits * 10
            }
            rateScore + bitScore
        } ?: return null

        val ok = am.setPreferredMixerAttributes(mediaAttributes, usb, best)
        if (!ok) return null
        return best.format.sampleRate to bitsOfAudioFormat(best.format.encoding)
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun bitsOf(media3Encoding: Int): Int = when (media3Encoding) {
        C.ENCODING_PCM_16BIT, C.ENCODING_PCM_16BIT_BIG_ENDIAN -> 16
        C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 24
        C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN, C.ENCODING_PCM_FLOAT -> 32
        else -> 24
    }

    private fun bitsOfAudioFormat(androidEncoding: Int): Int {
        if (androidEncoding == AudioFormat.ENCODING_PCM_16BIT) return 16
        if (androidEncoding == AudioFormat.ENCODING_PCM_FLOAT) return 32
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (androidEncoding == AudioFormat.ENCODING_PCM_24BIT_PACKED) return 24
            if (androidEncoding == AudioFormat.ENCODING_PCM_32BIT) return 32
        }
        return 16
    }
}

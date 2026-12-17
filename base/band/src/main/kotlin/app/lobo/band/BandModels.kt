package app.lobo.band

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

const val BAND_PROTOCOL_VERSION = 1
const val BAND_SAMPLE_RATE = 44_100

val BandJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

@Serializable
enum class StemType(val fileBase: String) {
    DRUMS("drums"),
    VOCALS("vocals"),
    BASS("bass"),
    OTHER("other"),
}

@Serializable
enum class ClickSound {
    WOODBLOCK,
    DIGITAL,
    HIHAT,
    RIMSHOT,
}

@Serializable
enum class Subdivision(val clicksPerBeat: Int, val label: String) {
    QUARTER(1, "1/4"),
    EIGHTH(2, "1/8"),
    TRIPLET(3, "1/8T"),
    SIXTEENTH(4, "1/16"),
}

@Serializable
enum class TimeSignature(val numerator: Int, val denominator: Int, val label: String) {
    FOUR_FOUR(4, 4, "4/4"),
    THREE_FOUR(3, 4, "3/4"),
    SIX_EIGHT(6, 8, "6/8"),
    TWO_FOUR(2, 4, "2/4"),
    FIVE_FOUR(5, 4, "5/4"),
    SEVEN_EIGHT(7, 8, "7/8");

    companion object {
        fun fromParts(num: Int, den: Int): TimeSignature =
            entries.firstOrNull { it.numerator == num && it.denominator == den } ?: FOUR_FOUR
    }
}

@Serializable
enum class SeparationEngine {
    FAST_DSP,
    AI_ONNX,
}

@Serializable
enum class IemRouting {
    STEREO,
    CLICK_LEFT_MUSIC_RIGHT,
    CLICK_RIGHT_MUSIC_LEFT,
}

enum class BandMixPreset {
    FULL_BAND,
    NO_DRUMS,
    NO_VOCALS,
    NO_BASS,
    NO_INSTRUMENTS,
    CLICK_AND_DRUMS,
}

/**
 * Per-device personal IEM mixer state.
 * Every band member controls their own stem gains, mute/solo, click volume, and IEM panning
 * independently while staying locked to the band leader's tempo and song timeline.
 */
data class BandMixState(
    val drums: Float = 1f,
    val vocals: Float = 1f,
    val bass: Float = 1f,
    val other: Float = 1f,
    val click: Float = 0.85f,
    val clickMuted: Boolean = false,
    val mutedStems: Set<StemType> = emptySet(),
    val soloStem: StemType? = null,
    val masterVolume: Float = 1f,
    val iemRouting: IemRouting = IemRouting.STEREO,
) {
    fun rawGain(stem: StemType): Float = when (stem) {
        StemType.DRUMS -> drums
        StemType.VOCALS -> vocals
        StemType.BASS -> bass
        StemType.OTHER -> other
    }.coerceIn(0f, 1.5f)

    fun effectiveGain(stem: StemType): Float {
        if (soloStem != null && soloStem != stem) return 0f
        if (stem in mutedStems) return 0f
        return rawGain(stem) * masterVolume.coerceIn(0f, 1.5f)
    }

    fun effectiveClickGain(): Float {
        if (clickMuted) return 0f
        return click.coerceIn(0f, 1.5f) * masterVolume.coerceIn(0f, 1.5f)
    }

    fun withStemGain(stem: StemType, gain: Float): BandMixState {
        val v = gain.coerceIn(0f, 1.5f)
        return when (stem) {
            StemType.DRUMS -> copy(drums = v)
            StemType.VOCALS -> copy(vocals = v)
            StemType.BASS -> copy(bass = v)
            StemType.OTHER -> copy(other = v)
        }
    }

    fun toggleMute(stem: StemType): BandMixState {
        val next = if (stem in mutedStems) mutedStems - stem else mutedStems + stem
        return copy(mutedStems = next)
    }

    fun toggleSolo(stem: StemType): BandMixState =
        copy(soloStem = if (soloStem == stem) null else stem)

    fun applyPreset(preset: BandMixPreset): BandMixState = when (preset) {
        BandMixPreset.FULL_BAND -> copy(drums = 1f, vocals = 1f, bass = 1f, other = 1f, mutedStems = emptySet(), soloStem = null)
        BandMixPreset.NO_DRUMS -> copy(drums = 0f, vocals = 1f, bass = 1f, other = 1f, mutedStems = setOf(StemType.DRUMS), soloStem = null)
        BandMixPreset.NO_VOCALS -> copy(drums = 1f, vocals = 0f, bass = 1f, other = 1f, mutedStems = setOf(StemType.VOCALS), soloStem = null)
        BandMixPreset.NO_BASS -> copy(drums = 1f, vocals = 1f, bass = 0f, other = 1f, mutedStems = setOf(StemType.BASS), soloStem = null)
        BandMixPreset.NO_INSTRUMENTS -> copy(drums = 1f, vocals = 1f, bass = 1f, other = 0f, mutedStems = setOf(StemType.OTHER), soloStem = null)
        BandMixPreset.CLICK_AND_DRUMS -> copy(drums = 1f, vocals = 0.2f, bass = 0.35f, other = 0.2f, click = 1f, clickMuted = false, mutedStems = emptySet(), soloStem = null)
    }
}

@Serializable
data class BandMember(
    val memberId: String,
    val name: String,
    val roleLabel: String = "Musician",
    val isHost: Boolean = false,
    val connected: Boolean = true,
    val hasAudio: Boolean = false,
)

/**
 * Shared rehearsal state broadcast by the Band Leader (Host) to all band members.
 * Playback start is scheduled at [startAtServerMs] in synchronized server clock time so every
 * phone starts the count-in, click, and backing stems on the exact same millisecond.
 */
@Serializable
data class BandSyncState(
    val roomCode: String = "",
    val roomName: String = "",
    val hostId: String = "",
    val bpm: Double = 120.0,
    val timeSigNum: Int = 4,
    val timeSigDen: Int = 4,
    val subdivision: Subdivision = Subdivision.QUARTER,
    val countInBars: Int = 1,
    val accentBeatOne: Boolean = true,
    val beatOffsetMs: Long = 0L,
    val followBeatGrid: Boolean = true,
    val songId: String = "",
    val songTitle: String = "",
    val songArtist: String = "",
    val songDurationMs: Long = 0L,
    val hasSharedAudio: Boolean = false,
    val audioTransferPort: Int = 0,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    /** Server-clock epoch ms when playback at [positionMs] (after count-in if any) begins/began. */
    val startAtServerMs: Long = 0L,
    val revision: Long = 0L,
    val members: List<BandMember> = emptyList(),
    val serverTimeMs: Long = 0L,
) {
    val timeSignature: TimeSignature get() = TimeSignature.fromParts(timeSigNum, timeSigDen)
    fun isHost(memberId: String): Boolean = hostId == memberId
}

@Serializable
data class BandClientMessage(
    val type: String,
    val protocolVersion: Int = BAND_PROTOCOL_VERSION,
    val memberId: String? = null,
    val name: String? = null,
    val roleLabel: String? = null,
    val token: String? = null,
    val clientSentMs: Long? = null,
    val hasAudio: Boolean? = null,
    val syncState: BandSyncState? = null,
) {
    companion object {
        const val HELLO = "hello"
        const val PING = "ping"
        const val UPDATE_STATE = "update_state"
        const val MEMBER_STATUS = "member_status"
        const val LEAVE = "leave"
    }
}

@Serializable
data class BandServerMessage(
    val type: String,
    val protocolVersion: Int = BAND_PROTOCOL_VERSION,
    val room: BandSyncState? = null,
    val clientSentMs: Long? = null,
    val serverRecvMs: Long? = null,
    val serverSentMs: Long? = null,
    val message: String? = null,
    val code: String? = null,
) {
    companion object {
        const val WELCOME = "welcome"
        const val STATE = "state"
        const val PONG = "pong"
        const val ERROR = "error"
        const val ROOM_CLOSED = "room_closed"
    }
}

/** Beat position snapshot for animating beat LEDs and bar counters on the UI. */
data class BandBeatSnapshot(
    val barNumber: Int = 1,
    val beatInBar: Int = 1,
    val subdivisionIndex: Int = 0,
    val isCountIn: Boolean = false,
    val countInRemaining: Int = 0,
    val positionMs: Long = 0L,
    val isPlaying: Boolean = false,
)

/**
 * Tap-tempo tracker: computes stable average BPM from recent taps, resetting automatically after
 * a 2.5-second pause.
 */
class TapTempoTracker(private val maxTaps: Int = 8, private val resetGapMs: Long = 2_500L) {
    private val taps = ArrayDeque<Long>()

    fun tap(nowMs: Long): Double? {
        if (taps.isNotEmpty() && nowMs - taps.last() > resetGapMs) {
            taps.clear()
        }
        taps.addLast(nowMs)
        while (taps.size > maxTaps) taps.removeFirst()
        if (taps.size < 2) return null
        val totalMs = taps.last() - taps.first()
        if (totalMs <= 0L) return null
        val avgIntervalMs = totalMs.toDouble() / (taps.size - 1)
        val bpm = 60_000.0 / avgIntervalMs
        return bpm.coerceIn(30.0, 300.0)
    }

    fun reset() = taps.clear()
}

package app.lobo.jam

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Shared wire protocol version between Lobo clients, LAN host server, and Online relay servers. */
const val JAM_PROTOCOL_VERSION = 1

val JamJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

@Serializable
enum class JamTransportMode {
    ONLINE,
    LAN,
}

/**
 * Who may control playback and queue in a Lobo Jam room.
 * - [COLLABORATIVE]: every participant can play/pause/seek/skip and edit the queue.
 * - [QUEUE_ONLY]: only the host controls playback; guests may add tracks to the shared queue.
 * - [HOST_ONLY]: only the host controls playback and queue; guests stay synced listeners.
 */
@Serializable
enum class JamPermissionMode {
    COLLABORATIVE,
    QUEUE_ONLY,
    HOST_ONLY,
}

@Serializable
enum class JamMatchStatus {
    IDLE,
    RESOLVING,
    SYNCED,
    UNAVAILABLE,
}

@Serializable
enum class JamControlAction {
    PLAY,
    PAUSE,
    SEEK,
    NEXT,
    PREVIOUS,
    PLAY_QUEUE_ITEM,
}

/**
 * Canonical cross-source track representation exchanged in a Lobo Jam room.
 * Carries identifiers for Spotify, YouTube Music, ISRC, and metadata so participants
 * on different music providers can resolve and play the same recording in sync.
 */
@Serializable
data class JamTrack(
    val id: String = "",
    val title: String,
    val artist: String,
    val album: String = "",
    val coverUrl: String = "",
    val durationMs: Long = 0L,
    val spotifyId: String = "",
    val ytmVideoId: String = "",
    val isrc: String = "",
    val sourceUri: String = "",
    val addedById: String = "",
    val addedByName: String = "",
    val addedAtMs: Long = 0L,
    val explicit: Boolean = false,
) {
    /** Stable recording key ignoring queue item UUID so clients recognize the same song. */
    fun recordingKey(): String = when {
        spotifyId.isNotBlank() -> "sp:$spotifyId"
        ytmVideoId.isNotBlank() -> "ytm:$ytmVideoId"
        isrc.isNotBlank() -> "isrc:${isrc.uppercase()}"
        sourceUri.isNotBlank() -> "uri:$sourceUri"
        else -> "meta:${title.lowercase().trim()}|${artist.lowercase().trim()}"
    }
}

@Serializable
data class JamMember(
    val memberId: String,
    val name: String,
    val isHost: Boolean = false,
    val sourceLabel: String = "",
    val joinedAtMs: Long = 0L,
    val connected: Boolean = true,
    val matchStatus: JamMatchStatus = JamMatchStatus.IDLE,
)

@Serializable
data class JamPlaybackState(
    val track: JamTrack? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val updatedAtServerMs: Long = 0L,
    val playbackRate: Double = 1.0,
    val revision: Long = 0L,
)

@Serializable
data class JamRoomState(
    val roomCode: String,
    val roomName: String,
    val mode: JamTransportMode,
    val hostId: String,
    val permissionMode: JamPermissionMode = JamPermissionMode.COLLABORATIVE,
    val playback: JamPlaybackState = JamPlaybackState(),
    val queue: List<JamTrack> = emptyList(),
    val history: List<JamTrack> = emptyList(),
    val members: List<JamMember> = emptyList(),
    val serverTimeMs: Long = 0L,
) {
    fun member(memberId: String): JamMember? = members.firstOrNull { it.memberId == memberId }
    fun isHost(memberId: String): Boolean = hostId == memberId

    fun canControlPlayback(memberId: String): Boolean =
        isHost(memberId) || permissionMode == JamPermissionMode.COLLABORATIVE

    fun canModifyQueue(memberId: String): Boolean =
        isHost(memberId) || permissionMode == JamPermissionMode.COLLABORATIVE || permissionMode == JamPermissionMode.QUEUE_ONLY
}

/**
 * Flat JSON wire envelope sent from client -> server/host.
 * Using a flat object with [type] guarantees seamless interop with JS relay servers.
 */
@Serializable
data class JamClientMessage(
    val type: String,
    val protocolVersion: Int = JAM_PROTOCOL_VERSION,
    val memberId: String? = null,
    val name: String? = null,
    val sourceLabel: String? = null,
    val roomCode: String? = null,
    val roomName: String? = null,
    val role: String? = null, // "host" or "guest"
    val token: String? = null,
    val permissionMode: JamPermissionMode? = null,
    val clientSentMs: Long? = null,
    val track: JamTrack? = null,
    val isPlaying: Boolean? = null,
    val positionMs: Long? = null,
    val reason: String? = null,
    val action: JamControlAction? = null,
    val queueItemId: String? = null,
    val playNext: Boolean? = null,
    val fromIndex: Int? = null,
    val toIndex: Int? = null,
    val targetMemberId: String? = null,
    val matchStatus: JamMatchStatus? = null,
) {
    companion object {
        const val HELLO = "hello"
        const val PING = "ping"
        const val SET_PLAYBACK = "set_playback"
        const val CONTROL = "control"
        const val QUEUE_ADD = "queue_add"
        const val QUEUE_REMOVE = "queue_remove"
        const val QUEUE_REORDER = "queue_reorder"
        const val QUEUE_CLEAR = "queue_clear"
        const val SET_PERMISSION = "set_permission"
        const val KICK_MEMBER = "kick_member"
        const val TRANSFER_HOST = "transfer_host"
        const val MEMBER_STATUS = "member_status"
        const val LEAVE = "leave"
    }
}

/** Flat JSON wire envelope sent from server/host -> client. */
@Serializable
data class JamServerMessage(
    val type: String,
    val memberId: String? = null,
    val room: JamRoomState? = null,
    val serverTimeMs: Long? = null,
    val clientSentMs: Long? = null,
    val inviteToken: String? = null,
    val actorName: String? = null,
    val eventSummary: String? = null,
    val code: String? = null,
    val message: String? = null,
    val reason: String? = null,
) {
    companion object {
        const val WELCOME = "welcome"
        const val ROOM_STATE = "room_state"
        const val PONG = "pong"
        const val ERROR = "error"
        const val ROOM_CLOSED = "room_closed"
    }
}

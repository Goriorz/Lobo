package app.lobo.desktop

import app.lobo.jam.JamClientMessage
import app.lobo.jam.JamClockSync
import app.lobo.jam.JamInvite
import app.lobo.jam.JamJson
import app.lobo.jam.JamMatchStatus
import app.lobo.jam.JamPermissionMode
import app.lobo.jam.JamRoomState
import app.lobo.jam.JamServerMessage
import app.lobo.jam.JamTrack
import app.lobo.jam.JamTransport
import app.lobo.jam.JamTransportListener
import app.lobo.jam.JamTransportMode
import app.lobo.jam.LanJamClient
import app.lobo.jam.LanJamServer
import app.lobo.jam.OnlineJamClient
import app.myspoti.api.PlayerState
import app.myspoti.spotify.SpotifyApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import org.json.JSONObject
import java.util.UUID
import kotlin.math.abs

/**
 * Coordinates Lobo Jam rooms (LAN Wi-Fi Host/Guest + Online Relay WebSocket) on Lobo Desktop,
 * staying 100% wire-compatible with Lobo Android's Jam protocol.
 */
class DesktopJamController(
    private val scope: CoroutineScope,
    private val apiProvider: () -> SpotifyApi?,
    private val onStateChanged: () -> Unit,
) {
    private val lock = Any()
    private val clockSync = JamClockSync()
    private val myMemberId = "pc-${UUID.randomUUID().toString().take(8)}"

    @Volatile private var lanServer: LanJamServer? = null
    @Volatile private var transport: JamTransport? = null
    @Volatile private var currentInvite: JamInvite? = null
    @Volatile private var roomState: JamRoomState? = null
    @Volatile private var connectionStatus: String = "idle" // idle, connecting, connected, reconnecting, error
    @Volatile private var lastError: String = ""
    @Volatile private var lastAppliedRevision: Long = -1L
    @Volatile private var lastBroadcastKey: String = ""
    @Volatile private var myDisplayName: String = System.getProperty("user.name").orEmpty().ifBlank { "Lobo PC" }

    fun snapshotJson(): JSONObject = synchronized(lock) {
        val room = roomState
        val inv = currentInvite
        JSONObject().apply {
            put("status", connectionStatus)
            put("memberId", myMemberId)
            put("displayName", myDisplayName)
            put("error", lastError)
            put("inviteUri", inv?.toUri() ?: "")
            put("lanAddress", if (inv?.mode == JamTransportMode.LAN && inv.host.isNotBlank()) "${inv.host}:${inv.port}/${inv.roomCode}" else "")
            if (room != null) {
                put("room", JSONObject(JamJson.encodeToString(room)))
            } else {
                put("room", JSONObject.NULL)
            }
        }
    }

    fun hostLanRoom(
        displayName: String,
        roomName: String,
        permission: JamPermissionMode = JamPermissionMode.COLLABORATIVE,
    ): JSONObject = synchronized(lock) {
        leaveInternal()
        myDisplayName = displayName.trim().ifBlank { myDisplayName }
        val cleanRoomName = roomName.trim().ifBlank { "$myDisplayName's Jam" }
        val code = JamInvite.generateRoomCode()
        try {
            val server = LanJamServer(
                roomCode = code,
                roomName = cleanRoomName,
                hostMemberId = myMemberId,
                hostName = myDisplayName,
                hostSourceLabel = "Lobo Desktop",
                initialPermissionMode = permission,
                onHostState = { msg -> handleServerMessage(msg) },
            ).start()
            lanServer = server
            currentInvite = server.invite
            connectionStatus = "connected"
            lastError = ""
            onStateChanged()
            // Immediately seed the room with whatever is currently playing on PC.
            apiProvider()?.player?.state?.value?.let { onLocalPlayerState(it) }
        } catch (t: Throwable) {
            connectionStatus = "error"
            lastError = t.message ?: "Could not start LAN Jam server"
            onStateChanged()
        }
        snapshotJson()
    }

    fun hostOnlineRoom(
        displayName: String,
        roomName: String,
        relayUrl: String,
        permission: JamPermissionMode = JamPermissionMode.COLLABORATIVE,
    ): JSONObject = synchronized(lock) {
        leaveInternal()
        myDisplayName = displayName.trim().ifBlank { myDisplayName }
        val cleanRelay = relayUrl.trim()
        if (cleanRelay.isBlank()) {
            connectionStatus = "error"
            lastError = "Relay WebSocket URL is required for Online Jam."
            onStateChanged()
            return snapshotJson()
        }
        val code = JamInvite.generateRoomCode()
        val invite = JamInvite(
            mode = JamTransportMode.ONLINE,
            roomCode = code,
            relayUrl = cleanRelay,
            roomName = roomName.trim().ifBlank { "$myDisplayName's Jam" },
        )
        connectClientLocked(invite, asHost = true, permission = permission)
        snapshotJson()
    }

    fun joinRoom(displayName: String, rawInvite: String, defaultRelayUrl: String = ""): JSONObject = synchronized(lock) {
        leaveInternal()
        myDisplayName = displayName.trim().ifBlank { myDisplayName }
        val parsed = JamInvite.parse(rawInvite, defaultRelayUrl)
        if (parsed == null) {
            connectionStatus = "error"
            lastError = "Invalid Jam invite link, LAN address, or room code."
            onStateChanged()
            return snapshotJson()
        }
        if (parsed.mode == JamTransportMode.ONLINE && parsed.relayUrl.isBlank()) {
            connectionStatus = "error"
            lastError = "Paste a full lobo://jam link or provide a Relay URL for Online rooms."
            onStateChanged()
            return snapshotJson()
        }
        connectClientLocked(parsed, asHost = false, permission = JamPermissionMode.COLLABORATIVE)
        snapshotJson()
    }

    fun setPermission(mode: JamPermissionMode): JSONObject {
        sendAction(JamClientMessage(type = JamClientMessage.SET_PERMISSION, permissionMode = mode))
        return snapshotJson()
    }

    fun leave(): JSONObject = synchronized(lock) {
        leaveInternal()
        onStateChanged()
        snapshotJson()
    }

    fun onLocalPlayerState(state: PlayerState) {
        val room = roomState ?: return
        if (!room.canControlPlayback(myMemberId)) return
        val item = state.item ?: return
        val track = JamTrack(
            id = item.uri,
            title = item.name,
            artist = item.artists.joinToString(", ") { it.name },
            album = item.album?.name.orEmpty(),
            coverUrl = item.imageUrl.orEmpty(),
            durationMs = item.durationMs,
            spotifyId = item.uri.removePrefix("spotify:track:").takeIf { item.uri.startsWith("spotify:track:") }.orEmpty(),
            sourceUri = item.uri,
            explicit = item.explicit,
        )
        val posNow = state.positionAt(System.currentTimeMillis())
        val key = "${track.recordingKey()}|${!state.isPaused}|${posNow / 2500L}"
        if (key == lastBroadcastKey) return
        lastBroadcastKey = key
        sendAction(
            JamClientMessage(
                type = JamClientMessage.SET_PLAYBACK,
                track = track,
                isPlaying = !state.isPaused,
                positionMs = posNow,
                reason = "desktop_sync",
            ),
        )
    }

    private fun connectClientLocked(invite: JamInvite, asHost: Boolean, permission: JamPermissionMode) {
        currentInvite = invite
        connectionStatus = "connecting"
        lastError = ""
        clockSync.reset()
        val listener = object : JamTransportListener {
            override fun onConnected() {
                connectionStatus = "connected"
                lastError = ""
                val hello = JamClientMessage(
                    type = JamClientMessage.HELLO,
                    memberId = myMemberId,
                    name = myDisplayName,
                    sourceLabel = "Lobo Desktop",
                    roomCode = invite.roomCode,
                    roomName = invite.roomName.ifBlank { null },
                    role = if (asHost) "host" else "guest",
                    token = invite.token.ifBlank { null },
                    permissionMode = if (asHost) permission else null,
                )
                transport?.send(hello)
                transport?.send(JamClientMessage(type = JamClientMessage.PING, clientSentMs = System.currentTimeMillis()))
                onStateChanged()
            }

            override fun onMessage(message: JamServerMessage) {
                handleServerMessage(message)
            }

            override fun onDisconnected(reason: String, willReconnect: Boolean) {
                connectionStatus = if (willReconnect) "reconnecting" else "idle"
                lastError = if (reason == "Closed") "" else reason
                if (!willReconnect) roomState = null
                onStateChanged()
            }
        }

        val client: JamTransport = if (invite.mode == JamTransportMode.LAN) {
            LanJamClient(invite.host, invite.port, listener)
        } else {
            OnlineJamClient(invite.relayUrl, listener)
        }
        transport = client
        client.connect()
        onStateChanged()
    }

    private fun handleServerMessage(msg: JamServerMessage) {
        when (msg.type) {
            JamServerMessage.PONG -> {
                val sent = msg.clientSentMs ?: return
                val serverTs = msg.serverTimeMs ?: return
                clockSync.recordPong(sent, serverTs, System.currentTimeMillis())
            }
            JamServerMessage.WELCOME, JamServerMessage.ROOM_STATE -> {
                msg.serverTimeMs?.let { clockSync.seedFromServerTime(it, System.currentTimeMillis()) }
                val nextRoom = msg.room ?: return
                roomState = nextRoom
                connectionStatus = "connected"
                lastError = ""
                onStateChanged()
                applyRemotePlaybackIfNeeded(nextRoom)
            }
            JamServerMessage.ERROR -> {
                lastError = msg.message ?: msg.code ?: "Jam error"
                onStateChanged()
            }
            JamServerMessage.ROOM_CLOSED -> {
                synchronized(lock) { leaveInternal() }
                lastError = msg.reason ?: "Jam room closed"
                onStateChanged()
            }
        }
    }

    private fun applyRemotePlaybackIfNeeded(room: JamRoomState) {
        if (room.isHost(myMemberId)) return
        val pb = room.playback
        if (pb.revision <= lastAppliedRevision) return
        val track = pb.track ?: return
        lastAppliedRevision = pb.revision
        val api = apiProvider() ?: return
        if (!api.ready.value) return

        val targetUri = when {
            track.sourceUri.startsWith("spotify:track:") -> track.sourceUri
            track.spotifyId.isNotBlank() -> "spotify:track:${track.spotifyId}"
            else -> ""
        }
        scope.launch(Dispatchers.IO) {
            runCatching {
                val resolvedUri = targetUri.ifBlank {
                    api.search.tracks("${track.title} ${track.artist}", limit = 1).items.firstOrNull()?.uri.orEmpty()
                }
                if (resolvedUri.isBlank()) {
                    sendAction(JamClientMessage(type = JamClientMessage.MEMBER_STATUS, matchStatus = JamMatchStatus.UNAVAILABLE))
                    return@launch
                }
                val expectedPos = clockSync.expectedPositionMs(pb)
                val current = api.player.state.value
                val sameTrack = current?.item?.uri == resolvedUri
                if (!sameTrack) {
                    api.player.play(contextUri = resolvedUri, trackUri = resolvedUri, positionMs = expectedPos)
                    if (!pb.isPlaying) api.player.pause()
                } else {
                    val curPos = current.positionAt(System.currentTimeMillis())
                    if (abs(curPos - expectedPos) > JamClockSync.CONTINUOUS_DRIFT_THRESHOLD_MS) {
                        api.player.seek(expectedPos)
                    }
                    if (pb.isPlaying && current.isPaused) api.player.resume()
                    if (!pb.isPlaying && !current.isPaused) api.player.pause()
                }
                sendAction(JamClientMessage(type = JamClientMessage.MEMBER_STATUS, matchStatus = JamMatchStatus.SYNCED))
            }
        }
    }

    private fun sendAction(message: JamClientMessage) {
        val srv = lanServer
        if (srv != null) {
            srv.dispatchHostAction(message)
        } else {
            transport?.send(message)
        }
    }

    private fun leaveInternal() {
        runCatching { lanServer?.stop("Host ended the Jam") }
        lanServer = null
        runCatching {
            transport?.send(JamClientMessage(type = JamClientMessage.LEAVE))
            transport?.close()
        }
        transport = null
        currentInvite = null
        roomState = null
        connectionStatus = "idle"
        lastAppliedRevision = -1L
        lastBroadcastKey = ""
    }

    fun shutdown() {
        synchronized(lock) { leaveInternal() }
    }
}

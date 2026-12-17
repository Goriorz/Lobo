package com.music.spotui.jam

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.runtime.snapshotFlow
import app.lobo.jam.JamClientMessage
import app.lobo.jam.JamClockSync
import app.lobo.jam.JamControlAction
import app.lobo.jam.JamInvite
import app.lobo.jam.JamMatchStatus
import app.lobo.jam.JamPermissionMode
import app.lobo.jam.JamPlaybackState
import app.lobo.jam.JamRoomState
import app.lobo.jam.JamServerMessage
import app.lobo.jam.JamTrack
import app.lobo.jam.JamTransport
import app.lobo.jam.JamTransportListener
import app.lobo.jam.JamTransportMode
import app.lobo.jam.LanJamClient
import app.lobo.jam.LanJamServer
import app.lobo.jam.OnlineJamClient
import app.myspoti.engine.R
import app.myspoti.host.android.AppLog
import com.music.spotui.data.entity.SongsModel
import com.music.spotui.di.Graph
import com.music.spotui.di.SongPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

/**
 * App-wide controller for **Lobo Jam** (Hybrid Online WebSocket + zero-server LAN listen-together).
 *
 * Bridges [LanJamServer] / [LanJamClient] / [OnlineJamClient] with [SongPlayer] and
 * [JamTrackResolver], maintaining NTP-style clock sync, echo-free bidirectional playback sync,
 * host permission enforcement, and automatic shared-queue progression.
 */
object LoboJamManager {
    const val BY_LOBO_JAM = "lobo jam"

    enum class ConnectionState {
        IDLE,
        CONNECTING,
        CONNECTED,
        RECONNECTING,
        ERROR,
    }

    data class UiState(
        val connection: ConnectionState = ConnectionState.IDLE,
        val room: JamRoomState? = null,
        val myMemberId: String = "",
        val invite: JamInvite? = null,
        val myMatchStatus: JamMatchStatus = JamMatchStatus.IDLE,
        val clockRttMs: Long = 0L,
        val lastBanner: String? = null,
        val lastError: String? = null,
    ) {
        val isActive: Boolean get() = connection != ConnectionState.IDLE && connection != ConnectionState.ERROR
        val isConnected: Boolean get() = connection == ConnectionState.CONNECTED && room != null
        val isHost: Boolean get() = room?.isHost(myMemberId) == true
        val canControlPlayback: Boolean get() = room?.canControlPlayback(myMemberId) == true
        val canModifyQueue: Boolean get() = room?.canModifyQueue(myMemberId) == true
        val memberCount: Int get() = room?.members?.size ?: 0
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val main = Handler(Looper.getMainLooper())
    private val clockSync = JamClockSync()

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    /** Global UI trigger so deep links or player badges can open [LoboJamSheet] from anywhere. */
    val sheetOpen = MutableStateFlow(false)

    val isActive: Boolean get() = _state.value.isActive
    val isConnected: Boolean get() = _state.value.isConnected

    @Volatile private var lanServer: LanJamServer? = null
    @Volatile private var transport: JamTransport? = null
    @Volatile private var pendingHello: JamClientMessage? = null
    @Volatile private var activeInviteDraft: JamInvite? = null

    private val suppressOutboundUntil = AtomicLong(0L)
    @Volatile private var lastAppliedRevision = -1L
    @Volatile private var lastAppliedTrackKey = ""
    @Volatile private var lastResolvedLocalUri = ""
    @Volatile private var lastDriftSeekAt = 0L
    @Volatile private var lastBroadcastTrackKey = ""
    @Volatile private var autoAdvancedTrackKey = ""

    private var syncMonitorJob: Job? = null
    private var pingJob: Job? = null
    private var resolveJob: Job? = null
    private var trackObserverStarted = false

    fun init(context: Context) {
        JamPreferences.init(context)
        _state.value = _state.value.copy(myMemberId = JamPreferences.memberId)
        startTrackObserver()
    }

    fun openSheet() {
        sheetOpen.value = true
    }

    fun closeSheet() {
        sheetOpen.value = false
    }

    // ── Hosting & Joining ──

    /** Starts a zero-server LAN Jam room on this device's Wi-Fi / Hotspot + advertises via mDNS. */
    fun hostLanRoom(
        context: Context,
        roomName: String,
        permissionMode: JamPermissionMode = JamPermissionMode.COLLABORATIVE,
    ) {
        leaveOrEndRoom(silent = true)
        val appCtx = context.applicationContext
        val name = JamPreferences.displayName
        val memberId = JamPreferences.memberId
        val code = JamInvite.generateRoomCode()
        val cleanRoomName = roomName.trim().ifBlank { "$name's Jam" }

        _state.value = UiState(
            connection = ConnectionState.CONNECTING,
            myMemberId = memberId,
        )

        scope.launch {
            val server = runCatching {
                LanJamServer(
                    roomCode = code,
                    roomName = cleanRoomName,
                    hostMemberId = memberId,
                    hostName = name,
                    hostSourceLabel = JamTrackResolver.currentSourceLabel(),
                    initialPermissionMode = permissionMode,
                    onHostState = { msg -> handleServerMessage(msg) },
                ).start()
            }.getOrElse { err ->
                AppLog.d("lobo-jam lan host failed: ${err.message}")
                _state.value = UiState(
                    connection = ConnectionState.ERROR,
                    myMemberId = memberId,
                    lastError = err.message ?: appCtx.getString(R.string.lobo_jam_lan_no_network),
                )
                return@launch
            }
            lanServer = server
            val inv = server.invite
            activeInviteDraft = inv
            clockSync.reset()
            LanJamDiscovery.advertise(appCtx, inv, name)
            _state.value = _state.value.copy(invite = inv)
            startBackgroundLoops(isLanHost = true)
            // Seed room with whatever is currently playing on the Host!
            seedCurrentTrackOnHost()
        }
    }

    /** Creates an Online Jam room on the configured WebSocket relay server. */
    fun hostOnlineRoom(
        context: Context,
        roomName: String,
        permissionMode: JamPermissionMode = JamPermissionMode.COLLABORATIVE,
        relayUrlOverride: String = JamPreferences.relayUrl,
    ) {
        val relay = relayUrlOverride.trim()
        if (relay.isBlank()) {
            _state.value = _state.value.copy(
                connection = ConnectionState.ERROR,
                lastError = context.getString(R.string.lobo_jam_relay_required),
            )
            return
        }
        JamPreferences.setRelayUrl(context, relay)
        leaveOrEndRoom(silent = true)
        val name = JamPreferences.displayName
        val memberId = JamPreferences.memberId
        val cleanRoomName = roomName.trim().ifBlank { "$name's Jam" }
        val code = JamInvite.generateRoomCode()

        val hello = JamClientMessage(
            type = JamClientMessage.HELLO,
            memberId = memberId,
            name = name,
            sourceLabel = JamTrackResolver.currentSourceLabel(),
            roomCode = code,
            roomName = cleanRoomName,
            role = "host",
            permissionMode = permissionMode,
        )
        pendingHello = hello
        activeInviteDraft = JamInvite(JamTransportMode.ONLINE, code, relayUrl = relay, roomName = cleanRoomName)
        connectTransport(OnlineJamClient(relay, transportListener), memberId)
    }

    /** Joins an existing Online or LAN Jam room from a parsed [JamInvite]. */
    fun joinRoom(context: Context, invite: JamInvite) {
        val resolvedRelay = invite.relayUrl.trim().ifBlank { JamPreferences.relayUrl.trim() }
        if (invite.mode == JamTransportMode.ONLINE && resolvedRelay.isBlank()) {
            _state.value = _state.value.copy(
                connection = ConnectionState.ERROR,
                lastError = context.getString(R.string.lobo_jam_relay_required),
            )
            return
        }
        if (invite.mode == JamTransportMode.LAN && (invite.host.isBlank() || invite.port <= 0)) {
            _state.value = _state.value.copy(
                connection = ConnectionState.ERROR,
                lastError = context.getString(R.string.lobo_jam_invalid_invite),
            )
            return
        }

        leaveOrEndRoom(silent = true)
        val memberId = JamPreferences.memberId
        val normalizedInvite = if (invite.mode == JamTransportMode.ONLINE) {
            invite.copy(relayUrl = resolvedRelay)
        } else invite

        pendingHello = JamClientMessage(
            type = JamClientMessage.HELLO,
            memberId = memberId,
            name = JamPreferences.displayName,
            sourceLabel = JamTrackResolver.currentSourceLabel(),
            roomCode = normalizedInvite.roomCode,
            token = normalizedInvite.token.ifBlank { null },
            role = "guest",
        )
        activeInviteDraft = normalizedInvite
        val clientTransport: JamTransport = if (normalizedInvite.mode == JamTransportMode.LAN) {
            LanJamClient(normalizedInvite.host, normalizedInvite.port, transportListener)
        } else {
            OnlineJamClient(resolvedRelay, transportListener)
        }
        connectTransport(clientTransport, memberId)
    }

    fun leaveOrEndRoom(silent: Boolean = false) {
        val wasActive = isActive
        syncMonitorJob?.cancel(); syncMonitorJob = null
        pingJob?.cancel(); pingJob = null
        resolveJob?.cancel(); resolveJob = null
        LanJamDiscovery.stopAdvertising()

        val srv = lanServer
        lanServer = null
        if (srv != null) {
            scope.launch { runCatching { srv.stop("Host ended the Jam") } }
        }
        val tr = transport
        transport = null
        if (tr != null) {
            scope.launch {
                runCatching { tr.send(JamClientMessage(type = JamClientMessage.LEAVE)) }
                runCatching { tr.close() }
            }
        }
        pendingHello = null
        activeInviteDraft = null
        lastAppliedRevision = -1L
        lastAppliedTrackKey = ""
        lastResolvedLocalUri = ""
        lastBroadcastTrackKey = ""
        autoAdvancedTrackKey = ""
        clockSync.reset()
        _state.value = UiState(myMemberId = JamPreferences.memberId)
        if (wasActive && !silent) {
            toast(Graph.app.getString(R.string.lobo_jam_left))
        }
    }

    // ── Room Controls & Queue Actions ──

    fun setPermissionMode(mode: JamPermissionMode) {
        sendAction(JamClientMessage(type = JamClientMessage.SET_PERMISSION, permissionMode = mode))
    }

    fun kickMember(targetMemberId: String) {
        sendAction(JamClientMessage(type = JamClientMessage.KICK_MEMBER, targetMemberId = targetMemberId))
    }

    fun transferHost(targetMemberId: String) {
        sendAction(JamClientMessage(type = JamClientMessage.TRANSFER_HOST, targetMemberId = targetMemberId))
    }

    /**
     * Adds [song] to the shared Lobo Jam queue. Returns true if dispatched to the active Jam.
     */
    fun enqueueSong(song: SongsModel, playNext: Boolean = false): Boolean {
        val st = _state.value
        if (!st.isConnected) return false
        if (!st.canModifyQueue) {
            toast(Graph.app.getString(R.string.lobo_jam_host_only_queue))
            return true
        }
        scope.launch {
            val base = JamTrackResolver.fromSong(song, st.myMemberId, JamPreferences.displayName)
            val enriched = JamTrackResolver.enrichIsrc(base)
            sendAction(JamClientMessage(type = JamClientMessage.QUEUE_ADD, track = enriched, playNext = playNext))
        }
        return true
    }

    fun removeQueueItem(queueItemId: String) {
        sendAction(JamClientMessage(type = JamClientMessage.QUEUE_REMOVE, queueItemId = queueItemId))
    }

    fun reorderQueue(fromIndex: Int, toIndex: Int) {
        sendAction(JamClientMessage(type = JamClientMessage.QUEUE_REORDER, fromIndex = fromIndex, toIndex = toIndex))
    }

    fun clearQueue() {
        sendAction(JamClientMessage(type = JamClientMessage.QUEUE_CLEAR))
    }

    fun playQueueItem(queueItemId: String) {
        if (!_state.value.canControlPlayback) {
            toast(Graph.app.getString(R.string.lobo_jam_host_only_control))
            return
        }
        sendAction(
            JamClientMessage(
                type = JamClientMessage.CONTROL,
                action = JamControlAction.PLAY_QUEUE_ITEM,
                queueItemId = queueItemId,
            ),
        )
    }

    fun requestResync() {
        val room = _state.value.room ?: return
        lastAppliedRevision = -1L
        lastAppliedTrackKey = ""
        applyRemotePlayback(room.playback, force = true)
    }

    // ── SongPlayer Hooks (Outbound Sync & Permission Guards) ──

    fun onUserPlay(by: String): Boolean {
        if (by == BY_LOBO_JAM || !isConnected || isSuppressingOutbound()) return false
        val st = _state.value
        if (!st.canControlPlayback) {
            toast(Graph.app.getString(R.string.lobo_jam_host_only_control))
            return true
        }
        sendAction(
            JamClientMessage(
                type = JamClientMessage.CONTROL,
                action = JamControlAction.PLAY,
                positionMs = SongPlayer.getCurrentPosition(),
            ),
        )
        return false
    }

    fun onUserPause(by: String): Boolean {
        if (by == BY_LOBO_JAM || !isConnected || isSuppressingOutbound()) return false
        val st = _state.value
        if (!st.canControlPlayback) {
            toast(Graph.app.getString(R.string.lobo_jam_host_only_control))
            return true
        }
        sendAction(
            JamClientMessage(
                type = JamClientMessage.CONTROL,
                action = JamControlAction.PAUSE,
                positionMs = SongPlayer.getCurrentPosition(),
            ),
        )
        return false
    }

    fun onUserSeek(targetMs: Long): Boolean {
        if (!isConnected || isSuppressingOutbound()) return false
        val st = _state.value
        if (!st.canControlPlayback) {
            toast(Graph.app.getString(R.string.lobo_jam_host_only_control))
            return true
        }
        sendAction(
            JamClientMessage(
                type = JamClientMessage.CONTROL,
                action = JamControlAction.SEEK,
                positionMs = targetMs,
            ),
        )
        return false
    }

    /** Intercepts `SongPlayer.next()` when a shared Jam queue item should lead or guest lacks permission. */
    fun onUserNext(by: String): Boolean {
        if (by == BY_LOBO_JAM || !isConnected || isSuppressingOutbound()) return false
        val st = _state.value
        if (!st.canControlPlayback) {
            toast(Graph.app.getString(R.string.lobo_jam_host_only_control))
            return true
        }
        if (st.room?.queue?.isNotEmpty() == true) {
            sendAction(JamClientMessage(type = JamClientMessage.CONTROL, action = JamControlAction.NEXT))
            return true
        }
        return false
    }

    /** Intercepts `SongPlayer.previous()` when shared Jam history applies or guest lacks permission. */
    fun onUserPrevious(by: String): Boolean {
        if (by == BY_LOBO_JAM || !isConnected || isSuppressingOutbound()) return false
        val st = _state.value
        if (!st.canControlPlayback) {
            toast(Graph.app.getString(R.string.lobo_jam_host_only_control))
            return true
        }
        if (st.room?.history?.isNotEmpty() == true || SongPlayer.getCurrentPosition() > 3_000L) {
            sendAction(JamClientMessage(type = JamClientMessage.CONTROL, action = JamControlAction.PREVIOUS))
            return true
        }
        return false
    }

    // ── Internals: Transport & Protocol Handling ──

    private fun connectTransport(clientTransport: JamTransport, memberId: String) {
        transport = clientTransport
        clockSync.reset()
        _state.value = UiState(
            connection = ConnectionState.CONNECTING,
            myMemberId = memberId,
            invite = activeInviteDraft,
        )
        clientTransport.connect()
    }

    private val transportListener = object : JamTransportListener {
        override fun onConnected() {
            pendingHello?.let { transport?.send(it) }
        }

        override fun onMessage(message: JamServerMessage) {
            handleServerMessage(message)
        }

        override fun onDisconnected(reason: String, willReconnect: Boolean) {
            if (transport == null) return
            if (willReconnect) {
                _state.value = _state.value.copy(
                    connection = ConnectionState.RECONNECTING,
                    lastBanner = reason,
                )
            } else {
                syncMonitorJob?.cancel()
                pingJob?.cancel()
                transport = null
                _state.value = _state.value.copy(
                    connection = ConnectionState.ERROR,
                    room = null,
                    lastError = reason,
                )
            }
        }
    }

    private fun handleServerMessage(msg: JamServerMessage) {
        val localNow = System.currentTimeMillis()
        when (msg.type) {
            JamServerMessage.PONG -> {
                val sent = msg.clientSentMs ?: return
                val srv = msg.serverTimeMs ?: return
                clockSync.recordPong(sent, srv, localNow)
                _state.value = _state.value.copy(clockRttMs = clockSync.lastRttMs)
            }

            JamServerMessage.WELCOME -> {
                val room = msg.room ?: return
                msg.serverTimeMs?.let { clockSync.seedFromServerTime(it, localNow) }
                val memberId = msg.memberId?.ifBlank { JamPreferences.memberId } ?: JamPreferences.memberId
                val finalInvite = when (room.mode) {
                    JamTransportMode.LAN -> lanServer?.invite ?: activeInviteDraft?.copy(
                        roomCode = room.roomCode,
                        roomName = room.roomName,
                        token = msg.inviteToken.orEmpty().ifBlank { activeInviteDraft?.token.orEmpty() },
                    )
                    JamTransportMode.ONLINE -> JamInvite(
                        mode = JamTransportMode.ONLINE,
                        roomCode = room.roomCode,
                        relayUrl = activeInviteDraft?.relayUrl.orEmpty().ifBlank { JamPreferences.relayUrl },
                        roomName = room.roomName,
                    )
                }
                activeInviteDraft = finalInvite
                _state.value = _state.value.copy(
                    connection = ConnectionState.CONNECTED,
                    room = room,
                    myMemberId = memberId,
                    invite = finalInvite,
                    lastError = null,
                )
                if (lanServer == null) {
                    startBackgroundLoops(isLanHost = false)
                }
                if (room.isHost(memberId) && room.playback.track == null) {
                    seedCurrentTrackOnHost()
                } else if (room.playback.track != null) {
                    applyRemotePlayback(room.playback, force = true)
                }
            }

            JamServerMessage.ROOM_STATE -> {
                val room = msg.room ?: return
                msg.serverTimeMs?.let { clockSync.seedFromServerTime(it, localNow) }
                val banner = if (!msg.actorName.isNullOrBlank() && !msg.eventSummary.isNullOrBlank()) {
                    "${msg.actorName} ${msg.eventSummary}"
                } else _state.value.lastBanner
                _state.value = _state.value.copy(
                    connection = ConnectionState.CONNECTED,
                    room = room,
                    lastBanner = banner,
                    lastError = null,
                )
                applyRemotePlayback(room.playback, force = false)
            }

            JamServerMessage.ERROR -> {
                val text = msg.message ?: msg.code ?: "Jam error"
                AppLog.d("lobo-jam error: ${msg.code} $text")
                _state.value = _state.value.copy(lastError = text)
                toast(text)
            }

            JamServerMessage.ROOM_CLOSED -> {
                val reason = msg.reason?.ifBlank { null } ?: Graph.app.getString(R.string.lobo_jam_room_closed)
                leaveOrEndRoom(silent = true)
                _state.value = _state.value.copy(lastBanner = reason)
                toast(reason)
            }
        }
    }

    private fun sendAction(msg: JamClientMessage) {
        val srv = lanServer
        if (srv != null) {
            scope.launch { srv.dispatchHostAction(msg) }
        } else {
            scope.launch { transport?.send(msg) }
        }
    }

    private fun seedCurrentTrackOnHost() {
        scope.launch {
            val captured = JamTrackResolver.captureCurrentTrack(JamPreferences.memberId, JamPreferences.displayName)
                ?: return@launch
            val enriched = JamTrackResolver.enrichIsrc(captured)
            lastBroadcastTrackKey = enriched.recordingKey()
            lastAppliedTrackKey = enriched.recordingKey()
            sendAction(
                JamClientMessage(
                    type = JamClientMessage.SET_PLAYBACK,
                    track = enriched,
                    isPlaying = SongPlayer.isPlaying(),
                    positionMs = SongPlayer.getCurrentPosition(),
                    reason = "started session",
                ),
            )
        }
    }

    /** Watches [SongPlayer.nowPlaying] across Spotify, YTM, and LocalPlayer for user-initiated track changes. */
    private fun startTrackObserver() {
        if (trackObserverStarted) return
        trackObserverStarted = true
        scope.launch(Dispatchers.Main.immediate) {
            snapshotFlow {
                val np = SongPlayer.nowPlaying.value
                val title = Graph.currentSongState.title.value
                Triple(np.uri, title, Graph.currentSongState.singer.value)
            }.distinctUntilChanged().collectLatest { (uri, title, _) ->
                if (uri.isBlank() || title.isBlank()) return@collectLatest
                val st = _state.value
                if (!st.isConnected || isSuppressingOutbound()) return@collectLatest
                if (!st.canControlPlayback) return@collectLatest
                if (uri == lastResolvedLocalUri) return@collectLatest
                // Small debounce so rapid track skips broadcast only the landed track.
                delay(350L)
                if (!isConnected || isSuppressingOutbound() || uri == lastResolvedLocalUri) return@collectLatest
                val captured = JamTrackResolver.captureCurrentTrack(st.myMemberId, JamPreferences.displayName)
                    ?: return@collectLatest
                val key = captured.recordingKey()
                val roomKey = _state.value.room?.playback?.track?.recordingKey().orEmpty()
                if (key == roomKey || key == lastBroadcastTrackKey) return@collectLatest
                lastBroadcastTrackKey = key
                val enriched = withContext(Dispatchers.IO) { JamTrackResolver.enrichIsrc(captured) }
                sendAction(
                    JamClientMessage(
                        type = JamClientMessage.SET_PLAYBACK,
                        track = enriched,
                        isPlaying = SongPlayer.isPlaying(),
                        positionMs = SongPlayer.getCurrentPosition(),
                    ),
                )
            }
        }
    }

    private fun startBackgroundLoops(isLanHost: Boolean) {
        pingJob?.cancel()
        if (!isLanHost) {
            pingJob = scope.launch {
                // Burst 3 quick pings on join for sharp clock offset lock, then every 8 s.
                repeat(3) {
                    if (!isActive || !isConnected) return@launch
                    transport?.send(JamClientMessage(type = JamClientMessage.PING, clientSentMs = System.currentTimeMillis()))
                    delay(1_000L)
                }
                while (isActive && isConnected) {
                    delay(8_000L)
                    transport?.send(JamClientMessage(type = JamClientMessage.PING, clientSentMs = System.currentTimeMillis()))
                }
            }
        }

        syncMonitorJob?.cancel()
        syncMonitorJob = scope.launch {
            while (isActive && isConnected) {
                delay(2_500L)
                val st = _state.value
                val room = st.room ?: continue
                val pb = room.playback
                val track = pb.track ?: continue

                // Host auto-advances the shared Jam queue when the current track finishes naturally.
                if (st.isHost && pb.isPlaying && room.queue.isNotEmpty()) {
                    val dur = SongPlayer.getDuration().takeIf { it > 0L } ?: track.durationMs
                    val pos = SongPlayer.getCurrentPosition()
                    val key = "${track.recordingKey()}@${pb.revision}"
                    if (dur > 5_000L && pos >= dur - 1_200L && autoAdvancedTrackKey != key) {
                        autoAdvancedTrackKey = key
                        sendAction(JamClientMessage(type = JamClientMessage.CONTROL, action = JamControlAction.NEXT))
                        continue
                    }
                }

                // Drift correction on all synced participants while actively playing.
                if (JamPreferences.driftSyncEnabled && pb.isPlaying && !SongPlayer.isBuffering && !SongPlayer.routing) {
                    val localKey = JamTrackResolver.captureCurrentTrack()?.recordingKey().orEmpty()
                    val sameSong = localKey == track.recordingKey() || lastAppliedTrackKey == track.recordingKey()
                    if (!sameSong) continue
                    val expected = clockSync.expectedPositionMs(pb)
                    val localPos = SongPlayer.getCurrentPosition()
                    val nowEl = SystemClock.elapsedRealtime()
                    if (nowEl - lastDriftSeekAt >= 6_000L && JamClockSync.shouldSeekToCorrect(localPos, expected, explicitJump = false)) {
                        lastDriftSeekAt = nowEl
                        AppLog.d("lobo-jam drift: local=${localPos}ms expected=${expected}ms -> seeking")
                        withContext(Dispatchers.Main) {
                            runAsRemote(1_800L) { SongPlayer.seekTo(expected) }
                        }
                    }
                }
            }
        }
    }

    private fun applyRemotePlayback(playback: JamPlaybackState, force: Boolean) {
        if (!force && playback.revision <= lastAppliedRevision) return
        lastAppliedRevision = playback.revision
        val track = playback.track ?: return
        val key = track.recordingKey()
        val expectedPos = clockSync.expectedPositionMs(playback)
        val trackChanged = force || key != lastAppliedTrackKey

        if (trackChanged) {
            lastAppliedTrackKey = key
            lastBroadcastTrackKey = key
            // If this device is already playing that exact track (e.g. Host echoed back its own change),
            // avoid restarting it from scratch — just verify play/pause & position.
            val currentLocal = JamTrackResolver.captureCurrentTrack()
            if (!force && currentLocal != null && currentLocal.recordingKey() == key) {
                reportMatchStatus(JamMatchStatus.SYNCED)
                syncPlayStateAndPosition(playback, expectedPos, explicitJump = false)
                return
            }

            resolveJob?.cancel()
            reportMatchStatus(JamMatchStatus.RESOLVING)
            resolveJob = scope.launch {
                val resolved = JamTrackResolver.resolvePlayable(track)
                if (resolved == null) {
                    AppLog.d("lobo-jam: could not resolve '${track.title}' by '${track.artist}' on local source")
                    reportMatchStatus(JamMatchStatus.UNAVAILABLE)
                    toast(Graph.app.getString(R.string.lobo_jam_track_unavailable, track.title))
                    return@launch
                }
                val latestPb = _state.value.room?.playback ?: playback
                if (latestPb.track?.recordingKey() != key) return@launch
                val posNow = clockSync.expectedPositionMs(latestPb)
                lastResolvedLocalUri = resolved.playUri.removePrefix(com.music.spotui.data.catalog.CatalogRuntime.PLAY_PREFIX)
                reportMatchStatus(JamMatchStatus.SYNCED)
                withContext(Dispatchers.Main) {
                    runAsRemote(3_500L) {
                        SongPlayer.playSong(
                            song = resolved.playUri,
                            songs = listOf(resolved.song),
                            positionMs = posNow,
                            alone = true,
                        )
                    }
                }
                if (!latestPb.isPlaying) {
                    delay(1_000L)
                    val stillPaused = _state.value.room?.playback?.isPlaying == false
                    if (stillPaused) {
                        withContext(Dispatchers.Main) {
                            runAsRemote(1_800L) { SongPlayer.pause(by = BY_LOBO_JAM) }
                        }
                    }
                }
            }
        } else {
            syncPlayStateAndPosition(playback, expectedPos, explicitJump = true)
        }
    }

    private fun syncPlayStateAndPosition(playback: JamPlaybackState, expectedPos: Long, explicitJump: Boolean) {
        main.post {
            runAsRemote(1_800L) {
                val localPlaying = SongPlayer.isPlaying()
                if (playback.isPlaying && !localPlaying) {
                    SongPlayer.play(by = BY_LOBO_JAM)
                } else if (!playback.isPlaying && localPlaying) {
                    SongPlayer.pause(by = BY_LOBO_JAM)
                }
                val localPos = SongPlayer.getCurrentPosition()
                if (JamClockSync.shouldSeekToCorrect(localPos, expectedPos, explicitJump = explicitJump)) {
                    lastDriftSeekAt = SystemClock.elapsedRealtime()
                    SongPlayer.seekTo(expectedPos)
                }
            }
        }
    }

    private fun reportMatchStatus(status: JamMatchStatus) {
        _state.value = _state.value.copy(myMatchStatus = status)
        sendAction(
            JamClientMessage(
                type = JamClientMessage.MEMBER_STATUS,
                matchStatus = status,
                sourceLabel = JamTrackResolver.currentSourceLabel(),
            ),
        )
    }

    private fun isSuppressingOutbound(): Boolean = SystemClock.elapsedRealtime() < suppressOutboundUntil.get()

    private inline fun runAsRemote(windowMs: Long, block: () -> Unit) {
        val until = SystemClock.elapsedRealtime() + windowMs
        suppressOutboundUntil.updateAndGet { prev -> maxOf(prev, until) }
        block()
    }

    private fun toast(message: String) {
        main.post { Toast.makeText(Graph.app, message, Toast.LENGTH_SHORT).show() }
    }
}

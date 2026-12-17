package app.lobo.jam

import kotlinx.serialization.encodeToString
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** Callbacks delivered by a [JamTransport] (LAN client or Online WebSocket client). */
interface JamTransportListener {
    fun onConnected()
    fun onMessage(message: JamServerMessage)
    fun onDisconnected(reason: String, willReconnect: Boolean)
}

interface JamTransport {
    fun connect()
    fun send(message: JamClientMessage): Boolean
    fun close()
}

/**
 * Length-prefixed UTF-8 JSON framing over plain TCP sockets for LAN Jam.
 * Works across Android devices on Wi-Fi / Hotspot without cleartext HTTP restrictions.
 */
internal object LanFrameCodec {
    private const val MAX_FRAME_BYTES = 512 * 1024

    @Throws(IOException::class)
    fun write(out: DataOutputStream, text: String) {
        val bytes = text.encodeToByteArray()
        if (bytes.size > MAX_FRAME_BYTES) throw IOException("Frame too large: ${bytes.size}")
        out.writeInt(bytes.size)
        out.write(bytes)
        out.flush()
    }

    @Throws(IOException::class)
    fun read(input: DataInputStream): String? {
        val length = try {
            input.readInt()
        } catch (_: EOFException) {
            return null
        }
        if (length <= 0 || length > MAX_FRAME_BYTES) {
            throw IOException("Invalid frame length: $length")
        }
        val bytes = ByteArray(length)
        input.readFully(bytes)
        return bytes.decodeToString()
    }
}

/**
 * Embedded LAN Jam server running on the Host device.
 *
 * Accepts multiple Lobo guests over framed TCP sockets on the local network while allowing
 * the Host itself to dispatch actions locally with zero loopback overhead.
 */
class LanJamServer(
    val roomCode: String,
    val roomName: String,
    val hostMemberId: String,
    hostName: String,
    hostSourceLabel: String,
    initialPermissionMode: JamPermissionMode = JamPermissionMode.COLLABORATIVE,
    val token: String = JamInvite.generateToken(),
    bindAddress: String? = JamInvite.localLanAddress(),
    bindPort: Int = 0,
    private val onHostState: (JamServerMessage) -> Unit,
) {
    private class ClientConn(
        val memberId: String,
        val socket: Socket,
        val out: DataOutputStream,
    ) {
        private val writeLock = Any()

        fun send(msg: JamServerMessage): Boolean = synchronized(writeLock) {
            runCatching {
                LanFrameCodec.write(out, JamJson.encodeToString(msg))
                true
            }.getOrDefault(false)
        }

        fun closeQuietly() {
            runCatching { socket.close() }
        }
    }

    private val hostIp = bindAddress ?: throw IOException("No local Wi-Fi or Hotspot address found.")
    private val serverSocket = ServerSocket().apply {
        reuseAddress = true
        soTimeout = 1_500
        bind(InetSocketAddress(InetAddress.getByName(hostIp), bindPort))
    }
    private val engine = JamRoomEngine(
        roomCode = roomCode,
        roomName = roomName,
        mode = JamTransportMode.LAN,
        initialHostId = hostMemberId,
        initialPermissionMode = initialPermissionMode,
    )
    private val clients = ConcurrentHashMap<String, ClientConn>()
    private val closed = AtomicBoolean(false)

    val port: Int get() = serverSocket.localPort
    val address: String get() = hostIp
    val invite: JamInvite
        get() = JamInvite(
            mode = JamTransportMode.LAN,
            roomCode = roomCode,
            host = hostIp,
            port = port,
            token = token,
            roomName = roomName,
        )

    init {
        engine.join(hostMemberId, hostName, hostSourceLabel, requestHost = true)
    }

    fun start(): LanJamServer {
        val welcome = JamServerMessage(
            type = JamServerMessage.WELCOME,
            memberId = hostMemberId,
            room = engine.snapshot(),
            serverTimeMs = System.currentTimeMillis(),
            inviteToken = token,
        )
        onHostState(welcome)
        Thread({ acceptLoop() }, "lobo-lan-jam-accept").apply {
            isDaemon = true
            start()
        }
        return this
    }

    /** Executes an action from the Host itself and broadcasts the resulting room state. */
    fun dispatchHostAction(message: JamClientMessage) {
        if (closed.get()) return
        val result = engine.handle(hostMemberId, message)
        applyResult(hostMemberId, result, senderConn = null)
    }

    fun currentState(): JamRoomState = engine.snapshot()

    fun stop(reason: String = "Host ended the Jam") {
        if (!closed.compareAndSet(false, true)) return
        val closeMsg = JamServerMessage(
            type = JamServerMessage.ROOM_CLOSED,
            reason = reason,
            serverTimeMs = System.currentTimeMillis(),
        )
        clients.values.forEach { conn ->
            conn.send(closeMsg)
            conn.closeQuietly()
        }
        clients.clear()
        runCatching { serverSocket.close() }
    }

    private fun acceptLoop() {
        while (!closed.get()) {
            val socket = try {
                serverSocket.accept()
            } catch (_: java.net.SocketTimeoutException) {
                continue
            } catch (_: IOException) {
                if (closed.get()) break else continue
            }
            Thread({ handleClient(socket) }, "lobo-lan-jam-client").apply {
                isDaemon = true
                start()
            }
        }
    }

    private fun handleClient(socket: Socket) {
        var joinedMemberId: String? = null
        var conn: ClientConn? = null
        try {
            socket.tcpNoDelay = true
            socket.soTimeout = 15_000
            val input = DataInputStream(socket.getInputStream().buffered())
            val out = DataOutputStream(socket.getOutputStream().buffered())

            val firstRaw = LanFrameCodec.read(input) ?: return
            val hello = runCatching { JamJson.decodeFromString<JamClientMessage>(firstRaw) }.getOrNull()
            if (hello == null || hello.type != JamClientMessage.HELLO) {
                LanFrameCodec.write(out, JamJson.encodeToString(JamServerMessage(type = JamServerMessage.ERROR, code = "expected_hello", message = "Handshake required.")))
                return
            }
            val exactCode = hello.roomCode.orEmpty().equals(roomCode, ignoreCase = true)
            val authOk = when {
                token.isBlank() -> exactCode
                hello.token.isNullOrBlank() -> exactCode
                else -> hello.token == token && (exactCode || hello.roomCode.orEmpty().equals("LAN", ignoreCase = true))
            }
            if (!authOk) {
                LanFrameCodec.write(out, JamJson.encodeToString(JamServerMessage(type = JamServerMessage.ERROR, code = "invalid_invite", message = "Invalid room code or invite token.")))
                return
            }
            val memberId = hello.memberId?.trim()?.takeIf { it.isNotBlank() && it != hostMemberId }
                ?: "guest-${System.nanoTime()}"
            val joinResult = engine.join(
                memberId = memberId,
                name = hello.name.orEmpty(),
                sourceLabel = hello.sourceLabel.orEmpty(),
                requestHost = false,
            )
            if (joinResult is JamRoomEngine.Result.Rejected) {
                LanFrameCodec.write(out, JamJson.encodeToString(JamServerMessage(type = JamServerMessage.ERROR, code = joinResult.code, message = joinResult.message)))
                return
            }

            joinedMemberId = memberId
            val clientConn = ClientConn(memberId, socket, out)
            conn = clientConn
            clients.put(memberId, clientConn)?.closeQuietly()

            // Send WELCOME directly to this guest, then broadcast updated participant list.
            val now = System.currentTimeMillis()
            clientConn.send(
                JamServerMessage(
                    type = JamServerMessage.WELCOME,
                    memberId = memberId,
                    room = engine.snapshot(),
                    serverTimeMs = now,
                    inviteToken = token,
                ),
            )
            if (joinResult is JamRoomEngine.Result.Broadcast) {
                broadcastState(joinResult.room, joinResult.actorName, joinResult.summary, excludeMemberId = memberId)
            }

            socket.soTimeout = 45_000
            while (!closed.get()) {
                val raw = LanFrameCodec.read(input) ?: break
                val msg = runCatching { JamJson.decodeFromString<JamClientMessage>(raw) }.getOrNull() ?: continue
                val res = engine.handle(memberId, msg)
                applyResult(memberId, res, senderConn = clientConn)
                if (msg.type == JamClientMessage.LEAVE) break
            }
        } catch (_: IOException) {
            // Client disconnected or timed out.
        } finally {
            val leftId = joinedMemberId
            if (leftId != null && conn != null) {
                val removed = clients.remove(leftId, conn)
                if (removed && !closed.get()) {
                    val leftRes = engine.leave(leftId)
                    applyResult(leftId, leftRes, senderConn = null)
                }
            }
            runCatching { socket.close() }
        }
    }

    private fun applyResult(memberId: String, result: JamRoomEngine.Result, senderConn: ClientConn?) {
        when (result) {
            is JamRoomEngine.Result.Broadcast -> broadcastState(result.room, result.actorName, result.summary)
            is JamRoomEngine.Result.Unicast -> {
                if (senderConn != null) senderConn.send(result.message)
                else if (memberId == hostMemberId) onHostState(result.message)
            }
            is JamRoomEngine.Result.Rejected -> {
                val err = JamServerMessage(
                    type = JamServerMessage.ERROR,
                    code = result.code,
                    message = result.message,
                    serverTimeMs = System.currentTimeMillis(),
                )
                if (senderConn != null) senderConn.send(err)
                else if (memberId == hostMemberId) onHostState(err)
            }
            is JamRoomEngine.Result.KickAndBroadcast -> {
                clients.remove(result.kickedMemberId)?.let { kicked ->
                    kicked.send(JamServerMessage(type = JamServerMessage.ROOM_CLOSED, reason = result.kickReason, serverTimeMs = System.currentTimeMillis()))
                    kicked.closeQuietly()
                }
                broadcastState(result.room, result.actorName, result.summary)
            }
            is JamRoomEngine.Result.RoomClosed -> stop(result.reason)
            JamRoomEngine.Result.NoOp -> Unit
        }
    }

    private fun broadcastState(
        room: JamRoomState,
        actorName: String,
        summary: String,
        excludeMemberId: String? = null,
    ) {
        val msg = JamServerMessage(
            type = JamServerMessage.ROOM_STATE,
            room = room,
            serverTimeMs = room.serverTimeMs,
            actorName = actorName,
            eventSummary = summary,
        )
        if (excludeMemberId != hostMemberId) {
            onHostState(msg)
        }
        clients.forEach { (id, conn) ->
            if (id != excludeMemberId) {
                if (!conn.send(msg)) {
                    conn.closeQuietly()
                }
            }
        }
    }
}

/** TCP guest transport connecting to a [LanJamServer] on the local Wi-Fi / Hotspot. */
class LanJamClient(
    private val host: String,
    private val port: Int,
    private val listener: JamTransportListener,
) : JamTransport {
    private val closed = AtomicBoolean(false)
    private val writeLock = Any()
    @Volatile private var socket: Socket? = null
    @Volatile private var out: DataOutputStream? = null

    override fun connect() {
        Thread({ runLoop() }, "lobo-lan-jam-guest").apply {
            isDaemon = true
            start()
        }
    }

    private fun runLoop() {
        var attempt = 0
        while (!closed.get()) {
            try {
                val s = Socket()
                s.tcpNoDelay = true
                s.connect(InetSocketAddress(host, port), 8_000)
                s.soTimeout = 45_000
                val input = DataInputStream(s.getInputStream().buffered())
                val output = DataOutputStream(s.getOutputStream().buffered())
                synchronized(writeLock) {
                    socket = s
                    out = output
                }
                attempt = 0
                listener.onConnected()
                while (!closed.get()) {
                    val raw = LanFrameCodec.read(input) ?: break
                    val msg = runCatching { JamJson.decodeFromString<JamServerMessage>(raw) }.getOrNull() ?: continue
                    listener.onMessage(msg)
                    if (msg.type == JamServerMessage.ROOM_CLOSED) {
                        closed.set(true)
                        break
                    }
                }
                if (closed.get()) {
                    listener.onDisconnected("Closed", willReconnect = false)
                    break
                }
                throw IOException("Connection closed by host")
            } catch (e: IOException) {
                closeSocketOnly()
                if (closed.get()) {
                    listener.onDisconnected("Closed", willReconnect = false)
                    break
                }
                attempt++
                if (attempt > MAX_RECONNECT_ATTEMPTS) {
                    closed.set(true)
                    listener.onDisconnected(e.message ?: "Lost connection to LAN host", willReconnect = false)
                    break
                }
                listener.onDisconnected(e.message ?: "Reconnecting...", willReconnect = true)
                try {
                    Thread.sleep((attempt * 1_500L).coerceAtMost(6_000L))
                } catch (_: InterruptedException) {
                    break
                }
            }
        }
        closeSocketOnly()
    }

    override fun send(message: JamClientMessage): Boolean = synchronized(writeLock) {
        val output = out ?: return false
        runCatching {
            LanFrameCodec.write(output, JamJson.encodeToString(message))
            true
        }.getOrDefault(false)
    }

    override fun close() {
        if (closed.compareAndSet(false, true)) {
            closeSocketOnly()
        }
    }

    private fun closeSocketOnly() {
        synchronized(writeLock) {
            out = null
            runCatching { socket?.close() }
            socket = null
        }
    }

    companion object {
        private const val MAX_RECONNECT_ATTEMPTS = 4
    }
}

/** Online WebSocket transport connecting to a Lobo Jam relay server (`wss://...` or dev `ws://...`). */
class OnlineJamClient(
    private val relayUrl: String,
    private val listener: JamTransportListener,
    private val client: OkHttpClient = defaultClient(),
) : JamTransport {
    private val closed = AtomicBoolean(false)
    @Volatile private var ws: WebSocket? = null
    @Volatile private var reconnectAttempt = 0

    override fun connect() {
        if (closed.get()) return
        val normalized = normalizeWsUrl(relayUrl)
        val req = Request.Builder().url(normalized).build()
        ws = client.newWebSocket(
            req,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    reconnectAttempt = 0
                    listener.onConnected()
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    val msg = runCatching { JamJson.decodeFromString<JamServerMessage>(text) }.getOrNull() ?: return
                    listener.onMessage(msg)
                    if (msg.type == JamServerMessage.ROOM_CLOSED) {
                        closed.set(true)
                        webSocket.close(1000, "room closed")
                    }
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(1000, null)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (closed.get() || code == 1000) {
                        closed.set(true)
                        listener.onDisconnected(reason.ifBlank { "Closed" }, willReconnect = false)
                    } else {
                        scheduleReconnect(reason.ifBlank { "Connection closed ($code)" })
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (closed.get()) {
                        listener.onDisconnected("Closed", willReconnect = false)
                    } else {
                        scheduleReconnect(t.message ?: t.javaClass.simpleName)
                    }
                }
            },
        )
    }

    private fun scheduleReconnect(reason: String) {
        reconnectAttempt++
        if (reconnectAttempt > MAX_RECONNECT_ATTEMPTS) {
            closed.set(true)
            listener.onDisconnected(reason, willReconnect = false)
            return
        }
        listener.onDisconnected(reason, willReconnect = true)
        val delayMs = (1_500L * (1L shl (reconnectAttempt - 1).coerceAtMost(3))).coerceAtMost(10_000L)
        Thread({
            try {
                Thread.sleep(delayMs)
            } catch (_: InterruptedException) {
                return@Thread
            }
            if (!closed.get()) connect()
        }, "lobo-online-jam-reconnect").apply {
            isDaemon = true
            start()
        }
    }

    override fun send(message: JamClientMessage): Boolean {
        val current = ws ?: return false
        return runCatching { current.send(JamJson.encodeToString(message)) }.getOrDefault(false)
    }

    override fun close() {
        if (closed.compareAndSet(false, true)) {
            runCatching { ws?.close(1000, "bye") }
            ws = null
        }
    }

    companion object {
        private const val MAX_RECONNECT_ATTEMPTS = 5

        fun normalizeWsUrl(raw: String): String {
            val trimmed = raw.trim()
            return when {
                trimmed.startsWith("wss://", ignoreCase = true) -> trimmed
                trimmed.startsWith("ws://", ignoreCase = true) -> trimmed
                trimmed.startsWith("https://", ignoreCase = true) -> "wss://" + trimmed.substring(8)
                trimmed.startsWith("http://", ignoreCase = true) -> "ws://" + trimmed.substring(7)
                else -> "wss://$trimmed"
            }
        }

        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS) // WebSockets stay open indefinitely
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
    }
}

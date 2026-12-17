package app.lobo.band

import kotlinx.serialization.encodeToString
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

/**
 * NTP-style clock offset estimator for Band Sync so every musician's phone starts the count-in,
 * metronome click, and song stems at the exact same synchronized millisecond.
 */
class BandClockSync(
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val windowSize: Int = 9,
) {
    private data class Sample(val offsetMs: Long, val rttMs: Long)

    private val lock = Any()
    private val samples = ArrayDeque<Sample>()

    @Volatile var offsetMs: Long = 0L
        private set

    @Volatile var bestRttMs: Long = 0L
        private set

    fun reset() = synchronized(lock) {
        samples.clear()
        offsetMs = 0L
        bestRttMs = 0L
    }

    fun recordPong(
        clientSentMs: Long,
        serverRecvMs: Long,
        serverSentMs: Long,
        clientRecvMs: Long = clockMs(),
    ): Long {
        val rtt = ((clientRecvMs - clientSentMs) - (serverSentMs - serverRecvMs)).coerceAtLeast(0L)
        val offset = ((serverRecvMs - clientSentMs) + (serverSentMs - clientRecvMs)) / 2L
        synchronized(lock) {
            samples.addLast(Sample(offset, rtt))
            while (samples.size > windowSize) samples.removeFirst()
            val sorted = samples.sortedBy { it.rttMs }
            val keep = maxOf(1, (sorted.size + 1) / 2)
            val best = sorted.take(keep)
            offsetMs = best.map { it.offsetMs }.sorted()[best.size / 2]
            bestRttMs = best.first().rttMs
        }
        return offsetMs
    }

    /** Current time on the Band Leader's clock (epoch ms). */
    fun serverNowMs(localNowMs: Long = clockMs()): Long = localNowMs + offsetMs

    /** Converts a future Band Leader timestamp [targetServerMs] to local delay in ms. */
    fun delayUntilServerMs(targetServerMs: Long, localNowMs: Long = clockMs()): Long =
        targetServerMs - serverNowMs(localNowMs)
}

/** Utility helpers for LAN Band room codes, tokens, and local Wi-Fi/Hotspot IP detection. */
object BandNetworkUtil {
    private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val rng = SecureRandom()

    fun generateRoomCode(length: Int = 6): String = buildString(length) {
        repeat(length) { append(CODE_ALPHABET[rng.nextInt(CODE_ALPHABET.length)]) }
    }

    fun generateToken(): String {
        val bytes = ByteArray(12)
        rng.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun localLanAddress(): String? {
        return runCatching {
            val ifaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            val candidates = ArrayList<Pair<Int, String>>()
            for (iface in ifaces) {
                if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                val name = iface.name.lowercase()
                val prio = when {
                    name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("swlan") -> 0
                    name.startsWith("eth") || name.startsWith("en") -> 1
                    else -> 2
                }
                for (addr in iface.inetAddresses.toList()) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                        candidates.add(prio to (addr.hostAddress ?: continue))
                    }
                }
            }
            candidates.sortedBy { it.first }.firstOrNull()?.second
        }.getOrNull()
    }
}

internal object BandFrameCodec {
    private const val MAX_FRAME_BYTES = 512 * 1024

    @Throws(IOException::class)
    fun write(out: DataOutputStream, text: String) {
        val bytes = text.encodeToByteArray()
        if (bytes.size > MAX_FRAME_BYTES) throw IOException("Band frame too large: ${bytes.size}")
        out.writeInt(bytes.size)
        out.write(bytes)
        out.flush()
    }

    @Throws(IOException::class)
    fun read(input: DataInputStream): String? {
        val len = try {
            input.readInt()
        } catch (_: EOFException) {
            return null
        }
        if (len <= 0 || len > MAX_FRAME_BYTES) throw IOException("Invalid band frame length: $len")
        val bytes = ByteArray(len)
        input.readFully(bytes)
        return bytes.decodeToString()
    }
}

/**
 * Lightweight LAN raw-file server embedded on the Band Leader's phone so band members can
 * automatically pull the active song's audio file over local Wi-Fi / Hotspot in ~1 second
 * (token-authenticated via a tiny binary handshake, zero HTTP cleartext issues!).
 */
class BandLanAudioServer(
    bindAddress: String,
    private val expectedToken: String,
    bindPort: Int = 0,
) {
    @Volatile private var currentSongId: String = ""
    @Volatile private var currentFile: File? = null
    private val closed = AtomicBoolean(false)
    private val serverSocket = ServerSocket().apply {
        reuseAddress = true
        soTimeout = 1_500
        bind(InetSocketAddress(InetAddress.getByName(bindAddress), bindPort))
    }

    val port: Int get() = serverSocket.localPort

    private val acceptThread = Thread({ acceptLoop() }, "lobo-band-audio-srv").apply {
        isDaemon = true
        start()
    }

    fun setSharedAudio(songId: String, file: File?) {
        currentSongId = songId
        currentFile = file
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
            Thread({ serve(socket) }, "lobo-band-audio-tx").apply { isDaemon = true; start() }
        }
    }

    private fun serve(socket: Socket) {
        try {
            socket.soTimeout = 15_000
            socket.tcpNoDelay = true
            val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
            val out = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))
            val token = input.readUTF()
            val requestedSongId = input.readUTF()
            val file = currentFile
            if (token != expectedToken || file == null || !file.isFile ||
                (requestedSongId.isNotBlank() && requestedSongId != currentSongId)
            ) {
                out.writeLong(-1L)
                out.flush()
                return
            }
            val length = file.length()
            out.writeLong(length)
            out.writeUTF(currentSongId)
            FileInputStream(file).use { fis ->
                val buf = ByteArray(32_768)
                while (true) {
                    val n = fis.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                }
            }
            out.flush()
        } catch (_: Throwable) {
            // Best-effort LAN transfer
        } finally {
            runCatching { socket.close() }
        }
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        runCatching { serverSocket.close() }
    }

    companion object {
        /** Downloads the Band Leader's shared audio WAV over LAN TCP into [destFile]. */
        fun downloadFromHost(
            host: String,
            port: Int,
            token: String,
            songId: String,
            destFile: File,
            onProgress: (Float) -> Unit = {},
            isCancelled: () -> Boolean = { false },
        ): Boolean {
            if (port <= 0) return false
            val tmp = File(destFile.parentFile, "${destFile.name}.part")
            destFile.parentFile?.mkdirs()
            return try {
                Socket().use { s ->
                    s.connect(InetSocketAddress(host, port), 5_000)
                    s.soTimeout = 15_000
                    s.tcpNoDelay = true
                    val out = DataOutputStream(BufferedOutputStream(s.getOutputStream()))
                    val input = DataInputStream(BufferedInputStream(s.getInputStream()))
                    out.writeUTF(token)
                    out.writeUTF(songId)
                    out.flush()

                    val totalBytes = input.readLong()
                    if (totalBytes <= 0L) return false
                    input.readUTF() // confirmed songId

                    FileOutputStream(tmp).use { fos ->
                        val buf = ByteArray(32_768)
                        var received = 0L
                        while (received < totalBytes) {
                            if (isCancelled()) return false
                            val toRead = minOf(buf.size.toLong(), totalBytes - received).toInt()
                            val n = input.read(buf, 0, toRead)
                            if (n <= 0) throw EOFException("Truncated LAN audio stream")
                            fos.write(buf, 0, n)
                            received += n
                            onProgress((received.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                }
                if (destFile.exists()) destFile.delete()
                tmp.renameTo(destFile)
            } catch (_: Throwable) {
                runCatching { tmp.delete() }
                false
            }
        }
    }
}

/**
 * Embedded LAN Band Sync server running on the Band Leader (Host) device.
 * Accepts bandmates over framed TCP JSON sockets, answers NTP clock pings with sub-ms server
 * timestamps, and broadcasts synchronized metronome/playback state updates.
 */
class BandSyncServer(
    val roomCode: String,
    val roomName: String,
    val hostMemberId: String,
    hostName: String,
    hostRoleLabel: String = "Band Leader",
    val token: String = BandNetworkUtil.generateToken(),
    bindAddress: String? = BandNetworkUtil.localLanAddress(),
    bindPort: Int = 0,
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val onStateChanged: (BandSyncState) -> Unit,
) {
    private class Peer(
        val memberId: String,
        val socket: Socket,
        val out: DataOutputStream,
    ) {
        private val lock = Any()
        fun send(msg: BandServerMessage): Boolean = synchronized(lock) {
            runCatching {
                BandFrameCodec.write(out, BandJson.encodeToString(msg))
                true
            }.getOrDefault(false)
        }
        fun closeQuietly() = runCatching { socket.close() }
    }

    val address: String = bindAddress ?: throw IOException("No local Wi-Fi or Hotspot address found.")
    private val serverSocket = ServerSocket().apply {
        reuseAddress = true
        soTimeout = 1_500
        bind(InetSocketAddress(InetAddress.getByName(address), bindPort))
    }
    val port: Int get() = serverSocket.localPort

    val audioServer = BandLanAudioServer(address, token)

    private val stateLock = Any()
    private val revisionCounter = AtomicLong(1L)
    private val peers = ConcurrentHashMap<String, Peer>()
    private val closed = AtomicBoolean(false)

    private var state: BandSyncState = BandSyncState(
        roomCode = roomCode,
        roomName = roomName,
        hostId = hostMemberId,
        audioTransferPort = audioServer.port,
        revision = 1L,
        members = listOf(
            BandMember(
                memberId = hostMemberId,
                name = hostName.ifBlank { "Host" },
                roleLabel = hostRoleLabel,
                isHost = true,
                connected = true,
                hasAudio = false,
            ),
        ),
        serverTimeMs = clockMs(),
    )

    private val acceptThread = Thread({ acceptLoop() }, "lobo-band-sync-srv").apply {
        isDaemon = true
        start()
    }

    fun currentState(): BandSyncState = synchronized(stateLock) {
        state.copy(serverTimeMs = clockMs())
    }

    /** Host updates rehearsal state (BPM, time sig, play/pause, scheduled startAtServerMs, song). */
    fun updateHostState(transform: (BandSyncState) -> BandSyncState): BandSyncState {
        val next = synchronized(stateLock) {
            val now = clockMs()
            val updated = transform(state).copy(
                roomCode = roomCode,
                roomName = roomName,
                hostId = hostMemberId,
                audioTransferPort = audioServer.port,
                revision = revisionCounter.incrementAndGet(),
                serverTimeMs = now,
            )
            state = updated
            updated
        }
        broadcast(BandServerMessage(type = BandServerMessage.STATE, room = next))
        onStateChanged(next)
        return next
    }

    fun setHostHasAudio(hasAudio: Boolean) {
        updateHostState { s ->
            s.copy(
                hasSharedAudio = hasAudio,
                members = s.members.map { if (it.memberId == hostMemberId) it.copy(hasAudio = hasAudio) else it },
            )
        }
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
            Thread({ handleSocket(socket) }, "lobo-band-peer").apply { isDaemon = true; start() }
        }
    }

    private fun handleSocket(socket: Socket) {
        var memberId: String? = null
        try {
            socket.tcpNoDelay = true
            socket.soTimeout = 30_000
            val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
            val out = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))

            while (!closed.get()) {
                val raw = BandFrameCodec.read(input) ?: break
                val msg = runCatching { BandJson.decodeFromString<BandClientMessage>(raw) }.getOrNull() ?: continue

                when (msg.type) {
                    BandClientMessage.PING -> {
                        val recv = clockMs()
                        val sent = clockMs()
                        val pong = BandServerMessage(
                            type = BandServerMessage.PONG,
                            clientSentMs = msg.clientSentMs ?: recv,
                            serverRecvMs = recv,
                            serverSentMs = sent,
                        )
                        synchronized(out) {
                            BandFrameCodec.write(out, BandJson.encodeToString(pong))
                        }
                    }
                    BandClientMessage.HELLO -> {
                        if (token.isNotBlank() && msg.token != token) {
                            BandFrameCodec.write(
                                out,
                                BandJson.encodeToString(
                                    BandServerMessage(type = BandServerMessage.ERROR, code = "BAD_TOKEN", message = "Invalid room token"),
                                ),
                            )
                            break
                        }
                        val id = msg.memberId?.takeIf { it.isNotBlank() } ?: BandNetworkUtil.generateToken()
                        memberId = id
                        val peer = Peer(id, socket, out)
                        peers.put(id, peer)?.closeQuietly()

                        val joined = BandMember(
                            memberId = id,
                            name = msg.name?.ifBlank { "Musician" } ?: "Musician",
                            roleLabel = msg.roleLabel?.ifBlank { "Musician" } ?: "Musician",
                            isHost = false,
                            connected = true,
                            hasAudio = msg.hasAudio == true,
                        )
                        val snapshot = synchronized(stateLock) {
                            val list = state.members.filterNot { it.memberId == id } + joined
                            state = state.copy(
                                members = list,
                                revision = revisionCounter.incrementAndGet(),
                                serverTimeMs = clockMs(),
                            )
                            state
                        }
                        peer.send(BandServerMessage(type = BandServerMessage.WELCOME, room = snapshot))
                        broadcast(BandServerMessage(type = BandServerMessage.STATE, room = snapshot), excludeId = id)
                        onStateChanged(snapshot)
                    }
                    BandClientMessage.MEMBER_STATUS -> {
                        val id = memberId ?: continue
                        val snapshot = synchronized(stateLock) {
                            val list = state.members.map { m ->
                                if (m.memberId == id) {
                                    m.copy(
                                        roleLabel = msg.roleLabel?.takeIf { it.isNotBlank() } ?: m.roleLabel,
                                        hasAudio = msg.hasAudio ?: m.hasAudio,
                                    )
                                } else m
                            }
                            state = state.copy(members = list, serverTimeMs = clockMs())
                            state
                        }
                        broadcast(BandServerMessage(type = BandServerMessage.STATE, room = snapshot))
                        onStateChanged(snapshot)
                    }
                    BandClientMessage.LEAVE -> break
                }
            }
        } catch (_: Throwable) {
            // Socket closed or timed out
        } finally {
            val id = memberId
            if (id != null) {
                peers.remove(id)
                val snapshot = synchronized(stateLock) {
                    val list = state.members.filterNot { it.memberId == id }
                    state = state.copy(members = list, serverTimeMs = clockMs())
                    state
                }
                broadcast(BandServerMessage(type = BandServerMessage.STATE, room = snapshot))
                onStateChanged(snapshot)
            }
            runCatching { socket.close() }
        }
    }

    private fun broadcast(msg: BandServerMessage, excludeId: String? = null) {
        for ((id, peer) in peers) {
            if (id == excludeId) continue
            if (!peer.send(msg)) {
                peers.remove(id)
                peer.closeQuietly()
            }
        }
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        val bye = BandServerMessage(type = BandServerMessage.ROOM_CLOSED, message = "Band room closed by host")
        peers.values.forEach { it.send(bye); it.closeQuietly() }
        peers.clear()
        audioServer.close()
        runCatching { serverSocket.close() }
    }
}

interface BandSyncClientListener {
    fun onConnected()
    fun onMessage(message: BandServerMessage)
    fun onDisconnected(reason: String)
}

/** Framed TCP JSON client for joining a Band Leader's LAN rehearsal room. */
class BandSyncClient(
    val host: String,
    val port: Int,
    private val listener: BandSyncClientListener,
) {
    private val closed = AtomicBoolean(false)
    private val writeLock = Any()
    @Volatile private var socket: Socket? = null
    @Volatile private var out: DataOutputStream? = null

    fun connect() {
        Thread({
            try {
                val s = Socket()
                s.connect(InetSocketAddress(host, port), 5_000)
                s.tcpNoDelay = true
                s.soTimeout = 30_000
                socket = s
                out = DataOutputStream(BufferedOutputStream(s.getOutputStream()))
                val input = DataInputStream(BufferedInputStream(s.getInputStream()))
                listener.onConnected()
                while (!closed.get()) {
                    val raw = BandFrameCodec.read(input) ?: break
                    val msg = runCatching { BandJson.decodeFromString<BandServerMessage>(raw) }.getOrNull() ?: continue
                    listener.onMessage(msg)
                }
                if (!closed.get()) listener.onDisconnected("Disconnected from band host")
            } catch (e: Throwable) {
                if (!closed.get()) listener.onDisconnected(e.message ?: "Connection lost")
            } finally {
                close()
            }
        }, "lobo-band-client").apply { isDaemon = true; start() }
    }

    fun send(msg: BandClientMessage): Boolean = synchronized(writeLock) {
        val o = out ?: return false
        runCatching {
            BandFrameCodec.write(o, BandJson.encodeToString(msg))
            true
        }.getOrDefault(false)
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        runCatching { socket?.close() }
        socket = null
        out = null
    }
}

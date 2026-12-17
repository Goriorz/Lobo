package app.lobo.jam

import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.Base64

/**
 * Invite descriptor for a Lobo Jam room (supports both Online Relay and local LAN Wi-Fi modes).
 *
 * URI formats:
 * - Online: `lobo://jam?mode=online&code=K7M9P2&relay=wss%3A%2F%2F...&name=My+Jam`
 * - LAN:    `lobo://jam?mode=lan&code=K7M9P2&host=192.168.1.42&port=48291&token=...&name=My+Jam`
 */
data class JamInvite(
    val mode: JamTransportMode,
    val roomCode: String,
    val relayUrl: String = "",
    val host: String = "",
    val port: Int = 0,
    val token: String = "",
    val roomName: String = "",
) {
    fun toUri(): String {
        fun enc(v: String) = URLEncoder.encode(v, "UTF-8")
        val parts = mutableListOf<String>()
        parts += "mode=${if (mode == JamTransportMode.LAN) "lan" else "online"}"
        parts += "code=${enc(roomCode.uppercase())}"
        if (mode == JamTransportMode.LAN) {
            if (host.isNotBlank()) parts += "host=${enc(host)}"
            if (port > 0) parts += "port=$port"
            if (token.isNotBlank()) parts += "token=${enc(token)}"
        } else {
            if (relayUrl.isNotBlank()) parts += "relay=${enc(relayUrl)}"
        }
        if (roomName.isNotBlank()) parts += "name=${enc(roomName)}"
        return "$SCHEME://$HOST?${parts.joinToString("&")}"
    }

    companion object {
        const val SCHEME = "lobo"
        const val HOST = "jam"

        private val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private val CODE_REGEX = Regex("^[A-Z0-9]{4,12}$")
        private val LAN_SHORTHAND = Regex("^([0-9a-zA-Z.\\-\\[\\]:]+):(\\d{2,5})(?:/([A-Za-z0-9]{4,12}))?$")
        private val rng = SecureRandom()

        fun generateRoomCode(length: Int = 6): String = buildString(length) {
            repeat(length) { append(CODE_ALPHABET[rng.nextInt(CODE_ALPHABET.length)]) }
        }

        fun generateToken(): String {
            val bytes = ByteArray(16)
            rng.nextBytes(bytes)
            return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        }

        fun isLoboJamLink(raw: String): Boolean =
            raw.trim().startsWith("$SCHEME://$HOST", ignoreCase = true)

        /**
         * Parses a `lobo://jam?...` URI, a bare room code (`K7M9P2` / `LOBO-K7M9P2`), or a
         * LAN `host:port/CODE` string. Returns null if the input cannot form a valid invite.
         */
        fun parse(raw: String, defaultRelayUrl: String = ""): JamInvite? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null

            // Extract embedded lobo://jam link if pasted with surrounding chat text.
            val embedded = Regex("lobo://jam\\?[^\\s]+", RegexOption.IGNORE_CASE).find(trimmed)?.value
            if (embedded != null) return parseUri(embedded, defaultRelayUrl)

            // LAN shorthand: 192.168.1.42:48291/K7M9P2
            LAN_SHORTHAND.matchEntire(trimmed)?.let { m ->
                val host = m.groupValues[1]
                val port = m.groupValues[2].toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
                val code = m.groupValues[3].uppercase().ifBlank { "LAN" }
                return JamInvite(
                    mode = JamTransportMode.LAN,
                    roomCode = code,
                    host = host,
                    port = port,
                )
            }

            // Bare online room code: e.g. "K7M9P2" or "LOBO-K7M9P2"
            val cleanedCode = trimmed.uppercase().removePrefix("LOBO-").replace(" ", "")
            if (CODE_REGEX.matches(cleanedCode)) {
                return JamInvite(
                    mode = JamTransportMode.ONLINE,
                    roomCode = cleanedCode,
                    relayUrl = defaultRelayUrl.trim(),
                )
            }
            return null
        }

        private fun parseUri(uri: String, defaultRelayUrl: String): JamInvite? {
            val query = uri.substringAfter('?', "").ifBlank { return null }
            val params = query.split('&').mapNotNull { kv ->
                val eq = kv.indexOf('=')
                if (eq <= 0) return@mapNotNull null
                val k = kv.substring(0, eq).lowercase()
                val v = runCatching { URLDecoder.decode(kv.substring(eq + 1), "UTF-8") }.getOrNull() ?: return@mapNotNull null
                k to v
            }.toMap()

            val modeStr = params["mode"]?.lowercase()
            val code = params["code"]?.trim()?.uppercase().orEmpty()
            if (code.isBlank() || !CODE_REGEX.matches(code)) return null
            val name = params["name"].orEmpty().trim()

            return if (modeStr == "lan") {
                val host = params["host"].orEmpty().trim()
                val port = params["port"]?.toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
                if (host.isBlank()) return null
                JamInvite(
                    mode = JamTransportMode.LAN,
                    roomCode = code,
                    host = host,
                    port = port,
                    token = params["token"].orEmpty().trim(),
                    roomName = name,
                )
            } else {
                val relay = params["relay"].orEmpty().trim().ifBlank { defaultRelayUrl.trim() }
                JamInvite(
                    mode = JamTransportMode.ONLINE,
                    roomCode = code,
                    relayUrl = relay,
                    roomName = name,
                )
            }
        }

        /** Picks the device's best non-loopback site-local IPv4 address for LAN Jam hosting. */
        fun localLanAddress(): String? {
            val candidates = runCatching {
                NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                    .filter { runCatching { it.isUp && !it.isLoopback && !it.isVirtual }.getOrDefault(false) }
                    .flatMap { iface ->
                        iface.inetAddresses.toList()
                            .filterIsInstance<Inet4Address>()
                            .filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                            .map { iface.name.lowercase() to it }
                    }
            }.getOrDefault(emptyList())
            if (candidates.isEmpty()) return null
            // Prefer Wi-Fi / hotspot interfaces (wlan, ap, swlan, eth) and RFC1918 site-local addresses.
            return candidates
                .sortedWith(
                    compareByDescending<Pair<String, Inet4Address>> { it.second.isSiteLocalAddress }
                        .thenByDescending { (n, _) -> n.startsWith("wlan") || n.startsWith("ap") || n.startsWith("swlan") || n.startsWith("en") || n.startsWith("eth") }
                )
                .firstOrNull()?.second?.hostAddress
        }
    }
}

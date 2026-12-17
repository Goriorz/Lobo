package app.lobo.jam

import java.util.UUID
import kotlin.math.roundToLong

/**
 * Authoritative in-memory state machine for a single Lobo Jam room.
 *
 * Used directly by [LanJamServer] on the host device and mirrored identically by the
 * deployable Online WebSocket relay server (`tools/jam-relay/`).
 */
class JamRoomEngine(
    roomCode: String,
    roomName: String,
    mode: JamTransportMode,
    initialHostId: String,
    initialPermissionMode: JamPermissionMode = JamPermissionMode.COLLABORATIVE,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    sealed interface Result {
        data class Broadcast(
            val room: JamRoomState,
            val actorName: String,
            val summary: String,
        ) : Result

        data class Unicast(val message: JamServerMessage) : Result
        data class Rejected(val code: String, val message: String) : Result
        data class KickAndBroadcast(
            val kickedMemberId: String,
            val kickReason: String,
            val room: JamRoomState,
            val actorName: String,
            val summary: String,
        ) : Result

        data class RoomClosed(val reason: String) : Result
        data object NoOp : Result
    }

    private val lock = Any()
    private var state = JamRoomState(
        roomCode = roomCode.uppercase(),
        roomName = roomName.ifBlank { "Lobo Jam" },
        mode = mode,
        hostId = initialHostId,
        permissionMode = initialPermissionMode,
        playback = JamPlaybackState(updatedAtServerMs = clock(), revision = 0L),
        serverTimeMs = clock(),
    )

    fun snapshot(): JamRoomState = synchronized(lock) { state.copy(serverTimeMs = clock()) }

    fun join(
        memberId: String,
        name: String,
        sourceLabel: String = "",
        requestHost: Boolean = false,
    ): Result = synchronized(lock) {
        val now = clock()
        val cleanName = name.trim().take(40).ifBlank { "Lobo User" }
        val cleanSource = sourceLabel.trim().take(32)
        val existingIdx = state.members.indexOfFirst { it.memberId == memberId }
        if (existingIdx < 0 && state.members.size >= MAX_MEMBERS) {
            return Result.Rejected("room_full", "This Jam room is full (max $MAX_MEMBERS participants).")
        }
        val becomeHost = state.hostId.isBlank() || state.hostId == memberId || (requestHost && state.members.isEmpty())
        val updatedMembers = state.members.toMutableList()
        if (existingIdx >= 0) {
            val prev = updatedMembers[existingIdx]
            updatedMembers[existingIdx] = prev.copy(
                name = cleanName,
                sourceLabel = cleanSource.ifBlank { prev.sourceLabel },
                connected = true,
                isHost = becomeHost || prev.isHost,
            )
        } else {
            updatedMembers += JamMember(
                memberId = memberId,
                name = cleanName,
                isHost = becomeHost,
                sourceLabel = cleanSource,
                joinedAtMs = now,
                connected = true,
                matchStatus = if (state.playback.track == null) JamMatchStatus.IDLE else JamMatchStatus.RESOLVING,
            )
        }
        val nextHostId = if (becomeHost) memberId else state.hostId
        state = state.copy(
            hostId = nextHostId,
            members = updatedMembers.map { it.copy(isHost = it.memberId == nextHostId) },
            serverTimeMs = now,
        )
        Result.Broadcast(state, cleanName, "joined")
    }

    fun leave(memberId: String): Result = synchronized(lock) {
        val now = clock()
        val departing = state.member(memberId) ?: return Result.NoOp
        val remaining = state.members.filterNot { it.memberId == memberId }
        if (departing.isHost) {
            // On LAN, the host's device runs the local server; closing the host closes the room.
            if (state.mode == JamTransportMode.LAN || remaining.isEmpty()) {
                state = state.copy(members = emptyList(), serverTimeMs = now)
                return Result.RoomClosed("Host ended the Jam")
            }
            // Online mode: smoothly promote the earliest-joined remaining participant.
            val newHost = remaining.minBy { it.joinedAtMs }
            state = state.copy(
                hostId = newHost.memberId,
                members = remaining.map { it.copy(isHost = it.memberId == newHost.memberId) },
                serverTimeMs = now,
            )
            return Result.Broadcast(state, departing.name, "left · ${newHost.name} is now host")
        }
        state = state.copy(members = remaining, serverTimeMs = now)
        Result.Broadcast(state, departing.name, "left")
    }

    fun handle(memberId: String, msg: JamClientMessage): Result = synchronized(lock) {
        val now = clock()
        if (msg.type == JamClientMessage.PING) {
            return Result.Unicast(
                JamServerMessage(
                    type = JamServerMessage.PONG,
                    clientSentMs = msg.clientSentMs ?: now,
                    serverTimeMs = now,
                ),
            )
        }
        if (msg.type == JamClientMessage.LEAVE) {
            return leave(memberId)
        }
        val actor = state.member(memberId)
            ?: return Result.Rejected("not_in_room", "Join the room first.")

        return when (msg.type) {
            JamClientMessage.SET_PLAYBACK -> handleSetPlayback(actor, msg, now)
            JamClientMessage.CONTROL -> handleControl(actor, msg, now)
            JamClientMessage.QUEUE_ADD -> handleQueueAdd(actor, msg, now)
            JamClientMessage.QUEUE_REMOVE -> handleQueueRemove(actor, msg, now)
            JamClientMessage.QUEUE_REORDER -> handleQueueReorder(actor, msg, now)
            JamClientMessage.QUEUE_CLEAR -> handleQueueClear(actor, now)
            JamClientMessage.SET_PERMISSION -> handleSetPermission(actor, msg, now)
            JamClientMessage.KICK_MEMBER -> handleKick(actor, msg, now)
            JamClientMessage.TRANSFER_HOST -> handleTransferHost(actor, msg, now)
            JamClientMessage.MEMBER_STATUS -> handleMemberStatus(actor, msg, now)
            else -> Result.Rejected("unknown_type", "Unsupported action: ${msg.type}")
        }
    }

    private fun handleSetPlayback(actor: JamMember, msg: JamClientMessage, now: Long): Result {
        if (!state.canControlPlayback(actor.memberId)) {
            return Result.Rejected("forbidden", "Only the host can control playback in this Jam.")
        }
        val incomingTrack = msg.track?.let { sanitizeTrack(it, actor, now) }
        val prevTrack = state.playback.track
        val trackChanged = incomingTrack?.recordingKey() != prevTrack?.recordingKey()
        val nextHistory = if (trackChanged && prevTrack != null) {
            (listOf(prevTrack) + state.history).take(MAX_HISTORY)
        } else {
            state.history
        }
        val nextPos = clampPosition(msg.positionMs ?: currentPositionLocked(now), incomingTrack ?: prevTrack)
        val nextPlayback = JamPlaybackState(
            track = incomingTrack ?: prevTrack,
            isPlaying = msg.isPlaying ?: state.playback.isPlaying,
            positionMs = nextPos,
            updatedAtServerMs = now,
            playbackRate = 1.0,
            revision = state.playback.revision + 1L,
        )
        val updatedMembers = if (trackChanged) {
            state.members.map {
                if (it.memberId == actor.memberId) it.copy(matchStatus = JamMatchStatus.SYNCED)
                else it.copy(matchStatus = JamMatchStatus.RESOLVING)
            }
        } else state.members
        state = state.copy(
            playback = nextPlayback,
            history = nextHistory,
            members = updatedMembers,
            serverTimeMs = now,
        )
        val label = msg.reason?.takeIf { it.isNotBlank() }
            ?: if (trackChanged && incomingTrack != null) "playing ${incomingTrack.title}" else if (nextPlayback.isPlaying) "resumed" else "paused"
        return Result.Broadcast(state, actor.name, label)
    }

    private fun handleControl(actor: JamMember, msg: JamClientMessage, now: Long): Result {
        if (!state.canControlPlayback(actor.memberId)) {
            return Result.Rejected("forbidden", "Only the host can control playback in this Jam.")
        }
        val action = msg.action ?: return Result.Rejected("invalid_action", "Missing control action.")
        val pb = state.playback
        val curPos = currentPositionLocked(now)
        return when (action) {
            JamControlAction.PLAY -> {
                val pos = clampPosition(msg.positionMs ?: curPos, pb.track)
                state = state.copy(
                    playback = pb.copy(isPlaying = true, positionMs = pos, updatedAtServerMs = now, revision = pb.revision + 1L),
                    serverTimeMs = now,
                )
                Result.Broadcast(state, actor.name, "resumed")
            }
            JamControlAction.PAUSE -> {
                val pos = clampPosition(msg.positionMs ?: curPos, pb.track)
                state = state.copy(
                    playback = pb.copy(isPlaying = false, positionMs = pos, updatedAtServerMs = now, revision = pb.revision + 1L),
                    serverTimeMs = now,
                )
                Result.Broadcast(state, actor.name, "paused")
            }
            JamControlAction.SEEK -> {
                val target = clampPosition(msg.positionMs ?: 0L, pb.track)
                state = state.copy(
                    playback = pb.copy(positionMs = target, updatedAtServerMs = now, revision = pb.revision + 1L),
                    serverTimeMs = now,
                )
                Result.Broadcast(state, actor.name, "seeked")
            }
            JamControlAction.NEXT -> {
                val nextTrack = state.queue.firstOrNull() ?: return Result.Rejected("empty_queue", "Jam queue is empty.")
                val nextQueue = state.queue.drop(1)
                val nextHistory = if (pb.track != null) (listOf(pb.track) + state.history).take(MAX_HISTORY) else state.history
                state = state.copy(
                    playback = JamPlaybackState(
                        track = nextTrack,
                        isPlaying = true,
                        positionMs = 0L,
                        updatedAtServerMs = now,
                        revision = pb.revision + 1L,
                    ),
                    queue = nextQueue,
                    history = nextHistory,
                    members = state.members.map {
                        if (it.memberId == actor.memberId) it.copy(matchStatus = JamMatchStatus.SYNCED)
                        else it.copy(matchStatus = JamMatchStatus.RESOLVING)
                    },
                    serverTimeMs = now,
                )
                Result.Broadcast(state, actor.name, "skipped to ${nextTrack.title}")
            }
            JamControlAction.PREVIOUS -> {
                if (curPos > 3_000L || state.history.isEmpty()) {
                    state = state.copy(
                        playback = pb.copy(positionMs = 0L, updatedAtServerMs = now, revision = pb.revision + 1L),
                        serverTimeMs = now,
                    )
                    return Result.Broadcast(state, actor.name, "restarted track")
                }
                val prevTrack = state.history.first()
                val nextHistory = state.history.drop(1)
                val nextQueue = if (pb.track != null) (listOf(pb.track) + state.queue).take(MAX_QUEUE) else state.queue
                state = state.copy(
                    playback = JamPlaybackState(
                        track = prevTrack,
                        isPlaying = true,
                        positionMs = 0L,
                        updatedAtServerMs = now,
                        revision = pb.revision + 1L,
                    ),
                    queue = nextQueue,
                    history = nextHistory,
                    members = state.members.map {
                        if (it.memberId == actor.memberId) it.copy(matchStatus = JamMatchStatus.SYNCED)
                        else it.copy(matchStatus = JamMatchStatus.RESOLVING)
                    },
                    serverTimeMs = now,
                )
                Result.Broadcast(state, actor.name, "went back to ${prevTrack.title}")
            }
            JamControlAction.PLAY_QUEUE_ITEM -> {
                val id = msg.queueItemId.orEmpty()
                val idx = state.queue.indexOfFirst { it.id == id }
                if (idx < 0) return Result.Rejected("not_found", "Track not found in queue.")
                val chosen = state.queue[idx]
                val nextQueue = state.queue.toMutableList().apply { removeAt(idx) }
                val nextHistory = if (pb.track != null) (listOf(pb.track) + state.history).take(MAX_HISTORY) else state.history
                state = state.copy(
                    playback = JamPlaybackState(
                        track = chosen,
                        isPlaying = true,
                        positionMs = 0L,
                        updatedAtServerMs = now,
                        revision = pb.revision + 1L,
                    ),
                    queue = nextQueue,
                    history = nextHistory,
                    members = state.members.map {
                        if (it.memberId == actor.memberId) it.copy(matchStatus = JamMatchStatus.SYNCED)
                        else it.copy(matchStatus = JamMatchStatus.RESOLVING)
                    },
                    serverTimeMs = now,
                )
                Result.Broadcast(state, actor.name, "playing ${chosen.title}")
            }
        }
    }

    private fun handleQueueAdd(actor: JamMember, msg: JamClientMessage, now: Long): Result {
        if (!state.canModifyQueue(actor.memberId)) {
            return Result.Rejected("forbidden", "Only the host can add songs in Host-only mode.")
        }
        val raw = msg.track ?: return Result.Rejected("invalid_track", "Missing track.")
        if (state.queue.size >= MAX_QUEUE) {
            return Result.Rejected("queue_full", "Jam queue is full (max $MAX_QUEUE tracks).")
        }
        val item = sanitizeTrack(raw, actor, now).copy(id = UUID.randomUUID().toString())
        // If nothing is playing yet and the actor can start playback (or room is empty-handed), start right away!
        if (state.playback.track == null && state.canControlPlayback(actor.memberId)) {
            state = state.copy(
                playback = JamPlaybackState(
                    track = item,
                    isPlaying = true,
                    positionMs = 0L,
                    updatedAtServerMs = now,
                    revision = state.playback.revision + 1L,
                ),
                serverTimeMs = now,
            )
            return Result.Broadcast(state, actor.name, "started ${item.title}")
        }
        val nextQueue = if (msg.playNext == true) listOf(item) + state.queue else state.queue + item
        state = state.copy(queue = nextQueue, serverTimeMs = now)
        return Result.Broadcast(state, actor.name, "queued ${item.title}")
    }

    private fun handleQueueRemove(actor: JamMember, msg: JamClientMessage, now: Long): Result {
        val id = msg.queueItemId.orEmpty()
        val target = state.queue.firstOrNull { it.id == id }
            ?: return Result.Rejected("not_found", "Track not found in queue.")
        // In QUEUE_ONLY mode, guests may remove their own added tracks; host & COLLABORATIVE can remove any.
        val allowed = state.canControlPlayback(actor.memberId) ||
            (state.permissionMode == JamPermissionMode.QUEUE_ONLY && target.addedById == actor.memberId)
        if (!allowed) {
            return Result.Rejected("forbidden", "You can only remove songs you added.")
        }
        state = state.copy(queue = state.queue.filterNot { it.id == id }, serverTimeMs = now)
        return Result.Broadcast(state, actor.name, "removed ${target.title}")
    }

    private fun handleQueueReorder(actor: JamMember, msg: JamClientMessage, now: Long): Result {
        if (!state.canControlPlayback(actor.memberId)) {
            return Result.Rejected("forbidden", "Only the host can reorder the queue.")
        }
        val from = msg.fromIndex ?: return Result.Rejected("invalid_index", "Missing fromIndex.")
        val to = msg.toIndex ?: return Result.Rejected("invalid_index", "Missing toIndex.")
        if (from !in state.queue.indices || to !in state.queue.indices) {
            return Result.Rejected("invalid_index", "Queue index out of range.")
        }
        if (from == to) return Result.NoOp
        val mutable = state.queue.toMutableList()
        val moved = mutable.removeAt(from)
        mutable.add(to, moved)
        state = state.copy(queue = mutable, serverTimeMs = now)
        return Result.Broadcast(state, actor.name, "reordered queue")
    }

    private fun handleQueueClear(actor: JamMember, now: Long): Result {
        if (!state.canControlPlayback(actor.memberId)) {
            return Result.Rejected("forbidden", "Only the host can clear the queue.")
        }
        state = state.copy(queue = emptyList(), serverTimeMs = now)
        return Result.Broadcast(state, actor.name, "cleared queue")
    }

    private fun handleSetPermission(actor: JamMember, msg: JamClientMessage, now: Long): Result {
        if (!state.isHost(actor.memberId)) {
            return Result.Rejected("forbidden", "Only the host can change room permissions.")
        }
        val mode = msg.permissionMode ?: return Result.Rejected("invalid_mode", "Missing permission mode.")
        if (state.permissionMode == mode) return Result.NoOp
        state = state.copy(permissionMode = mode, serverTimeMs = now)
        return Result.Broadcast(state, actor.name, "permissions: ${mode.name.lowercase()}")
    }

    private fun handleKick(actor: JamMember, msg: JamClientMessage, now: Long): Result {
        if (!state.isHost(actor.memberId)) {
            return Result.Rejected("forbidden", "Only the host can remove participants.")
        }
        val targetId = msg.targetMemberId.orEmpty()
        if (targetId.isBlank() || targetId == actor.memberId) {
            return Result.Rejected("invalid_target", "Cannot remove yourself.")
        }
        val target = state.member(targetId) ?: return Result.Rejected("not_found", "Participant not found.")
        state = state.copy(members = state.members.filterNot { it.memberId == targetId }, serverTimeMs = now)
        return Result.KickAndBroadcast(targetId, "Removed by host", state, actor.name, "removed ${target.name}")
    }

    private fun handleTransferHost(actor: JamMember, msg: JamClientMessage, now: Long): Result {
        if (!state.isHost(actor.memberId)) {
            return Result.Rejected("forbidden", "Only the host can transfer host role.")
        }
        if (state.mode == JamTransportMode.LAN) {
            return Result.Rejected("unsupported_lan", "Host transfer is only available in Online Jam rooms.")
        }
        val targetId = msg.targetMemberId.orEmpty()
        val target = state.member(targetId) ?: return Result.Rejected("not_found", "Participant not found.")
        state = state.copy(
            hostId = targetId,
            members = state.members.map { it.copy(isHost = it.memberId == targetId) },
            serverTimeMs = now,
        )
        return Result.Broadcast(state, actor.name, "made ${target.name} host")
    }

    private fun handleMemberStatus(actor: JamMember, msg: JamClientMessage, now: Long): Result {
        val status = msg.matchStatus ?: actor.matchStatus
        val src = msg.sourceLabel?.trim()?.takeIf { it.isNotBlank() } ?: actor.sourceLabel
        if (status == actor.matchStatus && src == actor.sourceLabel) return Result.NoOp
        state = state.copy(
            members = state.members.map {
                if (it.memberId == actor.memberId) it.copy(matchStatus = status, sourceLabel = src) else it
            },
            serverTimeMs = now,
        )
        return Result.Broadcast(state, actor.name, "")
    }

    private fun currentPositionLocked(now: Long): Long {
        val pb = state.playback
        val elapsed = if (pb.isPlaying && pb.updatedAtServerMs > 0L) (now - pb.updatedAtServerMs).coerceAtLeast(0L) else 0L
        return clampPosition(pb.positionMs + (elapsed * pb.playbackRate).roundToLong(), pb.track)
    }

    private fun clampPosition(pos: Long, track: JamTrack?): Long {
        val dur = track?.durationMs ?: 0L
        return if (dur > 0L) pos.coerceIn(0L, dur) else pos.coerceAtLeast(0L)
    }

    private fun sanitizeTrack(raw: JamTrack, actor: JamMember, now: Long): JamTrack = raw.copy(
        id = raw.id.ifBlank { UUID.randomUUID().toString() },
        title = raw.title.trim().take(200),
        artist = raw.artist.trim().take(200),
        album = raw.album.trim().take(200),
        coverUrl = raw.coverUrl.trim().take(600),
        durationMs = raw.durationMs.coerceAtLeast(0L),
        spotifyId = raw.spotifyId.trim().take(64),
        ytmVideoId = raw.ytmVideoId.trim().take(64),
        isrc = raw.isrc.trim().uppercase().take(32),
        sourceUri = raw.sourceUri.trim().take(256),
        addedById = raw.addedById.ifBlank { actor.memberId },
        addedByName = raw.addedByName.ifBlank { actor.name },
        addedAtMs = if (raw.addedAtMs > 0L) raw.addedAtMs else now,
    )

    companion object {
        const val MAX_QUEUE = 200
        const val MAX_HISTORY = 30
        const val MAX_MEMBERS = 32
    }
}

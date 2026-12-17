// Shared Lobo Jam room state machine (mirrors base/jam JamRoomEngine.kt).
// GPL-3.0 (see LICENSE at repository root).

export const MAX_QUEUE = 200;
export const MAX_HISTORY = 30;
export const MAX_MEMBERS = 32;
const CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

export function generateRoomCode(length = 6) {
  let out = "";
  for (let i = 0; i < length; i++) {
    out += CODE_ALPHABET[Math.floor(Math.random() * CODE_ALPHABET.length)];
  }
  return out;
}

export function generateId(prefix = "id") {
  if (typeof crypto !== "undefined" && typeof crypto.randomUUID === "function") {
    return `${prefix}-${crypto.randomUUID()}`;
  }
  return `${prefix}-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 10)}`;
}

export function recordingKey(track) {
  if (!track) return "";
  if (track.spotifyId) return `sp:${track.spotifyId}`;
  if (track.ytmVideoId) return `ytm:${track.ytmVideoId}`;
  if (track.isrc) return `isrc:${String(track.isrc).toUpperCase()}`;
  if (track.sourceUri) return `uri:${track.sourceUri}`;
  return `meta:${String(track.title || "").trim().toLowerCase()}|${String(track.artist || "").trim().toLowerCase()}`;
}

function clampPosition(pos, track) {
  const n = Number.isFinite(pos) ? Math.max(0, Math.round(pos)) : 0;
  const dur = track && Number.isFinite(track.durationMs) && track.durationMs > 0 ? track.durationMs : 0;
  return dur > 0 ? Math.min(n, dur) : n;
}

function sanitizeTrack(raw, actor, now) {
  return {
    id: raw.id && String(raw.id).trim() ? String(raw.id).trim().slice(0, 80) : generateId("trk"),
    title: String(raw.title || "").trim().slice(0, 200),
    artist: String(raw.artist || "").trim().slice(0, 200),
    album: String(raw.album || "").trim().slice(0, 200),
    coverUrl: String(raw.coverUrl || "").trim().slice(0, 600),
    durationMs: Math.max(0, Math.round(Number(raw.durationMs) || 0)),
    spotifyId: String(raw.spotifyId || "").trim().slice(0, 64),
    ytmVideoId: String(raw.ytmVideoId || "").trim().slice(0, 64),
    isrc: String(raw.isrc || "").trim().toUpperCase().slice(0, 32),
    sourceUri: String(raw.sourceUri || "").trim().slice(0, 256),
    addedById: raw.addedById && String(raw.addedById).trim() ? String(raw.addedById).trim() : actor.memberId,
    addedByName: raw.addedByName && String(raw.addedByName).trim() ? String(raw.addedByName).trim().slice(0, 40) : actor.name,
    addedAtMs: Number(raw.addedAtMs) > 0 ? Number(raw.addedAtMs) : now,
    explicit: Boolean(raw.explicit),
  };
}

export class JamRoom {
  constructor({ roomCode, roomName, hostId, permissionMode = "COLLABORATIVE", clock = () => Date.now() }) {
    this.clock = clock;
    const now = this.clock();
    this.lastActivityMs = now;
    this.state = {
      roomCode: String(roomCode).toUpperCase(),
      roomName: String(roomName || "Lobo Jam").trim().slice(0, 60) || "Lobo Jam",
      mode: "ONLINE",
      hostId: hostId || "",
      permissionMode: this.#validPermission(permissionMode),
      playback: {
        track: null,
        isPlaying: false,
        positionMs: 0,
        updatedAtServerMs: now,
        playbackRate: 1.0,
        revision: 0,
      },
      queue: [],
      history: [],
      members: [],
      serverTimeMs: now,
    };
  }

  #validPermission(mode) {
    return mode === "HOST_ONLY" || mode === "QUEUE_ONLY" || mode === "COLLABORATIVE"
      ? mode
      : "COLLABORATIVE";
  }

  snapshot() {
    return { ...this.state, serverTimeMs: this.clock() };
  }

  member(memberId) {
    return this.state.members.find((m) => m.memberId === memberId) || null;
  }

  isHost(memberId) {
    return this.state.hostId === memberId;
  }

  canControlPlayback(memberId) {
    return this.isHost(memberId) || this.state.permissionMode === "COLLABORATIVE";
  }

  canModifyQueue(memberId) {
    return (
      this.isHost(memberId) ||
      this.state.permissionMode === "COLLABORATIVE" ||
      this.state.permissionMode === "QUEUE_ONLY"
    );
  }

  #currentPosition(now) {
    const pb = this.state.playback;
    const elapsed = pb.isPlaying && pb.updatedAtServerMs > 0 ? Math.max(0, now - pb.updatedAtServerMs) : 0;
    return clampPosition(pb.positionMs + Math.round(elapsed * (pb.playbackRate || 1.0)), pb.track);
  }

  join(memberId, name, sourceLabel = "", requestHost = false) {
    const now = this.clock();
    this.lastActivityMs = now;
    const cleanName = String(name || "Lobo User").trim().slice(0, 40) || "Lobo User";
    const cleanSource = String(sourceLabel || "").trim().slice(0, 32);
    const idx = this.state.members.findIndex((m) => m.memberId === memberId);
    if (idx < 0 && this.state.members.length >= MAX_MEMBERS) {
      return { kind: "rejected", code: "room_full", message: `Room is full (max ${MAX_MEMBERS} participants).` };
    }
    const becomeHost =
      !this.state.hostId ||
      this.state.hostId === memberId ||
      (requestHost && this.state.members.length === 0);
    const members = this.state.members.slice();
    if (idx >= 0) {
      const prev = members[idx];
      members[idx] = {
        ...prev,
        name: cleanName,
        sourceLabel: cleanSource || prev.sourceLabel,
        connected: true,
        isHost: becomeHost || prev.isHost,
      };
    } else {
      members.push({
        memberId,
        name: cleanName,
        isHost: becomeHost,
        sourceLabel: cleanSource,
        joinedAtMs: now,
        connected: true,
        matchStatus: this.state.playback.track ? "RESOLVING" : "IDLE",
      });
    }
    const nextHostId = becomeHost ? memberId : this.state.hostId;
    this.state = {
      ...this.state,
      hostId: nextHostId,
      members: members.map((m) => ({ ...m, isHost: m.memberId === nextHostId })),
      serverTimeMs: now,
    };
    return { kind: "broadcast", room: this.snapshot(), actorName: cleanName, summary: "joined" };
  }

  leave(memberId) {
    const now = this.clock();
    this.lastActivityMs = now;
    const departing = this.member(memberId);
    if (!departing) return { kind: "noop" };
    const remaining = this.state.members.filter((m) => m.memberId !== memberId);
    if (remaining.length === 0) {
      this.state = { ...this.state, members: [], serverTimeMs: now };
      return { kind: "room_closed", reason: "All participants left" };
    }
    if (departing.isHost) {
      const newHost = remaining.reduce((a, b) => (a.joinedAtMs <= b.joinedAtMs ? a : b));
      this.state = {
        ...this.state,
        hostId: newHost.memberId,
        members: remaining.map((m) => ({ ...m, isHost: m.memberId === newHost.memberId })),
        serverTimeMs: now,
      };
      return {
        kind: "broadcast",
        room: this.snapshot(),
        actorName: departing.name,
        summary: `left · ${newHost.name} is now host`,
      };
    }
    this.state = { ...this.state, members: remaining, serverTimeMs: now };
    return { kind: "broadcast", room: this.snapshot(), actorName: departing.name, summary: "left" };
  }

  handle(memberId, msg) {
    const now = this.clock();
    this.lastActivityMs = now;
    if (msg.type === "ping") {
      return {
        kind: "unicast",
        message: { type: "pong", clientSentMs: msg.clientSentMs ?? now, serverTimeMs: now },
      };
    }
    if (msg.type === "leave") return this.leave(memberId);

    const actor = this.member(memberId);
    if (!actor) return { kind: "rejected", code: "not_in_room", message: "Join the room first." };

    switch (msg.type) {
      case "set_playback": {
        if (!this.canControlPlayback(memberId)) {
          return { kind: "rejected", code: "forbidden", message: "Only the host can control playback in this Jam." };
        }
        const incomingTrack = msg.track ? sanitizeTrack(msg.track, actor, now) : null;
        const prevTrack = this.state.playback.track;
        const trackChanged = recordingKey(incomingTrack) !== recordingKey(prevTrack);
        const history =
          trackChanged && prevTrack
            ? [prevTrack, ...this.state.history].slice(0, MAX_HISTORY)
            : this.state.history;
        const effectiveTrack = incomingTrack || prevTrack;
        const nextPos = clampPosition(
          msg.positionMs !== undefined && msg.positionMs !== null ? Number(msg.positionMs) : this.#currentPosition(now),
          effectiveTrack
        );
        const playback = {
          track: effectiveTrack,
          isPlaying: msg.isPlaying !== undefined && msg.isPlaying !== null ? Boolean(msg.isPlaying) : this.state.playback.isPlaying,
          positionMs: nextPos,
          updatedAtServerMs: now,
          playbackRate: 1.0,
          revision: (this.state.playback.revision || 0) + 1,
        };
        const members = trackChanged
          ? this.state.members.map((m) => ({
              ...m,
              matchStatus: m.memberId === memberId ? "SYNCED" : "RESOLVING",
            }))
          : this.state.members;
        this.state = { ...this.state, playback, history, members, serverTimeMs: now };
        const summary =
          msg.reason ||
          (trackChanged && incomingTrack
            ? `playing ${incomingTrack.title}`
            : playback.isPlaying
              ? "resumed"
              : "paused");
        return { kind: "broadcast", room: this.snapshot(), actorName: actor.name, summary };
      }

      case "control": {
        if (!this.canControlPlayback(memberId)) {
          return { kind: "rejected", code: "forbidden", message: "Only the host can control playback in this Jam." };
        }
        const pb = this.state.playback;
        const curPos = this.#currentPosition(now);
        switch (msg.action) {
          case "PLAY": {
            const pos = clampPosition(msg.positionMs ?? curPos, pb.track);
            this.state = {
              ...this.state,
              playback: { ...pb, isPlaying: true, positionMs: pos, updatedAtServerMs: now, revision: pb.revision + 1 },
              serverTimeMs: now,
            };
            return { kind: "broadcast", room: this.snapshot(), actorName: actor.name, summary: "resumed" };
          }
          case "PAUSE": {
            const pos = clampPosition(msg.positionMs ?? curPos, pb.track);
            this.state = {
              ...this.state,
              playback: { ...pb, isPlaying: false, positionMs: pos, updatedAtServerMs: now, revision: pb.revision + 1 },
              serverTimeMs: now,
            };
            return { kind: "broadcast", room: this.snapshot(), actorName: actor.name, summary: "paused" };
          }
          case "SEEK": {
            const pos = clampPosition(msg.positionMs ?? 0, pb.track);
            this.state = {
              ...this.state,
              playback: { ...pb, positionMs: pos, updatedAtServerMs: now, revision: pb.revision + 1 },
              serverTimeMs: now,
            };
            return { kind: "broadcast", room: this.snapshot(), actorName: actor.name, summary: "seeked" };
          }
          case "NEXT": {
            const nextTrack = this.state.queue[0];
            if (!nextTrack) return { kind: "rejected", code: "empty_queue", message: "Jam queue is empty." };
            const history = pb.track ? [pb.track, ...this.state.history].slice(0, MAX_HISTORY) : this.state.history;
            this.state = {
              ...this.state,
              playback: { track: nextTrack, isPlaying: true, positionMs: 0, updatedAtServerMs: now, playbackRate: 1.0, revision: pb.revision + 1 },
              queue: this.state.queue.slice(1),
              history,
              members: this.state.members.map((m) => ({
                ...m,
                matchStatus: m.memberId === memberId ? "SYNCED" : "RESOLVING",
              })),
              serverTimeMs: now,
            };
            return { kind: "broadcast", room: this.snapshot(), actorName: actor.name, summary: `skipped to ${nextTrack.title}` };
          }
          case "PREVIOUS": {
            if (curPos > 3000 || this.state.history.length === 0) {
              this.state = {
                ...this.state,
                playback: { ...pb, positionMs: 0, updatedAtServerMs: now, revision: pb.revision + 1 },
                serverTimeMs: now,
              };
              return { kind: "broadcast", room: this.snapshot(), actorName: actor.name, summary: "restarted track" };
            }
            const prevTrack = this.state.history[0];
            const queue = pb.track ? [pb.track, ...this.state.queue].slice(0, MAX_QUEUE) : this.state.queue;
            this.state = {
              ...this.state,
              playback: { track: prevTrack, isPlaying: true, positionMs: 0, updatedAtServerMs: now, playbackRate: 1.0, revision: pb.revision + 1 },
              queue,
              history: this.state.history.slice(1),
              members: this.state.members.map((m) => ({
                ...m,
                matchStatus: m.memberId === memberId ? "SYNCED" : "RESOLVING",
              })),
              serverTimeMs: now,
            };
            return { kind: "broadcast", room: this.snapshot(), actorName: actor.name, summary: `went back to ${prevTrack.title}` };
          }
          case "PLAY_QUEUE_ITEM": {
            const idx = this.state.queue.findIndex((q) => q.id === msg.queueItemId);
            if (idx < 0) return { kind: "rejected", code: "not_found", message: "Track not found in queue." };
            const chosen = this.state.queue[idx];
            const queue = this.state.queue.slice();
            queue.splice(idx, 1);
            const history = pb.track ? [pb.track, ...this.state.history].slice(0, MAX_HISTORY) : this.state.history;
            this.state = {
              ...this.state,
              playback: { track: chosen, isPlaying: true, positionMs: 0, updatedAtServerMs: now, playbackRate: 1.0, revision: pb.revision + 1 },
              queue,
              history,
              members: this.state.members.map((m) => ({
                ...m,
                matchStatus: m.memberId === memberId ? "SYNCED" : "RESOLVING",
              })),
              serverTimeMs: now,
            };
            return { kind: "broadcast", room: this.snapshot(), actorName: actor.name, summary: `playing ${chosen.title}` };
          }
          default:
            return { kind: "rejected", code: "invalid_action", message: `Unknown control action: ${msg.action}` };
        }
      }

      case "queue_add": {
        if (!this.canModifyQueue(memberId)) {
          return { kind: "rejected", code: "forbidden", message: "Only the host can add songs in Host-only mode." };
        }
        if (!msg.track) return { kind: "rejected", code: "invalid_track", message: "Missing track." };
        if (this.state.queue.length >= MAX_QUEUE) {
          return { kind: "rejected", code: "queue_full", message: `Jam queue is full (max ${MAX_QUEUE} tracks).` };
        }
        const item = { ...sanitizeTrack(msg.track, actor, now), id: generateId("trk") };
        if (!this.state.playback.track && this.canControlPlayback(memberId)) {
          this.state = {
            ...this.state,
            playback: { track: item, isPlaying: true, positionMs: 0, updatedAtServerMs: now, playbackRate: 1.0, revision: this.state.playback.revision + 1 },
            serverTimeMs: now,
          };
          return { kind: "broadcast", room: this.snapshot(), actorName: actor.name, summary: `started ${item.title}` };
        }
        const queue = msg.playNext ? [item, ...this.state.queue] : [...this.state.queue, item];
        this.state = { ...this.state, queue, serverTimeMs: now };
        return { kind: "broadcast", room: this.snapshot(), actorName: actor.name, summary: `queued ${item.title}` };
      }

      case "queue_remove": {
        const target = this.state.queue.find((q) => q.id === msg.queueItemId);
        if (!target) return { kind: "rejected", code: "not_found", message: "Track not found in queue." };
        const allowed =
          this.canControlPlayback(memberId) ||
          (this.state.permissionMode === "QUEUE_ONLY" && target.addedById === memberId);
        if (!allowed) return { kind: "rejected", code: "forbidden", message: "You can only remove songs you added." };
        this.state = { ...this.state, queue: this.state.queue.filter((q) => q.id !== msg.queueItemId), serverTimeMs: now };
        return { kind: "broadcast", room: this.snapshot(), actorName: actor.name, summary: `removed ${target.title}` };
      }

      case "queue_reorder": {
        if (!this.canControlPlayback(memberId)) {
          return { kind: "rejected", code: "forbidden", message: "Only the host can reorder the queue." };
        }
        const from = Number(msg.fromIndex);
        const to = Number(msg.toIndex);
        if (!Number.isInteger(from) || !Number.isInteger(to) || from < 0 || to < 0 || from >= this.state.queue.length || to >= this.state.queue.length) {
          return { kind: "rejected", code: "invalid_index", message: "Queue index out of range." };
        }
        if (from === to) return { kind: "noop" };
        const queue = this.state.queue.slice();
        const [moved] = queue.splice(from, 1);
        queue.splice(to, 0, moved);
        this.state = { ...this.state, queue, serverTimeMs: now };
        return { kind: "broadcast", room: this.snapshot(), actorName: actor.name, summary: "reordered queue" };
      }

      case "queue_clear": {
        if (!this.canControlPlayback(memberId)) {
          return { kind: "rejected", code: "forbidden", message: "Only the host can clear the queue." };
        }
        this.state = { ...this.state, queue: [], serverTimeMs: now };
        return { kind: "broadcast", room: this.snapshot(), actorName: actor.name, summary: "cleared queue" };
      }

      case "set_permission": {
        if (!this.isHost(memberId)) {
          return { kind: "rejected", code: "forbidden", message: "Only the host can change room permissions." };
        }
        const nextMode = this.#validPermission(msg.permissionMode);
        if (nextMode === this.state.permissionMode) return { kind: "noop" };
        this.state = { ...this.state, permissionMode: nextMode, serverTimeMs: now };
        return { kind: "broadcast", room: this.snapshot(), actorName: actor.name, summary: `permissions: ${nextMode.toLowerCase()}` };
      }

      case "kick_member": {
        if (!this.isHost(memberId)) {
          return { kind: "rejected", code: "forbidden", message: "Only the host can remove participants." };
        }
        const target = this.member(msg.targetMemberId);
        if (!target || target.memberId === memberId) {
          return { kind: "rejected", code: "invalid_target", message: "Invalid participant." };
        }
        this.state = {
          ...this.state,
          members: this.state.members.filter((m) => m.memberId !== target.memberId),
          serverTimeMs: now,
        };
        return {
          kind: "kick_and_broadcast",
          kickedMemberId: target.memberId,
          kickReason: "Removed by host",
          room: this.snapshot(),
          actorName: actor.name,
          summary: `removed ${target.name}`,
        };
      }

      case "transfer_host": {
        if (!this.isHost(memberId)) {
          return { kind: "rejected", code: "forbidden", message: "Only the host can transfer host role." };
        }
        const target = this.member(msg.targetMemberId);
        if (!target) return { kind: "rejected", code: "not_found", message: "Participant not found." };
        this.state = {
          ...this.state,
          hostId: target.memberId,
          members: this.state.members.map((m) => ({ ...m, isHost: m.memberId === target.memberId })),
          serverTimeMs: now,
        };
        return { kind: "broadcast", room: this.snapshot(), actorName: actor.name, summary: `made ${target.name} host` };
      }

      case "member_status": {
        const status = msg.matchStatus || actor.matchStatus;
        const src = msg.sourceLabel ? String(msg.sourceLabel).trim().slice(0, 32) : actor.sourceLabel;
        if (status === actor.matchStatus && src === actor.sourceLabel) return { kind: "noop" };
        this.state = {
          ...this.state,
          members: this.state.members.map((m) =>
            m.memberId === memberId ? { ...m, matchStatus: status, sourceLabel: src } : m
          ),
          serverTimeMs: now,
        };
        return { kind: "broadcast", room: this.snapshot(), actorName: actor.name, summary: "" };
      }

      default:
        return { kind: "rejected", code: "unknown_type", message: `Unsupported message type: ${msg.type}` };
    }
  }
}

// Cloudflare Workers + Durable Objects relay for Online Lobo Jam rooms.
// Deploy in 1 command: `npx wrangler deploy`
// GPL-3.0 (see LICENSE at repository root).

import { JamRoom, generateId, generateRoomCode } from "../../room-engine.mjs";

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (request.headers.get("Upgrade") !== "websocket") {
      if (url.pathname === "/health" || url.pathname === "/") {
        return Response.json({ ok: true, service: "lobo-jam-relay-cf", timeMs: Date.now() });
      }
      return new Response("Lobo Jam WebSocket Relay", { status: 200 });
    }
    const id = env.JAM_HUB.idFromName("global-hub");
    return env.JAM_HUB.get(id).fetch(request);
  },
};

export class LoboJamHub {
  constructor(state) {
    this.state = state;
    /** @type {Map<string, { room: JamRoom, sockets: Map<string, WebSocket> }>} */
    this.rooms = new Map();
  }

  async fetch(request) {
    if (request.headers.get("Upgrade") !== "websocket") {
      return new Response("Expected WebSocket upgrade", { status: 426 });
    }
    const pair = new WebSocketPair();
    const [client, server] = Object.values(pair);
    server.accept();

    const meta = { roomCode: null, memberId: null };

    const sendJson = (ws, obj) => {
      try {
        ws.send(JSON.stringify(obj));
      } catch {
        // ignore closed sockets
      }
    };

    const broadcastRoom = (entry, roomState, actorName, summary, excludeMemberId = null) => {
      const packet = {
        type: "room_state",
        room: roomState,
        serverTimeMs: roomState.serverTimeMs,
        actorName,
        eventSummary: summary,
      };
      for (const [id, ws] of entry.sockets.entries()) {
        if (id !== excludeMemberId) sendJson(ws, packet);
      }
    };

    const applyResult = (entry, senderWs, result) => {
      if (!result || result.kind === "noop") return;
      if (result.kind === "unicast") {
        sendJson(senderWs, result.message);
      } else if (result.kind === "rejected") {
        sendJson(senderWs, { type: "error", code: result.code, message: result.message, serverTimeMs: Date.now() });
      } else if (result.kind === "broadcast") {
        broadcastRoom(entry, result.room, result.actorName, result.summary);
      } else if (result.kind === "kick_and_broadcast") {
        const kicked = entry.sockets.get(result.kickedMemberId);
        if (kicked) {
          entry.sockets.delete(result.kickedMemberId);
          sendJson(kicked, { type: "room_closed", reason: result.kickReason, serverTimeMs: Date.now() });
          try { kicked.close(1000, result.kickReason); } catch {}
        }
        broadcastRoom(entry, result.room, result.actorName, result.summary);
      } else if (result.kind === "room_closed") {
        for (const ws of entry.sockets.values()) {
          sendJson(ws, { type: "room_closed", reason: result.reason, serverTimeMs: Date.now() });
          try { ws.close(1000, result.reason); } catch {}
        }
        entry.sockets.clear();
        this.rooms.delete(entry.room.state.roomCode);
      }
    };

    server.addEventListener("message", (event) => {
      let msg;
      try {
        msg = JSON.parse(String(event.data));
      } catch {
        sendJson(server, { type: "error", code: "bad_json", message: "Invalid JSON." });
        return;
      }
      if (!msg || typeof msg.type !== "string") return;

      if (msg.type === "ping") {
        sendJson(server, { type: "pong", clientSentMs: msg.clientSentMs ?? Date.now(), serverTimeMs: Date.now() });
        return;
      }

      if (msg.type === "hello") {
        const memberId = String(msg.memberId || "").trim() || generateId("u");
        const role = String(msg.role || "guest").toLowerCase();
        let code = String(msg.roomCode || "").trim().toUpperCase().replace(/[^A-Z0-9]/g, "");

        let entry = code ? this.rooms.get(code) : null;
        if (role === "host") {
          if (!code || code.length < 4 || entry) {
            do {
              code = generateRoomCode(6);
            } while (this.rooms.has(code));
          }
          const room = new JamRoom({
            roomCode: code,
            roomName: msg.roomName || `${msg.name || "Lobo"}'s Jam`,
            hostId: memberId,
            permissionMode: msg.permissionMode || "COLLABORATIVE",
          });
          entry = { room, sockets: new Map() };
          this.rooms.set(code, entry);
        } else if (!entry) {
          sendJson(server, { type: "error", code: "room_not_found", message: `Room ${code || "?"} was not found.`, serverTimeMs: Date.now() });
          server.close(1000, "room_not_found");
          return;
        }

        const joinRes = entry.room.join(memberId, msg.name, msg.sourceLabel, role === "host");
        if (joinRes.kind === "rejected") {
          sendJson(server, { type: "error", code: joinRes.code, message: joinRes.message, serverTimeMs: Date.now() });
          server.close(1000, joinRes.code);
          return;
        }

        meta.roomCode = code;
        meta.memberId = memberId;
        entry.sockets.set(memberId, server);
        sendJson(server, { type: "welcome", memberId, room: entry.room.snapshot(), serverTimeMs: Date.now() });
        if (joinRes.kind === "broadcast") {
          broadcastRoom(entry, joinRes.room, joinRes.actorName, joinRes.summary, memberId);
        }
        return;
      }

      if (!meta.roomCode || !meta.memberId) {
        sendJson(server, { type: "error", code: "not_in_room", message: "Send hello first." });
        return;
      }
      const entry = this.rooms.get(meta.roomCode);
      if (!entry) {
        sendJson(server, { type: "room_closed", reason: "Room no longer exists", serverTimeMs: Date.now() });
        server.close(1000, "closed");
        return;
      }
      const res = entry.room.handle(meta.memberId, msg);
      applyResult(entry, server, res);
      if (msg.type === "leave") {
        entry.sockets.delete(meta.memberId);
        meta.roomCode = null;
        server.close(1000, "left");
      }
    });

    const onDisconnect = () => {
      if (!meta.roomCode || !meta.memberId) return;
      const entry = this.rooms.get(meta.roomCode);
      const code = meta.roomCode;
      const memberId = meta.memberId;
      meta.roomCode = null;
      if (!entry) return;
      if (entry.sockets.get(memberId) === server) {
        entry.sockets.delete(memberId);
        const res = entry.room.leave(memberId);
        applyResult(entry, null, res);
        if (entry.sockets.size === 0) this.rooms.delete(code);
      }
    };
    server.addEventListener("close", onDisconnect);
    server.addEventListener("error", onDisconnect);

    return new Response(null, { status: 101, webSocket: client });
  }
}

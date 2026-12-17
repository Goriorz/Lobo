// Zero-dependency Node.js RFC 6455 WebSocket relay server for Online Lobo Jam rooms.
// Run with: node server.mjs (Node 18+). No npm install required.
// GPL-3.0 (see LICENSE at repository root).

import crypto from "node:crypto";
import http from "node:http";
import path from "node:path";
import { pathToFileURL } from "node:url";
import { JamRoom, generateId, generateRoomCode } from "./room-engine.mjs";

const WS_MAGIC = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";
const MAX_FRAME_BYTES = 512 * 1024;
const IDLE_ROOM_TTL_MS = 2 * 60 * 60 * 1000;

function encodeWsFrame(opcode, payloadBuf) {
  const len = payloadBuf.length;
  let header;
  if (len < 126) {
    header = Buffer.alloc(2);
    header[0] = 0x80 | opcode;
    header[1] = len;
  } else if (len < 65536) {
    header = Buffer.alloc(4);
    header[0] = 0x80 | opcode;
    header[1] = 126;
    header.writeUInt16BE(len, 2);
  } else {
    header = Buffer.alloc(10);
    header[0] = 0x80 | opcode;
    header[1] = 127;
    header.writeBigUInt64BE(BigInt(len), 2);
  }
  return Buffer.concat([header, payloadBuf]);
}

class WsClient {
  constructor(socket, onMessage, onClose) {
    this.socket = socket;
    this.onMessage = onMessage;
    this.onClose = onClose;
    this.buffer = Buffer.alloc(0);
    this.fragments = [];
    this.closed = false;
    this.roomCode = null;
    this.memberId = null;

    socket.setNoDelay(true);
    socket.on("data", (chunk) => this.#onData(chunk));
    socket.on("close", () => this.#cleanup());
    socket.on("error", () => this.#cleanup());
  }

  sendJson(obj) {
    if (this.closed || this.socket.destroyed) return;
    const payload = Buffer.from(JSON.stringify(obj), "utf8");
    try {
      this.socket.write(encodeWsFrame(0x1, payload));
    } catch {
      this.#cleanup();
    }
  }

  ping() {
    if (this.closed || this.socket.destroyed) return;
    try {
      this.socket.write(encodeWsFrame(0x9, Buffer.alloc(0)));
    } catch {
      this.#cleanup();
    }
  }

  close(code = 1000, reason = "") {
    if (this.closed) return;
    const reasonBuf = Buffer.from(reason.slice(0, 120), "utf8");
    const payload = Buffer.alloc(2 + reasonBuf.length);
    payload.writeUInt16BE(code, 0);
    reasonBuf.copy(payload, 2);
    try {
      this.socket.write(encodeWsFrame(0x8, payload));
    } catch {
      // ignore
    }
    this.socket.end();
    this.#cleanup();
  }

  #cleanup() {
    if (this.closed) return;
    this.closed = true;
    this.onClose(this);
  }

  #onData(chunk) {
    if (this.closed) return;
    this.buffer = Buffer.concat([this.buffer, chunk]);
    while (this.buffer.length >= 2) {
      const b0 = this.buffer[0];
      const b1 = this.buffer[1];
      const fin = (b0 & 0x80) !== 0;
      const opcode = b0 & 0x0f;
      const masked = (b1 & 0x80) !== 0;
      let payloadLen = b1 & 0x7f;
      let offset = 2;

      if (payloadLen === 126) {
        if (this.buffer.length < 4) return;
        payloadLen = this.buffer.readUInt16BE(2);
        offset = 4;
      } else if (payloadLen === 127) {
        if (this.buffer.length < 10) return;
        const bigLen = this.buffer.readBigUInt64BE(2);
        if (bigLen > BigInt(MAX_FRAME_BYTES)) {
          this.close(1009, "Message too big");
          return;
        }
        payloadLen = Number(bigLen);
        offset = 10;
      }

      if (payloadLen > MAX_FRAME_BYTES) {
        this.close(1009, "Message too big");
        return;
      }

      const maskBytes = masked ? 4 : 0;
      const frameLen = offset + maskBytes + payloadLen;
      if (this.buffer.length < frameLen) return;

      const payload = Buffer.alloc(payloadLen);
      if (masked) {
        const mask = this.buffer.subarray(offset, offset + 4);
        const raw = this.buffer.subarray(offset + 4, frameLen);
        for (let i = 0; i < payloadLen; i++) {
          payload[i] = raw[i] ^ mask[i & 3];
        }
      } else {
        this.buffer.copy(payload, 0, offset, frameLen);
      }
      this.buffer = this.buffer.subarray(frameLen);

      if (opcode === 0x8) {
        this.close(1000, "bye");
        return;
      }
      if (opcode === 0x9) {
        try {
          this.socket.write(encodeWsFrame(0xA, payload));
        } catch {
          this.#cleanup();
        }
        continue;
      }
      if (opcode === 0xA) continue;

      if (opcode === 0x1 || opcode === 0x0) {
        this.fragments.push(payload);
        const total = this.fragments.reduce((sum, b) => sum + b.length, 0);
        if (total > MAX_FRAME_BYTES) {
          this.close(1009, "Message too big");
          return;
        }
        if (fin) {
          const text = Buffer.concat(this.fragments).toString("utf8");
          this.fragments = [];
          this.onMessage(this, text);
        }
      }
    }
  }
}

export function createJamRelayServer() {
  /** @type {Map<string, { room: JamRoom, sockets: Map<string, WsClient> }>} */
  const rooms = new Map();

  function broadcastRoom(entry, roomState, actorName, summary, excludeMemberId = null) {
    const packet = {
      type: "room_state",
      room: roomState,
      serverTimeMs: roomState.serverTimeMs,
      actorName,
      eventSummary: summary,
    };
    for (const [id, client] of entry.sockets.entries()) {
      if (id !== excludeMemberId) client.sendJson(packet);
    }
  }

  function applyResult(entry, sender, result) {
    if (!result || result.kind === "noop") return;
    if (result.kind === "unicast") {
      sender?.sendJson(result.message);
    } else if (result.kind === "rejected") {
      sender?.sendJson({
        type: "error",
        code: result.code,
        message: result.message,
        serverTimeMs: Date.now(),
      });
    } else if (result.kind === "broadcast") {
      broadcastRoom(entry, result.room, result.actorName, result.summary);
    } else if (result.kind === "kick_and_broadcast") {
      const kicked = entry.sockets.get(result.kickedMemberId);
      if (kicked) {
        entry.sockets.delete(result.kickedMemberId);
        kicked.roomCode = null;
        kicked.sendJson({ type: "room_closed", reason: result.kickReason, serverTimeMs: Date.now() });
        kicked.close(1000, result.kickReason);
      }
      broadcastRoom(entry, result.room, result.actorName, result.summary);
    } else if (result.kind === "room_closed") {
      for (const client of entry.sockets.values()) {
        client.roomCode = null;
        client.sendJson({ type: "room_closed", reason: result.reason, serverTimeMs: Date.now() });
        client.close(1000, result.reason);
      }
      entry.sockets.clear();
      rooms.delete(entry.room.state.roomCode);
    }
  }

  function handleMessage(client, text) {
    let msg;
    try {
      msg = JSON.parse(text);
    } catch {
      client.sendJson({ type: "error", code: "bad_json", message: "Invalid JSON payload." });
      return;
    }
    if (!msg || typeof msg.type !== "string") return;

    if (msg.type === "ping") {
      client.sendJson({ type: "pong", clientSentMs: msg.clientSentMs ?? Date.now(), serverTimeMs: Date.now() });
      return;
    }

    if (msg.type === "hello") {
      const memberId = String(msg.memberId || "").trim() || generateId("u");
      const role = String(msg.role || "guest").toLowerCase();
      let code = String(msg.roomCode || "").trim().toUpperCase().replace(/[^A-Z0-9]/g, "");

      let entry = code ? rooms.get(code) : null;
      if (role === "host") {
        if (!code || code.length < 4 || entry) {
          do {
            code = generateRoomCode(6);
          } while (rooms.has(code));
        }
        const room = new JamRoom({
          roomCode: code,
          roomName: msg.roomName || `${msg.name || "Lobo"}'s Jam`,
          hostId: memberId,
          permissionMode: msg.permissionMode || "COLLABORATIVE",
        });
        entry = { room, sockets: new Map() };
        rooms.set(code, entry);
      } else if (!entry) {
        client.sendJson({
          type: "error",
          code: "room_not_found",
          message: `Room ${code || "?"} was not found.`,
          serverTimeMs: Date.now(),
        });
        client.close(1000, "room_not_found");
        return;
      }

      const joinRes = entry.room.join(memberId, msg.name, msg.sourceLabel, role === "host");
      if (joinRes.kind === "rejected") {
        client.sendJson({ type: "error", code: joinRes.code, message: joinRes.message, serverTimeMs: Date.now() });
        client.close(1000, joinRes.code);
        return;
      }

      const prevSocket = entry.sockets.get(memberId);
      if (prevSocket && prevSocket !== client) {
        prevSocket.roomCode = null;
        prevSocket.close(1000, "replaced");
      }
      client.roomCode = code;
      client.memberId = memberId;
      entry.sockets.set(memberId, client);

      client.sendJson({
        type: "welcome",
        memberId,
        room: entry.room.snapshot(),
        serverTimeMs: Date.now(),
      });
      if (joinRes.kind === "broadcast") {
        broadcastRoom(entry, joinRes.room, joinRes.actorName, joinRes.summary, memberId);
      }
      return;
    }

    if (!client.roomCode || !client.memberId) {
      client.sendJson({ type: "error", code: "not_in_room", message: "Send hello first.", serverTimeMs: Date.now() });
      return;
    }
    const entry = rooms.get(client.roomCode);
    if (!entry) {
      client.sendJson({ type: "room_closed", reason: "Room no longer exists", serverTimeMs: Date.now() });
      client.close(1000, "closed");
      return;
    }
    const res = entry.room.handle(client.memberId, msg);
    applyResult(entry, client, res);
    if (msg.type === "leave") {
      entry.sockets.delete(client.memberId);
      client.roomCode = null;
      client.close(1000, "left");
    }
  }

  function handleClose(client) {
    if (!client.roomCode || !client.memberId) return;
    const entry = rooms.get(client.roomCode);
    const code = client.roomCode;
    const memberId = client.memberId;
    client.roomCode = null;
    if (!entry) return;
    if (entry.sockets.get(memberId) === client) {
      entry.sockets.delete(memberId);
      const res = entry.room.leave(memberId);
      applyResult(entry, null, res);
      if (entry.sockets.size === 0) rooms.delete(code);
    }
  }

  const server = http.createServer((req, res) => {
    if (req.url === "/health" || req.url === "/") {
      const body = JSON.stringify({
        ok: true,
        service: "lobo-jam-relay",
        rooms: rooms.size,
        timeMs: Date.now(),
      });
      res.writeHead(200, { "Content-Type": "application/json", "Cache-Control": "no-store" });
      res.end(body);
      return;
    }
    res.writeHead(404, { "Content-Type": "text/plain" });
    res.end("Not found");
  });

  server.on("upgrade", (req, socket) => {
    const key = req.headers["sec-websocket-key"];
    if (!key) {
      socket.write("HTTP/1.1 400 Bad Request\r\n\r\n");
      socket.destroy();
      return;
    }
    const accept = crypto.createHash("sha1").update(key + WS_MAGIC).digest("base64");
    socket.write(
      [
        "HTTP/1.1 101 Switching Protocols",
        "Upgrade: websocket",
        "Connection: Upgrade",
        `Sec-WebSocket-Accept: ${accept}`,
        "",
        "",
      ].join("\r\n")
    );
    new WsClient(socket, handleMessage, handleClose);
  });

  const sweep = setInterval(() => {
    const now = Date.now();
    for (const [code, entry] of rooms.entries()) {
      for (const client of entry.sockets.values()) client.ping();
      if (entry.sockets.size === 0 || now - entry.room.lastActivityMs > IDLE_ROOM_TTL_MS) {
        applyResult(entry, null, { kind: "room_closed", reason: "Room expired due to inactivity" });
        rooms.delete(code);
      }
    }
  }, 30_000);
  sweep.unref();

  server.on("close", () => clearInterval(sweep));
  return server;
}

const isMain = Boolean(process.argv[1]) && import.meta.url === pathToFileURL(path.resolve(process.argv[1])).href;
if (isMain) {
  const port = Number(process.env.PORT || 8789);
  const host = process.env.HOST || "0.0.0.0";
  const server = createJamRelayServer();
  server.listen(port, host, () => {
    console.log(`Lobo Jam WebSocket Relay listening on ws://${host}:${port} (health: /health)`);
  });
}

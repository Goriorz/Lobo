// End-to-end test for Lobo Jam WebSocket Relay server (uses native Node.js WebSocket or raw socket).
import assert from "node:assert/strict";
import crypto from "node:crypto";
import net from "node:net";
import { createJamRelayServer } from "./server.mjs";

function connectRawWs(port) {
  return new Promise((resolve, reject) => {
    const socket = net.createConnection({ host: "127.0.0.1", port }, () => {
      const key = crypto.randomBytes(16).toString("base64");
      socket.write(
        [
          "GET /ws HTTP/1.1",
          `Host: 127.0.0.1:${port}`,
          "Upgrade: websocket",
          "Connection: Upgrade",
          `Sec-WebSocket-Key: ${key}`,
          "Sec-WebSocket-Version: 13",
          "",
          "",
        ].join("\r\n")
      );
    });

    let upgraded = false;
    let buf = Buffer.alloc(0);
    const queue = [];
    const waiters = [];

    function push(msg) {
      if (waiters.length > 0) waiters.shift()(msg);
      else queue.push(msg);
    }

    socket.on("data", (chunk) => {
      buf = Buffer.concat([buf, chunk]);
      if (!upgraded) {
        const idx = buf.indexOf("\r\n\r\n");
        if (idx < 0) return;
        const head = buf.subarray(0, idx).toString("utf8");
        assert.ok(head.includes("101 Switching Protocols"), "Expected 101 handshake");
        buf = buf.subarray(idx + 4);
        upgraded = true;
        resolve({
          send(obj) {
            const data = Buffer.from(JSON.stringify(obj), "utf8");
            const mask = crypto.randomBytes(4);
            const len = data.length;
            let hdr;
            if (len < 126) {
              hdr = Buffer.from([0x81, 0x80 | len]);
            } else {
              hdr = Buffer.alloc(4);
              hdr[0] = 0x81;
              hdr[1] = 0x80 | 126;
              hdr.writeUInt16BE(len, 2);
            }
            const masked = Buffer.alloc(len);
            for (let i = 0; i < len; i++) masked[i] = data[i] ^ mask[i & 3];
            socket.write(Buffer.concat([hdr, mask, masked]));
          },
          next() {
            if (queue.length > 0) return Promise.resolve(queue.shift());
            return new Promise((res) => waiters.push(res));
          },
          close() {
            socket.end();
          },
        });
      }
      while (buf.length >= 2) {
        const opcode = buf[0] & 0x0f;
        let len = buf[1] & 0x7f;
        let off = 2;
        if (len === 126) {
          if (buf.length < 4) return;
          len = buf.readUInt16BE(2);
          off = 4;
        }
        if (buf.length < off + len) return;
        const payload = buf.subarray(off, off + len);
        buf = buf.subarray(off + len);
        if (opcode === 0x1) push(JSON.parse(payload.toString("utf8")));
      }
    });
    socket.on("error", reject);
  });
}

async function run() {
  const server = createJamRelayServer();
  await new Promise((r) => server.listen(0, "127.0.0.1", r));
  const { port } = server.address();

  const host = await connectRawWs(port);
  const guest = await connectRawWs(port);

  try {
    host.send({
      type: "hello",
      role: "host",
      memberId: "host-1",
      name: "Adila",
      sourceLabel: "Spotify",
      roomName: "Lobo Online Test",
      permissionMode: "QUEUE_ONLY",
    });
    const hostWelcome = await host.next();
    assert.equal(hostWelcome.type, "welcome");
    const code = hostWelcome.room.roomCode;
    assert.equal(code.length, 6);

    guest.send({
      type: "hello",
      role: "guest",
      memberId: "guest-1",
      name: "Budi",
      sourceLabel: "YT Music",
      roomCode: code,
    });
    const guestWelcome = await guest.next();
    assert.equal(guestWelcome.type, "welcome");
    assert.equal(guestWelcome.room.members.length, 2);
    const hostJoinUpdate = await host.next();
    assert.equal(hostJoinUpdate.type, "room_state");
    assert.equal(hostJoinUpdate.room.members.length, 2);

    // Guest tries to pause in QUEUE_ONLY mode -> rejected.
    guest.send({ type: "control", action: "PAUSE" });
    const denied = await guest.next();
    assert.equal(denied.type, "error");
    assert.equal(denied.code, "forbidden");

    // Host starts playback -> both receive synced state.
    host.send({
      type: "set_playback",
      track: { title: "Nights", artist: "Frank Ocean", spotifyId: "7eqoqGkKwgOaWNNHx90uEZ", durationMs: 307000 },
      isPlaying: true,
      positionMs: 5000,
    });
    const [hSync, gSync] = await Promise.all([host.next(), guest.next()]);
    assert.equal(hSync.room.playback.track.title, "Nights");
    assert.equal(gSync.room.playback.track.title, "Nights");

    // Guest adds song to queue in QUEUE_ONLY mode -> allowed!
    guest.send({
      type: "queue_add",
      track: { title: "Redbone", artist: "Childish Gambino", ytmVideoId: "Kp7eSUU9oy8", durationMs: 326000 },
    });
    const [hQueue, gQueue] = await Promise.all([host.next(), guest.next()]);
    assert.equal(hQueue.room.queue.length, 1);
    assert.equal(gQueue.room.queue[0].addedByName, "Budi");

    // Ping/pong clock sync.
    guest.send({ type: "ping", clientSentMs: 99999 });
    const pong = await guest.next();
    assert.equal(pong.type, "pong");
    assert.equal(pong.clientSentMs, 99999);

    console.log("PASS: Lobo Jam relay server end-to-end test succeeded!");
  } finally {
    host.close();
    guest.close();
    server.close();
  }
}

run().catch((err) => {
  console.error(err);
  process.exit(1);
});

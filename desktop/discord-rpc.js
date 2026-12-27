const net = require('net');
const os = require('os');
const path = require('path');
const crypto = require('crypto');

const LOBO_DISCORD_CLIENT_ID = '1311358479521943662';

/**
 * Zero-dependency native Discord IPC Rich Presence client for Windows (named pipe) & macOS/Linux (Unix socket).
 * Connects straight to the local Discord desktop app — no Discord user token required!
 */
class DiscordIpcClient {
  constructor(clientId = LOBO_DISCORD_CLIENT_ID) {
    this.clientId = clientId;
    this.socket = null;
    this.ready = false;
    this.connecting = false;
    this.enabled = true;
    this.lastActivity = null;
    this.lastKey = '';
    this.rxBuf = Buffer.alloc(0);
    this.reconnectTimer = null;
  }

  setEnabled(on) {
    this.enabled = !!on;
    if (!this.enabled) {
      this.clear();
      this.disconnect();
    } else if (this.lastActivity) {
      this.update(this.lastActivity);
    }
  }

  _ipcPaths() {
    const out = [];
    for (let i = 0; i < 10; i++) {
      if (process.platform === 'win32') {
        out.push(`\\\\?\\pipe\\discord-ipc-${i}`);
      } else {
        const dir = process.env.XDG_RUNTIME_DIR || process.env.TMPDIR || process.env.TMP || process.env.TEMP || os.tmpdir();
        out.push(path.join(dir, `discord-ipc-${i}`));
      }
    }
    return out;
  }

  _encode(op, payload) {
    const json = Buffer.from(JSON.stringify(payload), 'utf8');
    const hdr = Buffer.alloc(8);
    hdr.writeInt32LE(op, 0);
    hdr.writeInt32LE(json.length, 4);
    return Buffer.concat([hdr, json]);
  }

  connect() {
    if (!this.enabled || this.ready || this.connecting) return;
    this.connecting = true;
    const paths = this._ipcPaths();
    let idx = 0;

    const tryNext = () => {
      if (!this.enabled || idx >= paths.length) {
        this.connecting = false;
        this._scheduleReconnect();
        return;
      }
      const p = paths[idx++];
      const sock = net.createConnection(p);
      let opened = false;

      sock.once('connect', () => {
        opened = true;
        this.socket = sock;
        this.rxBuf = Buffer.alloc(0);
        try {
          sock.write(this._encode(0, { v: 1, client_id: this.clientId }));
        } catch (_) {}
      });

      sock.on('data', (chunk) => {
        this.rxBuf = Buffer.concat([this.rxBuf, chunk]);
        while (this.rxBuf.length >= 8) {
          const op = this.rxBuf.readInt32LE(0);
          const len = this.rxBuf.readInt32LE(4);
          if (len < 0 || len > 1024 * 1024) {
            sock.destroy();
            return;
          }
          if (this.rxBuf.length < 8 + len) break;
          const body = this.rxBuf.subarray(8, 8 + len).toString('utf8');
          this.rxBuf = this.rxBuf.subarray(8 + len);
          this._handleFrame(op, body);
        }
      });

      sock.once('error', () => {
        if (!opened) {
          tryNext();
        } else {
          this._onClosed(sock);
        }
      });

      sock.once('close', () => {
        if (opened) this._onClosed(sock);
      });
    };

    tryNext();
  }

  _handleFrame(op, raw) {
    if (op === 2) {
      this._onClosed(this.socket);
      return;
    }
    if (op === 3) {
      try {
        this.socket?.write(this._encode(4, JSON.parse(raw || '{}')));
      } catch (_) {}
      return;
    }
    if (op === 1) {
      try {
        const msg = JSON.parse(raw);
        if (msg.evt === 'READY') {
          this.ready = true;
          this.connecting = false;
          this.lastKey = '';
          if (this.lastActivity) this._sendActivity(this.lastActivity);
        }
      } catch (_) {}
    }
  }

  _onClosed(sock) {
    if (this.socket === sock) this.socket = null;
    this.ready = false;
    this.connecting = false;
    this.lastKey = '';
    if (this.enabled) this._scheduleReconnect();
  }

  _scheduleReconnect() {
    if (this.reconnectTimer || !this.enabled) return;
    this.reconnectTimer = setTimeout(() => {
      this.reconnectTimer = null;
      if (this.enabled && !this.ready && !this.connecting) this.connect();
    }, 15000);
  }

  update(track) {
    this.lastActivity = track || null;
    if (!this.enabled) return;
    if (!this.ready) {
      if (!this.connecting) this.connect();
      return;
    }
    this._sendActivity(track);
  }

  clear() {
    this.lastActivity = null;
    this.lastKey = '';
    if (this.ready && this.socket) {
      this._sendActivity(null);
    }
  }

  _sendActivity(track) {
    if (!this.ready || !this.socket) return;
    const active = track && track.playing && track.title;
    const key = active
      ? `${track.title}|${track.artist}|${track.album}|${Math.floor((track.positionMs || 0) / 15000)}`
      : 'IDLE';
    if (key === this.lastKey) return;
    this.lastKey = key;

    let activity = null;
    if (active) {
      activity = {
        type: 2, // Listening
        details: String(track.title).slice(0, 128),
        state: String(track.artist || 'Lobo Desktop').slice(0, 128),
        assets: {
          large_image: track.coverUrl && /^https?:\/\//i.test(track.coverUrl) ? track.coverUrl : undefined,
          large_text: String(track.album || 'Listening on Lobo Desktop').slice(0, 128),
        },
      };
      if (track.durationMs > 0) {
        const start = Math.max(0, Math.floor((Date.now() - (track.positionMs || 0)) / 1000));
        const end = start + Math.floor(track.durationMs / 1000);
        activity.timestamps = { start, end };
      }
    }

    const packet = {
      cmd: 'SET_ACTIVITY',
      args: { pid: process.pid, activity },
      nonce: crypto.randomUUID ? crypto.randomUUID() : String(Date.now()),
    };
    try {
      this.socket.write(this._encode(1, packet));
    } catch (_) {}
  }

  disconnect() {
    if (this.reconnectTimer) {
      clearTimeout(this.reconnectTimer);
      this.reconnectTimer = null;
    }
    this.ready = false;
    this.connecting = false;
    if (this.socket) {
      try { this.socket.destroy(); } catch (_) {}
      this.socket = null;
    }
  }
}

module.exports = { DiscordIpcClient };

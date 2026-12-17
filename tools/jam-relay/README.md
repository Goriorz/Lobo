# Lobo Jam Online Relay Server

Lightweight WebSocket relay server powering **Online Lobo Jam** rooms across networks.
(Note: **LAN / Wi-Fi / Hotspot** Lobo Jam rooms run directly phone-to-phone with zero server.)

## Option 1: Node.js (Zero Dependencies — VPS, Railway, Render, Fly.io, Termux)

Requires Node.js 18+ (no `npm install` needed):

```bash
cd tools/jam-relay
PORT=8789 node server.mjs
```

Health check: `GET http://localhost:8789/health`
WebSocket endpoint: `wss://<your-domain>/ws` (or `ws://10.0.2.2:8789/ws` from Android emulator).

Run the end-to-end test suite:

```bash
node test.mjs
```

## Option 2: Cloudflare Workers + Durable Objects (Free Tier Global `wss://`)

```bash
cd tools/jam-relay/cloudflare-worker
npx wrangler deploy
```

Wrangler outputs `https://lobo-jam-relay.<subdomain>.workers.dev` — use `wss://lobo-jam-relay.<subdomain>.workers.dev` as your Lobo Jam Relay URL.

## Configuring in Lobo

- **At runtime**: Open **Settings → Lobo Jam** (or the **Lobo Jam** sheet in the player) and enter your relay URL (`wss://...`).
- **At build time**: Pass `-PloboJamRelayUrl=wss://your-relay.example.com` (or set env `LOBO_JAM_RELAY_URL`) when building the APK so every install uses your relay by default.

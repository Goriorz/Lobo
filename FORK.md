# Fork notes

**Lobo** (`Goriorz/Lobo`, `app.lobo.music`) is a GPL-3.0 community fork of [Revera](https://github.com/caruno-git/Revera), which itself is a GPL-3.0 fork of [Myspoti](https://github.com/kota-zo/myspoti) / [kota-zo/Orpheon](https://github.com/kota-zo/Orpheon). All original copyright notices, credits, and GPL-3.0 licensing terms (`LICENSE`, `AGENTS.md`, `THIRD_PARTY_NOTICES.md`) are preserved.

Modifications in **Lobo**:

- Rebranded app label and Package ID to **Lobo** (`app.lobo.music` across debug, release, and Wear OS builds) so it can be installed side by side with Revera and Orpheon.
- Added **Lobo Jam** (`:jam` pure-Kotlin module + Android integration + `tools/jam-relay/` server):
  - **Hybrid connectivity**: Online listen-together rooms over WebSocket relay (`wss://`) with shareable 6-character room codes, `lobo://jam` deep links, and QR codes, PLUS zero-server **LAN / Wi-Fi / Hotspot** rooms with mDNS (`_lobo-jam._tcp.`) auto-discovery.
  - **Flexible host permissions**: Host can switch live between **Collaborative** (everyone controls playback & queue), **Queue Only** (host controls playback, guests can queue), and **Host Only** (guests listen in sync).
  - **Cross-source sync**: Participants on Spotify, YouTube Music, or third-party audio extensions jam in the same room via ISRC / track-ID / catalog-match resolution and NTP-style clock/drift synchronization.
  - Deployable zero-dependency Node.js WebSocket relay server and Cloudflare Workers + Durable Objects relay included in `tools/jam-relay/`.

Upstream **Revera** modifications inherited by this fork:

- Rebranded package and app labels to **Revera** (`app.revera.dev` across all debug and release builds, updates via `caruno-git/Revera`; APK signing cert `CN=Android Debug, O=Android, C=US`, alias `androiddebugkey`, `SHA-256: 2168918614771421e3247050597896923591cf147edd0ee23bdbd96768a24dac`).
- Visible downloads saved in `Download/Revera` (with backwards-compatible reading of `Download/Orpheon` and `Music/Orpheon`).
- Lyrics and cover embedded in the downloaded file (USLT+SYLT / APIC for MP3, ©lyr / covr for M4A, Vorbis LYRICS + PICTURE + `.lrc` sidecar for FLAC), before the public scan or the private encryption.
- A lyrics badge in the track rows (checked over Wi-Fi only, cached).
- Server-verified profile badges and launcher icons (`ECDSA P-256`).
- Rust ARM64 CDN audio transport (`orpheon-audio-transport`) and Compose backdrop rendering optimizations.
- Login flow and diagnostic log improvements.
- YouTube Music as an Android music account: Home, library, account mutations, web playback, native queue, background playback, lyrics position, downloads through extensions and online radio after downloaded songs. Radio after a playlist is a separate opt-in; recommendation shelves are excluded from the playlist itself.
- YTM document-start content filter adapted from uBlock Origin/uAssets, with source revisions and license notices in THIRD_PARTY_NOTICES.md.
- Immersive regular cover sizing (maximum 45% of the former expansion range) with a separate full-screen switch, and Russian display/thermal-setting translations.

Upstream license (GPL-3.0) and credits are kept unchanged.

# Changelog

## 1.0.0-beta.1
- Rebranded fork to **Lobo** (`app.lobo.music`) with custom Lobo adaptive icon, Android TV banner, and Wear OS icon, installable side by side with Revera and Orpheon (GPL-3.0, upstream credits preserved).
- Added **Lobo Jam (Hybrid Online + LAN)**: listen together with other Lobo users over local Wi-Fi/Hotspot (zero server + mDNS auto-discovery) or Online via WebSocket relay (`tools/jam-relay/` for Node.js & Cloudflare Workers).
- Added flexible Host permission controls (**All control**, **Queue only**, **Host only**), shared Jam queue, QR code / `lobo://jam` deep-link invites, and NTP-style clock & drift synchronization.
- Added **cross-source track resolution** so participants on Spotify, YouTube Music, and audio extensions can jam together in the same room.
- Added bilingual English & Indonesian Lobo Jam UI across Classic and Immersive layouts.

## 1.1.0-gecko-necko
- Migrated embedded web playback host to GeckoView + Necko transport with improved VPN and background reliability.
- Fixed Immersive player lyric preview line wrapping and bottom-edge anchoring above the track title.
- Smoother Home scrolling and screen/tab transitions.
- Changed default extension download quality mode to Prefer for graceful fallback.
- Added one-time first-launch verification gate.

## 1.0.x
- Rebranded UI and package to Revera (`app.revera.dev`) with Classic and Immersive looks.
- Added word-by-word synced lyrics, Genius song meanings, Live Radio (Radio Browser), 10-band equalizer, A-B loop, and per-output audio profiles.
- Added Android TV Night Blackout, Sleep Timer, Wear OS companion, and sandboxed third-party extensions.

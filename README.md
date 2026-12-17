<p align="center">
  <img src="docs/brand/lobo-logo-512.png" alt="Lobo logo" width="128">
</p>

<h1 align="center">Lobo</h1>

<p align="center">
  <a href="https://github.com/Goriorz/Lobo/releases"><b>Download Lobo APKs (ARMv8 / ARMv7 / Universal / TV)</b></a>
</p>

Lobo (`app.lobo.music`) is an independent GPL-3.0 community fork of [Revera](https://github.com/caruno-git/Revera) and [Myspoti / Orpheon](https://github.com/kota-zo/myspoti). Original credits and GPL-3.0 licensing notices are preserved (see [`FORK.md`](FORK.md) and [`LICENSE`](LICENSE)).

**A modular music player for Android, Android TV, and Wear OS with Lobo Jam.** Features hybrid Online + LAN listen-together jamming between Lobo users across Spotify, YouTube Music, and audio extensions, Classic and Immersive UI layouts, local audio playback, synced word-by-word lyrics, internet radio, and sandboxed third-party extensions.

## Features

- **Lobo Jam (Listen Together)**: jam with other Lobo users either **online** (via a lightweight WebSocket relay server included in [`tools/jam-relay/`](tools/jam-relay/)) or **locally on Wi-Fi / Hotspot** with zero server via automatic mDNS discovery. Supports QR/deep-link invites (`lobo://jam`), flexible host permissions (Collaborative / Queue Only / Host Only), shared queue, NTP-style drift sync, and **cross-source track matching** across Spotify, YouTube Music, and audio extensions.
- **Lobo Band (Metronome, 4-Stem Separator & Band Sync)**: dedicated **Band** tab matching both Classic and Immersive looks. Send any track directly via **"Send to Lobo Band"** in its `...` menu, auto-detect BPM/beat grid/key via bundled Beat This! AI ONNX, separate into **Drums, Vocals, Bass, Instruments** via built-in Fast Offline DSP or optional on-demand **HTDemucs AI ONNX**, export custom WAV mixes/stems, and sync click + count-in + backing tracks over local Wi-Fi/Hotspot with independent personal IEM faders per band member.
- **Two visual layouts**: switch between Classic and Immersive (mesh backdrop, glass sheets, adaptive cover sizing) in Settings, Display.
- **Local library and offline playback**: play local device audio files and manage offline libraries stored in `Download/Lobo` (also reads existing `Download/Revera` files).
- **Playback tools**: 10-band equalizer with presets, playback speed (0.5x to 2x), skip silence, A-B loop, crossfade, sleep timer, and Stats for nerds.
- **Synced lyrics and meanings**: word-by-word and line-by-line lyrics with translation and romanization, plus song meanings from Genius.
- **Live Radio**: optional internet radio powered by [Radio Browser](https://www.radio-browser.info) (HTTPS streams only, favorites saved locally).
- **Sandboxed extensions**: optional third-party scripts for additional lyrics, metadata, or audio providers with explicit per-action permission prompts.
- **Multi-device support**: Android Auto, Android TV (with Night Blackout and remote shortcuts), Wear OS companion, and 69 languages.

## Get started

1. Open [Lobo Releases](https://github.com/Goriorz/Lobo/releases) and download **1 `.apk` file directly** (no `.zip` needed) matching your device (Android 10+):
   - **`ARMv8.apk`** — recommended for almost all modern 64-bit Android phones
   - **`ARMv7.apk`** — for older 32-bit Android phones
   - **`universal.apk`** — works on both 64-bit and 32-bit if you are unsure
   - **`TV.apk`** — for Android TV / Google TV
2. Configure your preferred audio sources, local folders, or extensions in Settings.
3. Open **Lobo Jam** from the player or Devices sheet to jam over local Wi-Fi/Hotspot (zero server) or Online (configure a relay URL from [`tools/jam-relay/`](tools/jam-relay/)).
4. For Obtainium, add `https://github.com/Goriorz/Lobo` (enable **Include prereleases** for beta builds).

## Screenshots

Two looks, switched in Settings, Display.

**Immersive**

| Home | Player |
|:---:|:---:|
| <img src="docs/screenshots/immersive-home.jpg" width="200" alt="Immersive home"> | <img src="docs/screenshots/immersive-player.jpg" width="200" alt="Immersive player"> |

**Classic**

| Home | Player | Artist | Album |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/home.jpg" width="200" alt="Classic home"> | <img src="docs/screenshots/player.jpg" width="200" alt="Classic player"> | <img src="docs/screenshots/artist.jpg" width="200" alt="Artist"> | <img src="docs/screenshots/album.jpg" width="200" alt="Album"> |

## Building from source

Requirements: JDK 17+ and Android SDK (`compileSdk 37`).

```bash
cd base
./gradlew :jam:test :app:testDebugUnitTest
./gradlew assembleDebug
```

## Support

Report bugs and feature requests in [Lobo Issues](https://github.com/Goriorz/Lobo/issues).

## Credits

### Upstream Projects

- [Revera](https://github.com/caruno-git/Revera) (GPL-3.0) — upstream fork
- [Myspoti / Orpheon](https://github.com/kota-zo/myspoti) (GPL-3.0) — original project

### Contributors

- **carunodev** ([@caruno-git](https://github.com/caruno-git))
- **Not-a-dude** ([@Not-a-dude](https://github.com/Not-a-dude))
- **DgM** ([@doggywatty](https://github.com/doggywatty))

### Third-party projects

- [BitChord](https://github.com/kushagrasinghx/BitChord) (GPL-3.0-or-later): Immersive look and equalizer.
- [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) (GPL-3.0): media metadata and extraction.
- [Reorderable](https://github.com/Calvin-LL/Reorderable) (Apache-2.0): draggable queue rows.
- Lyrics: [LRCLIB](https://lrclib.net), LyricsPlus, lrc.red, Kugou, NetEase; song meanings: [Genius](https://genius.com).
- [Material Icons](https://github.com/google/material-design-icons) (Apache 2.0) and [Manrope](https://github.com/googlefonts/manrope) (SIL OFL 1.1).

Full notices: [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).

## License

GPL-3.0. All derivatives must preserve license notices and publish complete source under GPL-3.0.

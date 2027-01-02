# Changelog

## 1.0.0-beta.17
- **6-DOF Head Angle (Roll / Yaw / Pitch) + Palpable Head Distance (IPD Z-Depth) Parallax (Android + Desktop):**
  - Android Camera2 (`STATISTICS_FACE_DETECT_MODE_FULL`) & Desktop Webcam (`FaceDetector` + covariance fallback) now compute real **Head Roll** (ear-to-shoulder tilt from eye line -> counter-horizon `rotationZ`), **Head Yaw & Pitch** (turning/nodding orientation from eye + mouth landmarks vs face box -> natural 3D perspective tilt), AND boosted **IPD Head Distance Z-Depth** (`cameraDistance` FOV widening + up to `1.22×` foreground magnification + expanding 3D corridor tunnel when leaning closer to the screen!), all auto-calibrated to your resting posture and smoothed via One-Euro + 120Hz Critically Damped Spring.
- **Rebuilt Kinetic 3D Home (`Flow` Default) — Silky 120FPS Vertical + Horizontal Left-Right 3D Scrolling:**
  - Replaced the single-axis Home layout with the new unified **`Flow`** 3D Home over the live 6-DOF wireframe corridor: horizontal Facet filter pills (`All · Music · Podcasts`), 2-column Quick Rotation glass shortcuts, a Featured **3D DISC™ horizontal swipe carousel** (`Wave | Shelf` toggle + opposite-direction shadows), AND every Spotify Home shelf flowing vertically with native **120FPS zero-recomposition horizontal left↔right 3D scrolling** (keeping `Corridor` with dual-axis vertical + horizontal drag & `Disc` 1 tap away!).
- **Fixed Home Navigation, Sub-Page Exit & `START` Landing Loop Bugs:**
  - Fixed `KineticBottomDock` so tapping Home/any tab while on a sub-page cleanly exits back to the tab root WITHOUT firing `TabReselect` (no unwanted scroll reset or forced `vm.refresh()`), and tapping Home from any other tab always lands cleanly on Home root.
  - Fixed `KineticLandingController` (`visible = false` by default, strict single cold-boot launch guard, `BackHandler` dismiss, and moved Landing preview cleanly into Settings instead of an accidental Home header button) + persisted `Corridor`/`Disc` scroll positions with `rememberSaveable` so Home never loops back to `START` or resets to item #0.

## 1.0.0-beta.16
- **Android Fix — Eliminated Random Auto-Pause Right After Switching to Lossless Source:**
  - Fixed a 3-way race during the overlapping **Spotify-first → Lossless** crossfade (`playFromStandby` + `pauseSlowly`):
    1. Added `SongPlayer.beginOverlappingLocalHandoff()` so `localStartedAt`, `engineUriBeforeLocal`, and `handoffFadeInFlight` are armed before `LocalPlayer` activates — preventing `engineWhileLocal()` from mistaking Spotify's fading-out state for a takeover and stopping `LocalPlayer`.
    2. Gated `AccountSync.onLocal()` (`SpotifyListenSync`) until Spotify's `pauseSlowly` actually settles to `isPaused = true` — preventing `SpotifyListenSync` from misinterpreting our own crossfade pause as `"paused on another device"` (`Follow.Pause` → `LocalPlayer.pause()`).
    3. Replaced the blind 380 ms AudioFocus timer with `finishOverlappingLocalHandoff()` + `LocalPlayer.claimHandoffAudioFocus()` and transient focus-loss protection (while always honoring an explicit manual user pause!).

## 1.0.0-beta.15
- **Android Off-Axis 3D Parallax Direction Fix (Camera2 Front-Camera Mirror + 4-Way Rotation):**
  - Fixed the inverted X & Y axis mapping on Android front cameras (`sensorOrientation = 270°` now maps `-sy to -sx` with live portrait/landscape `displayRotation` compensation) plus aligned Gravity Y tilt so moving your head **RIGHT** genuinely shifts foreground elements **LEFT** and lets you **peek behind the right edge** (and moving **LEFT** shifts foreground **RIGHT** to peek behind the left edge!).
  - Refined dynamic drop-shadow offset behind elevated cards so shadows track crisply without over-detaching.
  - Full Desktop (`Windows x64` + `macOS Apple Silicon arm64` on `macos-latest` + `macOS Intel x64`) installers included cleanly in `v1.0.0-beta.15`.

## 1.0.0-beta.14
- **True Off-Axis Window-Box 3D Projection Engine (Android + Windows & macOS Desktop!):**
  - **Physically Correct Off-Axis Frustum Math**: Properly inverted virtual camera — moving your head **LEFT** shifts elevated foreground cards/widgets **RIGHT** relative to the frame (`projRatio = -z / (eyeZ - z)`), midground stays anchored at the `Z = 0` focal plane, and background walls (`Z = -100` / `-150`) move slowest with `1.18×–1.30×` overscan and a mathematical edge-clipping guard so blank borders never appear.
  - **Real Inter-Pupillary Distance (IPD) Z-Depth / Dynamic FOV**: Computes real physical viewing distance from eye-to-eye IPD landmarks (Android Camera2 `STATISTICS_FACE_DETECT_MODE_FULL` & Desktop Chromium `FaceDetector` + universal zero-dependency YCbCr face-width fallback), dynamically expanding perspective FOV and foreground magnification when you lean closer to the phone or monitor.
  - **Multi-Layer Z-Space Hierarchy & Dynamic Opposite-Direction Drop Shadows**: Upgraded Android **Immersive** (backdrop mesh, blurred cover, portrait/landscape floating sleeve, cards, Liquid Glass dock), Android **Kinetic 3D** (3D CD Jewel Case, artist banner/avatar, floating dock), and **Lobo Desktop** (Spotify PC Classic & iPadOS Immersive full-screen player, hero covers, Now Playing right panel, floating Liquid Glass capsule dock) with dynamic drop shadows that shift opposite your head tilt to reinforce true elevation.
  - **One-Euro Filter (`1€`) + 120Hz Critically Damped Spring + Soft `tanh` Clamping**: Eliminated raw face-detector micro-jitter at rest while keeping fast head movements crisp and lag-free, with asymptotic `tanh` edge softening instead of robotic hard stops.
  - **Auto-Calibration, 1-Tap Re-Center & Low-Light Graceful Return**: Auto-calibrates your neutral resting posture on launch/resume (sitting, standing, or lying down), adds **Re-Center Neutral Head Pose** controls across Android Immersive/Kinetic/All Settings and Desktop Settings + Full-Screen Player (`Ctrl/Cmd+Shift+R`), and gracefully glides back to `(0, 0)` center when tracking is lost in low light.
  - **macOS Apple Silicon CI Fix**: Switched `package-macos (arm64)` to `macos-14` runner + added macOS `NSCameraUsageDescription` for native Desktop webcam permission prompts.

## 1.0.0-beta.13
- **Lobo Desktop (Windows & macOS) — Authentic 1:1 Rebuild (Zero AI Dashboard Look!):**
  - **Authentic Spotify PC Desktop (`Classic` Look)**: Rebuilt from the ground up with pure `#000000` outer frame, `8px` panel gutters, `#121212` rounded panels, genuine Spotify top bar (Back/Forward arrows, circular `#1F1F1F` Home icon + centered `474px` Search pill, user profile avatar, Settings popover), collapsible **Your Library** sidebar populated live with your Playlists, Albums & Artists + filter chips & inline search, Home filter pills (`All · Music · Podcasts`), 2×4 quick-access shortcut tiles with dynamic ambient color wash & hover `#1ED760` play buttons, borderless shelf cards with sliding green Play FABs, split **"Top Result | Songs"** search layout + colorful **"Browse all"** grid, collapsible **"Now Playing View" / Queue / Lyrics** right panel, and Spotify's exact `78px` `#000000` bottom playback bar with custom `4px` green-on-hover scrubbers, green active indicator dots, and live Save/Like sync (`/api/library/contains`).
  - **Authentic Apple Music iPadOS Liquid Glass (`Immersive` Look)**: Frosted translucent iPadOS sidebar (`blur(44px) saturate(1.85)`) with embedded Search field, Apple Music `#FA233B` icons & compact Library list, huge `34px` iPad editorial page headers, tall full-bleed `"Top Picks for You"` featured cards with frosted bottom caption glass, 2-column iPad Artist Top Songs grid, floating **iPadOS 26 Liquid Glass Bottom Now Playing Pill** with Ref 1 RGB micro-dot optical shimmer wave, AND a **Full-Screen iPad Split Now Playing Overlay** featuring a living 4-blob artwork-extracted Mesh Gradient, 3D-parallax cover art with pause step-back (`0.86×`), thick-on-hover Apple Music scrubbers, and giant `32px` bold distance-blurred synced lyrics with click-to-seek!
  - **Native Windows & macOS Polish + Re-Enabled Desktop Auto-Builds**: Added macOS `under-window` vibrancy + native traffic-light spacing, dynamic Windows titlebar overlay color sync (`#000000` / `#0b0b0e`), smooth 60fps interpolated seek/lyrics timer, keyboard shortcuts (`Space`, `Esc`, `Ctrl/Cmd+K`), and re-enabled automated Windows (`.exe` Setup & Portable) and macOS (`.dmg` Apple Silicon `arm64` & Intel `x64`) release builds alongside Android `.apk`s!

## 1.0.0-beta.12
- **Authentic 1:1 Reference Rebuild of `Lobo Kinetic 3D` & `Immersive` Optical Shader (Zero Neon / Zero AI Clutter!):**
  - **Strict Monochrome Swiss Editorial Palette**: Stripped all generic neon green accents, sci-fi index labels, and bulky boxed card clutter across Kinetic Dark Obsidian (`#000000`/`#FFFFFF`) & Studio Gallery Light (`#E6E6E8`/`#0B0B0D`) so **the album artwork itself carries all the color**.
  - **Home — True 3D Wireframe Corridor (`Over Sight / NULL SIGNAL` Ref 2) + 1-Tap `DISC™` Switch + `Index` Sheet**: Artworks are mounted directly in 3D perspective onto the **Left Wall, Right Wall, Floor, Ceiling, and Center Hero** of a dense 7×7 1-point perspective wireframe tunnel — vertical scroll literally flies deeper *into* the corridor and pulls *back out*, paired with an interactive right-edge vertical tick ruler (`— TITLE`), huge clean bottom-left typography, and a 1-tap `Index` slide-up sheet for instant access to all Spotify facets, shortcuts, and shelves.
  - **Horizontal 3D Swipe & Full Player (`DISC™ Archive` Ref 3)**: Realistic GPU **Clear Polycarbonate 3D CD Jewel Cases** (ribbed translucent left plastic hinge/spine, visible circular CD disc + 8-tooth plastic rosette spindle hub, 4 booklet clasps, and dynamic diagonal glass reflection!). Home `Disc` mode features both the dramatic diagonal cascading **`Wave`** 3D fan and upright **`Shelf`** row with a curved bottom index ruler & circular monochrome `←` `→` controls. The **Full Player** sits on pure `#000000` black with a **360° freely draggable rotatable 3D CD Jewel Case** (`Drag to rotate`), centered typography, a **60-column fine symmetrical monochrome dot-matrix waveform**, and minimal dark circular transport buttons.
  - **Search (`Under The Radar` Ref 4)**: Massive tight-tracked editorial display typography (`Explore\nThe Sound` + dynamic active genre) layered physically **behind** edge-to-edge full-bleed real-artwork portrait cards curving along a wide convex circular arc wheel (`rotZ -38°..+38°`).
  - **Cold-Launch Landing Page (`Kirill Epler` Ref 5)**: 100% pure pitch `#000000` black camera viewfinder with razor-thin L-brackets, midpoint `├` `┤` crosshairs, hollow `▷` start icon, bordered 12-tick vertical box `[||||||||||||]`, and pure text-free rounded most-played artwork covers morphing continuously across **Single Portrait → Tight 3D Stacked Deck → 9-Card Mosaic Cluster** with a clean monochrome `START ▷` fly-through!
  - **Library (`AWSMD` Ref 6)**: Exact `[ Flat | Tilt | Ring | List ]` top-right hairline pill switcher where your library covers continuously spring-morph between a rotating 2D circular orbit (`Flat`), undulating 3D tilted wave (`Tilt`), dramatic angled 3D perspective orbital halo (`Ring`), and clean hairline Spotify list (`List`) with `SCROLL TO EXPLORE` / `01 — 16` HUD.
  - **Immersive Optical Shader Upgrade (`boyegorka` Ref 1)**: Refined `immersiveRgbDotWave` to a tighter `5.2dp` RGB LED micro-dot dispersion matrix with subtle continuous corner/perimeter micro-dot shimmer aura + horizontal chromatic aberration sweep reacting live to 3D Eye/Face Tracking.
  - **Light-Mode Contrast Polish**: Fixed monochrome contrast across Material3 `ColorScheme`, Lobo Jam, Social/Discord Settings, and Lobo Band buttons in Studio Gallery Light mode.

## 1.0.0-beta.11
- **New Interactive 3D UI: `Kinetic` (`Lobo Kinetic 3D`) — Replaces Playful!**
  - **Dark Obsidian Default + Live Studio Light Toggle**: Switch anytime between pure black 3D Obsidian (`#050507`, glowing artwork & crisp `1px` wireframe corridor) and Studio Light (`#EAEAEB`, silver gallery matte studio) directly from Home or Kinetic Settings!
  - **Interactive Viewfinder Landing Page**: Opens on cold launch framed in camera viewfinder L-brackets, cycling your most-listened picks through a 3-stage 3D morphing stack (*Hero → 3D Fanned Deck → Editorial Collage*) with a **`START ▷`** Z-axis fly-through into Home (toggleable in Settings & replayable via the Home viewfinder icon).
  - **Hollow-Box 3D Perspective Corridor Scroll**: Scrolling down dives deeper *into* the 3D tunnel while scrolling up pulls smoothly *back out*, complete with a live right-edge vertical Z-depth tick ruler and vanishing point locked to your eyes!
  - **Lightweight 3D Horizontal Carousels (`Wave` ↔ `Shelf`) & DISC™ Full Player**: Pure-GPU 3D angled CD jewel cases with dynamic polycarbonate specular light sheen, dot-matrix interactive waveform scrubber, live **Dolby Atmos** pill, and zero-lag 120fps motion.
  - **Curved Circular Arc Wheel Search**: Spin genres along a convex circular arc overlapping oversized editorial background typography, with instant filtered search results.
  - **Ultra-Smooth Continuous Spatial Morph Transitions + 100% UI Coverage**: Eliminated harsh cut-to transitions across all tabs & detail pages, and unified Dark Obsidian / Studio Light styling across every screen, sheet, dialog, Settings, Equalizer, Lobo Jam, Discord/Scrobbling, and Lobo Band.
- **Immersive UI Upgrade — Optical RGB Dot-Matrix Wave + Deeper Hollow Parallax:**
  - Added GPU **Optical RGB Dot-Matrix Wave** (`immersiveRgbDotWave`) — sweeping diagonal RGB halftone refraction + chromatic prism edge glint on track, play/pause, and player changes (toggleable in Display settings).
  - Boosted multi-layer hollow-box depth across Immersive backdrop, floating sleeve, and chrome (`0.5×–2.4×` range).
- **Zero-Gap Spotify-First → Lossless Crossfade + Dolby Atmos 3D Spatial Audio:**
  - Cold/unbuffered tracks now ALWAYS start instantaneously via **Spotify-first** (<0.3 s) unless already downloaded or sitting hot in RAM (`StreamHead`), then a 2-pass phase-locked shadow ExoPlayer pre-buffers & cue-holds the Lossless FLAC stream before performing a **true overlapping 360–380 ms equal-power crossfade** (`api.player.pauseSlowly(340L)` fading Spotify out while Lossless fades in — ZERO dead silence, ZERO post-pause seek flush!).
  - Added **Dolby Atmos 3D Spatial Audio** (`DolbyAtmosProcessor` + Android 12L+ `Spatializer` hardware integration) with 4 acoustic profiles (**Music**, **Cinema**, **Studio Vocal**, **Dynamic 3D**), adjustable 3D depth, Haas early reflections, height air shelf, warm sub-bass, and live status in **Stats for Nerds** & **Equalizer**.
- **Zero-Lag 3D Eye & Face Tracker ("Hollow Phone Screen"):**
  - Upgraded front-camera ISP tracking to `STATISTICS_FACE_DETECT_MODE_FULL` (real left/right eye midpoint landmarks when supported), max FPS preview AE range, EIS/OIS disabled, 120Hz emission (`7 ms`), velocity-adaptive One-Euro filter + `22 ms` predictive lead, and **200Hz Gyroscope micro-fusion**!
- **Cleaner 3-Tab Bottom Navigation & Android-Only Release Focus:**
  - Moved **Lobo Band** out of the bottom navigation bar across Classic, Immersive, and Kinetic for a clean 3-tab bar (`Home · Search · Library`), while keeping Band 1 tap away from any track's `...` menu, the Full Player, and Settings (with Back button inside Band Studio).
  - Paused automatic Windows & macOS Desktop builds (`workflow_dispatch` only) to focus on Android `.apk` releases.

## 1.0.0-beta.10
- **Seamless Lossless Switch & 3–4× Faster Song Startup (Zero Dead-Silence Cuts!):**
  - **Shadow-Deck Pre-Buffer + Equal-Power Crossfade (`LocalPlayer` & `SongPlayer`)**: Switching from Spotify or another source to a Lossless FLAC extension now keeps current audio playing smoothly while a silent shadow ExoPlayer pre-buffers the Lossless stream to `STATE_READY`, then ramps/crossfades seamlessly over `200–260 ms` — eliminating the abrupt 2–4 second stop-and-restart silence!
  - **Fast-Start ExoPlayer `LoadControl`**: Lowered initial playback buffer threshold from `2,500 ms` → `550 ms` (while keeping a generous `15–60 s` steady-state buffer), cutting cold Hi-Res FLAC start time dramatically.
  - **Parallel Pre-Warm + Multi-Slot `StreamHead` (6 tracks in RAM) + Smart `HookDispatch` Grace Window**: Opening albums/playlists warms top tracks concurrently (both DASH init segments and direct URL heads), skips start prefetching after `2.5 s` instead of `10 s`, in-flight requests are deduplicated, and a lagging #1 extension can no longer stall playback for 12 s when #2 already answered.
- **Immersive & Playful — Deep 5-Layer 3D Spatial Parallax + Hardware Face Tracker (Front Camera!):**
  - Built a unified **`SpatialParallaxEngine`** using Android's native ISP `Camera2` hardware face detection (`STATISTICS_FACE_DETECT_MODE_SIMPLE`, zero extra APK bloat) + smooth Gravity/Tilt fallback.
  - Moving your head shifts deep backdrop mesh & blurred bloom behind the glass while the floating album art sleeve, specular light sheen, credits, controls, covers, and floating Liquid Glass dock pop forward in true 3D window depth!
  - Independent **Deep 3D Spatial Parallax**, **Parallax Depth (`0.5×–2.0×`)**, and **Face Tracker 3D** toggles in **Immersive Settings > Display**, **Playful Arcade Settings**, and **All Settings** (front camera permission requested only on enable and closed immediately when app goes to background).
  - Enhanced Desktop **Immersive** mode with live deep 3D mouse parallax across ambient backdrop, hero headers, and cards.
- **BitChord-Inspired Audiophile & Social Upgrades:**
  - **Karaoke Mode (Live Vocal Reducer 0%–100%)**: Real-time 3-band Mid/Side ExoPlayer DSP (`KaraokeProcessor`) that attenuates center-panned lead vocals while preserving kick/bass (<180 Hz) & air (>6.5 kHz), click-free in **Equalizer** across Playful, Immersive, and Classic!
  - **Bit-Perfect USB DAC Output (Android 14+)**: Negotiates hardware `MIXER_BEHAVIOR_BIT_PERFECT` matching each track's native sample rate & bit depth (`BitPerfectUsbAudio`), automatically bypassing in-app DSP while plugged in and reporting live status in **Stats for Nerds**.
  - **Discord Rich Presence (Android & PC Desktop)**: Live *"Listening to Lobo"* status via Discord Gateway v10 on Android and zero-token native local Discord IPC pipe/socket on Windows & macOS!
  - **Last.fm & ListenBrainz Scrobbling**: Automatic live "Now Playing" + standard scrobbling (`min(50%, 4 min)`) across Spotify, YouTube Music, Lossless Extensions, Local Files, and Downloads!

## 1.0.0-beta.9
- **Android Playful UI — Fixed Bottom Pill Shadow Alignment & Dark Status Bar Icons:**
  - Fixed `PlayfulPillButton` & `PlayfulCard` min-constraint propagation (`propagateMinConstraints = true`) so weighted buttons (`Lyrics`, `Band`, `Queue` on the full player, plus `Play` / `Follow` / `Shuffle` buttons) align pixel-for-pixel with their comic offset shadows.
  - Enabled crisp dark system status bar & navigation bar icons on Playful's bright Cream/Yellow canvas (`Theme.kt`).
- **100% Playful Neo-Brutalist Theming Everywhere (All Settings, Lobo Jam, Sheets, Equalizer & Dialogs):**
  - **All Settings (`SettingsScreen`) & Equalizer**: Full Playful ArcadeRose header bar with `PlayfulPopTitle` + top-left Back button (eliminating duplicate bars), scrollable Neo-Brutalist pill tabs, comic yellow `Section` stickers, bordered white `OptionRow` cards with `PlayfulTogglePill` switches, and bordered Playful choice chips.
  - **Lobo Jam (`LoboJamSheet`, Live Banner & Device Card)**: Full Playful Cream bottom sheet, bold Ink-bordered white cards with hard comic offset shadows, SunYellow/Sky/Lime/Coral Neo-Brutalist badges & buttons, and Playful QR/Name dialogs.
  - **Global Secondary Screens & Modals**: Made `Color.kt`, `Theme.kt`, `LookSheet`, `LookAlertDialog`, `SongOptionsSheet`, `QueueSheet`, `DevicesSheet`, Downloads, Local Files, and confirmation dialogs automatically adopt Playful's Cream/Ink/Coral/Lime palette in Playful mode (leaving Classic & Immersive 100% untouched).
- **Lobo Desktop (Windows & macOS) — Crisp Vector Controls, Fixed Tab Flash & Playful Lobo Jam:**
  - Replaced all Unicode/emoji player & sidebar buttons (`⏮`, `⏭`, `▶`, `⏸`, `🔊`, etc. — which Windows rendered as blue emoji squares) with crisp uniform inline **SVG** icons styled as chunky Neo-Brutalist buttons in Playful mode.
  - Fixed Playful Desktop bug where clicking playback/control buttons re-triggered the page zoom transition and made the current tab look like it was refreshing — zoom transitions now fire strictly on actual route navigation.
  - Styled Desktop **Lobo Jam** (`.panel-card`, `.code-box`, `.member-pill`, form inputs), mini track buttons, and right-drawer tabs in full Neo-Brutalist Playful design.

## 1.0.0-beta.8
- **New Brand Logo Everywhere (Crisply Vectorized & Optically Centered):**
  - Replaced all app icons, adaptive icon variants (Default, Blue, Orange, Pink, Purple, Monochrome), Splash screen mark, Notification bar icon (`msp_ic_notification`), Wear OS icons, Android TV banner, Playful header badge, Desktop titlebar SVG, and Windows `.ico` / macOS `.icns` Desktop icons with the new optically centered calligraphic **Lobo** logo!
- **Playful UI — Navigation & Tab Fixes:**
  - Fixed bottom dock bug where opening an Artist, Playlist, or Album from **Your Library** snapped the active tab highlight back to **Home**.
  - Added smart **1st-tap vs 2nd-tap tab navigation**: tapping another tab once switches straight to it; tapping the active tab a 2nd+ time pops back to that tab's root page, scrolls smoothly to top, and refreshes the tab (Home, Search, Library, and Band).
- **Playful UI — Always-Visible Settings Back Button & Smooth Dropdowns:**
  - Moved the Back button in **Playful Arcade Settings** to the top-left header (and added a clean Back bar inside **All Settings**) so it is never covered by the mini-player or bottom dock.
  - Replaced tap-to-cycle buttons with liquid-spring expandable **Neo-Brutalist Dropdowns** for **UI Style**, **Screenshake**, **CRT Filter**, and **Player Mood** (plus a **3D Parallax** toggle).
- **Playful UI — Fluid Tap-Origin Zoom Transitions ("Dive Into the Button"):**
  - Opening any Artist, Album, Playlist, Settings, or Full Player now dynamically zooms **out of the exact button/card you tapped** while the previous screen zooms **into** it — and pressing Back pulls it cleanly right back into that button!
  - Tab switches now glide directionally with elastic liquid spring physics.
- **Playful UI — Multi-Layer 3D Depth Parallax (Android Gyro/Gravity Tilt + Scroll + Desktop Mouse):**
  - Added real-time multi-layer 3D parallax so background doodles/gears, hard offset comic shadows, cards, artist headers, album decks (with live holographic tilt sheen!), and floating chrome pop out with true 3D depth as you tilt your phone, scroll, or move your mouse on Desktop.

## 1.0.0-beta.7
- **New 3rd UI Look: Playful (Neo-Brutalist Pop-Arcade + Balatro Screen Shake + Animated CRT Filter) on Android & Desktop!**
  - Switch live anytime between **Classic**, **Immersive**, and **Playful** in Settings > Display (or the Look switcher on Desktop).
  - Features bold Neo-Brutalist cream/yellow/lime/coral cards with thick crisp ink borders, solid hard offset comic shadows, physical press-squish & tilt rebound, an elastic liquid gliding bottom dock, a jelly-swipeable mini-player, stacked tilted fanned album art in the full player with 4 live mood palettes, high-contrast ink sticker badges for Official Artist & Album Logos, and a Retro Arcade Settings screen with spinning gears.
  - **Balatro-style Screen Shake**: punchy damped micro-shake + haptic feedback on button taps (`NORMAL` / `WILD` / `OFF` in Arcade Settings & Desktop toggle).
  - **Animated CRT Retro Overlay**: drifting CRT scanlines, rolling luminous phosphor refresh beam, subtle RGB phosphor edge glow, and arcade vignette (`ON` / `ARCADE` / `OFF` in Arcade Settings & Desktop toggle).
- **New: Lobo Desktop for Windows (`.exe` Setup & Portable) and macOS (`.dmg` Apple Silicon `arm64` & Intel `x64`)!**
  - Self-contained native installer with bundled minimal JRE + Lobo's pure-JVM Kotlin engine (`:desktop-server` reusing `:api-spotify`, `:host-cdp`, `:jam`, `:band`) — no Java install or terminal flags required.
  - Switchable **Immersive**, **Playful**, & **Classic** desktop UI, full Spotify Widevine playback via auto-launched Chrome/Edge/Brave, **automatic official artist & album logos**, Lyrics & Queue drawer, Global Media Keys, cross-device **Lobo Jam (Android ↔ Windows ↔ Mac)**, and live **BS-01 BANDSYNC (`band.keroyokan.com`)** Band tab with 4-stem WAV import.
- **Newbie-Friendly 1-Tap Lobo Jam UI (Android Classic/Immersive/Playful + Desktop):**
  - Replaced the technical form wall with a super clean **1-Tap Start Room** button, **Nearby Wi-Fi Rooms** highlighted right at the top, **Scan QR** + **1-Tap Paste & Join**, a compact editable name chip, a built-in 3-step guide, and collapsible advanced options (room name, Online relay, permissions).
  - Prominent **Show QR / Share / Copy** buttons inside active rooms so inviting friends takes 1 tap.
- **Much Faster Artist & Album Logos on Android (Zero-Flash Prefetch):**
  - Switched `ArtistLogoResolver` from sequential waterfall to **parallel 3-source lookup** (TheAudioDB + Wikidata + Logopedia concurrently) and eliminated redundant Wikidata fallback round-trips when Spotify ID matched — cutting cold lookup time by 4–6×!
  - Added proactive background **logo prefetching** as soon as artists & albums appear in **Search**, **Home**, **Library**, **Now Playing**, and **Artist pages** (popular releases & related artists), plus an in-memory decoded `ImageBitmap` LRU cache (`PageArtwork`) so logos appear **instantly on frame 0** when opening an artist or album (including on the Immersive loading header!).

## 1.0.0-beta.6
- Added **automatic official artist, band & album logos** across both **Classic** and **Immersive** looks (e.g., Hindia, Sheila On 7, Tulus, Coldplay, Arctic Monkeys, Dewa 19, and thousands more) — showing the crisp logo prominently alongside the readable name and seamlessly falling back to standard text when no source exists.
- Built-in zero-config multi-source resolver (**TheAudioDB**, **Wikidata / Wikimedia Commons** exact Spotify ID & verified entity lookup, and **Logopedia** music-verified lookup) with persistent disk caching, smart margin trimming, white/black canvas cleanup, and automatic dark-theme contrast normalization for black SVG/PNG wordmarks.
- Added **Artist & album logos / Logo artis & album** toggle in Display settings (enabled by default in both Classic & Immersive).
- Replaced the remaining Revera notification status bar icon (`msp_ic_notification`) with the **Lobo** monochrome mark across media playback, Now Bar, download, and new release notifications.

## 1.0.0-beta.5
- Connected the **Band** tab live to **BS-01 BANDSYNC (`https://band.keroyokan.com`)** so every upstream update on `band.keroyokan.com` automatically appears in Lobo without updating the `.apk` (wrapped cleanly in Classic & Immersive design styles, defaulting to dark `STAGE` theme).
- Added direct **Lobo → BS-01 BANDSYNC bridge**: tapping **"Send to Lobo Band" / "Masukkan ke Lobo Band"** on any song (or picking via **`+ Song`** / **Search in Lobo** / **Now Playing**) separates 4 stems + renders Beat This! AI click track + 240 waveform peaks and injects the song directly into BS-01 BANDSYNC's **`TRACKS`** bank ready to mix & play!
- Kept **Offline** mode 1 tap away in the Band top bar for zero-internet metronome, 4-stem DSP/ONNX mixing, WAV export, and LAN Band Sync.

## 1.0.0-beta.4
- Signed with Lobo's persistent release signing key so all future updates install cleanly in-place without uninstalling or losing app data/login.
- Enabled **In-App Auto-Update** directly from `Goriorz/Lobo` GitHub Releases (tap **Update** inside Lobo whenever a new version drops, or check manually in Settings > About).
- Includes the complete **Lobo Band** tab (Metronome + AI Beat Grid + 4-Stem DSP/ONNX Separator + WAV Export + LAN Band Sync) and **Lobo Jam**.

## 1.0.0-beta.3
- Added **Lobo Band** bottom tab (**Metronome + 4-Stem Separator + Band Sync**), automatically matching the active **Classic** or **Immersive** (Liquid Glass / Frost) design style.
- Added **"Send to Lobo Band" / "Masukkan ke Lobo Band"** inside every song's `...` options menu (Playlists, Albums, Search, Downloads, Player, and Local Files) plus in-tab library & device file picker.
- Added sample-accurate PCM metronome (`Woodblock`, `Digital`, `Hi-Hat`, `Rimshot`, time signatures `4/4`–`7/8`, subdivisions `1/4`–`1/16`, count-in `Off / 1 / 2 bars`, tap tempo) locked to Lobo's bundled **Beat This! AI ONNX** beat grid & key detector.
- Added built-in **Fast Offline 4-Stem DSP Separator** (`Drums`, `Vocals`, `Bass`, `Instruments`) plus optional on-demand **AI Neural HTDemucs ONNX** model download/import, custom external stem import, and **WAV export** (custom mix, mix + click, or all 4 stems).
- Added **Band Sync (LAN Wi-Fi / Hotspot)** with mDNS auto-discovery, NTP-style millisecond-accurate count-in & playback sync, automatic host song transfer, and independent personal IEM stem & click mixers (including Stereo and Click L / Music R split routing).

## 1.0.0-beta.2
- Completed full **Lobo** in-app rebranding across all locales (including Indonesian `app_name`, Welcome screen `brand_name`, Setup screens, Share card watermark, Android TV settings, and Wear OS), while keeping GPL-3.0 upstream credits.
- Disabled upstream Revera Discord announcement popup on first launch and updated public downloads directory to `Download/Lobo` (with automatic fallback reading `Download/Revera`).
- Updated all adaptive app icons (default, blue, orange, pink, purple, monochrome), Wear OS icons, brand assets, and Android TV banner to the new Lobo logo.
- Added direct per-device APK picker links in release notes so users can download `ARMv8`, `ARMv7`, `universal`, or `TV` `.apk` files directly without `.zip`.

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

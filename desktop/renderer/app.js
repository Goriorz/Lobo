(() => {
  const I18N = {
    en: {
      nav_home: 'Home', nav_browse: 'Browse', nav_search: 'Search', nav_library: 'Library',
      nav_jam: 'Lobo Jam', nav_band: 'Band', your_library: 'Your Library',
      filter_playlists: 'Playlists', filter_albums: 'Albums', filter_artists: 'Artists',
      filter_all: 'All', filter_music: 'Music', filter_podcasts: 'Podcasts',
      liked_songs: 'Liked Songs', now_playing: 'Now Playing', lyrics: 'Lyrics', queue: 'Queue',
      settings: 'Settings', setting_look: 'Desktop Look', setting_lang: 'Language',
      setting_logos: 'Official Artist & Album Logos',
      setting_spatial_3d: 'Off-Axis 3D Spatial Parallax',
      setting_face_track: '3D Webcam Eye & Face Tracker',
      setting_depth_strength: '3D Depth Strength',
      setting_recenter_hint: 'Auto-calibrates resting posture',
      btn_recenter: 'Re-Center',
      btn_recenter_short: 'Center',
      status_face_off: 'Off',
      status_face_mouse: 'Cursor tilt fallback',
      status_face_starting: 'Starting webcam…',
      status_face_calibrating: 'Calibrating neutral pose…',
      status_face_ipd: 'Eye & IPD locked',
      status_face_locked: 'Face locked (live)',
      status_face_lowlight: 'Low light — centering',
      status_face_denied: 'Webcam permission denied',
      status_face_unavail: 'No webcam detected',
      band_live_sub: 'Live from band.keroyokan.com · Auto-updates', band_import: '+ Import WAV (4-Stem)',
      band_local_list: 'Lobo Songs',
      connect_title: 'Connect your Spotify account',
      connect_desc: 'Sign in once via your installed Chrome or Edge browser (Widevine DRM) to unlock Home, Your Library, Official Artist Logos, Live Lyrics, Lobo Jam, and BS-01 BandSync.',
      btn_signin: 'Log in with Spotify', btn_reconnect: 'Reconnect Saved Session',
      btn_open_band: 'Open Band Studio (No Login)', btn_logout: 'Sign out',
      search_placeholder: 'What do you want to play?', lib_search_placeholder: 'Search in Your Library',
      popular: 'Popular', releases: 'Discography', related: 'Fans also like',
      top_result: 'Top result', songs: 'Songs', artists: 'Artists', albums: 'Albums', playlists: 'Playlists',
      browse_all: 'Browse all', top_picks: 'Top Picks for You', next_in_queue: 'Next in queue', open_queue: 'Open queue',
      play: 'Play', shuffle: 'Shuffle', follow: 'Follow', following: 'Following',
      jam_title: 'Lobo Jam',
      jam_join: 'Join Room',
    },
    id: {
      nav_home: 'Beranda', nav_browse: 'Jelajah', nav_search: 'Cari', nav_library: 'Koleksi',
      nav_jam: 'Lobo Jam', nav_band: 'Band', your_library: 'Koleksi Kamu',
      filter_playlists: 'Playlist', filter_albums: 'Album', filter_artists: 'Artis',
      filter_all: 'Semua', filter_music: 'Musik', filter_podcasts: 'Podcast',
      liked_songs: 'Lagu Disukai', now_playing: 'Sedang Diputar', lyrics: 'Lirik', queue: 'Antrean',
      settings: 'Pengaturan', setting_look: 'Tampilan Desktop', setting_lang: 'Bahasa',
      setting_logos: 'Logo Artis & Album Resmi',
      setting_spatial_3d: 'Paralaks 3D Off-Axis',
      setting_face_track: 'Webcam Eye & Face Tracker 3D',
      setting_depth_strength: 'Kedalaman 3D',
      setting_recenter_hint: 'Auto-kalibrasi posisi duduk santai',
      btn_recenter: 'Pusatkan',
      btn_recenter_short: 'Pusat',
      status_face_off: 'Mati',
      status_face_mouse: 'Mode kursor halus',
      status_face_starting: 'Membuka webcam…',
      status_face_calibrating: 'Mengkalibrasi posisi netral…',
      status_face_ipd: 'Mata & IPD terkunci',
      status_face_locked: 'Wajah terkunci (live)',
      status_face_lowlight: 'Minim cahaya — kembali netral',
      status_face_denied: 'Izin webcam ditolak',
      status_face_unavail: 'Webcam tidak ditemukan',
      band_live_sub: 'Live dari band.keroyokan.com · Selalu update', band_import: '+ Impor WAV (4-Stem)',
      band_local_list: 'Lagu Lobo',
      connect_title: 'Hubungkan akun Spotify kamu',
      connect_desc: 'Login sekali lewat Chrome atau Edge yang terpasang (Widevine DRM) untuk Beranda, Koleksi, Logo Artis Resmi, Lirik Sinkron, Lobo Jam, dan BS-01 BandSync.',
      btn_signin: 'Masuk dengan Spotify', btn_reconnect: 'Sambungkan Sesi Tersimpan',
      btn_open_band: 'Buka Band Studio (Tanpa Login)', btn_logout: 'Keluar',
      search_placeholder: 'Apa yang ingin kamu putar?', lib_search_placeholder: 'Cari di Koleksi Kamu',
      popular: 'Populer', releases: 'Diskografi', related: 'Penggemar juga menyukai',
      top_result: 'Hasil teratas', songs: 'Lagu', artists: 'Artis', albums: 'Album', playlists: 'Playlist',
      browse_all: 'Jelajahi semua', top_picks: 'Pilihan Terbaik Untukmu', next_in_queue: 'Berikutnya di antrean', open_queue: 'Buka antrean',
      play: 'Putar', shuffle: 'Acak', follow: 'Ikuti', following: 'Mengikuti',
      jam_title: 'Lobo Jam',
      jam_join: 'Gabung Room',
    },
  };

  const BROWSE_GENRES = [
    { label: 'Pop', q: 'pop hits', c: '#148a08' },
    { label: 'Indie', q: 'indie alternative', c: '#e91429' },
    { label: 'Indonesia', q: 'pop indonesia', c: '#dc148c' },
    { label: 'Hip-Hop', q: 'hip hop rap', c: '#bc5900' },
    { label: 'Rock', q: 'rock classics', c: '#006450' },
    { label: 'Lo-Fi', q: 'lofi beats chill', c: '#8d67ab' },
    { label: 'R&B', q: 'r&b soul', c: '#ba5d07' },
    { label: 'Electronic', q: 'electronic dance', c: '#0d73ec' },
    { label: 'Jazz', q: 'jazz vibes', c: '#477d95' },
    { label: 'K-Pop', q: 'k-pop hits', c: '#e8115b' },
    { label: 'Acoustic', q: 'acoustic chill', c: '#503750' },
    { label: 'Classical', q: 'classical essentials', c: '#7d4b32' },
  ];

  const SVG = {
    play: '<svg viewBox="0 0 16 16"><path fill="currentColor" d="M3 1.713a.7.7 0 0 1 1.05-.607l10.89 6.288a.7.7 0 0 1 0 1.212L4.05 14.894A.7.7 0 0 1 3 14.288V1.713z"/></svg>',
    pause: '<svg viewBox="0 0 16 16"><path fill="currentColor" d="M2.7 1a.7.7 0 0 0-.7.7v12.6a.7.7 0 0 0 .7.7h2.6a.7.7 0 0 0 .7-.7V1.7a.7.7 0 0 0-.7-.7H2.7zm8 0a.7.7 0 0 0-.7.7v12.6a.7.7 0 0 0 .7.7h2.6a.7.7 0 0 0 .7-.7V1.7a.7.7 0 0 0-.7-.7h-2.6z"/></svg>',
    fsPlay: '<svg viewBox="0 0 24 24" width="48" height="48"><path fill="currentColor" d="M8 5.14v13.72L19 12 8 5.14Z"/></svg>',
    fsPause: '<svg viewBox="0 0 24 24" width="48" height="48"><path fill="currentColor" d="M6.5 5h4v14h-4V5Zm7 0h4v14h-4V5Z"/></svg>',
    addCircle: '<svg viewBox="0 0 16 16"><path fill="currentColor" d="M8 1.5a6.5 6.5 0 1 0 0 13 6.5 6.5 0 0 0 0-13zM0 8a8 8 0 1 1 16 0A8 8 0 0 1 0 8z"/><path fill="currentColor" d="M11.75 8a.75.75 0 0 1-.75.75H8.75V11a.75.75 0 0 1-1.5 0V8.75H5a.75.75 0 0 1 0-1.5h2.25V5a.75.75 0 0 1 1.5 0v2.25H11a.75.75 0 0 1 .75.75z"/></svg>',
    checkCircle: '<svg viewBox="0 0 16 16"><path fill="currentColor" d="M0 8a8 8 0 1 1 16 0A8 8 0 0 1 0 8zm11.748-1.97a.75.75 0 0 0-1.06-1.06l-4.47 4.47-1.405-1.406a.75.75 0 1 0-1.061 1.06l2.466 2.467 5.53-5.53z"/></svg>',
    repeat: '<svg viewBox="0 0 16 16"><path fill="currentColor" d="M0 4.75A3.75 3.75 0 0 1 3.75 1h8.5A3.75 3.75 0 0 1 16 4.75v5a3.75 3.75 0 0 1-3.75 3.75H9.81l1.018 1.018a.75.75 0 1 1-1.06 1.06L6.939 12.75l2.829-2.828a.75.75 0 1 1 1.06 1.06L9.811 12h2.439a2.25 2.25 0 0 0 2.25-2.25v-5a2.25 2.25 0 0 0-2.25-2.25h-8.5A2.25 2.25 0 0 0 1.5 4.75v5A2.25 2.25 0 0 0 3.75 12H5v1.5H3.75A3.75 3.75 0 0 1 0 9.75v-5z"/></svg>',
    repeatOne: '<svg viewBox="0 0 16 16"><path fill="currentColor" d="M0 4.75A3.75 3.75 0 0 1 3.75 1h8.5A3.75 3.75 0 0 1 16 4.75v5a3.75 3.75 0 0 1-3.75 3.75H9.81l1.018 1.018a.75.75 0 1 1-1.06 1.06L6.939 12.75l2.829-2.828a.75.75 0 1 1 1.06 1.06L9.811 12h2.439a2.25 2.25 0 0 0 2.25-2.25v-5a2.25 2.25 0 0 0-2.25-2.25h-8.5A2.25 2.25 0 0 0 1.5 4.75v5A2.25 2.25 0 0 0 3.75 12H5v1.5H3.75A3.75 3.75 0 0 1 0 9.75v-5z"/><text x="8" y="9.5" text-anchor="middle" fill="currentColor" font-size="6.5" font-weight="900">1</text></svg>',
    volHigh: '<svg viewBox="0 0 16 16"><path fill="currentColor" d="M9.741.85a.75.75 0 0 1 .375.65v13a.75.75 0 0 1-1.125.65l-6.925-4a3.642 3.642 0 0 1-1.33-4.967 3.639 3.639 0 0 1 1.33-1.332l6.925-4a.75.75 0 0 1 .75 0zm-6.924 5.3a2.139 2.139 0 0 0 0 3.7l5.8 3.35V2.8l-5.8 3.35zm8.683 4.29V5.56a2.75 2.75 0 0 1 0 4.88z"/><path fill="currentColor" d="M11.5 13.614a5.752 5.752 0 0 0 0-11.228v1.55a4.252 4.252 0 0 1 0 8.127v1.55z"/></svg>',
    volMute: '<svg viewBox="0 0 16 16"><path fill="currentColor" d="M13.86 5.47a.75.75 0 0 0-1.061 0l-1.47 1.47-1.47-1.47A.75.75 0 0 0 8.8 6.53L10.269 8l-1.47 1.47a.75.75 0 1 0 1.06 1.06l1.47-1.47 1.47 1.47a.75.75 0 0 0 1.06-1.06L12.39 8l1.47-1.47a.75.75 0 0 0 0-1.06z"/><path fill="currentColor" d="M10.116 1.5A.75.75 0 0 0 8.991.85l-6.925 4a3.642 3.642 0 0 0-1.33 4.967 3.639 3.639 0 0 0 1.33 1.332l6.925 4a.75.75 0 0 0 1.125-.649v-1.906a4.73 4.73 0 0 1-1.5-.694v1.3L2.817 9.852a2.141 2.141 0 0 1-.781-2.92c.187-.324.456-.594.78-.782l5.8-3.35v1.3c.45-.313.956-.55 1.5-.694V1.5z"/></svg>',
    heart: '<svg viewBox="0 0 16 16" width="18" height="18"><path fill="currentColor" d="M15.724 4.22A4.313 4.313 0 0 0 12.192.814a4.269 4.269 0 0 0-3.622 1.13.837.837 0 0 1-1.14 0 4.272 4.272 0 0 0-6.21 5.855l5.916 7.05a1.128 1.128 0 0 0 1.727 0l5.916-7.05a4.228 4.228 0 0 0 .945-3.577z"/></svg>',
    queuePlus: '<svg viewBox="0 0 16 16" width="14" height="14"><path fill="currentColor" d="M15 15H1v-1.5h14V15zm0-4.5H1V9h14v1.5zm-14-7A2.5 2.5 0 0 1 3.5 1h9a2.5 2.5 0 0 1 0 5h-9A2.5 2.5 0 0 1 1 3.5zm2.5-1a1 1 0 0 0 0 2h9a1 1 0 1 0 0-2h-9z"/></svg>',
  };

  let config = { apiBase: '', version: '1.0.0-beta.13', platform: '' };
  const storedLook = localStorage.getItem('lobo.look');
  const initialLook = (storedLook === 'classic' || storedLook === 'immersive') ? storedLook : 'classic';

  const state = {
    look: initialLook,
    lang: localStorage.getItem('lobo.lang') || 'id',
    logosEnabled: localStorage.getItem('lobo.logos') !== '0',
    discordRpc: localStorage.getItem('lobo.rpc') !== '0',
    tab: 'home',
    homeFilter: 'ALL',
    libFilter: '',
    libQuery: '',
    sidebarCollapsed: localStorage.getItem('lobo.sidebarCollapsed') === '1',
    libraryItems: [],
    likedTotal: null,
    viewStack: [],
    forwardStack: [],
    auth: { state: 'disconnected' },
    player: null,
    playerSyncTime: 0,
    draggingSeek: false,
    volume: Number(localStorage.getItem('lobo.volume') ?? 0.8),
    prevVolume: 0.8,
    currentTrackSaved: false,
    lastTrackUri: '',
    lastPlayingState: null,
    jam: null,
    lyricsTrackUri: '',
    lyricsData: null,
    lastActiveLyricIdx: -1,
    rightPanelMode: null, // null | 'np' | 'queue' | 'lyrics'
    fsOpen: false,
    fsPanel: 'lyrics', // 'lyrics' | 'queue' | 'none'
    bandSongs: [],
  };

  const $ = (id) => document.getElementById(id);
  const t = (k) => (I18N[state.lang] && I18N[state.lang][k]) || I18N.en[k] || k;
  const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const fmtTime = (ms) => {
    const sec = Math.max(0, Math.floor((ms || 0) / 1000));
    const m = Math.floor(sec / 60);
    const s = sec % 60;
    return `${m}:${s < 10 ? '0' : ''}${s}`;
  };

  async function api(path, opts = {}) {
    const res = await fetch(`${config.apiBase}${path}`, {
      headers: { 'Content-Type': 'application/json' },
      ...opts,
    });
    const text = await res.text();
    let data = {};
    try { data = text ? JSON.parse(text) : {}; } catch (_) {}
    if (!res.ok) throw new Error(data.error || `HTTP ${res.status}`);
    return data;
  }

  // ── Artwork Palette Extraction (Powers Spotify Hero Wash & iPad Living Mesh Gradient!) ──
  const paletteCache = new Map();

  function hashColor(str) {
    let h = 2166136261;
    for (let i = 0; i < str.length; i++) {
      h ^= str.charCodeAt(i);
      h = Math.imul(h, 16777619);
    }
    const hue = Math.abs(h) % 360;
    return hslToRgb(hue / 360, 0.56, 0.36);
  }

  function hslToRgb(h, s, l) {
    const f = (n) => {
      const k = (n + h * 12) % 12;
      const a = s * Math.min(l, 1 - l);
      return Math.round((l - a * Math.max(-1, Math.min(k - 3, 9 - k, 1))) * 255);
    };
    return [f(0), f(8), f(4)];
  }

  function extractPalette(imageUrl) {
    return new Promise((resolve) => {
      if (!imageUrl) {
        resolve([[64, 58, 92], [32, 62, 114], [24, 24, 34], [128, 56, 72]]);
        return;
      }
      if (paletteCache.has(imageUrl)) {
        resolve(paletteCache.get(imageUrl));
        return;
      }
      const img = new Image();
      img.crossOrigin = 'anonymous';
      img.onload = () => {
        try {
          const canvas = document.createElement('canvas');
          canvas.width = 24;
          canvas.height = 24;
          const ctx = canvas.getContext('2d');
          ctx.drawImage(img, 0, 0, 24, 24);
          const data = ctx.getImageData(0, 0, 24, 24).data;
          const quadrants = [[0, 0, 0, 0], [0, 0, 0, 0], [0, 0, 0, 0], [0, 0, 0, 0]];
          for (let y = 0; y < 24; y++) {
            for (let x = 0; x < 24; x++) {
              const i = (y * 24 + x) * 4;
              const q = (y >= 12 ? 2 : 0) + (x >= 12 ? 1 : 0);
              quadrants[q][0] += data[i];
              quadrants[q][1] += data[i + 1];
              quadrants[q][2] += data[i + 2];
              quadrants[q][3] += 1;
            }
          }
          const colors = quadrants.map(([r, g, b, c]) => {
            if (!c) return [46, 54, 72];
            const ar = Math.round(r / c);
            const ag = Math.round(g / c);
            const ab = Math.round(b / c);
            // Boost slightly if overly dark so mesh glow & hero wash look rich
            const lum = 0.299 * ar + 0.587 * ag + 0.114 * ab;
            const boost = lum < 52 ? 1.55 : lum > 205 ? 0.78 : 1.08;
            return [
              Math.min(235, Math.max(18, Math.round(ar * boost))),
              Math.min(235, Math.max(18, Math.round(ag * boost))),
              Math.min(235, Math.max(18, Math.round(ab * boost))),
            ];
          });
          paletteCache.set(imageUrl, colors);
          resolve(colors);
        } catch (_) {
          const base = hashColor(imageUrl);
          const alt = [Math.min(230, base[2] + 30), Math.min(230, base[0] + 20), Math.min(230, base[1] + 40)];
          const pal = [base, alt, [24, 24, 34], [Math.min(230, base[0] + 40), base[1], base[2]]];
          paletteCache.set(imageUrl, pal);
          resolve(pal);
        }
      };
      img.onerror = () => {
        const base = hashColor(imageUrl);
        resolve([base, [36, 56, 98], [22, 22, 30], [110, 48, 66]]);
      };
      img.src = imageUrl;
    });
  }

  function applyHeroTint(imageUrl) {
    extractPalette(imageUrl).then(([c1]) => {
      document.documentElement.style.setProperty('--hero-rgb', c1.join(','));
    });
  }

  function applyMeshPalette(imageUrl) {
    extractPalette(imageUrl).then(([c1, c2, c3, c4]) => {
      const root = document.documentElement.style;
      root.setProperty('--m1', c1.join(','));
      root.setProperty('--m2', c2.join(','));
      root.setProperty('--m3', c3.join(','));
      root.setProperty('--m4', c4.join(','));
    });
  }

  function triggerRgbOpticalWave() {
    if (state.look !== 'immersive' && !state.fsOpen) return;
    [$('capsule-rgb-wave'), $('fs-rgb-wave')].forEach((el) => {
      if (!el) return;
      el.classList.remove('sweeping');
      void el.offsetWidth;
      el.classList.add('sweeping');
    });
  }

  // ── Look, Language, Navigation State ──
  function applyLookAndI18n(rerender = false) {
    document.documentElement.dataset.look = state.look;
    if (window.loboDesktop?.setWindowLook) {
      window.loboDesktop.setWindowLook(state.look).catch(() => {});
    }
    document.querySelectorAll('.look-seg-btn').forEach((btn) => {
      btn.classList.toggle('active', btn.dataset.setLook === state.look);
    });
    if ($('select-look')) $('select-look').value = state.look;
    if ($('select-lang')) $('select-lang').value = state.lang;
    if ($('toggle-logos')) $('toggle-logos').checked = state.logosEnabled;
    if ($('toggle-rpc')) $('toggle-rpc').checked = state.discordRpc;
    if ($('global-search')) $('global-search').placeholder = t('search_placeholder');
    if ($('ipad-search')) $('ipad-search').placeholder = t('nav_search');
    if ($('lib-search-input')) $('lib-search-input').placeholder = t('lib_search_placeholder');

    // Collapsed sidebar is Spotify PC Classic only
    $('sidebar').classList.toggle('collapsed', state.look === 'classic' && state.sidebarCollapsed);

    document.querySelectorAll('[data-i18n]').forEach((el) => {
      const k = el.getAttribute('data-i18n');
      if (k === 'band_local_list') {
        el.textContent = `${t(k)} (${state.bandSongs.length})`;
      } else {
        el.textContent = t(k);
      }
    });

    if (rerender && state.tab !== 'band') {
      renderCurrentRoute();
    }
  }

  function setLook(nextLook) {
    if (nextLook !== 'classic' && nextLook !== 'immersive') return;
    if (state.look === nextLook) return;
    state.look = nextLook;
    localStorage.setItem('lobo.look', state.look);
    applyLookAndI18n(true);
    renderSidebarLibrary();
    updatePlayerUi();
  }

  function setActiveNav(tab) {
    state.tab = tab;
    document.querySelectorAll('.ipad-nav-item').forEach((btn) => {
      btn.classList.toggle('active', btn.dataset.tab === tab);
    });
    if ($('btn-home-circle')) $('btn-home-circle').classList.toggle('active', tab === 'home');
    if ($('btn-top-jam')) $('btn-top-jam').classList.toggle('active', tab === 'jam');
    if ($('btn-top-band')) $('btn-top-band').classList.toggle('active', tab === 'band');
    const isBand = tab === 'band';
    $('band-view').classList.toggle('hidden', !isBand);
    $('content-view').classList.toggle('hidden', isBand);
    $('stage-ambient-wash').classList.toggle('hidden', isBand);
  }

  function updateNavArrows() {
    $('btn-back').disabled = state.viewStack.length <= 1;
    $('btn-forward').disabled = state.forwardStack.length === 0;
  }

  function pushRoute(route) {
    const cur = state.viewStack[state.viewStack.length - 1];
    if (cur && cur.type === route.type && cur.uri === route.uri && cur.query === route.query) return;
    state.viewStack.push(route);
    state.forwardStack = [];
    updateNavArrows();
    renderCurrentRoute();
    highlightSidebarActive(route.uri || route.type);
  }

  function replaceRoute(route) {
    state.viewStack = [route];
    state.forwardStack = [];
    updateNavArrows();
    renderCurrentRoute();
    highlightSidebarActive(route.uri || route.type);
  }

  function goBack() {
    if (state.viewStack.length > 1) {
      const popped = state.viewStack.pop();
      state.forwardStack.push(popped);
      const cur = state.viewStack[state.viewStack.length - 1];
      setActiveNav(cur.type === 'jam' ? 'jam' : cur.type === 'search' ? 'search' : cur.type === 'library' ? 'library' : 'home');
      updateNavArrows();
      renderCurrentRoute();
      highlightSidebarActive(cur.uri || cur.type);
    }
  }

  function goForward() {
    if (state.forwardStack.length > 0) {
      const next = state.forwardStack.pop();
      state.viewStack.push(next);
      setActiveNav(next.type === 'jam' ? 'jam' : next.type === 'search' ? 'search' : next.type === 'library' ? 'library' : 'home');
      updateNavArrows();
      renderCurrentRoute();
      highlightSidebarActive(next.uri || next.type);
    }
  }

  function highlightSidebarActive(key) {
    document.querySelectorAll('.lib-item').forEach((el) => {
      el.classList.toggle('active', el.dataset.key === key);
    });
  }

  // ── Official Artist & Album Logos ──
  function logoUrl(slot, uri, name, artist = '') {
    const q = new URLSearchParams({ slot, uri: uri || '', name: name || '', artist: artist || '' });
    return `${config.apiBase}/api/logo?${q.toString()}`;
  }

  function hydrateEntityLogo(container, slot, uri, name, artist = '') {
    if (!state.logosEnabled || !name || !container) return;
    const img = new Image();
    img.className = 'entity-logo-img';
    img.alt = name;
    img.onload = () => {
      if (img.naturalWidth > 0 && img.naturalHeight > 0) {
        container.innerHTML = '';
        container.appendChild(img);
        const cap = document.createElement('div');
        cap.className = 'entity-title-caption';
        cap.textContent = name;
        container.appendChild(cap);
      }
    };
    img.src = logoUrl(slot, uri, name, artist);
  }

  // ── Live "Your Library" Sidebar (Spotify PC + iPadOS Sidebar) ──
  async function refreshLibrarySidebar() {
    if (state.auth?.state !== 'ready') {
      renderSidebarLibrary();
      return;
    }
    try {
      const data = await api('/api/library');
      state.libraryItems = (data.items || []).filter((it) => it.kind !== 'COLLECTION');
    } catch (_) {}
    renderSidebarLibrary();
  }

  function renderSidebarLibrary() {
    const list = $('sidebar-library-list');
    if (!list) return;
    const q = state.libQuery.trim().toLowerCase();
    const activeRoute = state.viewStack[state.viewStack.length - 1];
    const activeKey = activeRoute?.uri || activeRoute?.type || '';

    const rows = [];
    // Always pin Liked Songs at the top unless filtering strictly by Albums/Artists
    if (!state.libFilter || state.libFilter === 'PLAYLIST') {
      const likedName = t('liked_songs');
      if (!q || likedName.toLowerCase().includes(q)) {
        const sub = state.likedTotal != null ? `Playlist · ${state.likedTotal} ${t('songs').toLowerCase()}` : 'Playlist';
        rows.push(`
          <div class="lib-item ${activeKey === 'liked' ? 'active' : ''}" data-key="liked" data-kind="LIKED">
            <div class="lib-thumb liked-grad">${SVG.heart}</div>
            <div class="lib-item-meta">
              <div class="lib-item-name">${esc(likedName)}</div>
              <div class="lib-item-sub">${esc(sub)}</div>
            </div>
          </div>`);
      }
    }

    const filtered = state.libraryItems.filter((it) => {
      if (state.libFilter && it.kind !== state.libFilter) return false;
      if (q && !(it.name || '').toLowerCase().includes(q) && !(it.subtitle || '').toLowerCase().includes(q)) return false;
      return true;
    });

    for (const it of filtered) {
      const isArtist = it.kind === 'ARTIST';
      const subText = it.subtitle || (it.kind === 'PLAYLIST' ? 'Playlist' : it.kind === 'ALBUM' ? 'Album' : 'Artist');
      rows.push(`
        <div class="lib-item ${activeKey === it.uri ? 'active' : ''}" data-key="${esc(it.uri)}" data-kind="${esc(it.kind)}" data-uri="${esc(it.uri)}" data-name="${esc(it.name)}">
          <img class="lib-thumb ${isArtist ? 'circle' : ''}" src="${esc(it.image || '')}" alt="" loading="lazy" />
          <div class="lib-item-meta">
            <div class="lib-item-name">${esc(it.name)}</div>
            <div class="lib-item-sub">${esc(subText)}</div>
          </div>
        </div>`);
    }

    if (!rows.length && state.auth?.state !== 'ready') {
      list.innerHTML = `<div class="muted" style="padding:14px 10px;font-size:12px">${esc(t('btn_signin'))}</div>`;
      return;
    }

    list.innerHTML = rows.join('');
    list.querySelectorAll('.lib-item').forEach((el) => {
      el.onclick = () => {
        const kind = el.dataset.kind;
        setActiveNav('library');
        if (kind === 'LIKED') pushRoute({ type: 'liked' });
        else if (kind === 'PLAYLIST') pushRoute({ type: 'playlist', uri: el.dataset.uri, name: el.dataset.name });
        else if (kind === 'ALBUM') pushRoute({ type: 'album', uri: el.dataset.uri, name: el.dataset.name });
        else if (kind === 'ARTIST') pushRoute({ type: 'artist', uri: el.dataset.uri, name: el.dataset.name });
      };
    });
  }

  // ── Auth Status & Profile Avatar ──
  function updateAuthUi() {
    const a = state.auth || {};
    const btn = $('btn-auth-pill');
    const st = $('engine-status');
    const logoutBtn = $('btn-pop-logout');
    const reconBtn = $('btn-pop-reconnect');

    if (a.state === 'ready') {
      btn.classList.add('connected');
      const initial = (a.userName || 'L').trim().charAt(0).toUpperCase();
      if (a.userImage) {
        btn.innerHTML = `<img class="avatar-img" src="${esc(a.userImage)}" alt="" /><span>${esc(a.userName || 'Account')}</span>`;
      } else {
        btn.innerHTML = `<span class="avatar-initial">${esc(initial)}</span><span>${esc(a.userName || 'Account')}</span>`;
      }
      st.textContent = `Connected · ${a.browserName || 'Spotify'}`;
      if (logoutBtn) logoutBtn.classList.remove('hidden');
      if (reconBtn) reconBtn.textContent = t('btn_reconnect');
    } else if (a.state === 'launching' || a.state === 'connecting' || a.state === 'awaiting_login') {
      btn.classList.remove('connected');
      btn.innerHTML = `<span>${a.state === 'awaiting_login' ? 'Waiting login…' : 'Connecting…'}</span>`;
      st.textContent = a.message || 'Connecting playback engine…';
      if (logoutBtn) logoutBtn.classList.add('hidden');
    } else {
      btn.classList.remove('connected');
      btn.innerHTML = `<span>${esc(t('btn_signin'))}</span>`;
      st.textContent = a.browserName ? `Ready (${a.browserName})` : 'Chrome/Edge required';
      if (logoutBtn) logoutBtn.classList.add('hidden');
      if (reconBtn) reconBtn.textContent = t('btn_signin');
    }
  }

  // ── Live Playback State + 60fps Interpolated Progress & Synced Lyrics ──
  function getInterpolatedPosMs() {
    const p = state.player;
    if (!p || !p.item) return 0;
    const base = p.positionMs || 0;
    const dur = p.item.durationMs || 0;
    if (p.isPaused || !state.playerSyncTime) return base;
    const elapsed = Date.now() - state.playerSyncTime;
    return dur > 0 ? Math.min(dur, base + elapsed) : base + elapsed;
  }

  function updateProgressVisuals(posMs, durMs) {
    const pct = durMs > 0 ? Math.max(0, Math.min(100, (posMs / durMs) * 100)) : 0;
    $('time-elapsed').textContent = fmtTime(posMs);
    $('time-total').textContent = fmtTime(durMs);
    $('seek-fill').style.width = `${pct}%`;
    $('seek-thumb').style.left = `${pct}%`;

    $('fs-time-cur').textContent = fmtTime(posMs);
    $('fs-time-rem').textContent = `-${fmtTime(Math.max(0, durMs - posMs))}`;
    $('fs-seek-fill').style.width = `${pct}%`;
  }

  function updateVolumeVisuals(vol) {
    const pct = Math.round(Math.max(0, Math.min(1, vol)) * 100);
    $('vol-fill').style.width = `${pct}%`;
    $('vol-thumb').style.left = `${pct}%`;
    $('fs-vol-fill').style.width = `${pct}%`;
    $('btn-mute').innerHTML = pct === 0 ? SVG.volMute : SVG.volHigh;
  }

  async function refreshCurrentTrackSaved(uri) {
    if (!uri || state.auth?.state !== 'ready') return;
    try {
      const r = await api(`/api/library/contains?uri=${encodeURIComponent(uri)}`);
      if (state.player?.item?.uri === uri) {
        state.currentTrackSaved = !!r.saved;
        renderLikeButtons();
      }
    } catch (_) {}
  }

  function renderLikeButtons() {
    const hasItem = !!state.player?.item?.uri;
    const npBtn = $('btn-np-like');
    npBtn.classList.toggle('hidden', !hasItem);
    npBtn.classList.toggle('saved', state.currentTrackSaved);
    npBtn.innerHTML = state.currentTrackSaved ? SVG.checkCircle : SVG.addCircle;
    if ($('fs-like')) $('fs-like').classList.toggle('saved', state.currentTrackSaved);
  }

  function updatePlayerUi() {
    const p = state.player;
    const item = p && p.item;
    if (!item) {
      $('np-cover').classList.add('hidden');
      $('np-cover-placeholder').classList.remove('hidden');
      $('np-title').textContent = 'Not playing';
      $('np-artist').textContent = state.auth?.state === 'ready' ? 'Pick a song to play' : 'Connect Spotify to play';
      renderLikeButtons();
      updateProgressVisuals(0, 0);
      if (window.loboDesktop?.updateDiscordRpc) {
        window.loboDesktop.updateDiscordRpc({ enabled: state.discordRpc, track: null }).catch(() => {});
      }
      return;
    }

    const trackChanged = item.uri && item.uri !== state.lastTrackUri;
    const playChanged = state.lastPlayingState !== null && state.lastPlayingState !== !p.isPaused;
    if (trackChanged || playChanged) {
      triggerRgbOpticalWave();
    }
    if (trackChanged) {
      state.lastTrackUri = item.uri;
      state.currentTrackSaved = false;
      refreshCurrentTrackSaved(item.uri);
      if (item.image) applyMeshPalette(item.image);
      if (state.fsOpen || state.rightPanelMode === 'lyrics') {
        loadLyrics(item.uri);
      }
    }
    state.lastPlayingState = !p.isPaused;

    if (item.image) {
      $('np-cover').src = item.image;
      $('np-cover').classList.remove('hidden');
      $('np-cover-placeholder').classList.add('hidden');
      $('fs-cover').src = item.image;
      $('fs-bg-art').style.backgroundImage = `url("${item.image}")`;
    }

    $('np-title').textContent = item.name;
    $('np-artist').textContent = item.artistText || '';
    $('fs-title').textContent = item.name;
    $('fs-artist').textContent = item.artistText || '';
    $('fs-context-label').textContent = (p.contextName || item.albumName || t('now_playing')).toUpperCase();

    const openFirstArtist = () => {
      const first = item.artists && item.artists[0];
      if (first && first.uri) {
        closeFullScreen();
        setActiveNav('home');
        pushRoute({ type: 'artist', uri: first.uri, name: first.name });
      }
    };
    $('np-artist').onclick = openFirstArtist;
    $('fs-artist').onclick = openFirstArtist;

    $('btn-playpause').innerHTML = p.isPaused ? SVG.play : SVG.pause;
    $('fs-playpause').innerHTML = p.isPaused ? SVG.fsPlay : SVG.fsPause;
    $('fs-art-wrap').classList.toggle('paused', !!p.isPaused);

    $('btn-shuffle').classList.toggle('active', !!p.shuffle);
    $('fs-btn-shuffle').classList.toggle('active', !!p.shuffle);
    const repActive = p.repeat && p.repeat !== 'OFF';
    $('btn-repeat').classList.toggle('active', repActive);
    $('fs-btn-repeat').classList.toggle('active', repActive);
    const repSvg = p.repeat === 'TRACK' ? SVG.repeatOne : SVG.repeat;
    $('btn-repeat').innerHTML = repSvg;
    $('fs-btn-repeat').innerHTML = repSvg;

    renderLikeButtons();

    if (!state.draggingSeek) {
      updateProgressVisuals(getInterpolatedPosMs(), item.durationMs || 0);
    }

    // Highlight currently playing row in visible track lists
    document.querySelectorAll('.track-row[data-track-uri]').forEach((row) => {
      row.classList.toggle('playing', row.dataset.trackUri === item.uri);
    });

    if (window.loboDesktop?.updateDiscordRpc) {
      window.loboDesktop.updateDiscordRpc({
        enabled: state.discordRpc,
        track: {
          title: item.name || '',
          artist: item.artistText || '',
          album: item.albumName || '',
          coverUrl: item.image || '',
          playing: !p.isPaused,
          positionMs: p.positionMs || 0,
          durationMs: item.durationMs || 0,
        },
      }).catch(() => {});
    }

    if (state.rightPanelMode) renderRightPanel();
    if (state.fsOpen && state.fsPanel === 'queue') renderFsQueue();
  }

  // Smooth 120ms progress & synced-lyrics interpolation loop
  setInterval(() => {
    const p = state.player;
    if (!p || !p.item) return;
    const pos = getInterpolatedPosMs();
    if (!p.isPaused && !state.draggingSeek) {
      updateProgressVisuals(pos, p.item.durationMs || 0);
    }
    if (state.lyricsData?.synced && state.lyricsData?.lines?.length) {
      syncActiveLyricLine(pos);
    }
  }, 120);

  // ── Route Rendering ──
  async function renderCurrentRoute() {
    const route = state.viewStack[state.viewStack.length - 1] || { type: 'home' };
    const view = $('content-view');

    if (route.type === 'jam') {
      renderJamView(view);
      return;
    }
    if (state.auth?.state !== 'ready') {
      renderConnectPrompt(view);
      return;
    }

    view.innerHTML = `<div class="muted" style="padding:28px 6px">Loading…</div>`;
    try {
      if (route.type === 'home') await renderHomeView(view);
      else if (route.type === 'search') await renderSearchView(view, route.query || '');
      else if (route.type === 'library') await renderLibraryView(view);
      else if (route.type === 'liked') await renderLikedView(view);
      else if (route.type === 'artist') await renderArtistView(view, route.uri, route.name);
      else if (route.type === 'album') await renderAlbumView(view, route.uri, route.name);
      else if (route.type === 'playlist') await renderPlaylistView(view, route.uri, route.name);
    } catch (e) {
      view.innerHTML = `<div class="panel-card"><h3>Error</h3><p class="muted">${esc(e.message)}</p></div>`;
    }
  }

  function renderConnectPrompt(view) {
    const a = state.auth || {};
    const statusLine = a.message ? `<p style="color:var(--accent);font-weight:600;margin-bottom:16px">${esc(a.message)}</p>` : '';
    view.innerHTML = `
      <div class="auth-hero">
        <h1>${esc(t('connect_title'))}</h1>
        <p>${esc(t('connect_desc'))}</p>
        ${statusLine}
        <div class="auth-btn-row">
          <button id="hero-signin" class="action-pill primary" style="padding:10px 22px;font-size:13px">${esc(t('btn_signin'))}</button>
          ${a.hasPreviousSession ? `<button id="hero-reconnect" class="action-pill">${esc(t('btn_reconnect'))}</button>` : ''}
          <button id="hero-band" class="action-pill">${esc(t('btn_open_band'))}</button>
        </div>
      </div>`;
    $('hero-signin').onclick = () => triggerConnect(true);
    if ($('hero-reconnect')) $('hero-reconnect').onclick = () => triggerConnect(false);
    $('hero-band').onclick = () => setActiveNav('band');
  }

  async function renderHomeView(view) {
    const data = await api(`/api/home?filter=${encodeURIComponent(state.homeFilter)}`);
    const shelves = (data.shelves || []).filter((s) => s.items && s.items.length);
    view.innerHTML = '';

    const isImmersive = state.look === 'immersive';

    if (isImmersive) {
      // ── Authentic Apple Music iPadOS Home Layout ──
      const hdr = document.createElement('div');
      hdr.className = 'ipad-page-header';
      hdr.innerHTML = `<div class="ipad-page-title">${esc(t('nav_home'))}</div>`;
      view.appendChild(hdr);

      if (shelves.length) {
        // First shelf -> Iconic Apple Music iPad large tall featured cards with frosted bottom glass!
        const firstItems = shelves[0].items.slice(0, 6);
        const featSec = document.createElement('div');
        featSec.className = 'shelf';
        featSec.innerHTML = `<div class="shelf-head"><div class="shelf-title">${esc(shelves[0].title || t('top_picks'))}</div></div><div class="ipad-featured-row"></div>`;
        const row = featSec.querySelector('.ipad-featured-row');
        firstItems.forEach((item) => {
          const card = document.createElement('div');
          card.className = 'ipad-feat-card';
          card.innerHTML = `
            <img src="${esc(item.image || '')}" alt="" loading="lazy" />
            <div class="ipad-feat-footer">
              <div style="min-width:0;flex:1">
                <div class="ipad-feat-kicker">${esc(item.kind || 'FEATURED')}</div>
                <div class="ipad-feat-name">${esc(item.title)}</div>
                <div class="ipad-feat-sub">${esc(item.subtitle || '')}</div>
              </div>
              <button class="ipad-glass-play" title="${esc(t('play'))}">${SVG.play}</button>
            </div>`;
          card.onclick = (ev) => {
            if (ev.target.closest('.ipad-glass-play')) {
              ev.stopPropagation();
              playEntityDirectly(item.kind, item.uri);
              return;
            }
            openEntity(item.kind, item.uri, item.title);
          };
          row.appendChild(card);
        });
        view.appendChild(featSec);

        // Remaining shelves -> clean borderless Apple Music iPad square covers
        for (const shelf of shelves.slice(1)) {
          view.appendChild(createShelfElement(shelf.title, shelf.items));
        }
      }
    } else {
      // ── Authentic Spotify PC Home Layout ──
      const topBar = document.createElement('div');
      topBar.className = 'home-header-row';
      topBar.innerHTML = `
        <div class="home-filter-pills">
          <button class="filter-pill ${state.homeFilter === 'ALL' ? 'active' : ''}" data-hf="ALL">${esc(t('filter_all'))}</button>
          <button class="filter-pill ${state.homeFilter === 'MUSIC' ? 'active' : ''}" data-hf="MUSIC">${esc(t('filter_music'))}</button>
          <button class="filter-pill ${state.homeFilter === 'PODCASTS' ? 'active' : ''}" data-hf="PODCASTS">${esc(t('filter_podcasts'))}</button>
        </div>`;
      topBar.querySelectorAll('.filter-pill').forEach((b) => {
        b.onclick = () => {
          state.homeFilter = b.dataset.hf;
          renderHomeView(view);
        };
      });
      view.appendChild(topBar);

      // 2x4 Compact Quick-Access Shortcut Grid (takes top 8 items from first shelf or library!)
      const quickPool = shelves[0]?.items?.slice(0, 8) || [];
      if (quickPool.length) {
        if (quickPool[0].image) applyHeroTint(quickPool[0].image);
        const grid = document.createElement('div');
        grid.className = 'shortcut-grid';
        quickPool.forEach((item) => {
          const tile = document.createElement('div');
          tile.className = 'shortcut-tile';
          tile.innerHTML = `
            <img src="${esc(item.image || '')}" alt="" loading="lazy" />
            <div class="shortcut-tile-title">${esc(item.title)}</div>
            <button class="shortcut-play-fab" title="${esc(t('play'))}">${SVG.play}</button>`;
          tile.onmouseenter = () => { if (item.image) applyHeroTint(item.image); };
          tile.onclick = (ev) => {
            if (ev.target.closest('.shortcut-play-fab')) {
              ev.stopPropagation();
              playEntityDirectly(item.kind, item.uri);
              return;
            }
            openEntity(item.kind, item.uri, item.title);
          };
          grid.appendChild(tile);
        });
        view.appendChild(grid);
      }

      // Clean Horizontal/Grid Shelves (skipping shelf[0] if it was pure untitled quick picks)
      const startIdx = shelves.length > 1 && (!shelves[0].title || shelves[0].title === 'Quick Picks') ? 1 : 0;
      for (const shelf of shelves.slice(startIdx)) {
        view.appendChild(createShelfElement(shelf.title, shelf.items));
      }
    }
  }

  function createShelfElement(title, items) {
    const sec = document.createElement('div');
    sec.className = 'shelf';
    sec.innerHTML = `<div class="shelf-head"><div class="shelf-title">${esc(title)}</div></div><div class="card-grid"></div>`;
    const grid = sec.querySelector('.card-grid');
    items.forEach((item) => {
      grid.appendChild(createMediaCard(item.kind, item.uri, item.title, item.subtitle, item.image));
    });
    return sec;
  }

  async function renderSearchView(view, query) {
    view.innerHTML = '';
    if (!query.trim()) {
      const head = document.createElement('div');
      head.className = state.look === 'immersive' ? 'ipad-page-header' : 'shelf-head';
      head.innerHTML = `<div class="${state.look === 'immersive' ? 'ipad-page-title' : 'shelf-title'}">${esc(t('browse_all'))}</div>`;
      view.appendChild(head);

      const grid = document.createElement('div');
      grid.className = 'browse-grid';
      BROWSE_GENRES.forEach((g) => {
        const tile = document.createElement('div');
        tile.className = 'browse-tile';
        tile.style.background = g.c;
        tile.innerHTML = `<div class="browse-tile-title">${esc(g.label)}</div><div class="browse-tile-deco"></div>`;
        tile.onclick = () => {
          $('global-search').value = g.q;
          $('ipad-search').value = g.q;
          $('btn-search-clear').classList.remove('hidden');
          pushRoute({ type: 'search', query: g.q });
        };
        grid.appendChild(tile);
      });
      view.appendChild(grid);
      return;
    }

    const data = await api(`/api/search?q=${encodeURIComponent(query)}`);

    // Authentic Spotify PC Top Split: Top Result (left) + Top 4 Songs (right)
    const topArtist = data.artists?.[0];
    const topTrack = data.tracks?.[0];
    const topEntity = topArtist
      ? { kind: 'ARTIST', uri: topArtist.uri, name: topArtist.name, sub: topArtist.verified ? 'Verified Artist' : 'Artist', image: topArtist.image, circle: true }
      : topTrack
        ? { kind: 'TRACK', uri: topTrack.uri, name: topTrack.name, sub: topTrack.artistText, image: topTrack.image, circle: false }
        : null;

    if (topEntity || data.tracks?.length) {
      const split = document.createElement('div');
      split.className = 'search-top-split';

      if (topEntity) {
        const left = document.createElement('div');
        left.innerHTML = `
          <div class="shelf-head"><div class="shelf-title">${esc(t('top_result'))}</div></div>
          <div class="top-result-card">
            <img class="top-result-art ${topEntity.circle ? 'circle' : ''}" src="${esc(topEntity.image || '')}" alt="" />
            <div class="top-result-name">${esc(topEntity.name)}</div>
            <div class="top-result-meta">
              <span class="type-chip">${esc(topEntity.kind)}</span>
              <span>${esc(topEntity.sub)}</span>
            </div>
            <button class="card-play-fab" title="${esc(t('play'))}">${SVG.play}</button>
          </div>`;
        const card = left.querySelector('.top-result-card');
        card.onclick = (ev) => {
          if (ev.target.closest('.card-play-fab')) {
            ev.stopPropagation();
            playEntityDirectly(topEntity.kind, topEntity.uri);
            return;
          }
          openEntity(topEntity.kind, topEntity.uri, topEntity.name);
        };
        split.appendChild(left);
      }

      if (data.tracks?.length) {
        const right = document.createElement('div');
        right.innerHTML = `<div class="shelf-head"><div class="shelf-title">${esc(t('songs'))}</div></div>`;
        right.appendChild(buildTrackList(data.tracks.slice(0, 4), null, { compact: true }));
        split.appendChild(right);
      }
      view.appendChild(split);
    }

    if (data.artists?.length) {
      view.appendChild(createShelfElement(t('artists'), data.artists.slice(0, 8).map((a) => ({
        kind: 'ARTIST', uri: a.uri, title: a.name, subtitle: 'Artist', image: a.image,
      }))));
    }
    if (data.albums?.length) {
      view.appendChild(createShelfElement(t('albums'), data.albums.slice(0, 8).map((al) => ({
        kind: 'ALBUM', uri: al.uri, title: al.name, subtitle: `${al.releaseDate?.slice(0, 4) || ''} · ${al.artistText || ''}`, image: al.image,
      }))));
    }
    if (data.playlists?.length) {
      view.appendChild(createShelfElement(t('playlists'), data.playlists.slice(0, 8).map((pl) => ({
        kind: 'PLAYLIST', uri: pl.uri, title: pl.name, subtitle: pl.owner ? `By ${pl.owner}` : 'Playlist', image: pl.image,
      }))));
    }
  }

  async function renderLibraryView(view) {
    const data = await api('/api/library');
    state.libraryItems = (data.items || []).filter((it) => it.kind !== 'COLLECTION');
    renderSidebarLibrary();
    view.innerHTML = state.look === 'immersive'
      ? `<div class="ipad-page-header"><div class="ipad-page-title">${esc(t('nav_library'))}</div></div><div class="card-grid"></div>`
      : `<div class="shelf-head"><div class="shelf-title">${esc(t('your_library'))}</div></div><div class="card-grid"></div>`;
    const grid = view.querySelector('.card-grid');
    state.libraryItems.forEach((item) => {
      grid.appendChild(createMediaCard(item.kind, item.uri, item.name, item.subtitle, item.image));
    });
  }

  async function renderLikedView(view) {
    const data = await api('/api/liked');
    state.likedTotal = data.total || 0;
    renderSidebarLibrary();
    document.documentElement.style.setProperty('--hero-rgb', '80, 56, 160');

    view.innerHTML = `
      <div class="entity-hero">
        <div class="entity-hero-inner">
          <div class="hero-cover liked-grad">${SVG.heart.replace('width="18" height="18"', 'width="68" height="68"')}</div>
          <div class="hero-meta">
            <div class="hero-kicker">PLAYLIST</div>
            <div class="entity-title-text">${esc(t('liked_songs'))}</div>
            <div class="hero-stats">${data.total || 0} ${esc(t('songs').toLowerCase())}</div>
          </div>
        </div>
      </div>
      <div class="entity-action-bar">
        <button id="btn-liked-play" class="big-play-btn">${SVG.play}<span class="big-play-label">${esc(t('play'))}</span></button>
      </div>`;

    const tracks = data.tracks || [];
    $('btn-liked-play').onclick = () => {
      if (tracks[0]?.uri) {
        api('/api/player/play', { method: 'POST', body: JSON.stringify({ trackUri: tracks[0].uri }) }).catch(() => {});
      }
    };
    view.appendChild(buildTrackTableHeader());
    view.appendChild(buildTrackList(tracks, null));
  }

  async function renderArtistView(view, uri, fallbackName) {
    const data = await api(`/api/artist?uri=${encodeURIComponent(uri)}`);
    const a = data.artist || { uri, name: fallbackName || 'Artist' };
    const heroImg = data.headerImage || a.image || '';
    if (heroImg) applyHeroTint(heroImg);
    const listeners = a.monthlyListeners ? `${Number(a.monthlyListeners).toLocaleString()} monthly listeners` : '';

    view.innerHTML = `
      <div class="entity-hero artist-hero" style="background-image:url('${esc(heroImg)}')">
        <div class="entity-hero-inner">
          <div class="hero-meta">
            ${a.verified ? `<div class="hero-kicker"><span class="verified-check">✓</span> Verified Artist</div>` : ''}
            <div id="artist-logo-slot" class="logo-title-block">
              <div class="entity-title-text">${esc(a.name)}</div>
            </div>
            ${listeners ? `<div class="hero-stats">${esc(listeners)}</div>` : ''}
          </div>
        </div>
      </div>
      <div class="entity-action-bar">
        <button id="btn-artist-play" class="big-play-btn">${SVG.play}<span class="big-play-label">${esc(t('play'))}</span></button>
        <button id="btn-artist-follow" class="outline-pill-btn">${esc(data.following ? t('following') : t('follow'))}</button>
      </div>`;

    hydrateEntityLogo($('artist-logo-slot'), 'artist-logo', a.uri, a.name);

    $('btn-artist-play').onclick = () => api('/api/player/play', {
      method: 'POST',
      body: JSON.stringify({ contextUri: a.uri }),
    }).catch(() => {});

    let following = !!data.following;
    $('btn-artist-follow').onclick = async () => {
      following = !following;
      $('btn-artist-follow').textContent = following ? t('following') : t('follow');
      await api('/api/library/save', { method: 'POST', body: JSON.stringify({ uri: a.uri, save: following }) }).catch(() => {});
      refreshLibrarySidebar();
    };

    if (data.topTracks?.length) {
      const sec = document.createElement('div');
      sec.className = 'shelf';
      sec.innerHTML = `<div class="shelf-head"><div class="shelf-title">${esc(t('popular'))}</div></div>`;
      sec.appendChild(buildTrackList(data.topTracks, a.uri, { twoColInImmersive: true }));
      view.appendChild(sec);
    }

    if (data.popularReleases?.length) {
      view.appendChild(createShelfElement(t('releases'), data.popularReleases.map((al) => ({
        kind: 'ALBUM', uri: al.uri, title: al.name, subtitle: `${al.releaseDate?.slice(0, 4) || ''} · ${al.type || 'Album'}`, image: al.image,
      }))));
    }

    if (data.related?.length) {
      view.appendChild(createShelfElement(t('related'), data.related.map((sim) => ({
        kind: 'ARTIST', uri: sim.uri, title: sim.name, subtitle: 'Artist', image: sim.image,
      }))));
    }
  }

  async function renderAlbumView(view, uri, fallbackName) {
    const data = await api(`/api/album?uri=${encodeURIComponent(uri)}`);
    const al = data.album || { uri, name: fallbackName || 'Album' };
    if (al.image) applyHeroTint(al.image);

    view.innerHTML = `
      <div class="entity-hero">
        <div class="entity-hero-inner">
          ${al.image ? `<img class="hero-cover" src="${esc(al.image)}" alt="" />` : ''}
          <div class="hero-meta">
            <div class="hero-kicker">${esc((al.type || 'ALBUM').toUpperCase())}</div>
            <div id="album-logo-slot" class="logo-title-block">
              <div class="entity-title-text">${esc(al.name)}</div>
            </div>
            <div class="hero-stats">
              <span id="album-artist-link" class="hero-artist-link">${esc(al.artistText || '')}</span>
              <span>· ${esc(al.releaseDate?.slice(0, 4) || '')} · ${al.trackCount || 0} ${esc(t('songs').toLowerCase())}</span>
            </div>
          </div>
        </div>
      </div>
      <div class="entity-action-bar">
        <button id="btn-album-play" class="big-play-btn">${SVG.play}<span class="big-play-label">${esc(t('play'))}</span></button>
        <button id="btn-album-shuffle" class="outline-pill-btn">${esc(t('shuffle'))}</button>
      </div>`;

    hydrateEntityLogo($('album-logo-slot'), 'album-logo', al.uri, al.name, al.artistText || '');
    $('btn-album-play').onclick = () => api('/api/player/play', { method: 'POST', body: JSON.stringify({ contextUri: al.uri }) }).catch(() => {});
    $('btn-album-shuffle').onclick = async () => {
      await api('/api/player/shuffle', { method: 'POST', body: JSON.stringify({ on: true }) }).catch(() => {});
      await api('/api/player/play', { method: 'POST', body: JSON.stringify({ contextUri: al.uri }) }).catch(() => {});
    };
    const firstArtist = al.artists && al.artists[0];
    if (firstArtist && firstArtist.uri) {
      $('album-artist-link').onclick = () => pushRoute({ type: 'artist', uri: firstArtist.uri, name: firstArtist.name });
    }
    view.appendChild(buildTrackTableHeader());
    view.appendChild(buildTrackList(data.tracks || [], al.uri));
  }

  async function renderPlaylistView(view, uri, fallbackName) {
    const data = await api(`/api/playlist?uri=${encodeURIComponent(uri)}`);
    const pl = data.playlist || { uri, name: fallbackName || 'Playlist' };
    if (pl.image) applyHeroTint(pl.image);

    view.innerHTML = `
      <div class="entity-hero">
        <div class="entity-hero-inner">
          ${pl.image ? `<img class="hero-cover" src="${esc(pl.image)}" alt="" />` : ''}
          <div class="hero-meta">
            <div class="hero-kicker">PLAYLIST</div>
            <div class="entity-title-text">${esc(pl.name)}</div>
            <div class="hero-stats">${esc(pl.owner || '')}${pl.owner ? ' · ' : ''}${pl.trackCount || 0} ${esc(t('songs').toLowerCase())}</div>
          </div>
        </div>
      </div>
      <div class="entity-action-bar">
        <button id="btn-pl-play" class="big-play-btn">${SVG.play}<span class="big-play-label">${esc(t('play'))}</span></button>
        <button id="btn-pl-shuffle" class="outline-pill-btn">${esc(t('shuffle'))}</button>
      </div>`;

    $('btn-pl-play').onclick = () => api('/api/player/play', { method: 'POST', body: JSON.stringify({ contextUri: pl.uri }) }).catch(() => {});
    $('btn-pl-shuffle').onclick = async () => {
      await api('/api/player/shuffle', { method: 'POST', body: JSON.stringify({ on: true }) }).catch(() => {});
      await api('/api/player/play', { method: 'POST', body: JSON.stringify({ contextUri: pl.uri }) }).catch(() => {});
    };
    view.appendChild(buildTrackTableHeader());
    view.appendChild(buildTrackList(data.tracks || [], pl.uri));
  }

  function renderJamView(view) {
    const j = state.jam || { status: 'idle', displayName: 'Lobo PC' };
    const room = j.room;
    const isId = state.lang === 'id';
    const headClass = state.look === 'immersive' ? 'ipad-page-header' : 'shelf-head';
    const titleClass = state.look === 'immersive' ? 'ipad-page-title' : 'shelf-title';

    if (room) {
      const membersHtml = (room.members || []).map((m) =>
        `<span class="member-pill">${m.isHost ? '★ ' : ''}${esc(m.name)} <span class="muted">(${esc(m.sourceLabel || 'Lobo')})</span></span>`
      ).join('');
      view.innerHTML = `
        <div class="${headClass}"><div class="${titleClass}">${esc(room.roomName)} · <span style="color:var(--accent)">${esc(room.roomCode)}</span></div></div>
        <div class="panel-card">
          <h3>${isId ? 'Room Aktif · Undang Teman' : 'Room Active · Invite Friends'}</h3>
          <p class="muted" style="margin-bottom:10px">${isId ? 'Kirim link di bawah ke teman di Lobo Android, Windows, atau Mac — tinggal Tempel & Gabung!' : 'Share this link with friends on Lobo Android, Windows, or Mac — just Paste & Join!'}</p>
          ${j.inviteUri ? `<div class="code-box">${esc(j.inviteUri)}</div>` : (j.lanAddress ? `<div class="code-box">${esc(j.lanAddress)}</div>` : '')}
          <div style="margin:12px 0">${membersHtml}</div>
          <div class="inline-row">
            <button id="btn-copy-invite" class="action-pill primary">${isId ? 'Salin Link Undangan' : 'Copy Invite Link'}</button>
            <button id="btn-jam-leave" class="action-pill danger">${isId ? 'Keluar Room' : 'Leave Room'}</button>
          </div>
        </div>`;
      $('btn-copy-invite').onclick = () => {
        navigator.clipboard.writeText(j.inviteUri || j.lanAddress || room.roomCode);
        $('btn-copy-invite').textContent = isId ? '✓ Disalin' : '✓ Copied';
      };
      $('btn-jam-leave').onclick = async () => {
        state.jam = await api('/api/jam/leave', { method: 'POST' });
        updateJamDot();
        renderJamView(view);
      };
      return;
    }

    view.innerHTML = `
      <div class="${headClass}"><div class="${titleClass}">${esc(t('jam_title'))}</div></div>
      <p class="muted" style="margin:-8px 0 20px">${isId ? 'Dengar musik bareng teman lintas Android ↔ Windows ↔ macOS cukup 1 klik.' : 'Listen together in sync across Android, Windows, and macOS in 1 click.'}</p>
      ${j.error ? `<div class="band-banner" style="background:rgba(244,63,94,0.16);color:#fda4af;border-radius:8px;margin-bottom:16px">${esc(j.error)}</div>` : ''}
      <div class="jam-grid">
        <div class="panel-card">
          <h3>${isId ? 'Buat Room (1 Klik)' : 'Start Room (1 Click)'}</h3>
          <p class="muted" style="margin-bottom:14px">${isId ? 'Langsung buat room Wi-Fi tanpa ribet, lalu kirim link-nya ke teman.' : 'Start a local Wi-Fi Jam room instantly and share the invite link.'}</p>
          <button id="btn-host-lan" class="action-pill primary" style="width:100%;padding:10px 16px;font-size:13px">${isId ? 'Buat Room Sekarang' : 'Start Room Now'}</button>
          <details style="margin-top:14px">
            <summary class="muted" style="cursor:pointer;font-weight:600">${isId ? 'Opsi lanjutan (nama & izin)' : 'More options (name & permissions)'}</summary>
            <div style="margin-top:12px">
              <div class="form-row"><label>${isId ? 'Nama kamu' : 'Your Name'}</label><input id="jam-name" value="${esc(j.displayName || 'Lobo PC')}" /></div>
              <div class="form-row"><label>${isId ? 'Nama room' : 'Room Name'}</label><input id="jam-room" placeholder="Studio Jam" /></div>
              <div class="form-row"><label>${isId ? 'Izin kontrol' : 'Permissions'}</label>
                <select id="jam-perm">
                  <option value="COLLABORATIVE">${isId ? 'Semua bisa kontrol' : 'All control'}</option>
                  <option value="QUEUE_ONLY">${isId ? 'Antrean saja' : 'Queue only'}</option>
                  <option value="HOST_ONLY">${isId ? 'Host saja' : 'Host only'}</option>
                </select>
              </div>
            </div>
          </details>
        </div>
        <div class="panel-card">
          <h3>${isId ? 'Gabung Room Teman' : 'Join a Friend'}</h3>
          <p class="muted" style="margin-bottom:14px">${isId ? 'Sudah salin link undangan? Klik Tempel & Gabung saja.' : 'Copied an invite link? Click Paste & Join.'}</p>
          <div class="inline-row" style="margin-bottom:12px">
            <button id="btn-paste-join" class="action-pill primary" style="flex:1;padding:10px">${isId ? 'Tempel & Gabung' : 'Paste & Join'}</button>
          </div>
          <div class="form-row"><label>${isId ? 'Atau tempel link / kode' : 'Or paste invite link / code'}</label><input id="jam-join-code" placeholder="lobo://jam/..." /></div>
          <button id="btn-join-jam" class="action-pill">${esc(t('jam_join'))}</button>
          <details style="margin-top:12px">
            <summary class="muted" style="cursor:pointer;font-weight:600">${isId ? 'Online Relay URL (opsional)' : 'Online Relay URL (optional)'}</summary>
            <div class="form-row" style="margin-top:10px"><input id="jam-relay-url" placeholder="wss://your-relay.workers.dev" /></div>
          </details>
        </div>
      </div>`;

    $('btn-host-lan').onclick = async () => {
      state.jam = await api('/api/jam/host', {
        method: 'POST',
        body: JSON.stringify({
          mode: 'lan',
          displayName: ($('jam-name')?.value || j.displayName || 'Lobo PC'),
          roomName: ($('jam-room')?.value || ''),
          permission: ($('jam-perm')?.value || 'COLLABORATIVE'),
        }),
      });
      updateJamDot();
      renderJamView(view);
    };
    $('btn-paste-join').onclick = async () => {
      const clip = (await navigator.clipboard.readText().catch(() => '')).trim();
      if (!clip) return;
      $('jam-join-code').value = clip;
      state.jam = await api('/api/jam/join', {
        method: 'POST',
        body: JSON.stringify({
          displayName: ($('jam-name')?.value || j.displayName || 'Lobo PC'),
          invite: clip,
          relayUrl: ($('jam-relay-url')?.value || ''),
        }),
      });
      updateJamDot();
      renderJamView(view);
    };
    $('btn-join-jam').onclick = async () => {
      state.jam = await api('/api/jam/join', {
        method: 'POST',
        body: JSON.stringify({
          displayName: ($('jam-name')?.value || j.displayName || 'Lobo PC'),
          invite: $('jam-join-code').value,
          relayUrl: ($('jam-relay-url')?.value || ''),
        }),
      });
      updateJamDot();
      renderJamView(view);
    };
  }

  function updateJamDot() {
    const active = !!(state.jam && state.jam.room);
    if ($('jam-dot')) $('jam-dot').classList.toggle('hidden', !active);
  }

  // ── Reusable Cards & Track Lists ──
  function openEntity(kind, uri, title) {
    if (kind === 'ARTIST') pushRoute({ type: 'artist', uri, name: title });
    else if (kind === 'ALBUM') pushRoute({ type: 'album', uri, name: title });
    else if (kind === 'PLAYLIST') pushRoute({ type: 'playlist', uri, name: title });
    else if (kind === 'TRACK') playEntityDirectly('TRACK', uri);
  }

  function playEntityDirectly(kind, uri) {
    if (!uri) return;
    const payload = kind === 'TRACK' ? { trackUri: uri } : { contextUri: uri };
    api('/api/player/play', { method: 'POST', body: JSON.stringify(payload) }).catch(() => {});
  }

  function createMediaCard(kind, uri, title, subtitle, image) {
    const el = document.createElement('div');
    el.className = `media-card ${kind === 'ARTIST' ? 'artist' : ''}`;
    el.innerHTML = `
      <div class="media-art-box">
        <img src="${esc(image || '')}" alt="" loading="lazy" />
        <button class="card-play-fab" title="${esc(t('play'))}">${SVG.play}</button>
      </div>
      <div class="card-name">${esc(title)}</div>
      <div class="card-sub">${esc(subtitle || kind)}</div>`;
    el.onclick = (ev) => {
      if (ev.target.closest('.card-play-fab')) {
        ev.stopPropagation();
        playEntityDirectly(kind, uri);
        return;
      }
      openEntity(kind, uri, title);
    };
    return el;
  }

  function buildTrackTableHeader() {
    const h = document.createElement('div');
    h.className = 'track-table-head';
    h.innerHTML = `<div style="text-align:right">#</div><div>Title</div><div>Album</div><div style="text-align:right">◷</div><div></div>`;
    return h;
  }

  function buildTrackList(tracks, contextUri, opts = {}) {
    const wrap = document.createElement('div');
    wrap.className = `track-list ${opts.twoColInImmersive ? 'ipad-two-col' : ''}`;
    const curUri = state.player?.item?.uri || '';

    tracks.forEach((tr, idx) => {
      const row = document.createElement('div');
      row.className = `track-row ${opts.compact ? 'compact' : ''} ${tr.uri === curUri ? 'playing' : ''}`;
      row.dataset.trackUri = tr.uri || '';

      const expBadge = tr.explicit ? `<span class="explicit-tag">E</span>` : '';
      if (opts.compact) {
        row.innerHTML = `
          <div class="track-title-col">
            <img class="track-thumb" src="${esc(tr.image || '')}" alt="" loading="lazy" />
            <div class="track-main">
              <div class="track-name">${esc(tr.name)}</div>
              <div class="track-artist">${expBadge}<span>${esc(tr.artistText || '')}</span></div>
            </div>
          </div>
          <div class="track-dur">${fmtTime(tr.durationMs)}</div>
          <button class="track-q-btn" title="Add to Queue">${SVG.queuePlus}</button>`;
      } else {
        row.innerHTML = `
          <div class="track-num-cell">
            <span class="track-num-text">${idx + 1}</span>
            <span class="track-num-hover">${SVG.play.replace('<svg ', '<svg width="12" height="12" ')}</span>
          </div>
          <div class="track-title-col">
            <img class="track-thumb" src="${esc(tr.image || '')}" alt="" loading="lazy" />
            <div class="track-main">
              <div class="track-name">${esc(tr.name)}</div>
              <div class="track-artist">${expBadge}<span>${esc(tr.artistText || '')}</span></div>
            </div>
          </div>
          <div class="track-album">${esc(tr.albumName || '')}</div>
          <div class="track-dur">${fmtTime(tr.durationMs)}</div>
          <button class="track-q-btn" title="Add to Queue">${SVG.queuePlus}</button>`;
      }

      row.onclick = (ev) => {
        if (ev.target.closest('.track-q-btn')) return;
        api('/api/player/play', {
          method: 'POST',
          body: JSON.stringify({ contextUri: contextUri || tr.albumUri || tr.uri, trackUri: tr.uri }),
        }).catch(() => {});
      };
      const artistSpan = row.querySelector('.track-artist span');
      if (artistSpan) {
        artistSpan.onclick = (ev) => {
          ev.stopPropagation();
          const a = tr.artists && tr.artists[0];
          if (a && a.uri) pushRoute({ type: 'artist', uri: a.uri, name: a.name });
        };
      }
      const qBtn = row.querySelector('.track-q-btn');
      if (qBtn) {
        qBtn.onclick = (ev) => {
          ev.stopPropagation();
          api('/api/player/queue/add', { method: 'POST', body: JSON.stringify({ uri: tr.uri }) }).catch(() => {});
        };
      }
      wrap.appendChild(row);
    });
    return wrap;
  }

  // ── Lyrics & Right Panel (Spotify PC Now Playing View / Queue / Lyrics) ──
  async function loadLyrics(trackUri) {
    if (!trackUri) return;
    state.lyricsTrackUri = trackUri;
    state.lyricsData = null;
    state.lastActiveLyricIdx = -1;
    if (state.rightPanelMode === 'lyrics') renderRightPanel();
    if (state.fsOpen && state.fsPanel === 'lyrics') renderFsLyrics();
    try {
      state.lyricsData = await api(`/api/lyrics?uri=${encodeURIComponent(trackUri)}`);
    } catch (_) {
      state.lyricsData = { available: false };
    }
    if (state.rightPanelMode === 'lyrics') renderRightPanel();
    if (state.fsOpen && state.fsPanel === 'lyrics') renderFsLyrics();
  }

  function openRightPanel(mode) {
    const panel = $('right-panel');
    if (state.rightPanelMode === mode && !panel.classList.contains('hidden')) {
      state.rightPanelMode = null;
      panel.classList.add('hidden');
      syncBottomPanelButtons();
      return;
    }
    state.rightPanelMode = mode;
    panel.classList.remove('hidden');
    syncBottomPanelButtons();
    if (mode === 'lyrics' && state.player?.item?.uri && state.player.item.uri !== state.lyricsTrackUri) {
      loadLyrics(state.player.item.uri);
    } else {
      renderRightPanel();
    }
  }

  function syncBottomPanelButtons() {
    $('btn-np-panel').classList.toggle('active', state.rightPanelMode === 'np');
    $('btn-queue').classList.toggle('active', state.rightPanelMode === 'queue');
    $('btn-lyrics').classList.toggle('active', state.rightPanelMode === 'lyrics' || (state.fsOpen && state.fsPanel === 'lyrics'));
  }

  function renderRightPanel() {
    const body = $('right-panel-body');
    $('rp-tab-np').classList.toggle('active', state.rightPanelMode === 'np');
    $('rp-tab-queue').classList.toggle('active', state.rightPanelMode === 'queue');
    $('rp-tab-lyrics').classList.toggle('active', state.rightPanelMode === 'lyrics');

    if (state.rightPanelMode === 'np') {
      const p = state.player;
      const item = p && p.item;
      if (!item) {
        body.innerHTML = `<div class="muted">Nothing is playing right now.</div>`;
        return;
      }
      const nextTrack = (p.queue || [])[0];
      body.innerHTML = `
        <div class="np-panel-context">${esc(p.contextName || item.albumName || t('now_playing'))}</div>
        ${item.image ? `<img class="np-panel-art" id="rp-art-open-fs" src="${esc(item.image)}" alt="" title="Open Full Screen" />` : ''}
        <div class="np-panel-title-row">
          <div style="min-width:0">
            <div class="np-panel-title">${esc(item.name)}</div>
            <div class="np-panel-artist" id="rp-artist-link">${esc(item.artistText || '')}</div>
          </div>
          <button id="rp-like-btn" class="ctrl-icon-btn like-btn ${state.currentTrackSaved ? 'saved' : ''}">${state.currentTrackSaved ? SVG.checkCircle : SVG.addCircle}</button>
        </div>
        ${nextTrack ? `
          <div class="np-next-card">
            <div class="np-next-head">
              <span>${esc(t('next_in_queue'))}</span>
              <span class="np-next-link" id="rp-open-queue">${esc(t('open_queue'))}</span>
            </div>
            <div class="queue-mini-row" id="rp-next-row">
              <img src="${esc(nextTrack.image || '')}" alt="" />
              <div style="min-width:0">
                <div class="track-name" style="font-size:13px">${esc(nextTrack.name)}</div>
                <div class="track-artist">${esc(nextTrack.artistText || '')}</div>
              </div>
            </div>
          </div>` : ''}`;
      if ($('rp-art-open-fs')) $('rp-art-open-fs').onclick = () => openFullScreen('lyrics');
      if ($('rp-artist-link')) {
        $('rp-artist-link').onclick = () => {
          const a = item.artists && item.artists[0];
          if (a && a.uri) pushRoute({ type: 'artist', uri: a.uri, name: a.name });
        };
      }
      if ($('rp-like-btn')) $('rp-like-btn').onclick = toggleCurrentTrackSave;
      if ($('rp-open-queue')) $('rp-open-queue').onclick = () => openRightPanel('queue');
      if ($('rp-next-row') && nextTrack) {
        $('rp-next-row').onclick = () => api('/api/player/play', { method: 'POST', body: JSON.stringify({ trackUri: nextTrack.uri }) }).catch(() => {});
      }
      return;
    }

    if (state.rightPanelMode === 'queue') {
      const q = state.player?.queue || [];
      if (!q.length) {
        body.innerHTML = `<div class="muted">Queue is empty.</div>`;
        return;
      }
      body.innerHTML = q.map((item, i) => `
        <div class="queue-mini-row" data-q-idx="${i}">
          <img src="${esc(item.image || '')}" alt="" />
          <div style="min-width:0">
            <div class="track-name" style="font-size:13px">${esc(item.name)}</div>
            <div class="track-artist">${esc(item.artistText || '')}</div>
          </div>
        </div>`).join('');
      body.querySelectorAll('.queue-mini-row').forEach((row) => {
        row.onclick = () => {
          const item = q[Number(row.dataset.qIdx)];
          if (item?.uri) api('/api/player/play', { method: 'POST', body: JSON.stringify({ trackUri: item.uri }) }).catch(() => {});
        };
      });
      return;
    }

    // Lyrics inside Right Panel
    const l = state.lyricsData;
    if (!l) { body.innerHTML = `<div class="muted">Loading lyrics…</div>`; return; }
    if (!l.available || !l.lines?.length) { body.innerHTML = `<div class="muted">No synced lyrics available.</div>`; return; }
    body.innerHTML = l.lines.map((line, i) =>
      `<div class="rp-lyric-line" data-l-idx="${i}" data-ms="${line.startMs || 0}">${esc(line.text || '♪')}</div>`
    ).join('');
    body.querySelectorAll('.rp-lyric-line').forEach((el) => {
      el.onclick = () => {
        const ms = Number(el.dataset.ms);
        if (ms >= 0 && l.synced) api('/api/player/seek', { method: 'POST', body: JSON.stringify({ positionMs: ms }) }).catch(() => {});
      };
    });
    syncActiveLyricLine(getInterpolatedPosMs(), true);
  }

  // ── Authentic iPad Full-Screen Split Player (Living Mesh + Blurred Synced Lyrics!) ──
  function openFullScreen(panelMode = 'lyrics') {
    if (!state.player?.item) return;
    state.fsOpen = true;
    state.fsPanel = panelMode;
    $('fs-player').classList.remove('hidden');
    $('fs-player').setAttribute('aria-hidden', 'false');
    syncFsPanel();
    syncBottomPanelButtons();
    if (state.player.item.uri && state.player.item.uri !== state.lyricsTrackUri) {
      loadLyrics(state.player.item.uri);
    } else if (panelMode === 'lyrics') {
      renderFsLyrics();
    } else if (panelMode === 'queue') {
      renderFsQueue();
    }
    triggerRgbOpticalWave();
  }

  function closeFullScreen() {
    if (!state.fsOpen) return;
    state.fsOpen = false;
    $('fs-player').classList.add('hidden');
    $('fs-player').setAttribute('aria-hidden', 'true');
    syncBottomPanelButtons();
  }

  function syncFsPanel() {
    const open = state.fsPanel !== 'none';
    $('fs-stage').classList.toggle('split-open', open);
    $('fs-lyrics-scroll').classList.toggle('hidden', state.fsPanel !== 'lyrics');
    $('fs-queue-scroll').classList.toggle('hidden', state.fsPanel !== 'queue');
    $('fs-btn-lyrics').classList.toggle('active', state.fsPanel === 'lyrics');
    $('fs-btn-queue').classList.toggle('active', state.fsPanel === 'queue');
  }

  function renderFsLyrics() {
    const box = $('fs-lyrics-scroll');
    const l = state.lyricsData;
    if (!l) {
      box.innerHTML = `<div class="muted" style="font-size:18px">Loading lyrics…</div>`;
      return;
    }
    if (!l.available || !l.lines?.length) {
      box.innerHTML = `<div class="muted" style="font-size:20px">No lyrics available for this song.</div>`;
      return;
    }
    box.innerHTML = l.lines.map((line, i) =>
      `<div class="fs-lyric-line" data-l-idx="${i}" data-ms="${line.startMs || 0}">${esc(line.text || '• • •')}</div>`
    ).join('');
    box.querySelectorAll('.fs-lyric-line').forEach((el) => {
      el.onclick = () => {
        const ms = Number(el.dataset.ms);
        if (ms >= 0 && l.synced) {
          api('/api/player/seek', { method: 'POST', body: JSON.stringify({ positionMs: ms }) }).catch(() => {});
        }
      };
    });
    state.lastActiveLyricIdx = -1;
    syncActiveLyricLine(getInterpolatedPosMs(), true);
  }

  function renderFsQueue() {
    const box = $('fs-queue-scroll');
    const q = state.player?.queue || [];
    if (!q.length) {
      box.innerHTML = `<div class="fs-queue-heading">${esc(t('next_in_queue'))}</div><div class="muted">Queue is empty.</div>`;
      return;
    }
    box.innerHTML = `<div class="fs-queue-heading">${esc(t('next_in_queue'))}</div>` + q.map((item, i) => `
      <div class="fs-queue-item" data-fsq="${i}">
        <img src="${esc(item.image || '')}" alt="" />
        <div style="min-width:0">
          <div class="track-name" style="font-size:15px;font-weight:600">${esc(item.name)}</div>
          <div class="track-artist" style="font-size:13px">${esc(item.artistText || '')}</div>
        </div>
      </div>`).join('');
    box.querySelectorAll('.fs-queue-item').forEach((row) => {
      row.onclick = () => {
        const item = q[Number(row.dataset.fsq)];
        if (item?.uri) api('/api/player/play', { method: 'POST', body: JSON.stringify({ trackUri: item.uri }) }).catch(() => {});
      };
    });
  }

  function syncActiveLyricLine(posMs, force = false) {
    const l = state.lyricsData;
    if (!l?.available || !l.lines?.length) return;
    let activeIdx = -1;
    if (l.synced) {
      for (let i = 0; i < l.lines.length; i++) {
        if (posMs >= (l.lines[i].startMs || 0)) activeIdx = i;
      }
    }
    if (!force && activeIdx === state.lastActiveLyricIdx) return;
    state.lastActiveLyricIdx = activeIdx;

    // Update iPad Full-Screen distance-blurred lyrics
    const fsLines = $('fs-lyrics-scroll')?.querySelectorAll('.fs-lyric-line');
    if (fsLines && fsLines.length) {
      fsLines.forEach((el, idx) => {
        const dist = activeIdx < 0 ? 0 : Math.abs(idx - activeIdx);
        el.classList.toggle('active', idx === activeIdx);
        el.classList.toggle('d1', activeIdx >= 0 && dist === 1);
        el.classList.toggle('d2', activeIdx >= 0 && dist === 2);
        el.classList.toggle('d3', activeIdx >= 0 && dist >= 3);
      });
      if (activeIdx >= 0 && fsLines[activeIdx] && state.fsOpen && state.fsPanel === 'lyrics') {
        fsLines[activeIdx].scrollIntoView({ behavior: force ? 'auto' : 'smooth', block: 'center' });
      }
    }

    // Update Right Panel lyrics
    const rpLines = $('right-panel-body')?.querySelectorAll('.rp-lyric-line');
    if (rpLines && rpLines.length) {
      rpLines.forEach((el, idx) => el.classList.toggle('active', idx === activeIdx));
      if (activeIdx >= 0 && rpLines[activeIdx] && state.rightPanelMode === 'lyrics') {
        rpLines[activeIdx].scrollIntoView({ behavior: force ? 'auto' : 'smooth', block: 'center' });
      }
    }
  }

  // ── Interactive Custom Scrub Bar Helper (Mouse Drag + Click) ──
  function wireScrubBar(el, onPreview, onCommit) {
    if (!el) return;
    const calcFrac = (clientX) => {
      const rect = el.getBoundingClientRect();
      return Math.max(0, Math.min(1, (clientX - rect.left) / Math.max(rect.width, 1)));
    };
    el.addEventListener('pointerdown', (e) => {
      e.preventDefault();
      el.setPointerCapture(e.pointerId);
      el.classList.add('dragging');
      let lastFrac = calcFrac(e.clientX);
      onPreview(lastFrac, true);

      const onMove = (ev) => {
        lastFrac = calcFrac(ev.clientX);
        onPreview(lastFrac, true);
      };
      const onUp = () => {
        el.classList.remove('dragging');
        el.removeEventListener('pointermove', onMove);
        el.removeEventListener('pointerup', onUp);
        el.removeEventListener('pointercancel', onUp);
        onCommit(lastFrac);
      };
      el.addEventListener('pointermove', onMove);
      el.addEventListener('pointerup', onUp);
      el.addEventListener('pointercancel', onUp);
    });
  }

  async function toggleCurrentTrackSave() {
    const uri = state.player?.item?.uri;
    if (!uri) return;
    const next = !state.currentTrackSaved;
    state.currentTrackSaved = next;
    renderLikeButtons();
    if (state.rightPanelMode === 'np') renderRightPanel();
    await api('/api/library/save', { method: 'POST', body: JSON.stringify({ uri, save: next }) }).catch(() => {});
  }

  async function triggerConnect(interactive) {
    await api('/api/auth/connect', {
      method: 'POST',
      body: JSON.stringify({ interactive, language: state.lang }),
    }).catch(() => {});
  }

  async function refreshBandSongs() {
    try {
      const res = await api('/api/band/songs');
      state.bandSongs = res.songs || [];
      applyLookAndI18n(false);
    } catch (_) {}
  }

  function subscribeEvents() {
    const es = new EventSource(`${config.apiBase}/api/events`);
    es.addEventListener('status', (ev) => {
      const data = JSON.parse(ev.data);
      const prevReady = state.auth?.state === 'ready';
      state.auth = data.auth || state.auth;
      if (data.player) {
        state.player = data.player;
        state.playerSyncTime = Date.now();
      }
      state.jam = data.jam || state.jam;
      updateAuthUi();
      updateJamDot();
      updatePlayerUi();
      if (!prevReady && state.auth?.state === 'ready') {
        refreshLibrarySidebar();
        if (state.tab !== 'band') renderCurrentRoute();
      }
    });
    es.addEventListener('auth', (ev) => {
      const prev = state.auth?.state;
      state.auth = JSON.parse(ev.data);
      updateAuthUi();
      if (prev !== state.auth?.state) {
        if (state.auth?.state === 'ready') refreshLibrarySidebar();
        if (state.tab !== 'band') renderCurrentRoute();
      }
    });
    es.addEventListener('player', (ev) => {
      state.player = JSON.parse(ev.data);
      state.playerSyncTime = Date.now();
      updatePlayerUi();
    });
    es.addEventListener('jam', (ev) => {
      state.jam = JSON.parse(ev.data);
      updateJamDot();
      const cur = state.viewStack[state.viewStack.length - 1];
      if (cur && cur.type === 'jam') renderJamView($('content-view'));
    });
  }

  // ── Wire All Interactive Controls ──
  function wireControls() {
    // Topbar Look Segment Switcher (Spotify PC Classic ↔ iPadOS Immersive)
    document.querySelectorAll('.look-seg-btn').forEach((btn) => {
      btn.onclick = () => setLook(btn.dataset.setLook);
    });

    // Topbar Navigation
    $('btn-brand-home').onclick = () => { setActiveNav('home'); replaceRoute({ type: 'home' }); };
    $('btn-home-circle').onclick = () => { setActiveNav('home'); replaceRoute({ type: 'home' }); };
    $('btn-back').onclick = goBack;
    $('btn-forward').onclick = goForward;
    $('btn-browse-all').onclick = () => {
      $('global-search').value = '';
      $('btn-search-clear').classList.add('hidden');
      setActiveNav('search');
      pushRoute({ type: 'search', query: '' });
    };
    $('btn-top-jam').onclick = () => { setActiveNav('jam'); pushRoute({ type: 'jam' }); };
    $('btn-top-band').onclick = () => setActiveNav('band');

    // iPadOS Sidebar Nav Items
    document.querySelectorAll('.ipad-nav-item').forEach((btn) => {
      btn.onclick = () => {
        const tab = btn.dataset.tab;
        setActiveNav(tab);
        if (tab === 'band') return;
        replaceRoute({ type: tab, query: tab === 'search' ? ($('ipad-search').value || '') : '' });
      };
    });

    // Sidebar Library Collapse, Refresh, Filter Pills & Search
    $('btn-collapse-sidebar').onclick = () => {
      if (state.look !== 'classic') return;
      state.sidebarCollapsed = !state.sidebarCollapsed;
      localStorage.setItem('lobo.sidebarCollapsed', state.sidebarCollapsed ? '1' : '0');
      $('sidebar').classList.toggle('collapsed', state.sidebarCollapsed);
    };
    $('btn-lib-refresh').onclick = refreshLibrarySidebar;
    document.querySelectorAll('.lib-chip').forEach((chip) => {
      chip.onclick = () => {
        const f = chip.dataset.libFilter;
        state.libFilter = state.libFilter === f ? '' : f;
        document.querySelectorAll('.lib-chip').forEach((c) => c.classList.toggle('active', c.dataset.libFilter === state.libFilter));
        renderSidebarLibrary();
      };
    });
    $('lib-search-input').addEventListener('input', (e) => {
      state.libQuery = e.target.value;
      renderSidebarLibrary();
    });

    // Synced Global Search (Spotify Pill + iPad Sidebar Search)
    let searchTimer = null;
    const handleSearchInput = (val, sourceId) => {
      if (sourceId !== 'global-search') $('global-search').value = val;
      if (sourceId !== 'ipad-search') $('ipad-search').value = val;
      $('btn-search-clear').classList.toggle('hidden', !val);
      clearTimeout(searchTimer);
      searchTimer = setTimeout(() => {
        setActiveNav('search');
        replaceRoute({ type: 'search', query: val });
      }, 280);
    };
    $('global-search').addEventListener('input', (e) => handleSearchInput(e.target.value, 'global-search'));
    $('ipad-search').addEventListener('input', (e) => handleSearchInput(e.target.value, 'ipad-search'));
    $('btn-search-clear').onclick = () => handleSearchInput('', 'clear');

    // Settings Popover
    const togglePopover = (forceClose = false) => {
      const pop = $('settings-popover');
      if (forceClose) pop.classList.add('hidden');
      else pop.classList.toggle('hidden');
    };
    $('btn-settings').onclick = (e) => { e.stopPropagation(); togglePopover(); };
    $('btn-auth-pill').onclick = (e) => {
      e.stopPropagation();
      if (state.auth?.state === 'ready') togglePopover();
      else triggerConnect(true);
    };
    document.addEventListener('click', (e) => {
      if (!e.target.closest('#settings-popover') && !e.target.closest('#btn-settings') && !e.target.closest('#btn-auth-pill')) {
        togglePopover(true);
      }
    });

    $('select-look').onchange = (e) => setLook(e.target.value);
    $('select-lang').onchange = (e) => {
      state.lang = e.target.value;
      localStorage.setItem('lobo.lang', state.lang);
      applyLookAndI18n(true);
      updateAuthUi();
      renderSidebarLibrary();
      if (typeof renderSpatialStatus === 'function') renderSpatialStatus();
    };
    $('toggle-logos').onchange = (e) => {
      state.logosEnabled = !!e.target.checked;
      localStorage.setItem('lobo.logos', state.logosEnabled ? '1' : '0');
      if (state.tab !== 'band') renderCurrentRoute();
    };
    $('toggle-rpc').onchange = (e) => {
      state.discordRpc = !!e.target.checked;
      localStorage.setItem('lobo.rpc', state.discordRpc ? '1' : '0');
      updatePlayerUi();
    };
    $('btn-pop-reconnect').onclick = () => { togglePopover(true); triggerConnect(true); };
    $('btn-pop-logout').onclick = async () => {
      togglePopover(true);
      state.auth = await api('/api/auth/logout', { method: 'POST', body: JSON.stringify({ clearProfile: true }) }).catch(() => ({ state: 'disconnected' }));
      state.libraryItems = [];
      updateAuthUi();
      renderSidebarLibrary();
      renderCurrentRoute();
    };

    // Playback Transport Controls (Bottom Bar + Full-Screen Split Player)
    const doPlayPause = () => {
      const paused = state.player?.isPaused;
      api(paused ? '/api/player/resume' : '/api/player/pause', { method: 'POST' }).catch(() => {});
    };
    const doPrev = () => api('/api/player/previous', { method: 'POST' }).catch(() => {});
    const doNext = () => api('/api/player/next', { method: 'POST' }).catch(() => {});
    const doShuffle = () => api('/api/player/shuffle', { method: 'POST', body: JSON.stringify({ on: !state.player?.shuffle }) }).catch(() => {});
    const doRepeat = () => {
      const cur = state.player?.repeat || 'OFF';
      const next = cur === 'OFF' ? 'CONTEXT' : cur === 'CONTEXT' ? 'TRACK' : 'OFF';
      api('/api/player/repeat', { method: 'POST', body: JSON.stringify({ mode: next }) }).catch(() => {});
    };

    $('btn-playpause').onclick = doPlayPause;
    $('fs-playpause').onclick = doPlayPause;
    $('btn-prev').onclick = doPrev;
    $('fs-prev').onclick = doPrev;
    $('btn-next').onclick = doNext;
    $('fs-next').onclick = doNext;
    $('btn-shuffle').onclick = doShuffle;
    $('fs-btn-shuffle').onclick = doShuffle;
    $('btn-repeat').onclick = doRepeat;
    $('fs-btn-repeat').onclick = doRepeat;
    $('btn-np-like').onclick = toggleCurrentTrackSave;
    $('fs-like').onclick = toggleCurrentTrackSave;

    // Custom Seek Scrub Bars (Bottom + Fullscreen)
    const onSeekPreview = (frac) => {
      state.draggingSeek = true;
      const dur = state.player?.item?.durationMs || 0;
      updateProgressVisuals(Math.round(frac * dur), dur);
    };
    const onSeekCommit = (frac) => {
      state.draggingSeek = false;
      const dur = state.player?.item?.durationMs || 0;
      if (dur > 0) {
        const ms = Math.round(frac * dur);
        if (state.player) {
          state.player.positionMs = ms;
          state.playerSyncTime = Date.now();
        }
        updateProgressVisuals(ms, dur);
        api('/api/player/seek', { method: 'POST', body: JSON.stringify({ positionMs: ms }) }).catch(() => {});
      }
    };
    wireScrubBar($('seek-bar'), onSeekPreview, onSeekCommit);
    wireScrubBar($('fs-seek-bar'), onSeekPreview, onSeekCommit);

    // Custom Volume Scrub Bars + Mute
    const setVol = (v, sendApi = true) => {
      state.volume = Math.max(0, Math.min(1, v));
      if (state.volume > 0.01) state.prevVolume = state.volume;
      localStorage.setItem('lobo.volume', String(state.volume));
      updateVolumeVisuals(state.volume);
      if (sendApi) api('/api/player/volume', { method: 'POST', body: JSON.stringify({ level: state.volume }) }).catch(() => {});
    };
    wireScrubBar($('vol-bar'), (f) => setVol(f, true), (f) => setVol(f, true));
    wireScrubBar($('fs-vol-bar'), (f) => setVol(f, true), (f) => setVol(f, true));
    $('btn-mute').onclick = () => setVol(state.volume > 0.01 ? 0 : (state.prevVolume || 0.8), true);

    // Right Panel & iPad Full-Screen Player Triggers
    $('btn-np-panel').onclick = () => openRightPanel('np');
    $('btn-queue').onclick = () => {
      if (state.look === 'immersive' && state.player?.item) openFullScreen('queue');
      else openRightPanel('queue');
    };
    $('btn-lyrics').onclick = () => {
      if (state.look === 'immersive' && state.player?.item) openFullScreen('lyrics');
      else openRightPanel('lyrics');
    };
    $('rp-tab-np').onclick = () => openRightPanel('np');
    $('rp-tab-queue').onclick = () => openRightPanel('queue');
    $('rp-tab-lyrics').onclick = () => openRightPanel('lyrics');
    $('btn-close-rp').onclick = () => {
      state.rightPanelMode = null;
      $('right-panel').classList.add('hidden');
      syncBottomPanelButtons();
    };

    $('btn-open-fs-cover').onclick = () => openFullScreen('lyrics');
    $('np-title').onclick = () => openFullScreen('lyrics');
    $('btn-fullscreen').onclick = () => openFullScreen('lyrics');
    $('btn-fs-close').onclick = closeFullScreen;
    $('fs-btn-lyrics').onclick = () => {
      state.fsPanel = state.fsPanel === 'lyrics' ? 'none' : 'lyrics';
      syncFsPanel();
      if (state.fsPanel === 'lyrics') {
        if (state.player?.item?.uri && state.player.item.uri !== state.lyricsTrackUri) loadLyrics(state.player.item.uri);
        else renderFsLyrics();
      }
    };
    $('fs-btn-queue').onclick = () => {
      state.fsPanel = state.fsPanel === 'queue' ? 'none' : 'queue';
      syncFsPanel();
      if (state.fsPanel === 'queue') renderFsQueue();
    };

    // Off-Axis 3D Spatial Parallax + Webcam Eye/Face Tracker Controls
    const sp = window.LoboSpatialParallax;
    const renderSpatialStatus = () => {
      if (!sp) return;
      const st = sp.getState();
      if ($('toggle-spatial')) $('toggle-spatial').checked = st.enabled;
      if ($('toggle-face-track')) $('toggle-face-track').checked = st.faceTracking;
      if ($('range-depth')) $('range-depth').value = String(st.depthStrength);
      if ($('depth-val-label')) $('depth-val-label').textContent = `${st.depthStrength.toFixed(1)}×`;
      const badge = $('face-track-status');
      if (badge) {
        const map = {
          off: ['status_face_off', true],
          mouse: ['status_face_mouse', true],
          starting: ['status_face_starting', false],
          calibrating: ['status_face_calibrating', false],
          'locked-ipd': ['status_face_ipd', false],
          'locked-face': ['status_face_locked', false],
          'low-light': ['status_face_lowlight', true],
          denied: ['status_face_denied', true],
          unavailable: ['status_face_unavail', true],
        };
        const [key, muted] = map[st.status] || ['status_face_off', true];
        badge.textContent = t(key);
        badge.classList.toggle('muted', muted);
      }
    };
    if (sp) {
      sp.onStatus(() => renderSpatialStatus());
      $('toggle-spatial').onchange = (e) => {
        sp.setEnabled(!!e.target.checked);
        renderSpatialStatus();
      };
      $('toggle-face-track').onchange = async (e) => {
        await sp.setFaceTracking(!!e.target.checked);
        renderSpatialStatus();
      };
      $('range-depth').oninput = (e) => {
        sp.setDepthStrength(Number(e.target.value));
        renderSpatialStatus();
      };
      const doRecenter = () => {
        sp.recenter();
        renderSpatialStatus();
      };
      $('btn-recenter-3d').onclick = doRecenter;
      $('btn-fs-recenter').onclick = doRecenter;
      sp.init();
      renderSpatialStatus();
    }

    // Global Desktop Keyboard Shortcuts (Space = Play/Pause, Esc = Close overlays, Ctrl/Cmd+K = Search, Ctrl/Cmd+Shift+R = Re-Center 3D)
    window.addEventListener('keydown', (e) => {
      const tag = (e.target && e.target.tagName) || '';
      const typing = tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT';
      if (e.key === 'Escape') {
        closeFullScreen();
        togglePopover(true);
        $('modal-band-import').classList.add('hidden');
        return;
      }
      if ((e.metaKey || e.ctrlKey) && e.shiftKey && e.key.toLowerCase() === 'r') {
        e.preventDefault();
        window.LoboSpatialParallax?.recenter();
        return;
      }
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        const inp = state.look === 'immersive' ? $('ipad-search') : $('global-search');
        inp?.focus();
        inp?.select();
        return;
      }
      if (!typing && e.code === 'Space') {
        e.preventDefault();
        doPlayPause();
      }
    });

    // BandSync Toolbar + WAV Import Modal
    $('btn-band-reload').onclick = () => $('band-webview').reload();
    $('btn-band-ext').onclick = () => window.loboDesktop.openExternal('https://band.keroyokan.com');
    $('btn-band-import').onclick = () => $('modal-band-import').classList.remove('hidden');
    $('btn-imp-cancel').onclick = () => $('modal-band-import').classList.add('hidden');
    $('btn-pick-wav').onclick = async () => {
      const p = await window.loboDesktop.pickWavFile();
      if (p) {
        $('imp-wav-path').value = p;
        if (!$('imp-title').value) {
          const base = p.split(/[\\/]/).pop().replace(/\.wav$/i, '');
          $('imp-title').value = base;
        }
      }
    };
    $('btn-imp-submit').onclick = async () => {
      const wavPath = $('imp-wav-path').value.trim();
      if (!wavPath) return;
      $('modal-band-import').classList.add('hidden');
      const banner = $('band-import-status');
      banner.textContent = 'Separating 4 stems (Drums / Vocals / Bass / Other) + Click stem…';
      banner.classList.remove('hidden');
      try {
        const rec = await api('/api/band/import', {
          method: 'POST',
          body: JSON.stringify({
            wavPath,
            title: $('imp-title').value,
            artist: $('imp-artist').value,
            bpm: Number($('imp-bpm').value) || 120,
            meter: $('imp-meter').value || '4/4',
          }),
        });
        await refreshBandSongs();
        banner.textContent = `✓ "${rec.title}" added to BS-01 BANDSYNC TRACKS! Reloading…`;
        $('band-webview').reload();
        setTimeout(() => banner.classList.add('hidden'), 5000);
      } catch (err) {
        banner.textContent = `Import failed: ${err.message}`;
      }
    };

    $('band-webview').addEventListener('dom-ready', () => {
      $('band-webview').executeJavaScript(`
        try {
          if (!localStorage.getItem('bs01_theme_set_by_lobo')) {
            localStorage.setItem('bs01_theme_set_by_lobo', '1');
            localStorage.setItem('theme', 'stage');
          }
        } catch(_) {}
      `).catch(() => {});
    });
  }

  async function init() {
    config = await window.loboDesktop.getConfig();
    document.body.classList.add(`platform-${config.platform}`);
    $('version-badge').textContent = `v${config.version}`;
    applyLookAndI18n(false);
    updateVolumeVisuals(state.volume);
    wireControls();

    const health = await api('/api/health').catch(() => ({}));
    const status = await api('/api/status').catch(() => ({}));
    state.auth = status.auth || { state: 'disconnected', browserName: health.browser, hasPreviousSession: health.hasPreviousSession };
    if (status.player) {
      state.player = status.player;
      state.playerSyncTime = Date.now();
    }
    state.jam = status.jam || null;
    updateAuthUi();
    updateJamDot();
    updatePlayerUi();
    subscribeEvents();
    refreshBandSongs();
    if (state.auth?.state === 'ready') refreshLibrarySidebar();
    replaceRoute({ type: 'home' });

    if (health.hasPreviousSession && state.auth.state === 'disconnected') {
      triggerConnect(false);
    }

    api('/api/update').then((u) => {
      if (u && u.updateAvailable && u.releaseUrl) {
        const btn = $('btn-update');
        btn.textContent = `Update v${u.latestVersion}`;
        btn.classList.remove('hidden');
        btn.onclick = () => window.loboDesktop.openExternal(u.releaseUrl);
      }
    }).catch(() => {});
  }

  init();
})();

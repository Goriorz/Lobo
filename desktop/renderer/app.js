(() => {
  const I18N = {
    en: {
      nav_home: 'Home', nav_search: 'Search', nav_library: 'Library', nav_jam: 'Lobo Jam', nav_band: 'Band',
      sidebar_quick: 'Quick Access', liked_songs: 'Liked Songs', setting_logos: 'Artist & album logos',
      band_live_sub: 'Live from band.keroyokan.com · Auto-updates', band_import: '+ Import WAV (4-Stem)',
      band_local_list: 'Lobo Songs', lyrics: 'Lyrics', queue: 'Queue',
      connect_title: 'Welcome to Lobo Desktop',
      connect_desc: 'Sign in once with your Spotify account (via your installed Chrome/Edge with signed Widevine DRM) to unlock Home, Search, Official Artist Logos, Lyrics, and cross-device Lobo Jam.',
      btn_signin: 'Sign in with Spotify', btn_reconnect: 'Reconnect Saved Session',
      btn_open_band: 'Open Band Tab (No Login Needed)',
      search_placeholder: 'Search songs, artists, albums...',
      popular: 'Popular', releases: 'Popular Releases', related: 'Fans Also Like',
      play: 'Play', follow: 'Follow', following: 'Following',
      jam_title: 'Lobo Jam — Listen Together (Android ↔ PC)',
      jam_host_lan: 'Host LAN Wi-Fi Room', jam_host_online: 'Host Online Room', jam_join: 'Join Room',
    },
    id: {
      nav_home: 'Beranda', nav_search: 'Cari', nav_library: 'Koleksi', nav_jam: 'Lobo Jam', nav_band: 'Band',
      sidebar_quick: 'Akses Cepat', liked_songs: 'Lagu Disukai', setting_logos: 'Logo artis & album',
      band_live_sub: 'Live dari band.keroyokan.com · Selalu update', band_import: '+ Impor WAV (4-Stem)',
      band_local_list: 'Lagu Lobo', lyrics: 'Lirik', queue: 'Antrean',
      connect_title: 'Selamat Datang di Lobo Desktop',
      connect_desc: 'Login sekali dengan akun Spotify kamu (otomatis memakai Chrome/Edge Widevine DRM) untuk Home, Pencarian, Logo Artis Resmi, Lirik, dan Lobo Jam lintas HP ↔ PC.',
      btn_signin: 'Login Spotify', btn_reconnect: 'Sambungkan Sesi Tersimpan',
      btn_open_band: 'Buka Tab Band (Tanpa Login)',
      search_placeholder: 'Cari lagu, artis, album...',
      popular: 'Populer', releases: 'Rilisan Populer', related: 'Artis Terkait',
      play: 'Putar', follow: 'Ikuti', following: 'Mengikuti',
      jam_title: 'Lobo Jam — Dengar Bareng (Android ↔ PC)',
      jam_host_lan: 'Buat Room LAN Wi-Fi', jam_host_online: 'Buat Room Online', jam_join: 'Gabung Room',
    },
  };

  let config = { apiBase: '', version: '1.0.0-beta.7', platform: '' };
  let state = {
    look: localStorage.getItem('lobo.look') || 'immersive',
    crt: localStorage.getItem('lobo.crt') !== '0',
    shake: localStorage.getItem('lobo.shake') !== '0',
    lang: localStorage.getItem('lobo.lang') || 'id',
    logosEnabled: localStorage.getItem('lobo.logos') !== '0',
    discordRpc: localStorage.getItem('lobo.rpc') !== '0',
    tab: 'home',
    viewStack: [],
    auth: { state: 'disconnected' },
    player: null,
    jam: null,
    lyricsTrackUri: '',
    lyricsData: null,
    drawerMode: 'lyrics',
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

  function triggerBalatroShake() {
    if (state.look !== 'playful' || !state.shake) return;
    document.body.classList.remove('balatro-shaking');
    void document.body.offsetWidth;
    document.body.classList.add('balatro-shaking');
  }

  function applyThemeAndI18n() {
    document.documentElement.dataset.look = state.look;
    document.documentElement.dataset.crt = state.crt ? 'on' : 'off';
    const lookLabels = { immersive: 'Immersive', playful: 'Playful', classic: 'Classic' };
    $('btn-look').textContent = lookLabels[state.look] || 'Immersive';
    $('btn-lang').textContent = state.lang.toUpperCase();
    $('global-search').placeholder = t('search_placeholder');
    $('toggle-logos').checked = state.logosEnabled;
    if ($('toggle-crt')) $('toggle-crt').checked = state.crt;
    if ($('toggle-shake')) $('toggle-shake').checked = state.shake;
    document.querySelectorAll('[data-i18n]').forEach((el) => {
      const k = el.getAttribute('data-i18n');
      if (k === 'band_local_list') {
        el.textContent = `${t(k)} (${state.bandSongs.length})`;
      } else {
        el.textContent = t(k);
      }
    });
  }

  function setActiveNav(tab) {
    state.tab = tab;
    document.querySelectorAll('.nav-item').forEach((btn) => {
      btn.classList.toggle('active', btn.dataset.tab === tab);
    });
    const isBand = tab === 'band';
    $('band-view').classList.toggle('hidden', !isBand);
    $('content-view').classList.toggle('hidden', isBand);
  }

  const SVG_ICONS = {
    play: '<svg viewBox="0 0 24 24"><path fill="currentColor" d="M8 5.2v13.6L19.2 12 8 5.2Z"/></svg>',
    pause: '<svg viewBox="0 0 24 24"><path fill="currentColor" d="M6.5 5h4v14h-4V5Zm7 0h4v14h-4V5Z"/></svg>',
    repeat: '<svg viewBox="0 0 24 24"><path fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" d="m17 2 4 4-4 4M3 11v-1a4 4 0 0 1 4-4h14M7 22l-4-4 4-4M21 13v1a4 4 0 0 1-4 4H3"/></svg>',
    repeatOne: '<svg viewBox="0 0 24 24"><path fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" d="m17 2 4 4-4 4M3 11v-1a4 4 0 0 1 4-4h14M7 22l-4-4 4-4M21 13v1a4 4 0 0 1-4 4H3"/><text x="12" y="15" text-anchor="middle" fill="currentColor" font-size="8.5" font-weight="900" font-family="sans-serif">1</text></svg>',
  };

  function triggerPlayfulPageZoom() {
    if (state.look !== 'playful') return;
    const cv = $('content-view');
    if (!cv) return;
    cv.classList.remove('playful-zooming');
    void cv.offsetWidth;
    cv.classList.add('playful-zooming');
  }

  function pushRoute(route) {
    state.viewStack.push(route);
    $('btn-back').disabled = state.viewStack.length <= 1;
    renderCurrentRoute();
    triggerPlayfulPageZoom();
  }

  function replaceRoute(route) {
    state.viewStack = [route];
    $('btn-back').disabled = true;
    renderCurrentRoute();
    triggerPlayfulPageZoom();
  }

  function goBack() {
    if (state.viewStack.length > 1) {
      state.viewStack.pop();
      $('btn-back').disabled = state.viewStack.length <= 1;
      renderCurrentRoute();
      triggerPlayfulPageZoom();
    }
  }

  function logoUrl(slot, uri, name, artist = '') {
    const q = new URLSearchParams({ slot, uri: uri || '', name: name || '', artist: artist || '' });
    return `${config.apiBase}/api/logo?${q.toString()}`;
  }

  /** Attaches automatic official artist/album logo with seamless fallback to bold heading text. */
  function hydrateEntityLogo(container, slot, uri, name, artist = '') {
    if (!state.logosEnabled || !name) return;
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

  function updateAuthUi() {
    const a = state.auth || {};
    const pill = $('btn-auth-pill');
    const st = $('engine-status');
    if (a.state === 'ready') {
      pill.textContent = a.userName ? `● ${a.userName}` : '● Connected';
      pill.classList.add('accent');
      st.textContent = `Connected (${a.browserName || 'Browser'})`;
    } else if (a.state === 'launching' || a.state === 'connecting' || a.state === 'awaiting_login') {
      pill.textContent = a.state === 'awaiting_login' ? 'Waiting login…' : 'Connecting…';
      pill.classList.remove('accent');
      st.textContent = a.message || 'Starting playback engine…';
    } else {
      pill.textContent = t('btn_signin');
      pill.classList.remove('accent');
      st.textContent = a.browserName ? `Ready (${a.browserName})` : 'No Chrome/Edge found';
    }
  }

  function updatePlayerUi() {
    const p = state.player;
    const item = p && p.item;
    if (!item) {
      $('np-cover').classList.add('hidden');
      $('np-cover-placeholder').classList.remove('hidden');
      $('np-title').textContent = 'Not playing';
      $('np-artist').textContent = state.auth?.state === 'ready' ? 'Pick a song to play' : 'Connect Spotify to play';
      $('ambient-bg').classList.remove('has-art');
      if (window.loboDesktop?.updateDiscordRpc) {
        window.loboDesktop.updateDiscordRpc({ enabled: state.discordRpc, track: null }).catch(() => {});
      }
      return;
    }

    if (item.image) {
      $('np-cover').src = item.image;
      $('np-cover').classList.remove('hidden');
      $('np-cover-placeholder').classList.add('hidden');
      $('ambient-bg').style.backgroundImage = `url("${item.image}")`;
      $('ambient-bg').classList.add('has-art');
    }
    $('np-title').textContent = item.name;
    $('np-artist').textContent = item.artistText || '';
    $('np-artist').onclick = () => {
      const first = item.artists && item.artists[0];
      if (first && first.uri) {
        setActiveNav('home');
        pushRoute({ type: 'artist', uri: first.uri, name: first.name });
      }
    };

    $('btn-playpause').innerHTML = p.isPaused ? SVG_ICONS.play : SVG_ICONS.pause;
    $('btn-shuffle').classList.toggle('active', !!p.shuffle);
    $('btn-repeat').classList.toggle('active', p.repeat && p.repeat !== 'OFF');
    $('btn-repeat').innerHTML = p.repeat === 'TRACK' ? SVG_ICONS.repeatOne : SVG_ICONS.repeat;

    const dur = item.durationMs || 0;
    const pos = p.positionMs || 0;
    $('time-elapsed').textContent = fmtTime(pos);
    $('time-total').textContent = fmtTime(dur);
    if (dur > 0) {
      $('seek-slider').value = String(Math.round((pos / dur) * 1000));
    }

    if (window.loboDesktop?.updateDiscordRpc) {
      window.loboDesktop.updateDiscordRpc({
        enabled: state.discordRpc,
        track: {
          title: item.name || '',
          artist: item.artistText || '',
          album: item.albumName || '',
          coverUrl: item.image || '',
          playing: !p.isPaused,
          positionMs: pos,
          durationMs: dur,
        },
      }).catch(() => {});
    }

    // Refresh lyrics when track changes and lyrics drawer is open.
    if (!$('right-drawer').classList.contains('hidden')) {
      if (state.drawerMode === 'lyrics' && item.uri && item.uri !== state.lyricsTrackUri) {
        loadLyrics(item.uri);
      } else {
        renderDrawer();
      }
    }
  }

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

    view.innerHTML = `<div class="muted" style="padding:20px">Loading…</div>`;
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
    const statusLine = a.message ? `<p style="color:var(--accent);font-weight:600">${esc(a.message)}</p>` : '';
    view.innerHTML = `
      <div class="auth-hero">
        <h1>${esc(t('connect_title'))}</h1>
        <p>${esc(t('connect_desc'))}</p>
        ${statusLine}
        <div class="auth-btn-row">
          <button id="hero-signin" class="pill-btn accent">${esc(t('btn_signin'))}</button>
          ${a.hasPreviousSession ? `<button id="hero-reconnect" class="pill-btn">${esc(t('btn_reconnect'))}</button>` : ''}
          <button id="hero-band" class="pill-btn">${esc(t('btn_open_band'))}</button>
        </div>
        <div class="feature-chips">
          <span class="chip">Classic &amp; Immersive UI</span>
          <span class="chip">Official Artist &amp; Album Logos</span>
          <span class="chip">Lobo Jam (Android ↔ PC)</span>
          <span class="chip">Live BS-01 BANDSYNC</span>
        </div>
      </div>`;
    $('hero-signin').onclick = () => triggerConnect(true);
    if ($('hero-reconnect')) $('hero-reconnect').onclick = () => triggerConnect(false);
    $('hero-band').onclick = () => setActiveNav('band');
  }

  async function renderHomeView(view) {
    const data = await api('/api/home');
    view.innerHTML = `<div class="page-title">${esc(data.greeting || t('nav_home'))}</div>`;
    for (const shelf of (data.shelves || [])) {
      if (!shelf.items || !shelf.items.length) continue;
      const sec = document.createElement('div');
      sec.className = 'shelf';
      sec.innerHTML = `<div class="shelf-title">${esc(shelf.title)}</div><div class="card-grid"></div>`;
      const grid = sec.querySelector('.card-grid');
      for (const item of shelf.items) {
        grid.appendChild(createMediaCard(item.kind, item.uri, item.title, item.subtitle, item.image));
      }
      view.appendChild(sec);
    }
  }

  async function renderSearchView(view, query) {
    if (!query.trim()) {
      view.innerHTML = `<div class="page-title">${esc(t('nav_search'))}</div><p class="muted">${esc(t('search_placeholder'))}</p>`;
      return;
    }
    const data = await api(`/api/search?q=${encodeURIComponent(query)}`);
    view.innerHTML = `<div class="page-title">${esc(t('nav_search'))}: “${esc(query)}”</div>`;

    if (data.artists?.length) {
      const sec = document.createElement('div');
      sec.className = 'shelf';
      sec.innerHTML = `<div class="shelf-title">Artists</div><div class="card-grid"></div>`;
      const g = sec.querySelector('.card-grid');
      data.artists.slice(0, 8).forEach((a) => g.appendChild(createMediaCard('ARTIST', a.uri, a.name, a.verified ? 'Verified Artist' : 'Artist', a.image)));
      view.appendChild(sec);
    }
    if (data.tracks?.length) {
      const sec = document.createElement('div');
      sec.className = 'shelf';
      sec.innerHTML = `<div class="shelf-title">Songs</div>`;
      sec.appendChild(buildTrackList(data.tracks, null));
      view.appendChild(sec);
    }
    if (data.albums?.length) {
      const sec = document.createElement('div');
      sec.className = 'shelf';
      sec.innerHTML = `<div class="shelf-title">Albums</div><div class="card-grid"></div>`;
      const g = sec.querySelector('.card-grid');
      data.albums.slice(0, 8).forEach((al) => g.appendChild(createMediaCard('ALBUM', al.uri, al.name, al.artistText, al.image)));
      view.appendChild(sec);
    }
    if (data.playlists?.length) {
      const sec = document.createElement('div');
      sec.className = 'shelf';
      sec.innerHTML = `<div class="shelf-title">Playlists</div><div class="card-grid"></div>`;
      const g = sec.querySelector('.card-grid');
      data.playlists.slice(0, 8).forEach((pl) => g.appendChild(createMediaCard('PLAYLIST', pl.uri, pl.name, pl.owner, pl.image)));
      view.appendChild(sec);
    }
  }

  async function renderLibraryView(view) {
    const data = await api('/api/library');
    view.innerHTML = `<div class="page-title">${esc(t('nav_library'))}</div><div class="card-grid"></div>`;
    const grid = view.querySelector('.card-grid');
    for (const item of (data.items || [])) {
      if (item.kind === 'COLLECTION') continue;
      grid.appendChild(createMediaCard(item.kind, item.uri, item.name, item.subtitle, item.image));
    }
  }

  async function renderLikedView(view) {
    const data = await api('/api/liked');
    view.innerHTML = `
      <div class="entity-hero" style="background:linear-gradient(135deg,#312e81,#064e3b)">
        <div class="entity-hero-inner">
          <div class="hero-meta">
            <div class="entity-title-text">${esc(t('liked_songs'))}</div>
            <div class="hero-stats">${data.total || 0} songs</div>
          </div>
        </div>
      </div>`;
    view.appendChild(buildTrackList(data.tracks || [], null));
  }

  async function renderArtistView(view, uri, fallbackName) {
    const data = await api(`/api/artist?uri=${encodeURIComponent(uri)}`);
    const a = data.artist || { uri, name: fallbackName || 'Artist' };
    const listeners = a.monthlyListeners ? `${Number(a.monthlyListeners).toLocaleString()} monthly listeners` : '';

    view.innerHTML = `
      <div class="entity-hero artist-hero" style="background-image:url('${esc(data.headerImage || a.image || '')}')">
        <div class="entity-hero-inner">
          <div class="hero-meta">
            <div id="artist-logo-slot" class="logo-title-block">
              <div class="entity-title-text">${esc(a.name)}</div>
            </div>
            <div class="hero-stats">
              ${a.verified ? `<span class="verified-badge">✓ Verified Artist</span>` : ''}
              <span>${esc(listeners)}</span>
            </div>
            <div class="hero-actions">
              <button id="btn-artist-play" class="pill-btn accent">▶ ${esc(t('play'))}</button>
              <button id="btn-artist-follow" class="pill-btn">${data.following ? t('following') : t('follow')}</button>
            </div>
          </div>
        </div>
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
    };

    if (data.topTracks?.length) {
      const sec = document.createElement('div');
      sec.className = 'shelf';
      sec.innerHTML = `<div class="shelf-title">${esc(t('popular'))}</div>`;
      sec.appendChild(buildTrackList(data.topTracks, a.uri));
      view.appendChild(sec);
    }

    if (data.popularReleases?.length) {
      const sec = document.createElement('div');
      sec.className = 'shelf';
      sec.innerHTML = `<div class="shelf-title">${esc(t('releases'))}</div><div class="card-grid"></div>`;
      const g = sec.querySelector('.card-grid');
      data.popularReleases.forEach((al) => g.appendChild(createMediaCard('ALBUM', al.uri, al.name, `${al.releaseDate?.slice(0,4) || ''} · ${al.type || 'Album'}`, al.image)));
      view.appendChild(sec);
    }

    if (data.related?.length) {
      const sec = document.createElement('div');
      sec.className = 'shelf';
      sec.innerHTML = `<div class="shelf-title">${esc(t('related'))}</div><div class="card-grid"></div>`;
      const g = sec.querySelector('.card-grid');
      data.related.forEach((sim) => g.appendChild(createMediaCard('ARTIST', sim.uri, sim.name, 'Artist', sim.image)));
      view.appendChild(sec);
    }
  }

  async function renderAlbumView(view, uri, fallbackName) {
    const data = await api(`/api/album?uri=${encodeURIComponent(uri)}`);
    const al = data.album || { uri, name: fallbackName || 'Album' };
    view.innerHTML = `
      <div class="entity-hero" style="background-image:url('${esc(al.image || '')}')">
        <div class="entity-hero-inner">
          ${al.image ? `<img class="hero-cover" src="${esc(al.image)}" alt="" />` : ''}
          <div class="hero-meta">
            <div id="album-logo-slot" class="logo-title-block">
              <div class="entity-title-text">${esc(al.name)}</div>
            </div>
            <div class="hero-stats">
              <span id="album-artist-link" style="cursor:pointer;font-weight:700">${esc(al.artistText || '')}</span>
              <span>${esc(al.releaseDate?.slice(0,4) || '')} · ${al.trackCount || 0} tracks</span>
            </div>
            <div class="hero-actions">
              <button id="btn-album-play" class="pill-btn accent">▶ ${esc(t('play'))}</button>
            </div>
          </div>
        </div>
      </div>`;

    hydrateEntityLogo($('album-logo-slot'), 'album-logo', al.uri, al.name, al.artistText || '');
    $('btn-album-play').onclick = () => api('/api/player/play', { method: 'POST', body: JSON.stringify({ contextUri: al.uri }) }).catch(() => {});
    const firstArtist = al.artists && al.artists[0];
    if (firstArtist && firstArtist.uri) {
      $('album-artist-link').onclick = () => pushRoute({ type: 'artist', uri: firstArtist.uri, name: firstArtist.name });
    }
    view.appendChild(buildTrackList(data.tracks || [], al.uri));
  }

  async function renderPlaylistView(view, uri, fallbackName) {
    const data = await api(`/api/playlist?uri=${encodeURIComponent(uri)}`);
    const pl = data.playlist || { uri, name: fallbackName || 'Playlist' };
    view.innerHTML = `
      <div class="entity-hero" style="background-image:url('${esc(pl.image || '')}')">
        <div class="entity-hero-inner">
          ${pl.image ? `<img class="hero-cover" src="${esc(pl.image)}" alt="" />` : ''}
          <div class="hero-meta">
            <div class="entity-title-text">${esc(pl.name)}</div>
            <div class="hero-stats">${esc(pl.owner || '')} · ${pl.trackCount || 0} tracks</div>
            <div class="hero-actions">
              <button id="btn-pl-play" class="pill-btn accent">▶ ${esc(t('play'))}</button>
            </div>
          </div>
        </div>
      </div>`;
    $('btn-pl-play').onclick = () => api('/api/player/play', { method: 'POST', body: JSON.stringify({ contextUri: pl.uri }) }).catch(() => {});
    view.appendChild(buildTrackList(data.tracks || [], pl.uri));
  }

  function renderJamView(view) {
    const j = state.jam || { status: 'idle', displayName: 'Lobo PC' };
    const room = j.room;
    const isId = state.lang === 'id';
    if (room) {
      const membersHtml = (room.members || []).map((m) =>
        `<span class="member-pill">${m.isHost ? '★ ' : ''}${esc(m.name)} <span class="muted">(${esc(m.sourceLabel || 'Lobo')})</span></span>`
      ).join('');
      view.innerHTML = `
        <div class="page-title">${esc(room.roomName)} · <span style="color:var(--accent)">${esc(room.roomCode)}</span></div>
        <div class="panel-card">
          <h3>${isId ? 'Room Aktif · Undang Teman' : 'Room Active · Invite Friends'}</h3>
          <p class="muted" style="margin-bottom:10px">${isId ? 'Kirim link undangan di bawah ke WhatsApp / Discord — teman di HP Android atau PC tinggal klik Tempel & Gabung!' : 'Send the invite link below to friends on Lobo Android or PC — they just click Paste & Join!'}</p>
          ${j.inviteUri ? `<div class="code-box">${esc(j.inviteUri)}</div>` : (j.lanAddress ? `<div class="code-box">${esc(j.lanAddress)}</div>` : '')}
          <div style="margin:12px 0">${membersHtml}</div>
          <div class="inline-row">
            <button id="btn-copy-invite" class="pill-btn accent">${isId ? 'Salin Link Undangan' : 'Copy Invite Link'}</button>
            <button id="btn-jam-leave" class="pill-btn danger">${isId ? 'Akhiri / Keluar' : 'Leave Room'}</button>
          </div>
        </div>`;
      $('btn-copy-invite').onclick = () => {
        navigator.clipboard.writeText(j.inviteUri || j.lanAddress || room.roomCode);
        $('btn-copy-invite').textContent = isId ? '✓ Link Disalin!' : '✓ Copied!';
      };
      $('btn-jam-leave').onclick = async () => {
        state.jam = await api('/api/jam/leave', { method: 'POST' });
        renderJamView(view);
      };
      return;
    }

    view.innerHTML = `
      <div class="page-title">${esc(t('jam_title'))}</div>
      <p class="muted" style="margin:-10px 0 18px">${isId ? 'Dengar musik bareng teman di HP Android, Windows, atau Mac cukup 1 klik.' : 'Listen together with friends on Android, Windows, or Mac in 1 click.'}</p>
      ${j.error ? `<div class="band-banner" style="background:rgba(244,63,94,0.16);color:#fda4af;border-radius:10px;margin-bottom:16px">${esc(j.error)}</div>` : ''}
      <div class="jam-grid">
        <div class="panel-card">
          <h3>${isId ? 'Buat Room (1 Klik)' : 'Start Room (1 Click)'}</h3>
          <p class="muted" style="margin-bottom:14px">${isId ? 'Langsung buat room Wi-Fi tanpa perlu isi form ribet. Kirim link-nya ke teman!' : 'Instantly start a Wi-Fi Jam room with zero setup. Share the link with friends!'}</p>
          <button id="btn-host-lan" class="pill-btn accent" style="width:100%;padding:11px 16px;font-size:14px">▶ ${isId ? 'Buat Room Sekarang' : 'Start Room Now'}</button>
          <details style="margin-top:14px">
            <summary class="muted" style="cursor:pointer;font-weight:600">${isId ? 'Pengaturan tambahan (nama & izin)' : 'Extra options (name & permissions)'}</summary>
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
          <p class="muted" style="margin-bottom:14px">${isId ? 'Sudah salin link undangan dari teman? Klik Tempel & Gabung saja!' : 'Copied an invite link from a friend? Just click Paste & Join!'}</p>
          <div class="inline-row" style="margin-bottom:12px">
            <button id="btn-paste-join" class="pill-btn accent" style="flex:1;padding:10px">${isId ? 'Tempel & Gabung' : 'Paste & Join'}</button>
          </div>
          <div class="form-row"><label>${isId ? 'Atau tempel link / kode di sini' : 'Or paste link / code here'}</label><input id="jam-join-code" placeholder="${isId ? 'Tempel link undangan dari teman…' : 'Paste invite link or code…'}" /></div>
          <button id="btn-join-jam" class="pill-btn">${esc(t('jam_join'))}</button>
          <details style="margin-top:12px">
            <summary class="muted" style="cursor:pointer;font-weight:600">${isId ? 'Mode Online Relay (opsional)' : 'Online Relay URL (optional)'}</summary>
            <div class="form-row" style="margin-top:10px"><input id="jam-relay-url" placeholder="wss://your-relay.workers.dev" /></div>
          </details>
        </div>
      </div>
      <div class="panel-card" style="margin-top:18px;opacity:0.88">
        <div style="font-weight:700;font-size:13px;margin-bottom:6px">${isId ? 'Cara pakai (gampang banget):' : 'How it works:'}</div>
        <div class="muted">${isId ? '1. Satu orang klik Buat Room Sekarang &nbsp;·&nbsp; 2. Kirim link undangan ke teman &nbsp;·&nbsp; 3. Putar lagu apa saja — langsung sinkron bareng!' : '1. One person clicks Start Room Now &nbsp;·&nbsp; 2. Share invite link &nbsp;·&nbsp; 3. Play any song — synced automatically!'}</div>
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
      renderJamView(view);
    };
  }

  function createMediaCard(kind, uri, title, subtitle, image) {
    const el = document.createElement('div');
    el.className = `media-card ${kind === 'ARTIST' ? 'artist' : ''}`;
    el.innerHTML = `
      <img src="${esc(image || '')}" alt="" loading="lazy" />
      <div class="card-name">${esc(title)}</div>
      <div class="card-sub">${esc(subtitle || kind)}</div>`;
    el.onclick = () => {
      if (kind === 'ARTIST') pushRoute({ type: 'artist', uri, name: title });
      else if (kind === 'ALBUM') pushRoute({ type: 'album', uri, name: title });
      else if (kind === 'PLAYLIST') pushRoute({ type: 'playlist', uri, name: title });
      else if (kind === 'TRACK') api('/api/player/play', { method: 'POST', body: JSON.stringify({ trackUri: uri }) }).catch(() => {});
    };
    return el;
  }

  function buildTrackList(tracks, contextUri) {
    const wrap = document.createElement('div');
    wrap.className = 'track-list';
    tracks.forEach((tr, idx) => {
      const row = document.createElement('div');
      row.className = 'track-row';
      row.innerHTML = `
        <div class="track-num">${idx + 1}</div>
        <img class="track-thumb" src="${esc(tr.image || '')}" alt="" loading="lazy" />
        <div class="track-main">
          <div class="track-name">${esc(tr.name)}</div>
          <div class="track-artist"><span>${esc(tr.artistText || '')}</span></div>
        </div>
        <div class="track-album">${esc(tr.albumName || '')}</div>
        <div class="track-dur">${fmtTime(tr.durationMs)}</div>
        <div class="track-btns">
          <button class="mini-btn" title="Add to Queue">+Q</button>
        </div>`;
      row.onclick = (ev) => {
        if (ev.target.closest('.mini-btn')) return;
        api('/api/player/play', {
          method: 'POST',
          body: JSON.stringify({ contextUri: contextUri || tr.albumUri || tr.uri, trackUri: tr.uri }),
        }).catch(() => {});
      };
      row.querySelector('.track-artist span').onclick = (ev) => {
        ev.stopPropagation();
        const a = tr.artists && tr.artists[0];
        if (a && a.uri) pushRoute({ type: 'artist', uri: a.uri, name: a.name });
      };
      row.querySelector('.mini-btn').onclick = (ev) => {
        ev.stopPropagation();
        api('/api/player/queue/add', { method: 'POST', body: JSON.stringify({ uri: tr.uri }) }).catch(() => {});
      };
      wrap.appendChild(row);
    });
    return wrap;
  }

  async function loadLyrics(trackUri) {
    state.lyricsTrackUri = trackUri;
    state.lyricsData = null;
    renderDrawer();
    try {
      state.lyricsData = await api(`/api/lyrics?uri=${encodeURIComponent(trackUri)}`);
    } catch (_) {
      state.lyricsData = { available: false };
    }
    renderDrawer();
  }

  function renderDrawer() {
    const body = $('drawer-body');
    $('drawer-tab-lyrics').classList.toggle('active', state.drawerMode === 'lyrics');
    $('drawer-tab-queue').classList.toggle('active', state.drawerMode === 'queue');

    if (state.drawerMode === 'queue') {
      const q = state.player?.queue || [];
      if (!q.length) {
        body.innerHTML = `<div class="muted">Queue is empty.</div>`;
        return;
      }
      body.innerHTML = q.map((item) => `
        <div style="display:flex;gap:10px;align-items:center;padding:6px 0">
          <img src="${esc(item.image || '')}" style="width:36px;height:36px;border-radius:6px;object-fit:cover" />
          <div style="min-width:0">
            <div class="track-name" style="font-size:13px">${esc(item.name)}</div>
            <div class="track-artist">${esc(item.artistText || '')}</div>
          </div>
        </div>`).join('');
      return;
    }

    const l = state.lyricsData;
    if (!l) {
      body.innerHTML = `<div class="muted">Loading lyrics…</div>`;
      return;
    }
    if (!l.available || !l.lines?.length) {
      body.innerHTML = `<div class="muted">No lyrics available for this track.</div>`;
      return;
    }
    const pos = state.player?.positionMs || 0;
    let activeIdx = -1;
    if (l.synced) {
      for (let i = 0; i < l.lines.length; i++) {
        if (pos >= l.lines[i].startMs) activeIdx = i;
      }
    }
    body.innerHTML = l.lines.map((line, i) =>
      `<div class="lyric-line ${i === activeIdx ? 'active' : ''}">${esc(line.text || '♪')}</div>`
    ).join('');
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
      applyThemeAndI18n();
    } catch (_) {}
  }

  function subscribeEvents() {
    const es = new EventSource(`${config.apiBase}/api/events`);
    es.addEventListener('status', (ev) => {
      const data = JSON.parse(ev.data);
      const prevReady = state.auth?.state === 'ready';
      state.auth = data.auth || state.auth;
      state.player = data.player || state.player;
      state.jam = data.jam || state.jam;
      updateAuthUi();
      updatePlayerUi();
      if (!prevReady && state.auth?.state === 'ready' && state.tab !== 'band') {
        renderCurrentRoute();
      }
    });
    es.addEventListener('auth', (ev) => {
      const prev = state.auth?.state;
      state.auth = JSON.parse(ev.data);
      updateAuthUi();
      if (prev !== state.auth?.state && state.tab !== 'band') renderCurrentRoute();
    });
    es.addEventListener('player', (ev) => {
      state.player = JSON.parse(ev.data);
      updatePlayerUi();
    });
    es.addEventListener('jam', (ev) => {
      state.jam = JSON.parse(ev.data);
      const cur = state.viewStack[state.viewStack.length - 1];
      if (cur && cur.type === 'jam') renderJamView($('content-view'));
    });
  }

  function wireControls() {
    document.querySelectorAll('.nav-item').forEach((btn) => {
      btn.onclick = () => {
        const tab = btn.dataset.tab;
        setActiveNav(tab);
        if (tab === 'band') return;
        replaceRoute({ type: tab, query: tab === 'search' ? $('global-search').value : '' });
      };
    });

    $('btn-back').onclick = goBack;
    $('btn-liked-shortcut').onclick = () => {
      setActiveNav('library');
      pushRoute({ type: 'liked' });
    };

    $('btn-look').onclick = () => {
      const order = ['immersive', 'playful', 'classic'];
      state.look = order[(order.indexOf(state.look) + 1) % order.length];
      localStorage.setItem('lobo.look', state.look);
      applyThemeAndI18n();
      triggerBalatroShake();
    };
    if ($('toggle-crt')) {
      $('toggle-crt').onchange = (e) => {
        state.crt = !!e.target.checked;
        localStorage.setItem('lobo.crt', state.crt ? '1' : '0');
        applyThemeAndI18n();
        triggerBalatroShake();
      };
    }
    if ($('toggle-shake')) {
      $('toggle-shake').onchange = (e) => {
        state.shake = !!e.target.checked;
        localStorage.setItem('lobo.shake', state.shake ? '1' : '0');
        triggerBalatroShake();
      };
    }
    document.addEventListener('click', (e) => {
      if (state.look !== 'playful') return;
      const target = e.target.closest('button, .card, .track-row, .nav-item');
      if (target) {
        const rect = target.getBoundingClientRect();
        const ox = `${Math.round(((rect.left + rect.width / 2) / Math.max(window.innerWidth, 1)) * 100)}%`;
        const oy = `${Math.round(((rect.top + rect.height / 2) / Math.max(window.innerHeight, 1)) * 100)}%`;
        document.documentElement.style.setProperty('--ox', ox);
        document.documentElement.style.setProperty('--oy', oy);
        if (state.shake) triggerBalatroShake();
      }
    }, true);
    window.addEventListener('mousemove', (e) => {
      if (state.look !== 'playful' && state.look !== 'immersive') return;
      const px = ((e.clientX / Math.max(window.innerWidth, 1)) - 0.5) * 2;
      const py = ((e.clientY / Math.max(window.innerHeight, 1)) - 0.5) * 2;
      document.documentElement.style.setProperty('--px', px.toFixed(3));
      document.documentElement.style.setProperty('--py', py.toFixed(3));
    }, { passive: true });
    if ($('toggle-rpc')) {
      $('toggle-rpc').checked = state.discordRpc;
      $('toggle-rpc').onchange = (e) => {
        state.discordRpc = !!e.target.checked;
        localStorage.setItem('lobo.rpc', state.discordRpc ? '1' : '0');
        updatePlayerUi();
      };
    }
    $('btn-lang').onclick = () => {
      state.lang = state.lang === 'id' ? 'en' : 'id';
      localStorage.setItem('lobo.lang', state.lang);
      applyThemeAndI18n();
      updateAuthUi();
      if (state.tab !== 'band') renderCurrentRoute();
    };
    $('toggle-logos').onchange = (e) => {
      state.logosEnabled = !!e.target.checked;
      localStorage.setItem('lobo.logos', state.logosEnabled ? '1' : '0');
      if (state.tab !== 'band') renderCurrentRoute();
    };
    $('btn-auth-pill').onclick = () => triggerConnect(true);

    // Search debounce
    let searchTimer = null;
    $('global-search').addEventListener('input', (e) => {
      const q = e.target.value;
      clearTimeout(searchTimer);
      searchTimer = setTimeout(() => {
        setActiveNav('search');
        replaceRoute({ type: 'search', query: q });
      }, 320);
    });

    // Playback controls
    $('btn-playpause').onclick = () => {
      const paused = state.player?.isPaused;
      api(paused ? '/api/player/resume' : '/api/player/pause', { method: 'POST' }).catch(() => {});
    };
    $('btn-next').onclick = () => api('/api/player/next', { method: 'POST' }).catch(() => {});
    $('btn-prev').onclick = () => api('/api/player/previous', { method: 'POST' }).catch(() => {});
    $('btn-shuffle').onclick = () => api('/api/player/shuffle', { method: 'POST', body: JSON.stringify({ on: !state.player?.shuffle }) }).catch(() => {});
    $('btn-repeat').onclick = () => {
      const cur = state.player?.repeat || 'OFF';
      const next = cur === 'OFF' ? 'CONTEXT' : cur === 'CONTEXT' ? 'TRACK' : 'OFF';
      api('/api/player/repeat', { method: 'POST', body: JSON.stringify({ mode: next }) }).catch(() => {});
    };
    $('seek-slider').onchange = (e) => {
      const dur = state.player?.item?.durationMs || 0;
      if (dur > 0) {
        const ms = Math.round((Number(e.target.value) / 1000) * dur);
        api('/api/player/seek', { method: 'POST', body: JSON.stringify({ positionMs: ms }) }).catch(() => {});
      }
    };
    $('volume-slider').oninput = (e) => {
      const level = Number(e.target.value) / 100;
      api('/api/player/volume', { method: 'POST', body: JSON.stringify({ level }) }).catch(() => {});
    };

    // Drawer controls
    const openDrawer = (mode) => {
      const drawer = $('right-drawer');
      if (!drawer.classList.contains('hidden') && state.drawerMode === mode) {
        drawer.classList.add('hidden');
        return;
      }
      state.drawerMode = mode;
      drawer.classList.remove('hidden');
      if (mode === 'lyrics' && state.player?.item?.uri) loadLyrics(state.player.item.uri);
      else renderDrawer();
    };
    $('btn-lyrics').onclick = () => openDrawer('lyrics');
    $('btn-queue').onclick = () => openDrawer('queue');
    $('drawer-tab-lyrics').onclick = () => openDrawer('lyrics');
    $('drawer-tab-queue').onclick = () => openDrawer('queue');
    $('btn-close-drawer').onclick = () => $('right-drawer').classList.add('hidden');

    // BandSync toolbar + WAV import modal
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

    // Default BS-01 BANDSYNC to dark STAGE theme on first load.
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
    applyThemeAndI18n();
    wireControls();

    const health = await api('/api/health').catch(() => ({}));
    const status = await api('/api/status').catch(() => ({}));
    state.auth = status.auth || { state: 'disconnected', browserName: health.browser, hasPreviousSession: health.hasPreviousSession };
    state.player = status.player || null;
    state.jam = status.jam || null;
    updateAuthUi();
    updatePlayerUi();
    subscribeEvents();
    refreshBandSongs();
    replaceRoute({ type: 'home' });

    // Auto-reconnect previously saved Spotify browser session silently on launch.
    if (health.hasPreviousSession && state.auth.state === 'disconnected') {
      triggerConnect(false);
    }

    // Check for newer Lobo Desktop releases on GitHub.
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

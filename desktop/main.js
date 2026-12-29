const { app, BrowserWindow, ipcMain, dialog, shell, session, globalShortcut } = require('electron');
const path = require('path');
const fs = require('fs');
const { spawn } = require('child_process');
const { DiscordIpcClient } = require('./discord-rpc');

// Enable Chromium's hardware-accelerated Shape Detection (FaceDetector) for webcam eye/IPD tracking on PC & Mac
app.commandLine.appendSwitch('enable-experimental-web-platform-features');

let mainWindow = null;
let backendProcess = null;
let backendPort = null;
const discordRpc = new DiscordIpcClient();

function resolveRuntimePaths() {
  const isPackaged = app.isPackaged;
  const runtimeDir = isPackaged
    ? path.join(process.resourcesPath, 'runtime')
    : path.join(__dirname, 'runtime');

  const jarCandidates = [
    path.join(runtimeDir, 'lobo-desktop-server.jar'),
    path.join(__dirname, '..', 'base', 'desktop-server', 'build', 'libs', 'lobo-desktop-server.jar'),
  ];
  const jarPath = jarCandidates.find((p) => fs.existsSync(p)) || jarCandidates[0];

  const javaBinName = process.platform === 'win32' ? 'java.exe' : 'java';
  const bundledJava = path.join(runtimeDir, 'jre', 'bin', javaBinName);
  const javaPath = fs.existsSync(bundledJava) ? bundledJava : 'java';

  return { jarPath, javaPath };
}

function startBackend() {
  return new Promise((resolve, reject) => {
    const { jarPath, javaPath } = resolveRuntimePaths();
    if (!fs.existsSync(jarPath)) {
      reject(new Error(`Lobo desktop server JAR not found at ${jarPath}`));
      return;
    }

    const dataDir = path.join(app.getPath('userData'), 'lobo-data');
    fs.mkdirSync(dataDir, { recursive: true });

    const args = [
      '-Xmx512m',
      '-Djava.awt.headless=true',
      '-jar',
      jarPath,
      '--port',
      '0',
      '--data-dir',
      dataDir,
      '--version',
      app.getVersion(),
    ];

    const child = spawn(javaPath, args, {
      stdio: ['ignore', 'pipe', 'pipe'],
      windowsHide: true,
    });
    backendProcess = child;

    let resolved = false;
    let stderrBuf = '';
    const timer = setTimeout(() => {
      if (!resolved) {
        resolved = true;
        reject(new Error(`Lobo backend timed out starting.\n${stderrBuf}`));
      }
    }, 20000);

    let stdoutBuf = '';
    child.stdout.on('data', (chunk) => {
      stdoutBuf += chunk.toString('utf8');
      const lines = stdoutBuf.split(/\r?\n/);
      stdoutBuf = lines.pop() || '';
      for (const line of lines) {
        const m = line.match(/LOBO_DESKTOP_READY\s+port=(\d+)/);
        if (m && !resolved) {
          resolved = true;
          clearTimeout(timer);
          backendPort = Number(m[1]);
          resolve(backendPort);
        }
      }
    });

    child.stderr.on('data', (chunk) => {
      stderrBuf += chunk.toString('utf8');
      if (stderrBuf.length > 4000) stderrBuf = stderrBuf.slice(-4000);
    });

    child.on('exit', (code) => {
      if (!resolved) {
        resolved = true;
        clearTimeout(timer);
        reject(new Error(`Lobo backend exited early (${code}).\n${stderrBuf}`));
      }
    });
  });
}

function stopBackend() {
  if (backendProcess && !backendProcess.killed) {
    try {
      backendProcess.kill();
    } catch (_) {}
    backendProcess = null;
  }
}

/**
 * Bridges live https://band.keroyokan.com (BS-01 BANDSYNC) inside the Band webview to our local
 * Lobo backend so imported/4-stem-separated Lobo songs show up seamlessly in BS-01 BANDSYNC's
 * TRACKS bank while keeping every upstream web update live!
 */
function installBandSyncBridge(port) {
  const bandSession = session.fromPartition('persist:bandsync');
  bandSession.webRequest.onBeforeRequest(
    { urls: ['https://band.keroyokan.com/api/songs*'] },
    (details, callback) => {
      try {
        const u = new URL(details.url);
        const p = u.pathname;
        if (p === '/api/songs' || p === '/api/songs/') {
          callback({ redirectURL: `http://127.0.0.1:${port}/api/band/keroyokan/songs` });
          return;
        }
        const manifestMatch = p.match(/^\/api\/songs\/(lobo-[^/]+)\/manifest\/?$/);
        if (manifestMatch) {
          callback({ redirectURL: `http://127.0.0.1:${port}/api/band/keroyokan/manifest/${manifestMatch[1]}` });
          return;
        }
        const chunkMatch = p.match(/^\/api\/songs\/(lobo-[^/]+)\/chunk\/[^/]+\/([^/]+)\/(\d+)/);
        if (chunkMatch) {
          const [, slug, stemId, idx] = chunkMatch;
          callback({ redirectURL: `http://127.0.0.1:${port}/api/band/keroyokan/chunk/${slug}/${stemId}/${idx}` });
          return;
        }
      } catch (_) {}
      callback({});
    },
  );
}

function registerMediaKeys(port) {
  const trigger = (endpoint) => {
    fetch(`http://127.0.0.1:${port}${endpoint}`, { method: 'POST' }).catch(() => {});
  };
  try {
    globalShortcut.register('MediaPlayPause', async () => {
      try {
        const res = await fetch(`http://127.0.0.1:${port}/api/status`);
        const st = await res.json();
        if (st?.player?.isPaused) trigger('/api/player/resume');
        else trigger('/api/player/pause');
      } catch (_) {}
    });
    globalShortcut.register('MediaNextTrack', () => trigger('/api/player/next'));
    globalShortcut.register('MediaPreviousTrack', () => trigger('/api/player/previous'));
  } catch (_) {}
}

function createWindow() {
  const isMac = process.platform === 'darwin';
  const iconPath = path.join(__dirname, 'build-resources', isMac ? 'icon.png' : 'icon.ico');

  mainWindow = new BrowserWindow({
    width: 1360,
    height: 860,
    minWidth: 960,
    minHeight: 640,
    backgroundColor: '#000000',
    icon: fs.existsSync(iconPath) ? iconPath : undefined,
    titleBarStyle: isMac ? 'hiddenInset' : 'hidden',
    ...(isMac
      ? {
          trafficLightPosition: { x: 18, y: 19 },
          vibrancy: 'under-window',
          visualEffectState: 'active',
        }
      : {
          titleBarOverlay: {
            color: '#000000',
            symbolColor: '#d4d4d8',
            height: 48,
          },
        }),
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      webviewTag: true,
    },
  });

  mainWindow.loadFile(path.join(__dirname, 'renderer', 'index.html'));
  mainWindow.on('closed', () => {
    mainWindow = null;
  });
}

ipcMain.handle('lobo:set-window-look', (_ev, look) => {
  if (!mainWindow || mainWindow.isDestroyed()) return;
  if (process.platform === 'win32' && typeof mainWindow.setTitleBarOverlay === 'function') {
    const isImmersive = look === 'immersive';
    try {
      mainWindow.setTitleBarOverlay({
        color: isImmersive ? '#0b0b0e' : '#000000',
        symbolColor: isImmersive ? '#e5e5ea' : '#b3b3b3',
        height: isImmersive ? 44 : 52,
      });
    } catch (_) {}
  }
});

ipcMain.handle('lobo:config', () => ({
  apiBase: `http://127.0.0.1:${backendPort}`,
  version: app.getVersion(),
  platform: process.platform,
}));

ipcMain.handle('lobo:pick-wav', async () => {
  const res = await dialog.showOpenDialog(mainWindow, {
    title: 'Select 16-bit PCM WAV track for Lobo Band',
    properties: ['openFile'],
    filters: [{ name: 'WAV Audio', extensions: ['wav'] }],
  });
  if (res.canceled || !res.filePaths.length) return null;
  return res.filePaths[0];
});

ipcMain.handle('lobo:open-external', (_ev, url) => {
  if (typeof url === 'string' && /^https?:\/\//i.test(url)) {
    shell.openExternal(url);
  }
});

ipcMain.handle('lobo:discord-rpc', (_ev, payload) => {
  if (!payload || typeof payload !== 'object') return;
  if (typeof payload.enabled === 'boolean') {
    discordRpc.setEnabled(payload.enabled);
  }
  if ('track' in payload) {
    discordRpc.update(payload.track);
  }
});

app.whenReady().then(async () => {
  try {
    // Allow webcam access solely when the user explicitly toggles 3D Eye & Face Tracker on Desktop
    session.defaultSession.setPermissionCheckHandler((_wc, permission) => permission === 'media');
    session.defaultSession.setPermissionRequestHandler((_wc, permission, callback) => {
      callback(permission === 'media');
    });

    const port = await startBackend();
    installBandSyncBridge(port);
    registerMediaKeys(port);
    createWindow();
  } catch (err) {
    dialog.showErrorBox('Lobo Desktop failed to start', String(err.message || err));
    app.quit();
  }

  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) createWindow();
  });
});

app.on('will-quit', () => {
  discordRpc.disconnect();
  globalShortcut.unregisterAll();
  stopBackend();
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') {
    stopBackend();
    app.quit();
  }
});

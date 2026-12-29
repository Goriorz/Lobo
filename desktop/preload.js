const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('loboDesktop', {
  getConfig: () => ipcRenderer.invoke('lobo:config'),
  pickWavFile: () => ipcRenderer.invoke('lobo:pick-wav'),
  openExternal: (url) => ipcRenderer.invoke('lobo:open-external', url),
  updateDiscordRpc: (payload) => ipcRenderer.invoke('lobo:discord-rpc', payload),
  setWindowLook: (look) => ipcRenderer.invoke('lobo:set-window-look', look),
  platform: process.platform,
});

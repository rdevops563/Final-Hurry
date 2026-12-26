const { contextBridge, ipcRenderer } = require('electron');
contextBridge.exposeInMainWorld('hurryDesktop', {
  openUrl: (url) => ipcRenderer.invoke('hurry:open-url', url),
  openApp: (name) => ipcRenderer.invoke('hurry:open-app', name),
  executeApprovedAction: (action) => ipcRenderer.invoke('hurry:execute-approved-action', action),
  captureScreen: () => ipcRenderer.invoke('hurry:capture-screen'),
  systemInfo: () => ipcRenderer.invoke('hurry:system-info'),
  platform: process.platform
});

'use strict';

const { contextBridge, ipcRenderer } = require('electron');

function subscribe(channel, handler) {
  const listener = (_event, payload) => handler(payload);
  ipcRenderer.on(channel, listener);
  return () => ipcRenderer.removeListener(channel, listener);
}

contextBridge.exposeInMainWorld('turbo', {
  init: () => ipcRenderer.invoke('app:init'),
  updateSettings: (patch) => ipcRenderer.invoke('settings:update', patch),
  pickDownloadFolder: () => ipcRenderer.invoke('settings:pick-folder'),

  addSpeedDial: (payload) => ipcRenderer.invoke('speeddial:add', payload),
  updateSpeedDial: (payload) => ipcRenderer.invoke('speeddial:update', payload),
  deleteSpeedDial: (id) => ipcRenderer.invoke('speeddial:delete', id),
  resetSpeedDial: () => ipcRenderer.invoke('speeddial:reset'),

  toggleBookmark: (payload) => ipcRenderer.invoke('bookmark:toggle', payload),
  deleteBookmark: (id) => ipcRenderer.invoke('bookmark:delete', id),

  recordHistory: (payload) => ipcRenderer.invoke('history:record', payload),
  clearHistory: () => ipcRenderer.invoke('history:clear'),
  recordSearch: (query) => ipcRenderer.invoke('search:record', query),
  clearSearchHistory: () => ipcRenderer.invoke('search:clear'),
  saveTabs: (payload) => ipcRenderer.invoke('tabs:save', payload),

  googleSuggest: (query) => ipcRenderer.invoke('suggest:google', query),
  fetchNews: (language, force = false) => ipcRenderer.invoke('news:fetch', { language, force }),
  normalizeDomain: (raw) => ipcRenderer.invoke('domain:normalize', raw),

  listDownloads: () => ipcRenderer.invoke('downloads:list'),
  probeUrl: (payload) => ipcRenderer.invoke('downloads:probe', payload),
  addDownload: (payload) => ipcRenderer.invoke('downloads:add', payload),
  pauseDownload: (id) => ipcRenderer.invoke('downloads:pause', id),
  resumeDownload: (id) => ipcRenderer.invoke('downloads:resume', id),
  pauseAllDownloads: () => ipcRenderer.invoke('downloads:pause-all'),
  resumeAllDownloads: () => ipcRenderer.invoke('downloads:resume-all'),
  deleteDownload: (id, deleteFile) => ipcRenderer.invoke('downloads:delete', { id, deleteFile }),
  clearCompletedDownloads: (deleteFiles) => ipcRenderer.invoke('downloads:clear-completed', { deleteFiles }),
  changeDownloadLink: (payload) => ipcRenderer.invoke('downloads:change-link', payload),
  openFile: (filePath, confirmed = false) => ipcRenderer.invoke('downloads:open-file', { filePath, confirmed }),
  showInFolder: (filePath) => ipcRenderer.invoke('downloads:show-in-folder', filePath),

  onDownloadsUpdate: (cb) => subscribe('downloads:update', cb),
  onDownloadCompleted: (cb) => subscribe('downloads:completed', cb),
  onDownloadExpired: (cb) => subscribe('downloads:expired', cb),
  onDownloadIntercepted: (cb) => subscribe('download:intercepted', cb),
  onAdsBlocked: (cb) => subscribe('ads:blocked', cb),
  onOpenUrlInNewTab: (cb) => subscribe('tab:open-url', cb),
});

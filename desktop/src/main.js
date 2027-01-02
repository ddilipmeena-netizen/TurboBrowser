'use strict';

const path = require('node:path');
const fs = require('node:fs');
const { app, BrowserWindow, ipcMain, session, dialog, shell, Menu } = require('electron');
const { JsonStore } = require('./store');
const { DownloadManager, probeUrl, DEFAULT_UA } = require('./download-engine');
const { shouldBlockRequest, shouldBlockPopup, normalizeDomain } = require('./adblocker');
const { fetchLatestNews, fetchGoogleSuggestions } = require('./news-suggest');
const { guessFileName, chooseBestFileName, resolveGoogleDriveDownloadUrl } = require('./url-utils');
const {
  isAllowedHttpUrl,
  isExecutableFileName,
  isSafeOpenPath,
  isAllowedPermission,
  sanitizeGuestWebPreferences,
} = require('./security');

let mainWindow = null;
let store = null;
let downloadManager = null;
let adsBlockedCount = 0;
const hookedSessions = new WeakSet();

function sendToRenderer(channel, payload) {
  if (mainWindow && !mainWindow.isDestroyed()) {
    mainWindow.webContents.send(channel, payload);
  }
}

function attachSessionHooks(ses) {
  if (!ses || hookedSessions.has(ses)) return;
  hookedSessions.add(ses);

  ses.setUserAgent(DEFAULT_UA);

  ses.setPermissionRequestHandler((_webContents, permission, callback) => {
    callback(isAllowedPermission(permission));
  });
  ses.setPermissionCheckHandler((_webContents, permission) => {
    return isAllowedPermission(permission);
  });

  ses.webRequest.onBeforeRequest({ urls: ['http://*/*', 'https://*/*'] }, (details, callback) => {
    const settings = store.getState().settings;
    if (
      settings.adBlockEnabled &&
      shouldBlockRequest(details.url, details.referrer, {
        enabled: settings.adBlockEnabled,
        customDomains: settings.customBlockedDomains || [],
      })
    ) {
      adsBlockedCount += 1;
      sendToRenderer('ads:blocked', adsBlockedCount);
      callback({ cancel: true });
      return;
    }
    callback({ cancel: false });
  });

  ses.on('will-download', (event, item, webContents) => {
    const downloadUrl = item.getURL();
    const fileName = item.getFilename();
    const totalBytes = item.getTotalBytes();
    const pageUrl = webContents ? webContents.getURL() : '';
    const mimeType = item.getMimeType();

    // Hand off to TurboBrowser's 1-32 connection download manager (http/https only)
    if (!isAllowedHttpUrl(downloadUrl)) {
      return;
    }
    event.preventDefault();
    item.cancel();

    ses.cookies
      .get({ url: downloadUrl })
      .then((cookieList) => {
        const cookies = cookieList.map((c) => `${c.name}=${c.value}`).join('; ');
        const resolvedUrl = resolveGoogleDriveDownloadUrl(downloadUrl);
        const bestName = chooseBestFileName(fileName, guessFileName(resolvedUrl, null, mimeType), mimeType);
        sendToRenderer('download:intercepted', {
          url: resolvedUrl,
          fileName: bestName,
          totalBytes: totalBytes > 0 ? totalBytes : -1,
          mimeType,
          pageUrl,
          referer: pageUrl,
          cookies,
        });
      })
      .catch(() => {
        const resolvedUrl = resolveGoogleDriveDownloadUrl(downloadUrl);
        sendToRenderer('download:intercepted', {
          url: resolvedUrl,
          fileName: guessFileName(resolvedUrl, null, mimeType),
          totalBytes: totalBytes > 0 ? totalBytes : -1,
          mimeType,
          pageUrl,
          referer: pageUrl,
          cookies: '',
        });
      });
  });
}

function createWindow() {
  const iconPath = path.join(__dirname, '..', 'build', 'icon.png');
  const indexHtmlPath = path.join(__dirname, 'renderer', 'index.html');
  mainWindow = new BrowserWindow({
    width: 1280,
    height: 820,
    minWidth: 860,
    minHeight: 580,
    title: 'TurboBrowser',
    icon: fs.existsSync(iconPath) ? iconPath : undefined,
    backgroundColor: '#0F172A',
    autoHideMenuBar: true,
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      webviewTag: true,
      sandbox: true,
      webSecurity: true,
      allowRunningInsecureContent: false,
    },
  });

  Menu.setApplicationMenu(null);

  // Prevent the shell UI window itself from ever navigating to external/untrusted pages
  mainWindow.webContents.on('will-navigate', (event, targetUrl) => {
    if (!targetUrl.startsWith('file://') || !targetUrl.includes('renderer/index.html')) {
      event.preventDefault();
      if (isAllowedHttpUrl(targetUrl)) {
        sendToRenderer('tab:open-url', { url: targetUrl, fromSource: '' });
      }
    }
  });

  mainWindow.webContents.setWindowOpenHandler(({ url }) => {
    if (isAllowedHttpUrl(url)) {
      sendToRenderer('tab:open-url', { url, fromSource: '' });
    }
    return { action: 'deny' };
  });

  // Harden every guest <webview> before attachment (blocks untrusted preload injection)
  mainWindow.webContents.on('will-attach-webview', (event, webPreferences, params) => {
    sanitizeGuestWebPreferences(webPreferences);
    if (params.src && params.src !== 'about:blank' && !isAllowedHttpUrl(params.src)) {
      event.preventDefault();
    }
  });

  mainWindow.webContents.on('did-attach-webview', (_evt, webContents) => {
    attachSessionHooks(webContents.session);
    webContents.setUserAgent(DEFAULT_UA);

    webContents.setWindowOpenHandler(({ url }) => {
      const sourceUrl = webContents.getURL();
      const settings = store.getState().settings;
      if (!isAllowedHttpUrl(url)) {
        return { action: 'deny' };
      }
      if (shouldBlockPopup(url, sourceUrl, settings.redirectGuardEnabled)) {
        adsBlockedCount += 1;
        sendToRenderer('ads:blocked', adsBlockedCount);
        return { action: 'deny' };
      }
      sendToRenderer('tab:open-url', { url, fromSource: sourceUrl });
      return { action: 'deny' };
    });
  });

  mainWindow.loadFile(indexHtmlPath);

  mainWindow.on('closed', () => {
    mainWindow = null;
  });
}

function registerIpc() {
  ipcMain.handle('app:init', () => ({
    ...store.getState(),
    downloads: downloadManager.list(),
    adsBlockedCount,
    version: app.getVersion(),
    platform: process.platform,
  }));

  ipcMain.handle('settings:update', (_e, patch) => {
    const updated = store.updateSettings(patch);
    return updated;
  });

  ipcMain.handle('settings:pick-folder', async () => {
    if (!mainWindow) return null;
    const res = await dialog.showOpenDialog(mainWindow, {
      title: 'Choose Download Folder',
      properties: ['openDirectory', 'createDirectory'],
      defaultPath: store.getState().settings.downloadFolder,
    });
    if (res.canceled || !res.filePaths[0]) return null;
    store.updateSettings({ downloadFolder: res.filePaths[0] });
    return res.filePaths[0];
  });

  ipcMain.handle('speeddial:add', (_e, { title, url, color }) => {
    if (!isAllowedHttpUrl(url)) throw new Error('Only http/https URLs allowed');
    return store.addSpeedDial(title, url, color);
  });
  ipcMain.handle('speeddial:update', (_e, { id, title, url, color }) => {
    if (!isAllowedHttpUrl(url)) throw new Error('Only http/https URLs allowed');
    return store.updateSpeedDial(id, title, url, color);
  });
  ipcMain.handle('speeddial:delete', (_e, id) => store.deleteSpeedDial(id));
  ipcMain.handle('speeddial:reset', () => store.resetSpeedDial());

  ipcMain.handle('bookmark:toggle', (_e, { title, url }) => {
    if (!isAllowedHttpUrl(url)) return store.getState().bookmarks;
    return store.toggleBookmark(title, url);
  });
  ipcMain.handle('bookmark:delete', (_e, id) => store.deleteBookmark(id));

  ipcMain.handle('history:record', (_e, { title, url }) => {
    store.recordHistory(title, url);
    return store.getState().history;
  });
  ipcMain.handle('history:clear', () => {
    store.clearHistory();
    return [];
  });
  ipcMain.handle('search:record', (_e, query) => {
    store.recordSearch(query);
    return store.getState().searchHistory;
  });
  ipcMain.handle('search:clear', () => {
    store.clearSearchHistory();
    return [];
  });
  ipcMain.handle('tabs:save', (_e, { tabs, activeTabId }) => {
    store.saveTabs(tabs, activeTabId);
    return true;
  });

  ipcMain.handle('suggest:google', (_e, query) => fetchGoogleSuggestions(query));
  ipcMain.handle('news:fetch', (_e, { language, force }) => fetchLatestNews(language, force));

  ipcMain.handle('domain:normalize', (_e, raw) => normalizeDomain(raw));

  // Download manager IPC
  ipcMain.handle('downloads:list', () => downloadManager.list());
  ipcMain.handle('downloads:probe', async (_e, { url, referer, cookies }) => {
    if (!isAllowedHttpUrl(url)) return { error: 'Only http/https URLs allowed' };
    try {
      return await probeUrl(url, { referer, cookies, userAgent: DEFAULT_UA });
    } catch (err) {
      return { error: err.message };
    }
  });
  ipcMain.handle('downloads:add', (_e, payload) => {
    if (!payload || !isAllowedHttpUrl(payload.url)) {
      throw new Error('Only http/https URLs allowed');
    }
    return downloadManager.addDownload(payload);
  });
  ipcMain.handle('downloads:pause', (_e, id) => downloadManager.pause(id));
  ipcMain.handle('downloads:resume', (_e, id) => downloadManager.resume(id));
  ipcMain.handle('downloads:pause-all', () => downloadManager.pauseAll());
  ipcMain.handle('downloads:resume-all', () => downloadManager.resumeAll());
  ipcMain.handle('downloads:delete', (_e, { id, deleteFile }) => downloadManager.delete(id, deleteFile));
  ipcMain.handle('downloads:clear-completed', (_e, { deleteFiles }) =>
    downloadManager.clearCompleted(deleteFiles)
  );
  ipcMain.handle('downloads:change-link', (_e, { id, newUrl, referer, cookies, restartFromZero }) => {
    if (!isAllowedHttpUrl(newUrl)) throw new Error('Only http/https URLs allowed');
    return downloadManager.validateAndReplaceLink(id, newUrl, { referer, cookies, restartFromZero });
  });
  ipcMain.handle('downloads:open-file', async (_e, payload) => {
    const filePath = typeof payload === 'string' ? payload : payload?.filePath;
    const confirmed = typeof payload === 'object' && Boolean(payload?.confirmed);
    const allowedPaths = downloadManager.list().map((t) => t.filePath).filter(Boolean);
    const downloadDir = store.getState().settings.downloadFolder;
    if (!isSafeOpenPath(filePath, allowedPaths, downloadDir)) {
      return { error: 'Blocked unsafe file path outside downloads' };
    }
    if (!fs.existsSync(filePath)) {
      return { error: 'File not found on disk' };
    }
    if (isExecutableFileName(filePath) && !confirmed) {
      return { needsConfirm: true, fileName: path.basename(filePath) };
    }
    const err = await shell.openPath(filePath);
    return err ? { error: err } : { ok: true };
  });
  ipcMain.handle('downloads:show-in-folder', (_e, filePath) => {
    const allowedPaths = downloadManager.list().map((t) => t.filePath).filter(Boolean);
    const downloadDir = store.getState().settings.downloadFolder;
    if (filePath && isSafeOpenPath(filePath, allowedPaths, downloadDir) && fs.existsSync(filePath)) {
      shell.showItemInFolder(filePath);
    } else {
      shell.openPath(downloadDir);
    }
    return true;
  });
}

app.whenReady().then(() => {
  const userDataDir = app.getPath('userData');
  const defaultDownloads = path.join(app.getPath('downloads'), 'TurboBrowser');
  store = new JsonStore(path.join(userDataDir, 'turbo-state.json'), defaultDownloads);

  downloadManager = new DownloadManager({
    persistPath: path.join(userDataDir, 'turbo-downloads.json'),
    getDownloadDir: () => store.getState().settings.downloadFolder || defaultDownloads,
    getSettings: () => store.getState().settings,
  });

  downloadManager.on('update', (list) => sendToRenderer('downloads:update', list));
  downloadManager.on('completed', (task) => sendToRenderer('downloads:completed', task));
  downloadManager.on('expired', (payload) => sendToRenderer('downloads:expired', payload));

  attachSessionHooks(session.defaultSession);
  attachSessionHooks(session.fromPartition('persist:turbo'));

  registerIpc();
  createWindow();

  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) createWindow();
  });
});

app.on('before-quit', () => {
  if (downloadManager) downloadManager.destroy();
  if (store) store.save();
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') app.quit();
});

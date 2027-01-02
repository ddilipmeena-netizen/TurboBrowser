'use strict';

const fs = require('node:fs');
const path = require('node:path');

const DEFAULT_SPEED_DIAL = [
  { id: 1, title: 'Google', url: 'https://www.google.com', color: '#4285F4' },
  { id: 2, title: 'YouTube', url: 'https://www.youtube.com', color: '#EF4444' },
  { id: 3, title: 'Google Drive', url: 'https://drive.google.com', color: '#10B981' },
  { id: 4, title: 'GitHub', url: 'https://github.com', color: '#334155' },
  { id: 5, title: 'Wikipedia', url: 'https://en.wikipedia.org', color: '#64748B' },
  { id: 6, title: 'Archive.org', url: 'https://archive.org', color: '#F59E0B' },
  { id: 7, title: 'DuckDuckGo', url: 'https://duckduckgo.com', color: '#F97316' },
  { id: 8, title: 'Ubuntu ISO', url: 'https://ubuntu.com/download/desktop', color: '#EA580C' },
];

const DEFAULT_SETTINGS = {
  defaultConnections: 16,
  maxRetries: 5,
  searchEngine: 'GOOGLE',
  adBlockEnabled: true,
  redirectGuardEnabled: true,
  nightMode: false,
  newsEnabled: true,
  newsLanguage: 'ENGLISH',
  promptRefreshOnExpire: true,
  autoSaveDownloads: true,
  downloadFolder: '',
  customBlockedDomains: [],
};

class JsonStore {
  constructor(filePath, defaultDownloadDir) {
    this.filePath = filePath;
    this.defaultDownloadDir = defaultDownloadDir;
    this.data = this._defaultData();
    this.load();
  }

  _defaultData() {
    return {
      settings: { ...DEFAULT_SETTINGS, downloadFolder: this.defaultDownloadDir },
      speedDial: DEFAULT_SPEED_DIAL.map((d) => ({ ...d })),
      bookmarks: [],
      history: [],
      searchHistory: [],
      tabs: [],
      activeTabId: null,
      nextItemId: 100,
    };
  }

  load() {
    try {
      if (!fs.existsSync(this.filePath)) return;
      const parsed = JSON.parse(fs.readFileSync(this.filePath, 'utf8'));
      const def = this._defaultData();
      this.data = {
        ...def,
        ...parsed,
        settings: {
          ...def.settings,
          ...(parsed.settings || {}),
        },
      };
      if (!this.data.settings.downloadFolder) {
        this.data.settings.downloadFolder = this.defaultDownloadDir;
      }
      if (!Array.isArray(this.data.speedDial) || this.data.speedDial.length === 0) {
        this.data.speedDial = DEFAULT_SPEED_DIAL.map((d) => ({ ...d }));
      }
    } catch {
      this.data = this._defaultData();
    }
  }

  save() {
    try {
      fs.mkdirSync(path.dirname(this.filePath), { recursive: true });
      fs.writeFileSync(this.filePath, JSON.stringify(this.data, null, 2), 'utf8');
    } catch { /* ignore */ }
  }

  getState() {
    return this.data;
  }

  updateSettings(patch) {
    this.data.settings = { ...this.data.settings, ...patch };
    if (patch.defaultConnections != null) {
      this.data.settings.defaultConnections = Math.min(32, Math.max(1, Number(patch.defaultConnections) || 16));
    }
    if (patch.maxRetries != null) {
      this.data.settings.maxRetries = Math.min(10, Math.max(0, Number(patch.maxRetries) || 0));
    }
    this.save();
    return this.data.settings;
  }

  addSpeedDial(title, url, color) {
    const id = this.data.nextItemId++;
    const item = { id, title: String(title || '').trim(), url: String(url || '').trim(), color: color || '#0EA5E9' };
    this.data.speedDial.push(item);
    this.save();
    return this.data.speedDial;
  }

  updateSpeedDial(id, title, url, color) {
    const idx = this.data.speedDial.findIndex((d) => d.id === Number(id));
    if (idx >= 0) {
      this.data.speedDial[idx] = {
        ...this.data.speedDial[idx],
        title: String(title || '').trim(),
        url: String(url || '').trim(),
        color: color || this.data.speedDial[idx].color,
      };
      this.save();
    }
    return this.data.speedDial;
  }

  deleteSpeedDial(id) {
    this.data.speedDial = this.data.speedDial.filter((d) => d.id !== Number(id));
    this.save();
    return this.data.speedDial;
  }

  resetSpeedDial() {
    this.data.speedDial = DEFAULT_SPEED_DIAL.map((d) => ({ ...d }));
    this.save();
    return this.data.speedDial;
  }

  toggleBookmark(title, url) {
    const cleanUrl = String(url || '').trim();
    if (!cleanUrl || cleanUrl === 'turbo://home') return this.data.bookmarks;
    const existingIdx = this.data.bookmarks.findIndex((b) => b.url === cleanUrl);
    if (existingIdx >= 0) {
      this.data.bookmarks.splice(existingIdx, 1);
    } else {
      this.data.bookmarks.unshift({
        id: this.data.nextItemId++,
        title: String(title || cleanUrl).trim(),
        url: cleanUrl,
        createdAt: Date.now(),
      });
    }
    this.save();
    return this.data.bookmarks;
  }

  deleteBookmark(id) {
    this.data.bookmarks = this.data.bookmarks.filter((b) => b.id !== Number(id));
    this.save();
    return this.data.bookmarks;
  }

  recordHistory(title, url) {
    const cleanUrl = String(url || '').trim();
    if (!cleanUrl || cleanUrl === 'turbo://home' || !/^https?:\/\//i.test(cleanUrl)) return;
    this.data.history = this.data.history.filter((h) => h.url !== cleanUrl);
    this.data.history.unshift({
      id: this.data.nextItemId++,
      title: String(title || cleanUrl).trim(),
      url: cleanUrl,
      visitedAt: Date.now(),
    });
    if (this.data.history.length > 300) this.data.history.length = 300;
    this.save();
  }

  recordSearch(query) {
    const q = String(query || '').trim();
    if (!q) return;
    this.data.searchHistory = this.data.searchHistory.filter((s) => s.toLowerCase() !== q.toLowerCase());
    this.data.searchHistory.unshift(q);
    if (this.data.searchHistory.length > 100) this.data.searchHistory.length = 100;
    this.save();
  }

  clearHistory() {
    this.data.history = [];
    this.save();
  }

  clearSearchHistory() {
    this.data.searchHistory = [];
    this.save();
  }

  saveTabs(tabs, activeTabId) {
    this.data.tabs = (tabs || [])
      .filter((t) => !t.isIncognito)
      .map((t) => ({ id: t.id, title: t.title, url: t.url, mainSiteUrl: t.mainSiteUrl || null }));
    this.data.activeTabId = activeTabId || null;
    this.save();
  }
}

module.exports = {
  DEFAULT_SPEED_DIAL,
  DEFAULT_SETTINGS,
  JsonStore,
};

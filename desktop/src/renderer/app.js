'use strict';

(function () {
  const HOME_URL = 'turbo://home';
  const PRESET_COLORS = ['#0EA5E9', '#EF4444', '#10B981', '#F59E0B', '#8B5CF6', '#EC4899', '#334155', '#EA580C'];

  const state = {
    settings: {},
    speedDial: [],
    bookmarks: [],
    history: [],
    searchHistory: [],
    downloads: [],
    tabs: [],
    activeTabId: null,
    adsBlockedCount: 0,
    news: [],
    newsLoading: false,
    openOverlay: null, // null | 'downloads' | 'settings' | 'history' | 'bookmarks'
    dismissedRedirectForTab: new Map(),
    tabCounter: 1,
  };

  const webviews = new Map(); // tabId -> <webview>
  const $ = (id) => document.getElementById(id);

  function esc(str) {
    return String(str == null ? '' : str)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function baseDomain(rawUrl) {
    try {
      const h = new URL(rawUrl).hostname.toLowerCase();
      if (/^\d+\.\d+\.\d+\.\d+$/.test(h) || h === 'localhost') return h;
      const parts = h.split('.').filter(Boolean);
      return parts.length <= 2 ? h : parts.slice(-2).join('.');
    } catch {
      return null;
    }
  }

  function formatBytes(b) {
    if (b == null || !Number.isFinite(b) || b < 0) return 'Unknown';
    if (b === 0) return '0 B';
    const units = ['B', 'KB', 'MB', 'GB', 'TB'];
    const i = Math.min(Math.floor(Math.log(b) / Math.log(1024)), units.length - 1);
    const v = b / Math.pow(1024, i);
    return `${v >= 100 || i === 0 ? v.toFixed(0) : v.toFixed(1)} ${units[i]}`;
  }

  function formatSpeed(bps) {
    return !bps || bps <= 0 ? '0 KB/s' : `${formatBytes(bps)}/s`;
  }

  function formatEta(rem, bps) {
    if (!rem || rem <= 0 || !bps || bps <= 0) return '--';
    const s = Math.ceil(rem / bps);
    if (s < 60) return `${s}s`;
    const m = Math.floor(s / 60);
    return m < 60 ? `${m}m ${s % 60}s` : `${Math.floor(m / 60)}h ${m % 60}m`;
  }

  function normalizeInput(input) {
    const t = String(input || '').trim();
    if (!t || t === HOME_URL) return HOME_URL;
    if (/^(javascript|vbscript|data|file):/i.test(t)) return HOME_URL;
    if (/^https?:\/\//i.test(t) || t.toLowerCase() === 'about:blank') return t;
    const noSpaces = !/\s/.test(t);
    if (
      noSpaces &&
      (/^localhost(:\d+)?(\/|$)/i.test(t) ||
        /^\d+\.\d+\.\d+\.\d+(:\d+)?(\/|$)/.test(t) ||
        /^[a-z0-9-]+(\.[a-z0-9-]+)+([/:?#]|$)/i.test(t))
    ) {
      return `${/^(localhost|\d+\.\d+\.\d+\.\d+)/i.test(t) ? 'http://' : 'https://'}${t}`;
    }
    const templates = {
      GOOGLE: 'https://www.google.com/search?q=%s',
      DUCKDUCKGO: 'https://duckduckgo.com/?q=%s',
      BING: 'https://www.bing.com/search?q=%s',
    };
    const tpl = templates[state.settings.searchEngine] || templates.GOOGLE;
    return tpl.replace('%s', encodeURIComponent(t));
  }

  function showToast(message) {
    const wrap = $('toast-container');
    const el = document.createElement('div');
    el.className = 'toast';
    el.textContent = message;
    wrap.appendChild(el);
    setTimeout(() => {
      el.style.opacity = '0';
      el.style.transition = 'opacity 0.25s ease';
      setTimeout(() => el.remove(), 260);
    }, 2800);
  }

  function applyTheme() {
    document.body.classList.toggle('theme-dark', Boolean(state.settings.nightMode));
    document.body.classList.toggle('theme-light', !state.settings.nightMode);
    $('set-night-mode').checked = Boolean(state.settings.nightMode);
  }

  function getActiveTab() {
    return state.tabs.find((t) => t.id === state.activeTabId) || state.tabs[0] || null;
  }

  function persistTabs() {
    window.turbo.saveTabs({ tabs: state.tabs, activeTabId: state.activeTabId });
  }

  function createTab({ url = HOME_URL, title = 'New Tab', incognito = false, mainSiteUrl = null, activate = true } = {}) {
    const id = `tab-${Date.now()}-${state.tabCounter++}`;
    const tab = {
      id,
      url: url || HOME_URL,
      title: incognito && url === HOME_URL ? 'Incognito' : title,
      isIncognito: Boolean(incognito),
      isLoading: false,
      progress: 0,
      canGoBack: false,
      canGoForward: false,
      mainSiteUrl: mainSiteUrl || (url.startsWith('http') ? url : null),
    };
    state.tabs.push(tab);
    if (activate) {
      state.activeTabId = id;
      closeOverlay();
    }
    if (tab.url !== HOME_URL) {
      ensureWebView(tab);
    }
    renderTabs();
    renderViewport();
    persistTabs();
    return tab;
  }

  function ensureWebView(tab) {
    if (webviews.has(tab.id)) return webviews.get(tab.id);
    const wv = document.createElement('webview');
    wv.className = 'tab-webview';
    wv.dataset.tabId = tab.id;
    wv.setAttribute('allowpopups', '');
    wv.setAttribute('partition', tab.isIncognito ? `incognito-${tab.id}` : 'persist:turbo');
    wv.src = tab.url;

    const updateNavFlags = () => {
      try {
        tab.canGoBack = wv.canGoBack();
        tab.canGoForward = wv.canGoForward();
      } catch { /* ignore before ready */ }
      if (tab.id === state.activeTabId) updateToolbar();
    };

    wv.addEventListener('did-start-loading', () => {
      tab.isLoading = true;
      tab.progress = Math.max(tab.progress, 18);
      if (tab.id === state.activeTabId) updateToolbar();
    });

    wv.addEventListener('did-stop-loading', () => {
      tab.isLoading = false;
      tab.progress = 100;
      updateNavFlags();
      if (tab.id === state.activeTabId) updateToolbar();
      renderTabs();
    });

    wv.addEventListener('did-fail-load', () => {
      tab.isLoading = false;
      tab.progress = 100;
      if (tab.id === state.activeTabId) updateToolbar();
    });

    wv.addEventListener('page-title-updated', (e) => {
      tab.title = e.title || tab.url;
      if (!tab.isIncognito && tab.url.startsWith('http')) {
        window.turbo.recordHistory({ title: tab.title, url: tab.url }).then((h) => {
          state.history = h;
        });
      }
      renderTabs();
    });

    const handleUrlChange = (newUrl) => {
      if (!newUrl || newUrl === 'about:blank') return;
      const oldDomain = baseDomain(tab.url);
      const newDomain = baseDomain(newUrl);
      if (!tab.mainSiteUrl && /^https?:\/\//i.test(newUrl)) {
        tab.mainSiteUrl = newUrl;
      }
      tab.url = newUrl;
      if (oldDomain && newDomain && oldDomain !== newDomain && !tab.isLoading) {
        state.dismissedRedirectForTab.delete(tab.id);
      }
      if (!tab.isIncognito && /^https?:\/\//i.test(newUrl)) {
        window.turbo.recordHistory({ title: tab.title || newUrl, url: newUrl }).then((h) => {
          state.history = h;
        });
      }
      updateNavFlags();
      renderTabs();
      if (tab.id === state.activeTabId) updateToolbar();
      persistTabs();
    };

    wv.addEventListener('did-navigate', (e) => handleUrlChange(e.url));
    wv.addEventListener('did-navigate-in-page', (e) => {
      if (e.isMainFrame) handleUrlChange(e.url);
    });

    $('webviews-layer').appendChild(wv);
    webviews.set(tab.id, wv);
    return wv;
  }

  function selectTab(id) {
    if (!state.tabs.some((t) => t.id === id)) return;
    state.activeTabId = id;
    closeOverlay();
    renderTabs();
    renderViewport();
    persistTabs();
  }

  function closeTab(id) {
    const idx = state.tabs.findIndex((t) => t.id === id);
    if (idx < 0) return;
    const tabEl = document.querySelector(`.tab-item[data-tab-id="${id}"]`);
    const finish = () => {
      const wv = webviews.get(id);
      if (wv) {
        wv.remove();
        webviews.delete(id);
      }
      state.tabs.splice(idx, 1);
      if (state.tabs.length === 0) {
        createTab({ url: HOME_URL, title: 'New Tab', activate: true });
        return;
      }
      if (state.activeTabId === id) {
        state.activeTabId = state.tabs[Math.max(0, idx - 1)].id;
      }
      renderTabs();
      renderViewport();
      persistTabs();
    };

    if (tabEl) {
      tabEl.classList.add('closing');
      setTimeout(finish, 180);
    } else {
      finish();
    }
  }

  function navigateActive(rawInput) {
    const tab = getActiveTab();
    if (!tab) return;
    const trimmed = String(rawInput || '').trim();
    const targetUrl = normalizeInput(trimmed);
    $('suggestions-dropdown').classList.add('hidden');
    if (trimmed && !/^https?:\/\//i.test(trimmed) && targetUrl.includes('?q=')) {
      if (!tab.isIncognito) {
        window.turbo.recordSearch(trimmed).then((s) => (state.searchHistory = s));
      }
    }
    tab.url = targetUrl;
    tab.mainSiteUrl = targetUrl.startsWith('http') ? targetUrl : null;
    state.dismissedRedirectForTab.delete(tab.id);
    if (targetUrl === HOME_URL) {
      tab.title = tab.isIncognito ? 'Incognito' : 'New Tab';
      tab.isLoading = false;
      tab.progress = 0;
    } else {
      const wv = ensureWebView(tab);
      tab.isLoading = true;
      tab.progress = 20;
      wv.loadURL(targetUrl);
    }
    closeOverlay();
    renderTabs();
    renderViewport();
    persistTabs();
  }

  function findSpeedDialForUrl(url) {
    if (!url || url === HOME_URL) return null;
    const clean = url.trim().replace(/\/+$/, '').toLowerCase();
    const dom = baseDomain(url);
    return (
      state.speedDial.find(
        (d) => d.url.trim().replace(/\/+$/, '').toLowerCase() === clean || (dom && baseDomain(d.url) === dom)
      ) || null
    );
  }

  function renderTabs() {
    const container = $('tabs-container');
    container.innerHTML = '';
    for (const tab of state.tabs) {
      const el = document.createElement('div');
      el.className = `tab-item${tab.id === state.activeTabId ? ' active' : ''}${tab.isIncognito ? ' incognito' : ''}`;
      el.dataset.tabId = tab.id;
      el.title = tab.title || tab.url;
      el.innerHTML = `
        <span class="tab-dot"></span>
        <span class="tab-title">${esc(tab.isLoading ? 'Loading…' : tab.title || 'New Tab')}</span>
        <button class="tab-close" title="Close tab (Ctrl+W)">✕</button>
      `;
      el.addEventListener('click', (e) => {
        if (e.target.closest('.tab-close')) {
          e.stopPropagation();
          closeTab(tab.id);
          return;
        }
        selectTab(tab.id);
      });
      container.appendChild(el);
    }
  }

  function updateToolbar() {
    const tab = getActiveTab();
    if (!tab) return;
    const isHome = tab.url === HOME_URL;
    $('btn-back').disabled = isHome || !tab.canGoBack;
    $('btn-forward').disabled = isHome || !tab.canGoForward;
    $('btn-reload').textContent = tab.isLoading ? '✕' : '↻';
    $('btn-reload').title = tab.isLoading ? 'Stop' : 'Reload (Ctrl+R)';

    if (document.activeElement !== $('address-input')) {
      $('address-input').value = isHome ? '' : tab.url;
    }
    $('omnibox-icon').textContent = tab.isIncognito ? '🕵' : isHome ? '🔍' : tab.url.startsWith('https://') ? '🔒' : '🌐';

    const dialBtn = $('btn-speed-dial-pin');
    const starBtn = $('btn-bookmark-star');
    if (isHome) {
      dialBtn.classList.add('hidden');
      starBtn.classList.add('hidden');
    } else {
      dialBtn.classList.remove('hidden');
      starBtn.classList.remove('hidden');
      const existingDial = findSpeedDialForUrl(tab.url);
      dialBtn.textContent = existingDial ? '✓ In Dial' : '＋ Dial';
      dialBtn.classList.toggle('active', Boolean(existingDial));
      const isBm = state.bookmarks.some((b) => b.url === tab.url);
      starBtn.textContent = isBm ? '★' : '☆';
      starBtn.classList.toggle('active', isBm);
    }

    const pb = $('progress-bar');
    if (tab.isLoading) {
      pb.style.opacity = '1';
      pb.style.width = `${Math.max(12, Math.min(92, tab.progress || 30))}%`;
    } else {
      pb.style.width = '100%';
      setTimeout(() => {
        if (!getActiveTab()?.isLoading) {
          pb.style.opacity = '0';
          pb.style.width = '0%';
        }
      }, 220);
    }

    // Redirect Guard banner
    const rb = $('redirect-banner');
    const mainDom = baseDomain(tab.mainSiteUrl);
    const curDom = baseDomain(tab.url);
    const dismissed = state.dismissedRedirectForTab.get(tab.id) === curDom;
    if (
      state.settings.redirectGuardEnabled &&
      !isHome &&
      mainDom &&
      curDom &&
      mainDom !== curDom &&
      !dismissed
    ) {
      rb.classList.remove('hidden');
      $('redirect-banner-text').textContent = `Left ${mainDom} → now on ${curDom}`;
      $('btn-back-main-site').textContent = `← Back to ${mainDom}`;
    } else {
      rb.classList.add('hidden');
    }

    // AdBlock shield badge
    $('btn-adblock').classList.toggle('shield-on', Boolean(state.settings.adBlockEnabled));
    $('ads-blocked-badge').textContent = String(state.adsBlockedCount);

    // Downloads badge
    const activeCount = state.downloads.filter((d) => d.status === 'DOWNLOADING' || d.status === 'CONNECTING').length;
    const expiredCount = state.downloads.filter((d) => d.status === 'EXPIRED').length;
    const badge = $('downloads-badge');
    $('home-dl-count').textContent = String(state.downloads.length);
    if (expiredCount > 0) {
      badge.className = 'badge-dot expired';
      badge.textContent = `${expiredCount}!`;
    } else if (activeCount > 0) {
      badge.className = 'badge-dot';
      badge.textContent = String(activeCount);
    } else {
      badge.className = 'badge-dot hidden';
    }
  }

  function renderViewport() {
    const tab = getActiveTab();
    if (!tab) return;
    const isHome = tab.url === HOME_URL;
    const homeView = $('home-view');
    homeView.classList.toggle('hidden', !isHome);
    homeView.classList.toggle('incognito', tab.isIncognito);
    if (isHome) {
      $('home-subtitle').textContent = tab.isIncognito
        ? 'Private Incognito session — history & cookies are discarded when closed'
        : 'Fast multi-connection Chromium browser & resumable downloader';
      renderSpeedDial();
      renderNews();
    }
    for (const [id, wv] of webviews.entries()) {
      wv.classList.toggle('active', !isHome && id === tab.id);
    }
    updateToolbar();
  }

  function renderSpeedDial() {
    const grid = $('speed-dial-grid');
    grid.innerHTML = '';
    for (const item of state.speedDial) {
      const card = document.createElement('div');
      card.className = 'dial-card';
      const initial = (item.title || '?').charAt(0).toUpperCase();
      card.innerHTML = `
        <button class="dial-edit" title="Edit">✎</button>
        <div class="dial-icon" style="background:${esc(item.color || '#0EA5E9')}">${esc(initial)}</div>
        <div class="dial-title">${esc(item.title)}</div>
      `;
      card.addEventListener('click', (e) => {
        if (e.target.closest('.dial-edit')) {
          e.stopPropagation();
          openSpeedDialModal(item);
          return;
        }
        navigateActive(item.url);
      });
      grid.appendChild(card);
    }
    const addTile = document.createElement('div');
    addTile.className = 'dial-card';
    addTile.innerHTML = `
      <div class="dial-icon" style="background:linear-gradient(135deg,#FF8A1F,#F97316)">＋</div>
      <div class="dial-title">Add Website</div>
    `;
    addTile.addEventListener('click', () => openSpeedDialModal(null));
    grid.appendChild(addTile);
  }

  function renderNews() {
    const section = $('news-section');
    section.classList.toggle('hidden', !state.settings.newsEnabled);
    if (!state.settings.newsEnabled) return;
    $('btn-news-en').classList.toggle('active', state.settings.newsLanguage !== 'HINDI');
    $('btn-news-hi').classList.toggle('active', state.settings.newsLanguage === 'HINDI');

    const list = $('news-list');
    if (state.newsLoading && state.news.length === 0) {
      list.innerHTML = '<div class="muted small">Loading latest headlines…</div>';
      return;
    }
    if (state.news.length === 0) {
      list.innerHTML = '<div class="muted small">No headlines available offline. Click ↻ to retry.</div>';
      return;
    }
    list.innerHTML = '';
    for (const art of state.news) {
      const card = document.createElement('div');
      card.className = 'news-card';
      card.innerHTML = `
        <div class="news-title">${esc(art.title)}</div>
        <div class="news-meta">${esc(art.source)}${art.publishedAt ? ' • ' + esc(art.publishedAt) : ''}</div>
      `;
      card.addEventListener('click', () => navigateActive(art.url));
      list.appendChild(card);
    }
  }

  async function loadNews(force = false) {
    if (!state.settings.newsEnabled) return;
    state.newsLoading = true;
    renderNews();
    try {
      state.news = await window.turbo.fetchNews(state.settings.newsLanguage, force);
    } catch {
      state.news = [];
    } finally {
      state.newsLoading = false;
      renderNews();
    }
  }

  function openOverlay(name) {
    state.openOverlay = name;
    $('downloads-overlay').classList.toggle('hidden', name !== 'downloads');
    $('settings-overlay').classList.toggle('hidden', name !== 'settings');
    $('list-overlay').classList.toggle('hidden', name !== 'history' && name !== 'bookmarks');
    if (name === 'downloads') renderDownloads();
    if (name === 'settings') renderSettings();
    if (name === 'history') renderListOverlay('history');
    if (name === 'bookmarks') renderListOverlay('bookmarks');
  }

  function closeOverlay() {
    state.openOverlay = null;
    $('downloads-overlay').classList.add('hidden');
    $('settings-overlay').classList.add('hidden');
    $('list-overlay').classList.add('hidden');
  }

  function renderDownloads() {
    $('dl-folder-label').textContent = `Folder: ${state.settings.downloadFolder || 'Downloads/TurboBrowser'}`;
    const list = $('downloads-list');
    if (state.downloads.length === 0) {
      list.innerHTML = '<div class="muted" style="padding:36px;text-align:center;">No downloads yet. Click <strong>＋ New Download</strong> or download any file in the browser.</div>';
      return;
    }
    list.innerHTML = '';
    for (const d of state.downloads) {
      const pct = d.totalBytes > 0 ? Math.min(100, Math.round((d.downloadedBytes / d.totalBytes) * 100)) : d.status === 'COMPLETED' ? 100 : 0;
      const segs = Array.isArray(d.segments) && d.segments.length > 0 ? d.segments : [{ start: 0, end: d.totalBytes > 0 ? d.totalBytes - 1 : -1, downloaded: d.downloadedBytes }];
      const segHtml = segs
        .map((s) => {
          const totalSeg = s.end >= 0 ? s.end - s.start + 1 : d.totalBytes > 0 ? d.totalBytes : 1;
          const p = d.status === 'COMPLETED' ? 100 : Math.min(100, Math.round((s.downloaded / Math.max(1, totalSeg)) * 100));
          return `<div class="seg-cell"><div class="seg-fill" style="width:${p}%"></div></div>`;
        })
        .join('');

      const remaining = d.totalBytes > 0 ? Math.max(0, d.totalBytes - d.downloadedBytes) : 0;
      const card = document.createElement('div');
      card.className = `dl-card ${d.status.toLowerCase()}`;
      card.innerHTML = `
        <div class="dl-top">
          <div class="dl-name">${esc(d.fileName)}</div>
          <span class="dl-status ${esc(d.status)}">${esc(d.status)}</span>
        </div>
        <div class="seg-bar">${segHtml}</div>
        <div class="dl-meta">
          <span><strong>${pct}%</strong> • ${formatBytes(d.downloadedBytes)}${d.totalBytes > 0 ? ' / ' + formatBytes(d.totalBytes) : ''}</span>
          ${d.status === 'DOWNLOADING' ? `<span>⚡ ${formatSpeed(d.speedBps)} • ETA ${formatEta(remaining, d.speedBps)}</span>` : ''}
          <span>${d.connections} conn${d.supportsRanges ? ' (Range)' : ''}</span>
          ${d.errorMessage ? `<span style="color:var(--danger)">${esc(d.errorMessage)}</span>` : ''}
        </div>
        <div class="dl-actions">
          ${d.status === 'DOWNLOADING' || d.status === 'CONNECTING'
            ? `<button class="btn-sm btn-outline" data-act="pause">⏸ Pause</button>`
            : d.status !== 'COMPLETED'
              ? `<button class="btn-sm btn-primary" data-act="resume">▶ Resume</button>`
              : ''}
          ${d.status === 'COMPLETED'
            ? `<button class="btn-sm btn-primary" data-act="open">Open File</button>
               <button class="btn-sm btn-outline" data-act="folder">Show in Folder</button>`
            : `<button class="btn-sm btn-outline" data-act="change-link">🔗 Change Link</button>`}
          ${d.pageUrl && d.status !== 'COMPLETED' ? `<button class="btn-sm btn-outline" data-act="source">Source Site</button>` : ''}
          <button class="btn-sm btn-danger-outline" data-act="delete">🗑 ${d.status === 'COMPLETED' ? 'Delete File' : 'Remove'}</button>
        </div>
      `;

      card.querySelectorAll('button[data-act]').forEach((btn) => {
        btn.addEventListener('click', () => {
          const act = btn.dataset.act;
          if (act === 'pause') window.turbo.pauseDownload(d.id);
          if (act === 'resume') window.turbo.resumeDownload(d.id);
          if (act === 'open') {
            window.turbo.openFile(d.filePath, false).then((res) => {
              if (!res) return;
              if (res.error) {
                showToast(res.error);
              } else if (res.needsConfirm) {
                showModal(
                  `
                  <h3>⚠ Open Executable File?</h3>
                  <div class="small"><strong>${esc(res.fileName)}</strong></div>
                  <div class="small muted mt-8">This file can run code on your computer. Only open it if you trust the website you downloaded it from.</div>
                  <div class="modal-actions">
                    <button class="btn-outline" id="md-exe-cancel">Cancel</button>
                    <button class="btn-primary" style="background:var(--amber)" id="md-exe-open">Open Anyway</button>
                  </div>
                  `,
                  (box, close) => {
                    box.querySelector('#md-exe-cancel').addEventListener('click', close);
                    box.querySelector('#md-exe-open').addEventListener('click', () => {
                      close();
                      window.turbo.openFile(d.filePath, true).then((r2) => r2?.error && showToast(r2.error));
                    });
                  }
                );
              }
            });
          }
          if (act === 'folder') window.turbo.showInFolder(d.filePath);
          if (act === 'source') createTab({ url: d.pageUrl, activate: true });
          if (act === 'change-link') openChangeLinkModal(d);
          if (act === 'delete') openDeleteDownloadModal(d);
        });
      });
      list.appendChild(card);
    }
  }

  function renderSettings() {
    const s = state.settings;
    $('set-download-folder').value = s.downloadFolder || '';
    $('set-conn-range').value = s.defaultConnections || 16;
    $('set-conn-val').textContent = s.defaultConnections || 16;
    $('set-retry-range').value = s.maxRetries ?? 5;
    $('set-retry-val').textContent = s.maxRetries ?? 5;
    $('set-expire-popup').checked = s.promptRefreshOnExpire !== false;
    $('set-adblock').checked = Boolean(s.adBlockEnabled);
    $('set-redirect-guard').checked = Boolean(s.redirectGuardEnabled);
    $('set-search-engine').value = s.searchEngine || 'GOOGLE';
    $('set-news-enabled').checked = Boolean(s.newsEnabled);
    $('set-news-lang').value = s.newsLanguage || 'ENGLISH';
    $('set-night-mode').checked = Boolean(s.nightMode);

    const chips = $('custom-blocked-chips');
    chips.innerHTML = '';
    for (const dom of s.customBlockedDomains || []) {
      const chip = document.createElement('span');
      chip.className = 'domain-chip';
      chip.innerHTML = `${esc(dom)} <button title="Remove">✕</button>`;
      chip.querySelector('button').addEventListener('click', async () => {
        const next = (state.settings.customBlockedDomains || []).filter((x) => x !== dom);
        state.settings = await window.turbo.updateSettings({ customBlockedDomains: next });
        renderSettings();
      });
      chips.appendChild(chip);
    }
  }

  function renderListOverlay(kind) {
    const isHistory = kind === 'history';
    $('list-overlay-title').textContent = isHistory ? 'Browsing History' : 'Bookmarks';
    $('btn-list-clear').classList.toggle('hidden', !isHistory);
    const body = $('list-overlay-body');
    const items = isHistory ? state.history : state.bookmarks;
    if (items.length === 0) {
      body.innerHTML = `<div class="muted" style="padding:28px;text-align:center;">No ${kind} yet.</div>`;
      return;
    }
    body.innerHTML = '';
    for (const item of items) {
      const row = document.createElement('div');
      row.className = 'list-item';
      row.innerHTML = `
        <div class="list-item-main">
          <div class="list-item-title">${esc(item.title || item.url)}</div>
          <div class="list-item-url">${esc(item.url)}</div>
        </div>
        ${!isHistory ? `<button class="btn-sm btn-danger-outline" data-del="${item.id}">Delete</button>` : ''}
      `;
      row.addEventListener('click', (e) => {
        if (e.target.closest('button[data-del]')) {
          e.stopPropagation();
          window.turbo.deleteBookmark(item.id).then((bm) => {
            state.bookmarks = bm;
            renderListOverlay('bookmarks');
            updateToolbar();
          });
          return;
        }
        navigateActive(item.url);
      });
      body.appendChild(row);
    }
  }

  /* Modals */
  function showModal(html, bind) {
    const backdrop = $('modal-backdrop');
    const box = $('modal-box');
    box.innerHTML = html;
    backdrop.classList.remove('hidden');
    const close = () => backdrop.classList.add('hidden');
    if (bind) bind(box, close);
  }

  function openConfirmDownloadModal(info) {
    const connDefault = state.settings.defaultConnections || 16;
    showModal(
      `
      <h3>Confirm Download</h3>
      <div class="small muted" id="dl-probe-note">${info.totalBytes > 0 ? `Size: ${formatBytes(info.totalBytes)}` : 'Detecting real file name & size from server…'}</div>
      <label class="field-label mt-12">File Name</label>
      <input id="md-dl-name" type="text" value="${esc(info.fileName || '')}" />
      <label class="field-label mt-12">Download URL</label>
      <input id="md-dl-url" type="url" value="${esc(info.url || '')}" />
      <label class="field-label mt-12">Parallel Connections: <strong id="md-dl-conn-val">${connDefault}</strong></label>
      <input id="md-dl-conn" type="range" min="1" max="32" value="${connDefault}" />
      <div class="modal-actions">
        <button class="btn-outline" id="md-cancel">Cancel</button>
        <button class="btn-primary" id="md-start">Start Download</button>
      </div>
      `,
      (box, close) => {
        const connEl = box.querySelector('#md-dl-conn');
        connEl.addEventListener('input', () => (box.querySelector('#md-dl-conn-val').textContent = connEl.value));
        box.querySelector('#md-cancel').addEventListener('click', close);
        box.querySelector('#md-start').addEventListener('click', async () => {
          const url = box.querySelector('#md-dl-url').value.trim();
          const name = box.querySelector('#md-dl-name').value.trim();
          if (!url) return;
          close();
          await window.turbo.addDownload({
            url,
            fileName: name,
            pageUrl: info.pageUrl,
            referer: info.referer,
            cookies: info.cookies,
            connections: Number(connEl.value),
            startImmediately: true,
          });
          showToast(`Started: ${name || 'download'}`);
          openOverlay('downloads');
        });

        // Live server probe for proper filename & exact size
        if (info.url) {
          window.turbo.probeUrl({ url: info.url, referer: info.referer, cookies: info.cookies }).then((res) => {
            if (!res || res.error || $('modal-backdrop').classList.contains('hidden')) return;
            if (res.fileName && res.fileName !== 'download') {
              const nameInput = box.querySelector('#md-dl-name');
              if (nameInput && (nameInput.value === info.fileName || nameInput.value === 'download')) {
                nameInput.value = res.fileName;
              }
            }
            const note = box.querySelector('#dl-probe-note');
            if (note) {
              note.textContent = res.expired
                ? `⚠ Link returned HTTP ${res.statusCode}`
                : `${res.totalBytes > 0 ? formatBytes(res.totalBytes) : 'Unknown size'} • ${res.supportsRanges ? 'Multi-connection Range supported' : 'Single stream'}`;
            }
          });
        }
      }
    );
  }

  function openChangeLinkModal(task) {
    showModal(
      `
      <h3>Change Link &amp; Resume</h3>
      <div class="small muted"><strong>${esc(task.fileName)}</strong> — ${formatBytes(task.downloadedBytes)}${task.totalBytes > 0 ? ' / ' + formatBytes(task.totalBytes) : ''} saved</div>
      <label class="field-label mt-12">New Download URL</label>
      <input id="md-new-url" type="url" placeholder="Paste refreshed download URL…" value="" />
      <div id="md-cl-err" class="small mt-8" style="color:var(--danger)"></div>
      <div class="modal-actions">
        ${task.pageUrl ? `<button class="btn-outline" id="md-cl-source">Open Source Site</button>` : ''}
        <button class="btn-outline" id="md-cancel">Cancel</button>
        <button class="btn-primary" id="md-cl-go">Validate &amp; Resume</button>
      </div>
      `,
      (box, close) => {
        box.querySelector('#md-cancel').addEventListener('click', close);
        const srcBtn = box.querySelector('#md-cl-source');
        if (srcBtn) {
          srcBtn.addEventListener('click', () => {
            close();
            createTab({ url: task.pageUrl, activate: true });
          });
        }
        box.querySelector('#md-cl-go').addEventListener('click', async () => {
          const newUrl = box.querySelector('#md-new-url').value.trim();
          const errEl = box.querySelector('#md-cl-err');
          if (!newUrl) {
            errEl.textContent = 'Paste a valid URL first';
            return;
          }
          errEl.textContent = 'Validating new link…';
          try {
            const res = await window.turbo.changeDownloadLink({ id: task.id, newUrl });
            close();
            showToast(res.canResume ? 'Link verified — resuming from saved offset!' : 'Link updated — restarting download');
          } catch (err) {
            errEl.textContent = err.message || 'Failed to validate link';
          }
        });
      }
    );
  }

  function openExpiredPopup(ev) {
    const task = state.downloads.find((d) => d.id === ev.taskId);
    if (!task) return;
    const pct = ev.totalBytes > 0 ? Math.round((ev.downloadedBytes / ev.totalBytes) * 100) : 0;
    showModal(
      `
      <h3>⚠ Download Link Expired</h3>
      <div class="small"><strong>${esc(ev.fileName)}</strong></div>
      <div class="small muted mt-8">${esc(ev.reason)} • Saved ${pct}% (${formatBytes(ev.downloadedBytes)})</div>
      <div class="modal-actions">
        <button class="btn-outline" id="md-exp-close">Later</button>
        <button class="btn-outline" id="md-exp-retry">Retry</button>
        <button class="btn-outline" id="md-exp-paste">Change Link</button>
        ${ev.pageUrl ? `<button class="btn-primary" id="md-exp-source">Open Source Site</button>` : ''}
      </div>
      `,
      (box, close) => {
        box.querySelector('#md-exp-close').addEventListener('click', close);
        box.querySelector('#md-exp-retry').addEventListener('click', () => {
          close();
          window.turbo.resumeDownload(ev.taskId);
        });
        box.querySelector('#md-exp-paste').addEventListener('click', () => {
          close();
          openChangeLinkModal(task);
        });
        const srcBtn = box.querySelector('#md-exp-source');
        if (srcBtn) {
          srcBtn.addEventListener('click', () => {
            close();
            createTab({ url: ev.pageUrl, activate: true });
          });
        }
      }
    );
  }

  function openDeleteDownloadModal(task) {
    const isDone = task.status === 'COMPLETED';
    showModal(
      `
      <h3>${isDone ? 'Delete Downloaded File?' : 'Remove Download?'}</h3>
      <div class="small muted">${esc(task.fileName)}</div>
      <div class="modal-actions">
        <button class="btn-outline" id="md-del-cancel">Cancel</button>
        <button class="btn-outline" id="md-del-list">List Only</button>
        <button class="btn-primary" style="background:var(--danger)" id="md-del-file">Delete File Too</button>
      </div>
      `,
      (box, close) => {
        box.querySelector('#md-del-cancel').addEventListener('click', close);
        box.querySelector('#md-del-list').addEventListener('click', async () => {
          close();
          await window.turbo.deleteDownload(task.id, false);
          showToast('Removed from list');
        });
        box.querySelector('#md-del-file').addEventListener('click', async () => {
          close();
          const res = await window.turbo.deleteDownload(task.id, true);
          showToast(res.freedBytes > 0 ? `Deleted (${formatBytes(res.freedBytes)} freed)` : 'Removed');
        });
      }
    );
  }

  function openSpeedDialModal(existing, prefill = null) {
    let selectedColor = existing?.color || PRESET_COLORS[0];
    const initTitle = existing ? existing.title : prefill?.title || '';
    const initUrl = existing ? existing.url : prefill?.url || '';
    showModal(
      `
      <h3>${existing ? 'Edit Speed Dial Site' : 'Add to Speed Dial'}</h3>
      <label class="field-label">Website Name</label>
      <input id="md-sd-title" type="text" placeholder="e.g. YouTube" value="${esc(initTitle)}" />
      <label class="field-label mt-12">Website URL</label>
      <input id="md-sd-url" type="url" placeholder="https://example.com" value="${esc(initUrl)}" />
      <label class="field-label mt-12">Card Color</label>
      <div class="color-swatches">
        ${PRESET_COLORS.map((c) => `<div class="swatch${c === selectedColor ? ' selected' : ''}" data-color="${c}" style="background:${c}"></div>`).join('')}
      </div>
      <div class="modal-actions">
        ${existing ? `<button class="btn-danger-outline" id="md-sd-del">Delete</button>` : ''}
        <button class="btn-outline" id="md-cancel">Cancel</button>
        <button class="btn-primary" id="md-sd-save">Save</button>
      </div>
      `,
      (box, close) => {
        box.querySelectorAll('.swatch').forEach((sw) => {
          sw.addEventListener('click', () => {
            selectedColor = sw.dataset.color;
            box.querySelectorAll('.swatch').forEach((x) => x.classList.remove('selected'));
            sw.classList.add('selected');
          });
        });
        box.querySelector('#md-cancel').addEventListener('click', close);
        const delBtn = box.querySelector('#md-sd-del');
        if (delBtn) {
          delBtn.addEventListener('click', async () => {
            state.speedDial = await window.turbo.deleteSpeedDial(existing.id);
            close();
            renderSpeedDial();
            updateToolbar();
            showToast('Removed from Speed Dial');
          });
        }
        box.querySelector('#md-sd-save').addEventListener('click', async () => {
          const title = box.querySelector('#md-sd-title').value.trim();
          const rawUrl = box.querySelector('#md-sd-url').value.trim();
          const url = /^https?:\/\//i.test(rawUrl) ? rawUrl : `https://${rawUrl}`;
          if (!title || !rawUrl) return;
          state.speedDial = existing
            ? await window.turbo.updateSpeedDial({ id: existing.id, title, url, color: selectedColor })
            : await window.turbo.addSpeedDial({ title, url, color: selectedColor });
          close();
          renderSpeedDial();
          updateToolbar();
          showToast(existing ? 'Speed Dial updated' : 'Added to Speed Dial');
        });
      }
    );
  }

  /* Mixed Omnibox Suggestions (Google Suggest + History + Bookmarks + Search History) */
  let suggestTimer = null;
  function updateSuggestions(raw) {
    clearTimeout(suggestTimer);
    const q = String(raw || '').trim();
    const dd = $('suggestions-dropdown');
    if (q.length < 1) {
      dd.classList.add('hidden');
      return;
    }
    const lower = q.toLowerCase();
    const tab = getActiveTab();
    const localMatches = [];
    for (const b of state.bookmarks) {
      if (b.title.toLowerCase().includes(lower) || b.url.toLowerCase().includes(lower)) {
        localMatches.push({ kind: 'Bookmark', text: b.title, value: b.url });
      }
    }
    for (const h of state.history) {
      if (localMatches.length >= 6) break;
      if (h.title.toLowerCase().includes(lower) || h.url.toLowerCase().includes(lower)) {
        localMatches.push({ kind: 'History', text: `${h.title} — ${h.url}`, value: h.url });
      }
    }
    for (const s of state.searchHistory) {
      if (localMatches.length >= 8) break;
      if (s.toLowerCase().includes(lower)) {
        localMatches.push({ kind: 'Search', text: s, value: s });
      }
    }

    const renderList = (rows) => {
      if (rows.length === 0) {
        dd.classList.add('hidden');
        return;
      }
      dd.innerHTML = '';
      for (const r of rows.slice(0, 9)) {
        const div = document.createElement('div');
        div.className = 'suggestion-row';
        div.innerHTML = `<span class="suggestion-kind">${esc(r.kind)}</span><span class="suggestion-main">${esc(r.text)}</span>`;
        div.addEventListener('mousedown', (e) => {
          e.preventDefault();
          $('address-input').value = r.value;
          navigateActive(r.value);
        });
        dd.appendChild(div);
      }
      dd.classList.remove('hidden');
    };

    renderList(localMatches);
    if (!tab?.isIncognito && q.length >= 2 && !/^https?:\/\//i.test(q)) {
      suggestTimer = setTimeout(async () => {
        const gRows = await window.turbo.googleSuggest(q);
        const merged = [
          ...gRows.map((g) => ({ kind: 'Google', text: g, value: g })),
          ...localMatches,
        ];
        if (document.activeElement === $('address-input')) {
          renderList(merged);
        }
      }, 180);
    }
  }

  function wireEvents() {
    $('btn-new-tab').addEventListener('click', () => createTab({ url: HOME_URL, incognito: false }));
    $('btn-new-incognito').addEventListener('click', () => createTab({ url: HOME_URL, incognito: true }));
    $('btn-back').addEventListener('click', () => {
      const tab = getActiveTab();
      const wv = tab && webviews.get(tab.id);
      if (wv && wv.canGoBack()) wv.goBack();
    });
    $('btn-forward').addEventListener('click', () => {
      const tab = getActiveTab();
      const wv = tab && webviews.get(tab.id);
      if (wv && wv.canGoForward()) wv.goForward();
    });
    $('btn-reload').addEventListener('click', () => {
      const tab = getActiveTab();
      if (!tab) return;
      if (tab.url === HOME_URL) {
        loadNews(true);
        return;
      }
      const wv = webviews.get(tab.id);
      if (!wv) return;
      if (tab.isLoading) wv.stop();
      else wv.reload();
    });
    $('btn-home').addEventListener('click', () => navigateActive(HOME_URL));

    const addr = $('address-input');
    addr.addEventListener('focus', () => addr.select());
    addr.addEventListener('input', () => updateSuggestions(addr.value));
    addr.addEventListener('blur', () => setTimeout(() => $('suggestions-dropdown').classList.add('hidden'), 150));
    addr.addEventListener('keydown', (e) => {
      if (e.key === 'Enter') {
        e.preventDefault();
        navigateActive(addr.value);
      } else if (e.key === 'Escape') {
        $('suggestions-dropdown').classList.add('hidden');
        addr.blur();
      }
    });

    $('home-search-form').addEventListener('submit', (e) => {
      e.preventDefault();
      navigateActive($('home-search-input').value);
      $('home-search-input').value = '';
    });

    $('btn-speed-dial-pin').addEventListener('click', () => {
      const tab = getActiveTab();
      if (!tab || tab.url === HOME_URL) return;
      const existing = findSpeedDialForUrl(tab.url);
      if (existing) openSpeedDialModal(existing);
      else openSpeedDialModal(null, { title: tab.title.slice(0, 24), url: tab.url });
    });

    $('btn-bookmark-star').addEventListener('click', async () => {
      const tab = getActiveTab();
      if (!tab || tab.url === HOME_URL) return;
      state.bookmarks = await window.turbo.toggleBookmark({ title: tab.title, url: tab.url });
      updateToolbar();
      showToast(state.bookmarks.some((b) => b.url === tab.url) ? 'Bookmarked' : 'Bookmark removed');
    });

    $('btn-adblock').addEventListener('click', async () => {
      state.settings = await window.turbo.updateSettings({ adBlockEnabled: !state.settings.adBlockEnabled });
      updateToolbar();
      showToast(`Ad Block ${state.settings.adBlockEnabled ? 'ON' : 'OFF'}`);
    });
    $('btn-downloads').addEventListener('click', () => openOverlay(state.openOverlay === 'downloads' ? null : 'downloads'));
    $('btn-home-downloads').addEventListener('click', () => openOverlay('downloads'));
    $('btn-home-add-dial').addEventListener('click', () => openSpeedDialModal(null));
    $('btn-bookmarks').addEventListener('click', () => openOverlay(state.openOverlay === 'bookmarks' ? null : 'bookmarks'));
    $('btn-history').addEventListener('click', () => openOverlay(state.openOverlay === 'history' ? null : 'history'));
    $('btn-settings').addEventListener('click', () => openOverlay(state.openOverlay === 'settings' ? null : 'settings'));
    $('btn-theme').addEventListener('click', async () => {
      state.settings = await window.turbo.updateSettings({ nightMode: !state.settings.nightMode });
      applyTheme();
    });

    $('btn-back-main-site').addEventListener('click', () => {
      const tab = getActiveTab();
      if (tab && tab.mainSiteUrl) navigateActive(tab.mainSiteUrl);
    });
    $('btn-dismiss-redirect').addEventListener('click', () => {
      const tab = getActiveTab();
      if (tab) state.dismissedRedirectForTab.set(tab.id, baseDomain(tab.url));
      updateToolbar();
    });

    // News controls
    $('btn-news-en').addEventListener('click', async () => {
      state.settings = await window.turbo.updateSettings({ newsLanguage: 'ENGLISH' });
      state.news = [];
      loadNews(true);
    });
    $('btn-news-hi').addEventListener('click', async () => {
      state.settings = await window.turbo.updateSettings({ newsLanguage: 'HINDI' });
      state.news = [];
      loadNews(true);
    });
    $('btn-news-refresh').addEventListener('click', () => loadNews(true));

    // Overlay close & controls
    $('btn-dl-close').addEventListener('click', closeOverlay);
    $('btn-settings-close').addEventListener('click', closeOverlay);
    $('btn-list-close').addEventListener('click', closeOverlay);
    $('btn-dl-add').addEventListener('click', () => openConfirmDownloadModal({ url: '', fileName: '', pageUrl: getActiveTab()?.url }));
    $('btn-dl-pause-all').addEventListener('click', () => window.turbo.pauseAllDownloads());
    $('btn-dl-resume-all').addEventListener('click', () => window.turbo.resumeAllDownloads());
    $('btn-dl-clear-done').addEventListener('click', async () => {
      const res = await window.turbo.clearCompletedDownloads(false);
      showToast(`Cleared ${res.count} completed download${res.count === 1 ? '' : 's'}`);
    });
    $('btn-list-clear').addEventListener('click', async () => {
      state.history = await window.turbo.clearHistory();
      renderListOverlay('history');
      showToast('Browsing history cleared');
    });

    // Settings controls
    $('btn-pick-folder').addEventListener('click', async () => {
      const folder = await window.turbo.pickDownloadFolder();
      if (folder) {
        state.settings.downloadFolder = folder;
        renderSettings();
        showToast(`Download folder set: ${folder}`);
      }
    });
    $('set-conn-range').addEventListener('input', (e) => ($('set-conn-val').textContent = e.target.value));
    $('set-conn-range').addEventListener('change', async (e) => {
      state.settings = await window.turbo.updateSettings({ defaultConnections: Number(e.target.value) });
    });
    $('set-retry-range').addEventListener('input', (e) => ($('set-retry-val').textContent = e.target.value));
    $('set-retry-range').addEventListener('change', async (e) => {
      state.settings = await window.turbo.updateSettings({ maxRetries: Number(e.target.value) });
    });
    $('set-expire-popup').addEventListener('change', async (e) => {
      state.settings = await window.turbo.updateSettings({ promptRefreshOnExpire: e.target.checked });
    });
    $('set-adblock').addEventListener('change', async (e) => {
      state.settings = await window.turbo.updateSettings({ adBlockEnabled: e.target.checked });
      updateToolbar();
    });
    $('set-redirect-guard').addEventListener('change', async (e) => {
      state.settings = await window.turbo.updateSettings({ redirectGuardEnabled: e.target.checked });
      updateToolbar();
    });
    $('btn-add-block-domain').addEventListener('click', async () => {
      const raw = $('set-block-input').value;
      const dom = await window.turbo.normalizeDomain(raw);
      if (!dom) return showToast('Enter a valid domain like ads.example.com');
      const next = Array.from(new Set([...(state.settings.customBlockedDomains || []), dom]));
      state.settings = await window.turbo.updateSettings({ customBlockedDomains: next });
      $('set-block-input').value = '';
      renderSettings();
    });
    $('btn-clear-searches').addEventListener('click', async () => {
      state.searchHistory = await window.turbo.clearSearchHistory();
      showToast('Search history cleared');
    });
    $('btn-clear-history').addEventListener('click', async () => {
      state.history = await window.turbo.clearHistory();
      showToast('Browsing history cleared');
    });
    $('set-search-engine').addEventListener('change', async (e) => {
      state.settings = await window.turbo.updateSettings({ searchEngine: e.target.value });
    });
    $('set-news-enabled').addEventListener('change', async (e) => {
      state.settings = await window.turbo.updateSettings({ newsEnabled: e.target.checked });
      if (e.target.checked) loadNews(false);
      renderViewport();
    });
    $('set-news-lang').addEventListener('change', async (e) => {
      state.settings = await window.turbo.updateSettings({ newsLanguage: e.target.value });
      state.news = [];
      loadNews(true);
    });
    $('set-night-mode').addEventListener('change', async (e) => {
      state.settings = await window.turbo.updateSettings({ nightMode: e.target.checked });
      applyTheme();
    });
    $('btn-reset-speeddial').addEventListener('click', async () => {
      state.speedDial = await window.turbo.resetSpeedDial();
      renderSpeedDial();
      showToast('Speed Dial reset to defaults');
    });

    // Global Keyboard Shortcuts
    window.addEventListener('keydown', (e) => {
      const mod = e.ctrlKey || e.metaKey;
      if (e.key === 'Escape') {
        if (!$('modal-backdrop').classList.contains('hidden')) $('modal-backdrop').classList.add('hidden');
        else if (state.openOverlay) closeOverlay();
      } else if (mod && e.key.toLowerCase() === 't') {
        e.preventDefault();
        createTab({ url: HOME_URL });
      } else if (mod && e.shiftKey && e.key.toLowerCase() === 'n') {
        e.preventDefault();
        createTab({ url: HOME_URL, incognito: true });
      } else if (mod && e.key.toLowerCase() === 'w') {
        e.preventDefault();
        if (state.activeTabId) closeTab(state.activeTabId);
      } else if (mod && e.key.toLowerCase() === 'l') {
        e.preventDefault();
        $('address-input').focus();
        $('address-input').select();
      } else if ((mod && e.key.toLowerCase() === 'r') || e.key === 'F5') {
        e.preventDefault();
        $('btn-reload').click();
      } else if (mod && e.key.toLowerCase() === 'j') {
        e.preventDefault();
        openOverlay('downloads');
      } else if (mod && e.key.toLowerCase() === 'h') {
        e.preventDefault();
        openOverlay('history');
      } else if (mod && e.key === ',') {
        e.preventDefault();
        openOverlay('settings');
      } else if (e.altKey && e.key === 'ArrowLeft') {
        $('btn-back').click();
      } else if (e.altKey && e.key === 'ArrowRight') {
        $('btn-forward').click();
      }
    });

    // Main-process push events
    window.turbo.onDownloadsUpdate((list) => {
      state.downloads = list;
      updateToolbar();
      if (state.openOverlay === 'downloads') renderDownloads();
    });
    window.turbo.onDownloadCompleted((task) => {
      showToast(`Completed: ${task.fileName}`);
    });
    window.turbo.onDownloadExpired((ev) => {
      openExpiredPopup(ev);
    });
    window.turbo.onDownloadIntercepted((info) => {
      openConfirmDownloadModal(info);
    });
    window.turbo.onAdsBlocked((count) => {
      state.adsBlockedCount = count;
      $('ads-blocked-badge').textContent = String(count);
    });
    window.turbo.onOpenUrlInNewTab(({ url, fromSource }) => {
      createTab({ url, mainSiteUrl: fromSource || url, activate: true });
    });
  }

  async function boot() {
    const init = await window.turbo.init();
    state.settings = init.settings || {};
    state.speedDial = init.speedDial || [];
    state.bookmarks = init.bookmarks || [];
    state.history = init.history || [];
    state.searchHistory = init.searchHistory || [];
    state.downloads = init.downloads || [];
    state.adsBlockedCount = init.adsBlockedCount || 0;

    applyTheme();
    wireEvents();

    if (Array.isArray(init.tabs) && init.tabs.length > 0) {
      for (const saved of init.tabs) {
        createTab({ url: saved.url || HOME_URL, title: saved.title || 'Tab', mainSiteUrl: saved.mainSiteUrl, activate: false });
      }
      state.activeTabId = state.tabs[0].id;
    } else {
      createTab({ url: HOME_URL, title: 'New Tab', activate: true });
    }
    renderTabs();
    renderViewport();
    loadNews(false);
  }

  boot();
})();

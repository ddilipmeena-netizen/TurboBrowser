'use strict';

const fs = require('node:fs');
const path = require('node:path');
const http = require('node:http');
const https = require('node:https');
const { EventEmitter } = require('node:events');
const {
  guessFileName,
  chooseBestFileName,
  resolveGoogleDriveDownloadUrl,
  sanitizeFileName,
} = require('./url-utils');

const {
  isAllowedHttpUrl,
  isPathInsideDir,
} = require('./security');

const DEFAULT_UA =
  'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/156.0.0.0 Safari/537.36';

const HARD_EXPIRY_CODES = new Set([401, 403, 404, 410, 416]);

function pickClient(urlStr) {
  if (!isAllowedHttpUrl(urlStr)) {
    throw new Error('Blocked unsupported URL scheme (only http/https allowed)');
  }
  return urlStr.startsWith('https://') ? https : http;
}

function buildHeaders({ referer, cookies, userAgent, range } = {}) {
  const headers = {
    'User-Agent': userAgent || DEFAULT_UA,
    Accept: '*/*',
    'Accept-Encoding': 'identity',
  };
  if (referer && isAllowedHttpUrl(referer)) headers.Referer = referer;
  if (cookies) headers.Cookie = cookies;
  if (range) headers.Range = range;
  return headers;
}

function resolveUniqueFilePath(dir, fileName) {
  fs.mkdirSync(dir, { recursive: true });
  const baseDir = path.resolve(dir);
  const rawBase = path.basename(sanitizeFileName(fileName) || 'download');
  const clean = rawBase && rawBase !== '.' && rawBase !== '..' ? rawBase : 'download';
  const ext = path.extname(clean);
  const base = ext ? clean.slice(0, -ext.length) : clean;
  let candidate = path.join(baseDir, clean);
  let i = 1;
  while (fs.existsSync(candidate)) {
    candidate = path.join(baseDir, `${base} (${i})${ext}`);
    i += 1;
  }
  if (!isPathInsideDir(candidate, baseDir)) {
    throw new Error('Refusing unsafe download target path');
  }
  return candidate;
}

function probeUrl(rawUrl, options = {}, redirectCount = 0) {
  const targetUrl = resolveGoogleDriveDownloadUrl(rawUrl);
  if (!isAllowedHttpUrl(targetUrl)) {
    return Promise.reject(new Error('Blocked unsupported URL scheme (only http/https allowed)'));
  }
  if (redirectCount > 10) {
    return Promise.reject(new Error('Too many redirects'));
  }

  const makeRequest = (method, extraHeaders = {}) =>
    new Promise((resolve, reject) => {
      let parsed;
      try {
        parsed = new URL(targetUrl);
      } catch {
        reject(new Error('Invalid URL'));
        return;
      }
      const client = pickClient(targetUrl);
      const req = client.request(
        parsed,
        {
          method,
          headers: buildHeaders({ ...options, ...extraHeaders }),
          timeout: 20000,
        },
        (res) => resolve({ res, req })
      );
      req.on('error', reject);
      req.on('timeout', () => req.destroy(new Error('Connection timed out')));
      req.end();
    });

  return (async () => {
    let headName = '';
    try {
      const { res } = await makeRequest('HEAD');
      if (res.statusCode >= 300 && res.statusCode < 400 && res.headers.location) {
        res.resume();
        const nextUrl = new URL(res.headers.location, targetUrl).toString();
        return probeUrl(nextUrl, options, redirectCount + 1);
      }
      headName = guessFileName(targetUrl, res.headers['content-disposition'], res.headers['content-type']);
      if (res.statusCode >= 200 && res.statusCode < 300) {
        const len = Number(res.headers['content-length'] || -1);
        const acceptRanges = String(res.headers['accept-ranges'] || '').toLowerCase();
        const supportsRanges = acceptRanges.includes('bytes') && len > 0;
        res.resume();
        return {
          finalUrl: targetUrl,
          statusCode: res.statusCode,
          fileName: headName,
          mimeType: String(res.headers['content-type'] || '').split(';')[0].trim(),
          totalBytes: Number.isFinite(len) && len > 0 ? len : -1,
          supportsRanges,
          eTag: res.headers.etag || null,
          lastModified: res.headers['last-modified'] || null,
        };
      }
      if (HARD_EXPIRY_CODES.has(res.statusCode)) {
        res.resume();
        return {
          finalUrl: targetUrl,
          statusCode: res.statusCode,
          expired: true,
          fileName: headName || guessFileName(targetUrl),
          mimeType: '',
          totalBytes: -1,
          supportsRanges: false,
          eTag: null,
          lastModified: null,
        };
      }
      res.resume();
    } catch {
      // Fall back to GET with Range: bytes=0-0
    }

    const { res, req } = await makeRequest('GET', { range: 'bytes=0-0' });
    if (res.statusCode >= 300 && res.statusCode < 400 && res.headers.location) {
      res.resume();
      const nextUrl = new URL(res.headers.location, targetUrl).toString();
      return probeUrl(nextUrl, options, redirectCount + 1);
    }
    const statusCode = res.statusCode || 0;
    const contentDisp = res.headers['content-disposition'];
    const contentType = String(res.headers['content-type'] || '').split(';')[0].trim();
    const contentRange = res.headers['content-range'];
    let totalBytes = -1;
    let supportsRanges = false;
    if (statusCode === 206 && contentRange) {
      const m = String(contentRange).match(/\/(\d+)\s*$/);
      if (m) totalBytes = Number(m[1]);
      supportsRanges = totalBytes > 0;
    } else if (statusCode === 200) {
      const len = Number(res.headers['content-length'] || -1);
      totalBytes = Number.isFinite(len) && len > 0 ? len : -1;
      supportsRanges = String(res.headers['accept-ranges'] || '').toLowerCase().includes('bytes') && totalBytes > 0;
    }
    const getName = guessFileName(targetUrl, contentDisp, contentType);
    const fileName = chooseBestFileName(headName, getName, contentType);
    const eTag = res.headers.etag || null;
    const lastModified = res.headers['last-modified'] || null;
    res.destroy();
    req.destroy();

    if (HARD_EXPIRY_CODES.has(statusCode)) {
      return {
        finalUrl: targetUrl,
        statusCode,
        expired: true,
        fileName,
        mimeType: contentType,
        totalBytes: -1,
        supportsRanges: false,
        eTag: null,
        lastModified: null,
      };
    }
    if (statusCode < 200 || statusCode >= 300) {
      throw new Error(`Server returned HTTP ${statusCode}`);
    }
    return {
      finalUrl: targetUrl,
      statusCode,
      fileName,
      mimeType: contentType,
      totalBytes,
      supportsRanges,
      eTag,
      lastModified,
    };
  })();
}

function buildSegments(totalBytes, connections) {
  if (!totalBytes || totalBytes <= 0 || connections <= 1) {
    return [{ index: 0, start: 0, end: totalBytes > 0 ? totalBytes - 1 : -1, downloaded: 0, done: false }];
  }
  const count = Math.min(Math.max(1, connections), 32, Math.max(1, Math.floor(totalBytes / 65536) || 1));
  const chunk = Math.floor(totalBytes / count);
  const segs = [];
  for (let i = 0; i < count; i += 1) {
    const start = i * chunk;
    const end = i === count - 1 ? totalBytes - 1 : (i + 1) * chunk - 1;
    segs.push({ index: i, start, end, downloaded: 0, done: false });
  }
  return segs;
}

class DownloadManager extends EventEmitter {
  constructor({ persistPath, getDownloadDir, getSettings }) {
    super();
    this.persistPath = persistPath;
    this.getDownloadDir = getDownloadDir;
    this.getSettings = getSettings;
    this.tasks = new Map();
    this.activeControllers = new Map(); // id -> { aborted, requests: Set }
    this.speedSamples = new Map(); // id -> { lastBytes, lastAt, bps }
    this.nextId = 1;
    this.loadState();
    this._ticker = setInterval(() => this._emitProgressTick(), 350);
    if (this._ticker.unref) this._ticker.unref();
  }

  destroy() {
    clearInterval(this._ticker);
    for (const id of this.activeControllers.keys()) {
      this._abortTask(id);
    }
    this.saveState();
  }

  loadState() {
    if (!this.persistPath) return;
    try {
      if (!fs.existsSync(this.persistPath)) return;
      const raw = JSON.parse(fs.readFileSync(this.persistPath, 'utf8'));
      const list = Array.isArray(raw.tasks) ? raw.tasks : [];
      this.nextId = Number(raw.nextId) || 1;
      for (const t of list) {
        if (t.status === 'DOWNLOADING' || t.status === 'CONNECTING') {
          t.status = 'PAUSED';
        }
        t.speedBps = 0;
        this.tasks.set(t.id, t);
        if (t.id >= this.nextId) this.nextId = t.id + 1;
      }
    } catch { /* ignore corrupt state */ }
  }

  saveState() {
    if (!this.persistPath) return;
    try {
      fs.mkdirSync(path.dirname(this.persistPath), { recursive: true });
      const data = {
        nextId: this.nextId,
        tasks: Array.from(this.tasks.values()).map((t) => ({ ...t, speedBps: 0 })),
      };
      fs.writeFileSync(this.persistPath, JSON.stringify(data, null, 2), 'utf8');
    } catch { /* ignore */ }
  }

  list() {
    return Array.from(this.tasks.values()).sort((a, b) => b.updatedAt - a.updatedAt);
  }

  get(id) {
    return this.tasks.get(Number(id)) || null;
  }

  async addDownload({ url, fileName, pageUrl, connections, referer, cookies, userAgent, startImmediately = true }) {
    const cleanUrl = resolveGoogleDriveDownloadUrl(String(url || '').trim());
    if (!isAllowedHttpUrl(cleanUrl)) {
      throw new Error('Blocked unsupported URL scheme (only http/https allowed)');
    }
    const settings = this.getSettings();
    const id = this.nextId++;
    const now = Date.now();
    const initialName = sanitizeFileName(fileName) || guessFileName(cleanUrl);
    const task = {
      id,
      url: cleanUrl,
      originalUrl: String(url || '').trim(),
      pageUrl: pageUrl || null,
      fileName: initialName,
      filePath: '',
      mimeType: '',
      totalBytes: -1,
      downloadedBytes: 0,
      supportsRanges: false,
      eTag: null,
      lastModified: null,
      connections: Math.min(Math.max(1, Number(connections) || settings.defaultConnections || 16), 32),
      segments: [],
      status: 'PAUSED',
      speedBps: 0,
      errorMessage: null,
      referer: referer || pageUrl || null,
      cookies: cookies || null,
      userAgent: userAgent || DEFAULT_UA,
      createdAt: now,
      updatedAt: now,
    };
    this.tasks.set(id, task);
    this.saveState();
    this.emit('update', this.list());
    if (startImmediately) {
      this.start(id);
    }
    return task;
  }

  _abortTask(id) {
    const ctrl = this.activeControllers.get(id);
    if (!ctrl) return;
    ctrl.aborted = true;
    for (const req of ctrl.requests) {
      try { req.destroy(); } catch { /* ignore */ }
    }
    ctrl.requests.clear();
    this.activeControllers.delete(id);
  }

  pause(id) {
    const numId = Number(id);
    const task = this.tasks.get(numId);
    if (!task) return;
    this._abortTask(numId);
    if (task.status === 'DOWNLOADING' || task.status === 'CONNECTING') {
      task.status = 'PAUSED';
      task.speedBps = 0;
      task.updatedAt = Date.now();
      this.saveState();
      this.emit('update', this.list());
    }
  }

  pauseAll() {
    for (const t of this.tasks.values()) {
      if (t.status === 'DOWNLOADING' || t.status === 'CONNECTING') {
        this.pause(t.id);
      }
    }
  }

  resume(id) {
    return this.start(Number(id));
  }

  resumeAll() {
    for (const t of this.tasks.values()) {
      if (t.status === 'PAUSED' || t.status === 'FAILED') {
        this.start(t.id);
      }
    }
  }

  async delete(id, deleteFile = true) {
    const numId = Number(id);
    const task = this.tasks.get(numId);
    if (!task) return { freedBytes: 0 };
    this._abortTask(numId);
    let freedBytes = 0;
    if (deleteFile && task.filePath && fs.existsSync(task.filePath)) {
      try {
        freedBytes = fs.statSync(task.filePath).size;
        fs.unlinkSync(task.filePath);
      } catch { /* ignore */ }
    }
    this.tasks.delete(numId);
    this.speedSamples.delete(numId);
    this.saveState();
    this.emit('update', this.list());
    return { freedBytes, fileName: task.fileName };
  }

  async clearCompleted(deleteFiles = false) {
    const done = Array.from(this.tasks.values()).filter((t) => t.status === 'COMPLETED');
    let freedBytes = 0;
    for (const t of done) {
      const res = await this.delete(t.id, deleteFiles);
      freedBytes += res.freedBytes;
    }
    return { count: done.length, freedBytes };
  }

  async validateAndReplaceLink(id, newUrl, { referer, cookies, restartFromZero = false } = {}) {
    if (!isAllowedHttpUrl(newUrl)) {
      throw new Error('Blocked unsupported URL scheme (only http/https allowed)');
    }
    const numId = Number(id);
    const task = this.tasks.get(numId);
    if (!task) throw new Error('Download not found');
    this.pause(numId);

    const probe = await probeUrl(newUrl, {
      referer: referer || task.referer || task.pageUrl,
      cookies: cookies || task.cookies,
      userAgent: task.userAgent,
    });
    if (probe.expired) {
      throw new Error(`New link is already expired (HTTP ${probe.statusCode})`);
    }
    const sizeMatches = task.totalBytes <= 0 || probe.totalBytes <= 0 || task.totalBytes === probe.totalBytes;
    const eTagMatches = !task.eTag || !probe.eTag || task.eTag === probe.eTag;
    const canResume = !restartFromZero && probe.supportsRanges && sizeMatches && task.downloadedBytes > 0;

    task.url = probe.finalUrl;
    task.originalUrl = String(newUrl).trim();
    if (referer) task.referer = referer;
    if (cookies) task.cookies = cookies;
    task.eTag = probe.eTag || task.eTag;
    task.lastModified = probe.lastModified || task.lastModified;
    task.supportsRanges = probe.supportsRanges;
    if (probe.mimeType) task.mimeType = probe.mimeType;
    if (!canResume) {
      task.totalBytes = probe.totalBytes;
      task.downloadedBytes = 0;
      task.segments = buildSegments(probe.totalBytes, probe.supportsRanges ? task.connections : 1);
      if (task.filePath && fs.existsSync(task.filePath)) {
        try { fs.unlinkSync(task.filePath); } catch { /* ignore */ }
      }
      task.fileName = chooseBestFileName(task.fileName, probe.fileName, probe.mimeType);
      task.filePath = '';
    }
    task.errorMessage = null;
    task.status = 'PAUSED';
    task.updatedAt = Date.now();
    this.saveState();
    this.emit('update', this.list());

    this.start(numId);
    return { canResume, sizeMatches, eTagMatches, probe };
  }

  async start(id) {
    const task = this.tasks.get(id);
    if (!task || task.status === 'COMPLETED') return;
    if (this.activeControllers.has(id)) return;

    const ctrl = { aborted: false, requests: new Set() };
    this.activeControllers.set(id, ctrl);
    task.status = 'CONNECTING';
    task.errorMessage = null;
    task.updatedAt = Date.now();
    this.emit('update', this.list());

    const settings = this.getSettings();
    const maxRetries = Math.min(Math.max(1, Number(settings.maxRetries) || 2), 10);

    try {
      // Probe if we don't have file metadata / segments yet
      let probe = null;
      const needsProbe = !task.filePath || task.segments.length === 0;
      if (needsProbe) {
        let lastErr = null;
        for (let attempt = 0; attempt <= Math.min(2, maxRetries); attempt += 1) {
          if (ctrl.aborted) return;
          try {
            probe = await probeUrl(task.url, {
              referer: task.referer,
              cookies: task.cookies,
              userAgent: task.userAgent,
            });
            break;
          } catch (err) {
            lastErr = err;
            await this._sleep(attempt === 0 ? 1000 : 2000);
          }
        }
        if (ctrl.aborted) return;
        if (!probe) throw lastErr || new Error('Failed to connect to server');

        if (probe.expired) {
          this._markExpired(task, `Server returned HTTP ${probe.statusCode}`, true);
          return;
        }

        const bestName = chooseBestFileName(task.fileName, probe.fileName, probe.mimeType || task.mimeType);
        task.url = probe.finalUrl;
        task.fileName = path.basename(resolveUniqueFilePath(this.getDownloadDir(), bestName));
        task.filePath = path.join(this.getDownloadDir(), task.fileName);
        task.mimeType = probe.mimeType || task.mimeType;
        task.totalBytes = probe.totalBytes;
        task.supportsRanges = probe.supportsRanges;
        task.eTag = probe.eTag;
        task.lastModified = probe.lastModified;
        task.segments = buildSegments(probe.totalBytes, probe.supportsRanges ? task.connections : 1);
        task.downloadedBytes = 0;
      }

      // Open (or create) target file for random-access parallel writes
      fs.mkdirSync(path.dirname(task.filePath), { recursive: true });
      const fd = fs.openSync(task.filePath, fs.existsSync(task.filePath) ? 'r+' : 'w+');

      try {
        task.status = 'DOWNLOADING';
        task.updatedAt = Date.now();
        this.speedSamples.set(id, { lastBytes: task.downloadedBytes, lastAt: Date.now(), bps: 0 });
        this.saveState();
        this.emit('update', this.list());

        const pending = task.segments.filter((s) => !s.done);
        let expiredError = null;

        await Promise.all(
          pending.map(async (seg) => {
            for (let attempt = 0; attempt <= maxRetries; attempt += 1) {
              if (ctrl.aborted) return;
              try {
                await this._downloadSegment(task, seg, fd, ctrl);
                return;
              } catch (err) {
                if (ctrl.aborted) return;
                if (err.isExpired) {
                  expiredError = err;
                  // Wait slightly and retry only once or twice on hard expiry
                  if (attempt < 1) {
                    await this._sleep(1500);
                    continue;
                  }
                  throw err;
                }
                if (attempt >= maxRetries) throw err;
                await this._sleep(Math.min(4000, 1200 * (attempt + 1)));
              }
            }
          })
        );

        if (ctrl.aborted) return;
        if (expiredError) {
          this._markExpired(task, expiredError.message, true);
          return;
        }

        // Verify all segments completed
        const totalWritten = task.segments.reduce((acc, s) => acc + s.downloaded, 0);
        task.downloadedBytes = totalWritten;
        if (task.totalBytes > 0 && totalWritten < task.totalBytes) {
          throw new Error(`Incomplete download (${totalWritten}/${task.totalBytes} bytes)`);
        }

        task.status = 'COMPLETED';
        task.speedBps = 0;
        if (task.totalBytes <= 0) task.totalBytes = totalWritten;
        task.updatedAt = Date.now();
        this.saveState();
        this.emit('completed', { ...task });
        this.emit('update', this.list());
      } finally {
        try { fs.closeSync(fd); } catch { /* ignore */ }
      }
    } catch (err) {
      if (ctrl.aborted) return;
      if (err && err.isExpired) {
        this._markExpired(task, err.message, true);
      } else {
        task.status = 'FAILED';
        task.speedBps = 0;
        task.errorMessage = err ? err.message : 'Download failed';
        task.updatedAt = Date.now();
        this.saveState();
        this.emit('update', this.list());
        if (this.getSettings().promptRefreshOnExpire && task.pageUrl) {
          this.emit('expired', {
            taskId: task.id,
            fileName: task.fileName,
            reason: task.errorMessage,
            pageUrl: task.pageUrl,
            downloadedBytes: task.downloadedBytes,
            totalBytes: task.totalBytes,
            isHardExpiry: false,
          });
        }
      }
    } finally {
      this.activeControllers.delete(id);
    }
  }

  _markExpired(task, reason, isHardExpiry) {
    task.status = 'EXPIRED';
    task.speedBps = 0;
    task.errorMessage = reason;
    task.updatedAt = Date.now();
    this.saveState();
    this.emit('update', this.list());
    this.emit('expired', {
      taskId: task.id,
      fileName: task.fileName,
      reason,
      pageUrl: task.pageUrl,
      downloadedBytes: task.downloadedBytes,
      totalBytes: task.totalBytes,
      isHardExpiry,
    });
  }

  _downloadSegment(task, seg, fd, ctrl, redirectCount = 0) {
    return new Promise((resolve, reject) => {
      if (ctrl.aborted) return resolve();
      if (redirectCount > 10) return reject(new Error('Too many redirects'));

      const startOffset = seg.start + seg.downloaded;
      if (seg.end >= 0 && startOffset > seg.end) {
        seg.done = true;
        return resolve();
      }

      const rangeHeader =
        task.supportsRanges && seg.end >= 0 ? `bytes=${startOffset}-${seg.end}` : undefined;
      const client = pickClient(task.url);
      let parsed;
      try {
        parsed = new URL(task.url);
      } catch {
        return reject(new Error('Invalid download URL'));
      }

      const req = client.request(
        parsed,
        {
          method: 'GET',
          headers: buildHeaders({
            referer: task.referer,
            cookies: task.cookies,
            userAgent: task.userAgent,
            range: rangeHeader,
          }),
          timeout: 30000,
        },
        (res) => {
          const code = res.statusCode || 0;
          if (code >= 300 && code < 400 && res.headers.location) {
            res.resume();
            ctrl.requests.delete(req);
            const nextUrl = new URL(res.headers.location, task.url).toString();
            if (!isAllowedHttpUrl(nextUrl)) {
              return reject(new Error('Blocked redirect to unsupported URL scheme'));
            }
            const cloneTask = { ...task, url: nextUrl };
            this._downloadSegment(cloneTask, seg, fd, ctrl, redirectCount + 1).then(resolve, reject);
            return;
          }
          if (HARD_EXPIRY_CODES.has(code)) {
            res.resume();
            ctrl.requests.delete(req);
            const err = new Error(`Link expired (HTTP ${code})`);
            err.isExpired = true;
            return reject(err);
          }
          if (code !== 200 && code !== 206) {
            res.resume();
            ctrl.requests.delete(req);
            return reject(new Error(`Server returned HTTP ${code}`));
          }

          let position = startOffset;
          if (code === 200 && seg.downloaded > 0) {
            // Server ignored Range header; restart this single stream from 0
            seg.downloaded = 0;
            position = seg.start;
          }

          res.on('data', (chunk) => {
            if (ctrl.aborted) {
              req.destroy();
              return;
            }
            try {
              fs.writeSync(fd, chunk, 0, chunk.length, position);
              position += chunk.length;
              seg.downloaded += chunk.length;
              task.downloadedBytes = task.segments.reduce((acc, s) => acc + s.downloaded, 0);
            } catch (writeErr) {
              req.destroy(writeErr);
            }
          });
          res.on('end', () => {
            ctrl.requests.delete(req);
            if (ctrl.aborted) return resolve();
            if (seg.end >= 0 && seg.start + seg.downloaded <= seg.end) {
              return reject(new Error('Connection closed early'));
            }
            seg.done = true;
            resolve();
          });
          res.on('error', (err) => {
            ctrl.requests.delete(req);
            reject(err);
          });
        }
      );

      ctrl.requests.add(req);
      req.on('timeout', () => req.destroy(new Error('Connection timed out')));
      req.on('error', (err) => {
        ctrl.requests.delete(req);
        if (ctrl.aborted) return resolve();
        reject(err);
      });
      req.end();
    });
  }

  _emitProgressTick() {
    let anyActive = false;
    const now = Date.now();
    for (const t of this.tasks.values()) {
      if (t.status === 'DOWNLOADING') {
        anyActive = true;
        const sample = this.speedSamples.get(t.id) || { lastBytes: t.downloadedBytes, lastAt: now, bps: 0 };
        const dt = (now - sample.lastAt) / 1000;
        if (dt >= 0.3) {
          const delta = Math.max(0, t.downloadedBytes - sample.lastBytes);
          const instant = delta / dt;
          t.speedBps = sample.bps > 0 ? sample.bps * 0.65 + instant * 0.35 : instant;
          this.speedSamples.set(t.id, { lastBytes: t.downloadedBytes, lastAt: now, bps: t.speedBps });
        }
      }
    }
    if (anyActive) {
      this.emit('update', this.list());
    }
  }

  _sleep(ms) {
    return new Promise((r) => setTimeout(r, ms));
  }
}

module.exports = {
  DEFAULT_UA,
  probeUrl,
  buildSegments,
  DownloadManager,
};

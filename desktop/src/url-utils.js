'use strict';

const path = require('node:path');

const MIME_EXTENSIONS = {
  'video/mp4': '.mp4',
  'video/x-matroska': '.mkv',
  'video/webm': '.webm',
  'video/quicktime': '.mov',
  'video/x-msvideo': '.avi',
  'audio/mpeg': '.mp3',
  'audio/mp4': '.m4a',
  'audio/flac': '.flac',
  'audio/ogg': '.ogg',
  'audio/wav': '.wav',
  'application/pdf': '.pdf',
  'application/zip': '.zip',
  'application/x-7z-compressed': '.7z',
  'application/x-rar-compressed': '.rar',
  'application/vnd.rar': '.rar',
  'application/gzip': '.gz',
  'application/x-tar': '.tar',
  'application/x-iso9660-image': '.iso',
  'application/vnd.android.package-archive': '.apk',
  'application/x-msdownload': '.exe',
  'application/octet-stream': '',
  'image/png': '.png',
  'image/jpeg': '.jpg',
  'image/webp': '.webp',
  'image/gif': '.gif',
  'application/epub+zip': '.epub',
  'application/vnd.openxmlformats-officedocument.wordprocessingml.document': '.docx',
  'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet': '.xlsx',
};

const GENERIC_NAMES = new Set([
  'download', 'file', 'index', 'index.html', 'index.htm', 'index.php',
  'uc', 'dl', 'get', 'stream', 'video', 'media', 'attachment', 'bin',
  'download.bin', 'download.php', 'download.html', 'file.bin',
]);

const SEARCH_ENGINES = {
  GOOGLE: { name: 'Google', template: 'https://www.google.com/search?q=%s' },
  DUCKDUCKGO: { name: 'DuckDuckGo', template: 'https://duckduckgo.com/?q=%s' },
  BING: { name: 'Bing', template: 'https://www.bing.com/search?q=%s' },
};

function sanitizeFileName(name) {
  if (!name) return '';
  let clean = String(name)
    .replace(/[\r\n\t\0]/g, ' ')
    .replace(/[<>:"/\\|?*]/g, '_')
    .replace(/\s+/g, ' ')
    .trim();
  clean = clean.replace(/^\.+/, '').replace(/\.+$/, '').trim();
  if (clean.length > 180) {
    const ext = path.extname(clean);
    clean = clean.slice(0, 180 - ext.length) + ext;
  }
  return clean;
}

function isGenericFileName(name) {
  if (!name) return true;
  const trimmed = String(name).trim().toLowerCase();
  if (!trimmed) return true;
  if (GENERIC_NAMES.has(trimmed)) return true;
  const noExt = trimmed.replace(/\.[a-z0-9]{1,5}$/i, '');
  if (['download', 'uc', 'dl', 'file', 'index', 'get'].includes(noExt) && trimmed.endsWith('.bin')) return true;
  return false;
}

function parseContentDispositionFileName(header) {
  if (!header) return '';
  const str = String(header);

  // RFC 5987 filename*=UTF-8'en'encoded%20name.mp4
  const extMatch = str.match(/filename\*\s*=\s*(?:[^']*'[^']*')?([^;\r\n]+)/i);
  if (extMatch && extMatch[1]) {
    const raw = extMatch[1].trim().replace(/^["']|["']$/g, '');
    try {
      const decoded = decodeURIComponent(raw);
      const cleaned = sanitizeFileName(decoded);
      if (cleaned) return cleaned;
    } catch {
      const cleaned = sanitizeFileName(raw);
      if (cleaned) return cleaned;
    }
  }

  // Standard filename="..." or filename=...
  const stdMatch = str.match(/filename\s*=\s*(?:"([^"]+)"|'([^']+)'|([^;\r\n]+))/i);
  const stdRaw = stdMatch ? (stdMatch[1] || stdMatch[2] || stdMatch[3] || '').trim() : '';
  if (stdRaw) {
    let candidate = stdRaw;
    try {
      if (/%[0-9a-fA-F]{2}/.test(candidate)) {
        candidate = decodeURIComponent(candidate);
      }
    } catch { /* ignore */ }
    const cleaned = sanitizeFileName(candidate);
    if (cleaned) return cleaned;
  }

  return '';
}

function extractFileNameFromUrl(rawUrl) {
  if (!rawUrl) return '';
  try {
    const parsed = new URL(rawUrl);
    // Check common query params carrying real filename (S3/R2/Azure/GDrive/CDNs)
    const rcd = parsed.searchParams.get('response-content-disposition') || parsed.searchParams.get('rscd');
    if (rcd) {
      const fromRcd = parseContentDispositionFileName(rcd);
      if (fromRcd && !isGenericFileName(fromRcd)) return fromRcd;
    }
    for (const key of ['filename', 'file', 'name', 'title', 'attname', 'fn', 'dl']) {
      const val = parsed.searchParams.get(key);
      if (val) {
        const cleaned = sanitizeFileName(val);
        if (cleaned && !isGenericFileName(cleaned)) return cleaned;
      }
    }
    const lastSeg = parsed.pathname.split('/').filter(Boolean).pop() || '';
    if (lastSeg) {
      let decoded = lastSeg;
      try { decoded = decodeURIComponent(lastSeg); } catch { /* ignore */ }
      const cleaned = sanitizeFileName(decoded);
      if (cleaned) return cleaned;
    }
  } catch { /* ignore */ }
  return '';
}

function extensionFromMime(mimeType) {
  if (!mimeType) return '';
  const base = String(mimeType).split(';')[0].trim().toLowerCase();
  return MIME_EXTENSIONS[base] || '';
}

function guessFileName(rawUrl, contentDisposition, mimeType) {
  const fromCd = parseContentDispositionFileName(contentDisposition);
  if (fromCd && !isGenericFileName(fromCd)) return ensureExtension(fromCd, mimeType);

  const fromUrl = extractFileNameFromUrl(rawUrl);
  if (fromUrl && !isGenericFileName(fromUrl)) return ensureExtension(fromUrl, mimeType);

  const fallback = fromCd || fromUrl || 'download';
  return ensureExtension(fallback, mimeType);
}

function ensureExtension(name, mimeType) {
  const clean = sanitizeFileName(name) || 'download';
  if (/\.[a-z0-9]{1,6}$/i.test(clean)) return clean;
  const ext = extensionFromMime(mimeType);
  return ext ? `${clean}${ext}` : clean;
}

function chooseBestFileName(existingName, probedName, mimeType) {
  const a = sanitizeFileName(existingName);
  const b = sanitizeFileName(probedName);
  if (!a || isGenericFileName(a)) {
    if (b && !isGenericFileName(b)) return ensureExtension(b, mimeType);
  }
  if (b && !isGenericFileName(b) && (a.length < 3 || !/\.[a-z0-9]{1,6}$/i.test(a))) {
    return ensureExtension(b, mimeType);
  }
  return ensureExtension(a || b || 'download', mimeType);
}

function extractHost(rawUrl) {
  if (!rawUrl) return null;
  try {
    return new URL(rawUrl).hostname.toLowerCase();
  } catch {
    return null;
  }
}

function baseDomain(rawUrl) {
  const host = extractHost(rawUrl);
  if (!host) return null;
  if (/^\d+\.\d+\.\d+\.\d+$/.test(host) || host === 'localhost') return host;
  const parts = host.split('.').filter(Boolean);
  if (parts.length <= 2) return host;
  const twoPartTlds = new Set(['co.in', 'org.in', 'net.in', 'co.uk', 'org.uk', 'com.au', 'co.jp', 'com.br']);
  const tail2 = parts.slice(-2).join('.');
  if (twoPartTlds.has(tail2) && parts.length >= 3) {
    return parts.slice(-3).join('.');
  }
  return tail2;
}

function isTrustedCloudHost(rawUrl) {
  const host = extractHost(rawUrl);
  if (!host) return false;
  const suffixes = [
    'google.com', 'googleapis.com', 'googleusercontent.com', 'gstatic.com',
    'github.com', 'githubusercontent.com', 'microsoft.com', 'onedrive.com',
    'live.com', 'dropbox.com', 'mediafire.com', 'mega.nz', 'archive.org',
  ];
  return suffixes.some((s) => host === s || host.endsWith(`.${s}`));
}

function normalizeUserInput(input, searchEngineKey = 'GOOGLE') {
  const trimmed = String(input || '').trim();
  if (!trimmed || trimmed === 'turbo://home') return 'turbo://home';
  if (/^https?:\/\//i.test(trimmed) || /^about:/i.test(trimmed) || /^file:\/\//i.test(trimmed)) {
    return trimmed;
  }
  // Looks like a domain / localhost / IP
  const noSpaces = !/\s/.test(trimmed);
  if (
    noSpaces &&
    (/^localhost(:\d+)?(\/|$)/i.test(trimmed) ||
      /^\d+\.\d+\.\d+\.\d+(:\d+)?(\/|$)/.test(trimmed) ||
      /^[a-z0-9-]+(\.[a-z0-9-]+)+([/:?#]|$)/i.test(trimmed))
  ) {
    const scheme = /^(localhost|\d+\.\d+\.\d+\.\d+)/i.test(trimmed) ? 'http://' : 'https://';
    return `${scheme}${trimmed}`;
  }
  const engine = SEARCH_ENGINES[searchEngineKey] || SEARCH_ENGINES.GOOGLE;
  return engine.template.replace('%s', encodeURIComponent(trimmed));
}

function isDirectGoogleDriveUrl(rawUrl) {
  const host = extractHost(rawUrl);
  return host === 'drive.google.com' || host === 'drive.usercontent.google.com';
}

function resolveGoogleDriveDownloadUrl(rawUrl) {
  if (!isDirectGoogleDriveUrl(rawUrl)) return rawUrl;
  try {
    const parsed = new URL(rawUrl);
    if (parsed.hostname === 'drive.usercontent.google.com') return rawUrl;
    const m = parsed.pathname.match(/\/file\/d\/([a-zA-Z0-9_-]+)/);
    const id = (m && m[1]) || parsed.searchParams.get('id');
    if (id) {
      return `https://drive.usercontent.google.com/download?id=${encodeURIComponent(id)}&export=download&confirm=t`;
    }
  } catch { /* ignore */ }
  return rawUrl;
}

function formatBytes(bytes) {
  if (bytes == null || !Number.isFinite(bytes) || bytes < 0) return 'Unknown';
  if (bytes === 0) return '0 B';
  const units = ['B', 'KB', 'MB', 'GB', 'TB'];
  const idx = Math.min(Math.floor(Math.log(bytes) / Math.log(1024)), units.length - 1);
  const val = bytes / Math.pow(1024, idx);
  return `${val >= 100 || idx === 0 ? val.toFixed(0) : val.toFixed(1)} ${units[idx]}`;
}

function formatSpeed(bps) {
  if (!bps || bps <= 0) return '0 KB/s';
  return `${formatBytes(bps)}/s`;
}

function formatEta(remainingBytes, bps) {
  if (!remainingBytes || remainingBytes <= 0 || !bps || bps <= 0) return '--';
  const secs = Math.ceil(remainingBytes / bps);
  if (secs < 60) return `${secs}s`;
  const mins = Math.floor(secs / 60);
  if (mins < 60) return `${mins}m ${secs % 60}s`;
  return `${Math.floor(mins / 60)}h ${mins % 60}m`;
}

module.exports = {
  SEARCH_ENGINES,
  sanitizeFileName,
  isGenericFileName,
  parseContentDispositionFileName,
  extractFileNameFromUrl,
  extensionFromMime,
  guessFileName,
  chooseBestFileName,
  extractHost,
  baseDomain,
  isTrustedCloudHost,
  normalizeUserInput,
  resolveGoogleDriveDownloadUrl,
  formatBytes,
  formatSpeed,
  formatEta,
};

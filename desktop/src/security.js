'use strict';

const path = require('node:path');

const EXECUTABLE_EXTENSIONS = new Set([
  '.exe', '.msi', '.msp', '.bat', '.cmd', '.ps1', '.vbs', '.vbe', '.js', '.jse',
  '.wsf', '.wsh', '.scr', '.pif', '.com', '.reg', '.hta',
  '.appimage', '.deb', '.rpm', '.sh', '.run', '.bin', '.elf',
  '.dmg', '.pkg', '.command', '.jar', '.apk', '.xapk',
]);

const ALLOWED_PERMISSIONS = new Set([
  'fullscreen',
  'clipboard-sanitized-write',
]);

function isAllowedHttpUrl(rawUrl) {
  if (!rawUrl || typeof rawUrl !== 'string') return false;
  try {
    const parsed = new URL(rawUrl.trim());
    return (parsed.protocol === 'http:' || parsed.protocol === 'https:') && Boolean(parsed.hostname);
  } catch {
    return false;
  }
}

function isExecutableFileName(filePathOrName) {
  if (!filePathOrName || typeof filePathOrName !== 'string') return false;
  const ext = path.extname(filePathOrName.trim()).toLowerCase();
  return EXECUTABLE_EXTENSIONS.has(ext);
}

function isPathInsideDir(targetPath, baseDir) {
  if (!targetPath || !baseDir) return false;
  const resolvedTarget = path.resolve(targetPath);
  const resolvedBase = path.resolve(baseDir);
  if (resolvedTarget === resolvedBase) return false;
  const rel = path.relative(resolvedBase, resolvedTarget);
  return Boolean(rel) && !rel.startsWith('..') && !path.isAbsolute(rel);
}

function isSafeOpenPath(filePath, allowedPaths = [], downloadDir = '') {
  if (!filePath || typeof filePath !== 'string') return false;
  const resolved = path.resolve(filePath);
  if (Array.isArray(allowedPaths)) {
    for (const p of allowedPaths) {
      if (p && path.resolve(p) === resolved) return true;
    }
  }
  if (downloadDir && isPathInsideDir(resolved, downloadDir)) {
    return true;
  }
  return false;
}

function isAllowedPermission(permission) {
  return ALLOWED_PERMISSIONS.has(String(permission || ''));
}

function sanitizeGuestWebPreferences(webPreferences) {
  if (!webPreferences || typeof webPreferences !== 'object') return {};
  delete webPreferences.preload;
  delete webPreferences.preloadURL;
  webPreferences.nodeIntegration = false;
  webPreferences.nodeIntegrationInSubFrames = false;
  webPreferences.contextIsolation = true;
  webPreferences.webSecurity = true;
  webPreferences.allowRunningInsecureContent = false;
  webPreferences.sandbox = true;
  webPreferences.enableBlinkFeatures = '';
  return webPreferences;
}

module.exports = {
  EXECUTABLE_EXTENSIONS,
  ALLOWED_PERMISSIONS,
  isAllowedHttpUrl,
  isExecutableFileName,
  isPathInsideDir,
  isSafeOpenPath,
  isAllowedPermission,
  sanitizeGuestWebPreferences,
};

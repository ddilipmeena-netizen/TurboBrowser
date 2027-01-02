'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const path = require('node:path');
const fs = require('node:fs');
const os = require('node:os');

const sec = require('../src/security');
const { probeUrl, DownloadManager } = require('../src/download-engine');

test('isAllowedHttpUrl accepts only http/https with host', () => {
  assert.equal(sec.isAllowedHttpUrl('https://example.com/file.mp4'), true);
  assert.equal(sec.isAllowedHttpUrl('http://127.0.0.1:8080/test'), true);
  assert.equal(sec.isAllowedHttpUrl('file:///etc/passwd'), false);
  assert.equal(sec.isAllowedHttpUrl('javascript:alert(1)'), false);
  assert.equal(sec.isAllowedHttpUrl('data:text/html,<script>alert(1)</script>'), false);
  assert.equal(sec.isAllowedHttpUrl('ftp://example.com/file'), false);
  assert.equal(sec.isAllowedHttpUrl(''), false);
});

test('isSafeOpenPath prevents path traversal outside downloads folder', () => {
  const base = path.join(os.tmpdir(), 'turbo-safe-open-test');
  const inside = path.join(base, 'video.mp4');
  const outside = path.join(os.tmpdir(), 'evil.sh');
  const traversal = path.join(base, '..', 'evil.sh');

  assert.equal(sec.isPathInsideDir(inside, base), true);
  assert.equal(sec.isPathInsideDir(outside, base), false);
  assert.equal(sec.isPathInsideDir(traversal, base), false);
  assert.equal(sec.isPathInsideDir(base, base), false);

  assert.equal(sec.isSafeOpenPath(inside, [], base), true);
  assert.equal(sec.isSafeOpenPath(traversal, [], base), false);
  assert.equal(sec.isSafeOpenPath(outside, [outside], base), true);
  assert.equal(sec.isSafeOpenPath('/etc/shadow', [], base), false);
});

test('isExecutableFileName flags dangerous executable extensions', () => {
  assert.equal(sec.isExecutableFileName('installer.exe'), true);
  assert.equal(sec.isExecutableFileName('setup.MSI'), true);
  assert.equal(sec.isExecutableFileName('Turbo.AppImage'), true);
  assert.equal(sec.isExecutableFileName('script.sh'), true);
  assert.equal(sec.isExecutableFileName('pkg.deb'), true);
  assert.equal(sec.isExecutableFileName('movie.mp4'), false);
  assert.equal(sec.isExecutableFileName('notes.pdf'), false);
});

test('isAllowedPermission denies sensitive device permissions by default', () => {
  assert.equal(sec.isAllowedPermission('fullscreen'), true);
  assert.equal(sec.isAllowedPermission('clipboard-sanitized-write'), true);
  assert.equal(sec.isAllowedPermission('media'), false);
  assert.equal(sec.isAllowedPermission('geolocation'), false);
  assert.equal(sec.isAllowedPermission('usb'), false);
  assert.equal(sec.isAllowedPermission('notifications'), false);
  assert.equal(sec.isAllowedPermission('openExternal'), false);
});

test('sanitizeGuestWebPreferences strips preload and enforces isolation', () => {
  const prefs = {
    preload: '/tmp/evil-preload.js',
    preloadURL: 'file:///tmp/evil.js',
    nodeIntegration: true,
    nodeIntegrationInSubFrames: true,
    contextIsolation: false,
    webSecurity: false,
    allowRunningInsecureContent: true,
    sandbox: false,
    enableBlinkFeatures: 'SomeRiskyFeature',
  };
  sec.sanitizeGuestWebPreferences(prefs);
  assert.equal(prefs.preload, undefined);
  assert.equal(prefs.preloadURL, undefined);
  assert.equal(prefs.nodeIntegration, false);
  assert.equal(prefs.nodeIntegrationInSubFrames, false);
  assert.equal(prefs.contextIsolation, true);
  assert.equal(prefs.webSecurity, true);
  assert.equal(prefs.allowRunningInsecureContent, false);
  assert.equal(prefs.sandbox, true);
  assert.equal(prefs.enableBlinkFeatures, '');
});

test('download-engine rejects non-http/https schemes in probeUrl, addDownload, and validateAndReplaceLink', async () => {
  await assert.rejects(() => probeUrl('file:///etc/passwd'), /unsupported URL scheme/i);
  await assert.rejects(() => probeUrl('javascript:alert(1)'), /unsupported URL scheme/i);

  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'turbo-sec-dm-'));
  const dm = new DownloadManager({
    persistPath: path.join(tmpDir, 'dl.json'),
    getDownloadDir: () => tmpDir,
    getSettings: () => ({ defaultConnections: 4, maxRetries: 1, promptRefreshOnExpire: false }),
  });
  try {
    await assert.rejects(
      () => dm.addDownload({ url: 'file:///etc/passwd', fileName: 'x', startImmediately: false }),
      /unsupported URL scheme/i
    );
    const task = await dm.addDownload({
      url: 'https://example.com/file.bin',
      fileName: 'file.bin',
      startImmediately: false,
    });
    await assert.rejects(
      () => dm.validateAndReplaceLink(task.id, 'javascript:alert(1)'),
      /unsupported URL scheme/i
    );
  } finally {
    dm.destroy();
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const http = require('node:http');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const crypto = require('node:crypto');

const urlUtils = require('../src/url-utils');
const adblocker = require('../src/adblocker');
const { parseRssItems } = require('../src/news-suggest');
const { DownloadManager, buildSegments } = require('../src/download-engine');

test('url-utils resolves proper filenames (RFC 5987, query params, avoids generic download)', () => {
  assert.equal(
    urlUtils.parseContentDispositionFileName("attachment; filename*=UTF-8''My%20Video%20720p.mp4"),
    'My Video 720p.mp4'
  );
  assert.equal(
    urlUtils.guessFileName(
      'https://cdn.example.com/uc?id=123&response-content-disposition=attachment%3Bfilename%3D%22Turbo_Movie.mkv%22',
      null,
      'video/x-matroska'
    ),
    'Turbo_Movie.mkv'
  );
  assert.equal(
    urlUtils.chooseBestFileName('download', 'Real_File.zip', 'application/zip'),
    'Real_File.zip'
  );
  assert.equal(urlUtils.isGenericFileName('download'), true);
  assert.equal(urlUtils.isGenericFileName('Ubuntu-24.04.iso'), false);
  assert.equal(
    urlUtils.resolveGoogleDriveDownloadUrl('https://drive.google.com/file/d/abc123XYZ/view?usp=sharing'),
    'https://drive.usercontent.google.com/download?id=abc123XYZ&export=download&confirm=t'
  );
  assert.equal(urlUtils.baseDomain('https://sub.drive.google.com/foo'), 'google.com');
  assert.equal(urlUtils.normalizeUserInput('hello world', 'GOOGLE'), 'https://www.google.com/search?q=hello%20world');
  assert.equal(urlUtils.normalizeUserInput('github.com'), 'https://github.com');
});

test('adblocker blocks trackers/popups while preserving Google Drive and GitHub', () => {
  assert.equal(adblocker.shouldBlockRequest('https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js', 'https://example.com'), true);
  assert.equal(adblocker.shouldBlockRequest('https://custom-ads.site/banner.js', 'https://example.com', { enabled: true, customDomains: ['custom-ads.site'] }), true);
  assert.equal(adblocker.shouldBlockRequest('https://drive.google.com/drive/my-drive', 'https://drive.google.com'), false);
  assert.equal(adblocker.shouldBlockRequest('https://ssl.gstatic.com/docs/script.js', 'https://drive.google.com'), false);
  assert.equal(adblocker.shouldBlockPopup('https://tracker.popads.net/click.php', 'https://movies.example'), true);
  assert.equal(adblocker.shouldBlockPopup('https://accounts.google.com/signin', 'https://drive.google.com'), false);
});

test('parseRssItems parses and deduplicates Google News RSS entries', () => {
  const xml = `
    <rss><channel>
      <item>
        <title>Breaking News Story - The Hindu</title>
        <link>https://news.example/1</link>
        <pubDate>Fri, 01 Jan 2027 10:00:00 GMT</pubDate>
        <source>The Hindu</source>
      </item>
      <item>
        <title>Duplicate Story - The Hindu</title>
        <link>https://news.example/1</link>
        <source>The Hindu</source>
      </item>
      <item>
        <title><![CDATA[Hindi &amp; Tech Update]]></title>
        <link>https://news.example/2</link>
        <source>BBC Hindi</source>
      </item>
    </channel></rss>`;
  const items = parseRssItems(xml, 10);
  assert.equal(items.length, 2);
  assert.equal(items[0].title, 'Breaking News Story');
  assert.equal(items[1].title, 'Hindi & Tech Update');
});

test('buildSegments splits ranges accurately across connections', () => {
  const segs = buildSegments(1024 * 1024, 8);
  assert.equal(segs.length, 8);
  assert.equal(segs[0].start, 0);
  assert.equal(segs[segs.length - 1].end, 1024 * 1024 - 1);
  for (let i = 1; i < segs.length; i += 1) {
    assert.equal(segs[i].start, segs[i - 1].end + 1);
  }
});

test('DownloadManager performs multi-connection Range download and Change Link resume with identical bytes', async () => {
  const payload = crypto.randomBytes(512 * 1024); // 512 KB
  const expectedHash = crypto.createHash('sha256').update(payload).digest('hex');
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'turbo-dl-test-'));
  let serveV1 = true;

  const server = http.createServer((req, res) => {
    const isV1 = req.url.startsWith('/v1/');
    const isV2 = req.url.startsWith('/v2/');
    if ((isV1 && !serveV1) || (!isV1 && !isV2)) {
      res.writeHead(404);
      res.end('Gone');
      return;
    }
    res.setHeader('Accept-Ranges', 'bytes');
    res.setHeader('Content-Type', 'video/mp4');
    res.setHeader('Content-Disposition', 'attachment; filename="Turbo_Test_Video.mp4"');
    res.setHeader('ETag', '"abc-identical-etag"');

    const range = req.headers.range;
    if (req.method === 'HEAD') {
      res.setHeader('Content-Length', String(payload.length));
      res.writeHead(200);
      res.end();
      return;
    }
    if (range) {
      const m = range.match(/bytes=(\d+)-(\d*)/);
      const start = Number(m[1]);
      const end = m[2] ? Math.min(Number(m[2]), payload.length - 1) : payload.length - 1;
      res.writeHead(206, {
        'Content-Range': `bytes ${start}-${end}/${payload.length}`,
        'Content-Length': String(end - start + 1),
      });
      res.end(payload.subarray(start, end + 1));
      return;
    }
    res.writeHead(200, { 'Content-Length': String(payload.length) });
    res.end(payload);
  });

  await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
  const port = server.address().port;

  const dm = new DownloadManager({
    persistPath: path.join(tmpDir, 'downloads.json'),
    getDownloadDir: () => tmpDir,
    getSettings: () => ({ defaultConnections: 4, maxRetries: 1, promptRefreshOnExpire: true }),
  });

  try {
    // 1. Multi-connection full download from v1
    const donePromise = new Promise((resolve, reject) => {
      dm.once('completed', resolve);
      setTimeout(() => reject(new Error('Timed out waiting for completed download')), 8000);
    });
    const t1 = await dm.addDownload({
      url: `http://127.0.0.1:${port}/v1/file`,
      fileName: 'download',
      connections: 4,
      startImmediately: true,
    });
    const completed = await donePromise;
    assert.equal(completed.fileName, 'Turbo_Test_Video.mp4');
    assert.equal(completed.status, 'COMPLETED');
    const actualHash = crypto.createHash('sha256').update(fs.readFileSync(completed.filePath)).digest('hex');
    assert.equal(actualHash, expectedHash);

    // 2. Delete v1 -> verify expired event triggers, then Change Link to v2
    serveV1 = false;
    const t2 = await dm.addDownload({
      url: `http://127.0.0.1:${port}/v1/file`,
      fileName: 'Resume_Video.mp4',
      connections: 4,
      startImmediately: false,
    });
    const expiredPromise = new Promise((resolve, reject) => {
      dm.once('expired', resolve);
      setTimeout(() => reject(new Error('Timed out waiting for expired event')), 8000);
    });
    dm.start(t2.id);
    const expiredEv = await expiredPromise;
    assert.equal(expiredEv.taskId, t2.id);
    assert.equal(expiredEv.isHardExpiry, true);

    const resumedDone = new Promise((resolve, reject) => {
      dm.once('completed', resolve);
      setTimeout(() => reject(new Error('Timed out waiting for resumed download')), 8000);
    });
    await dm.validateAndReplaceLink(t2.id, `http://127.0.0.1:${port}/v2/file`);
    const completed2 = await resumedDone;
    const hash2 = crypto.createHash('sha256').update(fs.readFileSync(completed2.filePath)).digest('hex');
    assert.equal(hash2, expectedHash);

    // 3. Delete file cleanup
    const delRes = await dm.delete(t1.id, true);
    assert.equal(delRes.freedBytes, payload.length);
    assert.equal(fs.existsSync(completed.filePath), false);
  } finally {
    dm.destroy();
    server.close();
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

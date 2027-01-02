'use strict';

const https = require('node:https');

const NEWS_FEEDS = {
  ENGLISH: 'https://news.google.com/rss?hl=en-IN&gl=IN&ceid=IN:en',
  HINDI: 'https://news.google.com/rss?hl=hi&gl=IN&ceid=IN:hi',
};

const NEWS_CACHE_TTL_MS = 15 * 60 * 1000;
const newsCache = new Map();

function fetchText(url, timeoutMs = 8000) {
  return new Promise((resolve, reject) => {
    const req = https.get(
      url,
      {
        headers: {
          'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36',
        },
        timeout: timeoutMs,
      },
      (res) => {
        if (res.statusCode >= 300 && res.statusCode < 400 && res.headers.location) {
          res.resume();
          fetchText(res.headers.location, timeoutMs).then(resolve, reject);
          return;
        }
        if (res.statusCode !== 200) {
          res.resume();
          reject(new Error(`HTTP ${res.statusCode}`));
          return;
        }
        const chunks = [];
        res.on('data', (c) => chunks.push(c));
        res.on('end', () => resolve(Buffer.concat(chunks).toString('utf8')));
      }
    );
    req.on('error', reject);
    req.on('timeout', () => {
      req.destroy(new Error('Request timed out'));
    });
  });
}

function decodeXmlEntities(str) {
  if (!str) return '';
  return String(str)
    .replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, '$1')
    .replace(/&amp;/g, '&')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&#39;|&apos;/g, "'")
    .replace(/&#(\d+);/g, (_, n) => String.fromCharCode(Number(n)))
    .trim();
}

function parseRssItems(xml, maxItems = 20) {
  if (!xml) return [];
  const items = [];
  const seen = new Set();
  const itemMatches = xml.match(/<item\b[\s\S]*?<\/item>/gi) || [];

  for (const block of itemMatches) {
    const titleMatch = block.match(/<title\b[^>]*>([\s\S]*?)<\/title>/i);
    const linkMatch = block.match(/<link\b[^>]*>([\s\S]*?)<\/link>/i);
    const pubMatch = block.match(/<pubDate\b[^>]*>([\s\S]*?)<\/pubDate>/i);
    const sourceMatch = block.match(/<source\b[^>]*>([\s\S]*?)<\/source>/i);

    let title = decodeXmlEntities(titleMatch ? titleMatch[1] : '');
    const url = decodeXmlEntities(linkMatch ? linkMatch[1] : '');
    const source = decodeXmlEntities(sourceMatch ? sourceMatch[1] : 'Google News');
    const rawDate = decodeXmlEntities(pubMatch ? pubMatch[1] : '');

    if (!title || !url || seen.has(url)) continue;
    seen.add(url);

    // Strip duplicate trailing " - Source Name" from Google News titles
    if (source && title.endsWith(` - ${source}`)) {
      title = title.slice(0, -(` - ${source}`).length).trim();
    }

    let publishedAt = '';
    if (rawDate) {
      const dt = new Date(rawDate);
      if (!Number.isNaN(dt.getTime())) {
        publishedAt = dt.toLocaleString('en-IN', {
          day: 'numeric',
          month: 'short',
          hour: '2-digit',
          minute: '2-digit',
        });
      }
    }

    items.push({ title, url, source, publishedAt });
    if (items.length >= maxItems) break;
  }

  return items;
}

async function fetchLatestNews(language = 'ENGLISH', force = false) {
  const langKey = language === 'HINDI' ? 'HINDI' : 'ENGLISH';
  const cached = newsCache.get(langKey);
  if (!force && cached && Date.now() - cached.at < NEWS_CACHE_TTL_MS) {
    return cached.items;
  }
  const xml = await fetchText(NEWS_FEEDS[langKey], 8000);
  const items = parseRssItems(xml, 20);
  newsCache.set(langKey, { at: Date.now(), items });
  return items;
}

async function fetchGoogleSuggestions(query) {
  const trimmed = String(query || '').trim();
  if (trimmed.length < 2) return [];
  const url = `https://suggestqueries.google.com/complete/search?client=firefox&q=${encodeURIComponent(trimmed)}`;
  try {
    const raw = await fetchText(url, 3500);
    const data = JSON.parse(raw);
    if (Array.isArray(data) && Array.isArray(data[1])) {
      return data[1].filter((s) => typeof s === 'string').slice(0, 6);
    }
  } catch { /* ignore */ }
  return [];
}

module.exports = {
  parseRssItems,
  fetchLatestNews,
  fetchGoogleSuggestions,
};

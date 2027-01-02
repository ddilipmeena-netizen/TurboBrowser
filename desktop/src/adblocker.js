'use strict';

const { extractHost, baseDomain, isTrustedCloudHost } = require('./url-utils');

const BLOCKED_DOMAINS = [
  'doubleclick.net', 'googlesyndication.com', 'googleadservices.com',
  'google-analytics.com', 'googletagmanager.com', 'adservice.google.com',
  'pagead2.googlesyndication.com', 'ads.youtube.com', 'adnxs.com',
  'adsrvr.org', 'advertising.com', 'adsystem.com', 'adroll.com',
  'amazon-adsystem.com', 'taboola.com', 'outbrain.com', 'mgid.com',
  'popads.net', 'popcash.net', 'propellerads.com', 'adsterra.com',
  'highperformanceformat.com', 'highcpmgate.com', 'effectivegatecpm.com',
  'profitableratecpm.com', 'exoclick.com', 'juicyads.com', 'trafficjunky.com',
  'trafficstars.com', 'onclickmax.com', 'onclickalgo.com', 'onclickperformance.com',
  'monetag.com', 'al5sm.com', 'richads.com', 'clickadu.com', 'hilltopads.com',
  'evadav.com', 'pushground.com', 'criteo.com', 'pubmatic.com', 'rubiconproject.com',
  'openx.net', 'casalemedia.com', 'moatads.com', 'scorecardresearch.com',
  'quantserve.com', 'hotjar.com', 'mixpanel.com', 'segment.io',
  'yandex.ru', 'mc.yandex.ru', 'facebook.net', 'connect.facebook.net',
  'ads.twitter.com', 'analytics.tiktok.com', 'applovin.com', 'unityads.unity3d.com',
];

const BLOCKED_URL_PATTERNS = [
  /\/popunder\b/i,
  /\/pop\.js(\?|$)/i,
  /\/ads?\.js(\?|$)/i,
  /\/adserver\b/i,
  /\/pagead\//i,
];

function shouldBlockRequest(requestUrl, referrerUrl, options = {}) {
  const { enabled = true, customDomains = [] } = options;
  if (!enabled || !requestUrl) return false;
  if (!/^https?:\/\//i.test(requestUrl)) return false;

  // Never break trusted cloud / Drive / GitHub apps or requests originating from them
  if (isTrustedCloudHost(requestUrl) || isTrustedCloudHost(referrerUrl)) {
    return false;
  }

  const host = extractHost(requestUrl);
  if (!host) return false;

  for (const dom of customDomains) {
    const clean = String(dom || '').trim().toLowerCase().replace(/^https?:\/\//, '').split('/')[0];
    if (clean && (host === clean || host.endsWith(`.${clean}`))) return true;
  }

  for (const blocked of BLOCKED_DOMAINS) {
    if (host === blocked || host.endsWith(`.${blocked}`)) return true;
  }

  for (const pat of BLOCKED_URL_PATTERNS) {
    if (pat.test(requestUrl)) return true;
  }

  return false;
}

function shouldBlockPopup(targetUrl, sourceUrl, redirectGuardEnabled = true) {
  if (!redirectGuardEnabled || !targetUrl) return false;
  if (isTrustedCloudHost(sourceUrl) || isTrustedCloudHost(targetUrl)) return false;
  if (shouldBlockRequest(targetUrl, sourceUrl, { enabled: true })) return true;
  const srcDom = baseDomain(sourceUrl);
  const dstDom = baseDomain(targetUrl);
  if (!srcDom || !dstDom) return false;
  // Block common suspicious popup schemes/redirects targeting ad trackers
  const lower = targetUrl.toLowerCase();
  if (/(redirect|click\.php|out\.php|popunder|trk\.|track\.)/.test(lower) && srcDom !== dstDom) {
    return true;
  }
  return false;
}

function normalizeDomain(raw) {
  if (!raw) return null;
  const cleaned = String(raw)
    .trim()
    .toLowerCase()
    .replace(/^https?:\/\//, '')
    .replace(/^www\./, '')
    .split('/')[0]
    .split(':')[0]
    .trim();
  return cleaned && cleaned.includes('.') ? cleaned : null;
}

module.exports = {
  BLOCKED_DOMAINS,
  shouldBlockRequest,
  shouldBlockPopup,
  normalizeDomain,
};

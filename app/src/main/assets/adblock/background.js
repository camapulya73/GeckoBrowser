"use strict";

/*
 * GeckoBrowser blocker: background script.
 *  - loads filter lists and blocks matching requests (webRequest, blocking):
 *      lists/domains.txt          advertising (switched by the ad blocker switch)
 *      lists/trackers.txt         trackers, level Standard (trackerLevel >= 1)
 *      lists/trackers-strict.txt  more trackers, level Strict (trackerLevel >= 2)
 *  - keeps a per-tab counter of blocked requests, answers the content script
 *  - receives settings (ads on/off, tracker level, per-site allowlist) from the app
 *
 * Supported list line formats (mix them freely, so any public list can be dropped in):
 *   example.com                 plain domain
 *   0.0.0.0 example.com         hosts file line
 *   ||example.com^              Adblock-style domain rule (options after $ are ignored)
 *   @@||example.com^            exception: never block this domain
 *   ! comment / # comment       ignored
 * A domain rule also covers all of its subdomains.
 */

// Used only if lists/domains.txt cannot be loaded.
const FALLBACK_DOMAINS = [
  "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com",
  "googletagservices.com", "2mdn.net", "adnxs.com", "taboola.com", "outbrain.com", "criteo.com",
  "amazon-adsystem.com", "an.yandex.ru", "yabs.yandex.ru", "adfox.ru", "adriver.ru"
];

// Containers that are hidden on every page (cosmetic filtering). Kept conservative.
const COSMETIC_SELECTORS = [
  "ins.adsbygoogle",
  ".adsbygoogle",
  "[id^='google_ads_iframe']",
  "[id^='google_ads_']",
  "[id^='div-gpt-ad']",
  "[data-google-query-id]",
  "[data-ad-slot]",
  "iframe[src*='googlesyndication.com']",
  "iframe[src*='doubleclick.net']",
  "[id^='yandex_rtb_']",
  ".advertisement",
  ".ad-banner",
  ".ad-slot"
];

const state = {
  adsEnabled: true,
  trackerLevel: 1,
  allowlist: new Set(),
  ads: new Set(),
  trackers: new Set(),
  trackersStrict: new Set(),
  exceptions: new Set()
};

const counts = new Map(); // tabId -> number of blocked requests on the current page

function hostOf(url) {
  try {
    return new URL(url).hostname.toLowerCase();
  } catch (e) {
    return "";
  }
}

// true if `host` or any parent domain of it is in `set`
function inSet(set, host) {
  let h = host;
  while (h) {
    if (set.has(h)) return true;
    const dot = h.indexOf(".");
    if (dot < 0) break;
    h = h.slice(dot + 1);
  }
  return false;
}

function sameSite(a, b) {
  return a === b || a.endsWith("." + b) || b.endsWith("." + a);
}

function topUrl(details) {
  const fa = details.frameAncestors;
  if (fa && fa.length) return fa[fa.length - 1].url;
  return details.documentUrl || details.originUrl || "";
}

function parseList(text, target) {
  for (let line of text.split(/\r?\n/)) {
    line = line.trim();
    if (!line || line[0] === "#" || line[0] === "!" || line[0] === "[") continue;
    let m;
    if ((m = /^@@\|\|([a-z0-9.-]+)\^?(\$.*)?$/i.exec(line))) {
      state.exceptions.add(m[1].toLowerCase());
    } else if ((m = /^\|\|([a-z0-9.-]+)\^(\$.*)?$/i.exec(line))) {
      target.add(m[1].toLowerCase());
    } else if ((m = /^(?:0\.0\.0\.0|127\.0\.0\.1)\s+([a-z0-9._-]+)/i.exec(line))) {
      if (m[1] !== "localhost") target.add(m[1].toLowerCase());
    } else if (/^[a-z0-9-]+(\.[a-z0-9-]+)+$/i.test(line)) {
      target.add(line.toLowerCase());
    }
  }
}

async function loadList(file, target) {
  try {
    const response = await fetch(browser.runtime.getURL("lists/" + file));
    parseList(await response.text(), target);
  } catch (e) {
    console.error("blocker: cannot load lists/" + file, e);
  }
}

async function loadLists() {
  await Promise.all([
    loadList("domains.txt", state.ads),
    loadList("trackers.txt", state.trackers),
    loadList("trackers-strict.txt", state.trackersStrict)
  ]);
  if (state.ads.size === 0) FALLBACK_DOMAINS.forEach(d => state.ads.add(d));
  console.log("blocker: loaded " + state.ads.size + " ad, " + state.trackers.size + " tracker, " +
              state.trackersStrict.size + " strict-tracker domains");
}

// Which list (if any) blocks this host under the current settings
function categoryOf(host) {
  if (state.adsEnabled && inSet(state.ads, host)) return "ad";
  if (state.trackerLevel >= 1 && inSet(state.trackers, host)) return "tracker";
  if (state.trackerLevel >= 2 && inSet(state.trackersStrict, host)) return "tracker";
  return null;
}

function isAllowlisted(host) {
  return !!host && inSet(state.allowlist, host);
}

browser.webRequest.onBeforeRequest.addListener(
  details => {
    if (details.type === "main_frame") {
      counts.set(details.tabId, 0);
      return {};
    }

    const host = hostOf(details.url);
    if (!host) return {};
    if (!categoryOf(host) || inSet(state.exceptions, host)) return {};

    const top = hostOf(topUrl(details));
    if (top && (isAllowlisted(top) || sameSite(host, top))) return {};

    counts.set(details.tabId, (counts.get(details.tabId) || 0) + 1);
    return { cancel: true };
  },
  { urls: ["<all_urls>"] },
  ["blocking"]
);

browser.tabs && browser.tabs.onRemoved && browser.tabs.onRemoved.addListener(id => counts.delete(id));

// Content script asks: "should I hide ads here, and how many requests were blocked on this tab?"
browser.runtime.onMessage.addListener((message, sender) => {
  if (!message) return;
  const tabId = sender && sender.tab ? sender.tab.id : -1;
  if (message.type === "page") {
    const active = state.adsEnabled && !isAllowlisted((message.host || "").toLowerCase());
    return Promise.resolve({
      active: active,
      selectors: active ? COSMETIC_SELECTORS : [],
      count: counts.get(tabId) || 0
    });
  }
  if (message.type === "count") {
    return Promise.resolve({ count: counts.get(tabId) || 0 });
  }
});

// Settings from the app
function connectToApp() {
  const port = browser.runtime.connectNative("browser");
  port.onMessage.addListener(message => {
    if (message && message.type === "config") {
      state.adsEnabled = message.enabled !== false;
      state.trackerLevel = Number(message.trackerLevel) || 0;
      state.allowlist = new Set((message.allowlist || []).map(s => String(s).toLowerCase()));
    }
  });
  port.onDisconnect.addListener(() => console.log("blocker: app port closed"));
}

loadLists();
connectToApp();

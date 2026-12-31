(function () {
  const MEDIA_EXT_RE = /\.(mp4|m3u8|webm|mkv|mov|m4v|mp3|m4a)(\?|$|#)/i;
  const SCRIPT_URL_RE = /https?:\/\/[^"'\s<>\\]+?(?:\.m3u8|\.mp4|\.webm)(?:\?[^"'\s<>\\]*)?/gi;
  const IGNORE_SEG_RE = /\.(ts|m4s)(\?|$|#)/i;
  const reported = new Set();

  function looksLikeMedia(url) {
    if (!url || typeof url !== "string") return false;
    const clean = url.trim();
    if (!/^https?:\/\//i.test(clean)) return false;
    if (IGNORE_SEG_RE.test(clean)) return false;
    return MEDIA_EXT_RE.test(clean);
  }

  function emit(url, quality, duration, isDrm, force) {
    if (!looksLikeMedia(url)) return;
    const clean = url.trim();
    if (!force && reported.has(clean)) return;
    reported.add(clean);

    browser.runtime.sendMessage({
      type: "media",
      url: clean,
      title: document.title || "",
      referer: location.href || "",
      quality: String(quality || ""),
      duration: Number(duration || 0) || 0,
      isDrm: Boolean(isDrm),
      force: Boolean(force)
    }).catch(() => {});
  }

  // deep = also read network entries and inline scripts (expensive, so only done a few times)
  function scanPage(force, deep) {
    try {
      // 1. Scan <video>, <audio>, and <source> elements (with height quality hint & DRM flag)
      const mediaEls = document.querySelectorAll("video, audio");
      mediaEls.forEach((el) => {
        const isDrm = Boolean(el.mediaKeys);
        const dur = isFinite(el.duration) && el.duration > 0 ? el.duration : 0;
        const q = (el.videoHeight && el.videoHeight > 0)
          ? (el.videoHeight + "p")
          : (el.tagName === "AUDIO" ? "Audio" : "");
        if (el.currentSrc) emit(el.currentSrc, q, dur, isDrm, force);
        if (el.src) emit(el.src, q, dur, isDrm, force);
        el.querySelectorAll("source").forEach((s) => {
          const sq = s.getAttribute("label") || s.getAttribute("res") || q;
          if (s.src) emit(s.src, sq, dur, isDrm, force);
        });
      });

      if (!deep) return;

      // 2. Scan Performance Resource entries
      const entries = (window.performance && performance.getEntriesByType)
        ? (performance.getEntriesByType("resource") || [])
        : [];
      entries.forEach((e) => {
        if (e && e.name && looksLikeMedia(e.name)) {
          emit(e.name, "", 0, false, force);
        }
      });

      // 3. Scan inline <script> tags for multi-quality video URLs (same approach as Android WebView)
      //    Sites like Pornhub embed all 240p/480p/720p/1080p MP4/M3U8 links inside inline JS/JSON.
      const scripts = document.querySelectorAll("script:not([src])");
      for (let s = 0; s < scripts.length && s < 60; s++) {
        const txt = scripts[s].textContent || "";
        if (txt.length === 0 || txt.length > 400000) continue;
        if (txt.indexOf(".m3u8") === -1 && txt.indexOf(".mp4") === -1 && txt.indexOf(".webm") === -1) continue;
        const unescaped = txt
          .replace(/\\\//g, "/")
          .replace(/\\u0026/gi, "&")
          .replace(/\\u003d/gi, "=")
          .replace(/\\u002f/gi, "/");
        SCRIPT_URL_RE.lastIndex = 0;
        const matches = unescaped.match(SCRIPT_URL_RE);
        if (matches) {
          for (let m = 0; m < matches.length && m < 30; m++) {
            emit(matches[m], "", 0, false, force);
          }
        }
      }
    } catch (_e) {
      // Ignore DOM scan failures on restricted frames
    }
  }

  browser.runtime.onMessage.addListener((msg) => {
    if (msg && msg.type === "scan") {
      scanPage(true, true);
    }
    if (msg && msg.type === "forward" && window === window.top) {
      const payload = msg.payload;
      try {
        // Cookies are only passed along for media on the same site as the page.
        if (new URL(payload.url).hostname === location.hostname) payload.cookie = document.cookie;
      } catch (_e) {}
      return browser.runtime.sendNativeMessage("beesurf_media", payload)
        .then(() => true)
        .catch(() => true);
    }
  });

  // Many players create their stream only when the user presses play
  document.addEventListener("play", () => {
    scanPage(false, false);
    setTimeout(() => scanPage(false, true), 1500);
  }, true);

  // Full scans only when the page is ready and once more shortly after
  document.addEventListener("DOMContentLoaded", () => scanPage(false, true));
  window.addEventListener("load", () => {
    setTimeout(() => scanPage(false, true), 2500);
  });

  // While the page changes, only look at video/audio elements, at most every 3 seconds
  let scanTimer = null;
  const observer = new MutationObserver(() => {
    if (scanTimer) return;
    scanTimer = setTimeout(() => {
      scanTimer = null;
      scanPage(false, false);
    }, 3000);
  });
  if (document.documentElement) {
    observer.observe(document.documentElement, { childList: true, subtree: true });
  }
})();

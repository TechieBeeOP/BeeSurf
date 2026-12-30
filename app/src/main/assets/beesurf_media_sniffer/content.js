(function () {
  const MEDIA_EXT_RE = /\.(mp4|m3u8|webm|mkv|mov|m4v)(\?|$|#)/i;
  const reported = new Set();

  function emit(url, duration, force) {
    if (!url || typeof url !== "string") return;
    const clean = url.trim();
    if (!/^https?:\/\//i.test(clean)) return;
    if (!force && reported.has(clean)) return;
    reported.add(clean);

    browser.runtime.sendMessage({
      type: "media",
      url: clean,
      title: document.title || "",
      referer: location.href || "",
      duration: Number(duration || 0) || 0,
      force: Boolean(force)
    }).catch(() => {});
  }

  function scanPage(force) {
    try {
      const videos = document.querySelectorAll("video");
      videos.forEach((v) => {
        const dur = isFinite(v.duration) && v.duration > 0 ? v.duration : 0;
        if (v.currentSrc) emit(v.currentSrc, dur, force);
        if (v.src) emit(v.src, dur, force);
        v.querySelectorAll("source").forEach((s) => {
          if (s.src) emit(s.src, dur, force);
        });
      });

      const entries = performance.getEntriesByType ? performance.getEntriesByType("resource") : [];
      entries.forEach((e) => {
        if (e && e.name && MEDIA_EXT_RE.test(e.name)) {
          emit(e.name, 0, force);
        }
      });
    } catch (_e) {
      // Ignore DOM scan failures on restricted frames
    }
  }

  browser.runtime.onMessage.addListener((msg) => {
    if (msg && msg.type === "scan") {
      scanPage(true);
    }
  });

  // Initial scan + debounced observer for dynamically loaded players
  scanPage(false);
  let scanTimer = null;
  const observer = new MutationObserver(() => {
    if (scanTimer) return;
    scanTimer = setTimeout(() => {
      scanTimer = null;
      scanPage(false);
    }, 1200);
  });
  if (document.documentElement) {
    observer.observe(document.documentElement, { childList: true, subtree: true });
  }
})();

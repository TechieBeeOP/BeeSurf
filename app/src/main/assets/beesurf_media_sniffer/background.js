(function () {
  const NATIVE_APP = "beesurf_media";
  const seenUrls = new Set();
  const MEDIA_EXT_RE = /\.(mp4|m3u8|webm|mkv|mov|m4v|mp3|m4a)(\?|$|#)/i;
  const MEDIA_TYPE_RE = /(video\/|audio\/|application\/vnd\.apple\.mpegurl|application\/x-mpegurl)/i;

  let nativePort = null;

  function connectNativePort() {
    try {
      nativePort = browser.runtime.connectNative(NATIVE_APP);
      nativePort.onMessage.addListener((msg) => {
        if (msg && msg.type === "scan") {
          browser.tabs.query({}).then((tabs) => {
            tabs.forEach((tab) => {
              if (tab.id != null) {
                browser.tabs.sendMessage(tab.id, { type: "scan" }).catch(() => {});
              }
            });
          }).catch(() => {});
        }
      });
      nativePort.onDisconnect.addListener(() => {
        nativePort = null;
      });
    } catch (_e) {
      nativePort = null;
    }
  }

  connectNativePort();

  function normalizeStreamUrl(rawUrl) {
    try {
      const u = new URL(rawUrl);
      const host = u.hostname.toLowerCase();
      // YouTube videoplayback: strip byte-range chunk params to recover full stream URL
      if (host.includes("googlevideo.com") && u.pathname.includes("/videoplayback")) {
        ["range", "rn", "rbuf", "alr", "ump", "srfvp"].forEach((k) => u.searchParams.delete(k));
        return u.toString();
      }
      // Facebook / Instagram DASH CDN: strip bytestart/byteend to get full stream URL
      if (host.includes("fbcdn.net") || host.includes("cdninstagram.com")) {
        ["bytestart", "byteend"].forEach((k) => u.searchParams.delete(k));
        return u.toString();
      }
    } catch (_e) {}
    return rawUrl;
  }

  function reportCandidate(payload) {
    if (!payload || !payload.url || typeof payload.url !== "string") return;
    const url = normalizeStreamUrl(payload.url.trim());
    if (!/^https?:\/\//i.test(url)) return;
    if (seenUrls.has(url) && !payload.force) return;
    seenUrls.add(url);
    if (seenUrls.size > 400) {
      const first = seenUrls.values().next().value;
      if (first) seenUrls.delete(first);
    }

    const msg = {
      type: "media",
      url: url,
      title: String(payload.title || ""),
      referer: String(payload.referer || ""),
      quality: String(payload.quality || ""),
      userAgent: navigator.userAgent || "",
      duration: Number(payload.duration || 0) || 0,
      isDrm: Boolean(payload.isDrm)
    };

    // Hand the result to the tab's own content script so the app knows which tab it came from.
    // Fall back to sending directly if the tab cannot receive it.
    const direct = () => browser.runtime.sendNativeMessage(NATIVE_APP, msg).catch(() => {});
    if (payload.tabId != null && payload.tabId >= 0) {
      browser.tabs.sendMessage(payload.tabId, { type: "forward", payload: msg }, { frameId: 0 })
        .then((ok) => { if (!ok) direct(); })
        .catch(direct);
    } else {
      direct();
    }
  }

  browser.webRequest.onResponseStarted.addListener(
    (details) => {
      if (!details || !details.url) return;
      const url = details.url;
      let contentType = "";
      if (Array.isArray(details.responseHeaders)) {
        const hdr = details.responseHeaders.find(
          (h) => h && h.name && h.name.toLowerCase() === "content-type"
        );
        if (hdr && hdr.value) contentType = hdr.value;
      }

      const isAdaptiveStream = /googlevideo\.com\/videoplayback/i.test(url) || ((/fbcdn\.net|cdninstagram\.com/i.test(url)) && MEDIA_TYPE_RE.test(contentType));
      if (isAdaptiveStream || MEDIA_EXT_RE.test(url) || MEDIA_TYPE_RE.test(contentType)) {
        if (/\.ts(\?|$|#)/i.test(url) || /\.m4s(\?|$|#)/i.test(url)) return;
        reportCandidate({
          url: url,
          referer: details.originUrl || details.documentUrl || "",
          tabId: details.tabId
        });
      }
    },
    { urls: ["<all_urls>"] },
    ["responseHeaders"]
  );

  browser.runtime.onMessage.addListener((message, sender) => {
    if (!message || message.type !== "media") return;
    reportCandidate({
      url: message.url,
      title: message.title || (sender && sender.tab && sender.tab.title) || "",
      referer: message.referer || (sender && sender.url) || "",
      quality: message.quality || "",
      duration: message.duration || 0,
      isDrm: message.isDrm || false,
      force: message.force || false,
      tabId: sender && sender.tab ? sender.tab.id : -1
    });
  });
})();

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

  const YT_ITAG_LABELS = {
    "18": "360p (MP4+Audio)",
    "22": "720p (MP4+Audio)",
    "37": "1080p (MP4+Audio)",
    "134": "360p Video",
    "135": "480p Video",
    "136": "720p Video",
    "137": "1080p Video",
    "140": "Audio (M4A)",
    "243": "360p WebM",
    "244": "480p WebM",
    "247": "720p WebM",
    "248": "1080p WebM",
    "251": "Audio (Opus/WebM)"
  };

  function getYtQualityHint(rawUrl) {
    try {
      const u = new URL(rawUrl);
      if (!u.hostname.toLowerCase().includes("googlevideo.com")) return "";
      const itag = u.searchParams.get("itag") || "";
      const mime = (u.searchParams.get("mime") || "").toLowerCase();
      const label = YT_ITAG_LABELS[itag] || (mime.includes("audio") ? "Audio" : (mime.includes("video") ? "Video" : ""));
      const clen = Number(u.searchParams.get("clen") || 0);
      if (clen > 0 && label) {
        return label + " · " + (clen / (1024 * 1024)).toFixed(1) + " MB";
      }
      return label;
    } catch (_e) {
      return "";
    }
  }

  function normalizeStreamUrl(rawUrl) {
    try {
      const u = new URL(rawUrl);
      const host = u.hostname.toLowerCase();
      // YouTube videoplayback: keep auth params intact and request full range via clen to avoid 31B UMP/SABR stub
      if (host.includes("googlevideo.com") && u.pathname.includes("/videoplayback")) {
        const clen = Number(u.searchParams.get("clen") || 0);
        const isUmpOrSabr = u.searchParams.get("ump") === "1" || u.searchParams.get("sabr") === "1";
        if (isUmpOrSabr && !(clen > 0)) {
          return "";
        }
        ["rn", "rbuf"].forEach((k) => u.searchParams.delete(k));
        if (clen > 0) {
          u.searchParams.set("range", "0-" + (clen - 1));
          u.searchParams.delete("ump");
          u.searchParams.delete("alr");
        }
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
    if (!url || !/^https?:\/\//i.test(url)) return;
    const qHint = payload.quality || getYtQualityHint(url);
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
      quality: String(qHint || ""),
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
        const emitWithTitle = (tabTitle) => {
          reportCandidate({
            url: url,
            title: tabTitle || "",
            referer: details.originUrl || details.documentUrl || "",
            tabId: details.tabId
          });
        };
        if (details.tabId != null && details.tabId >= 0 && browser.tabs && browser.tabs.get) {
          browser.tabs.get(details.tabId)
            .then((t) => emitWithTitle(t && t.title ? t.title : ""))
            .catch(() => emitWithTitle(""));
        } else {
          emitWithTitle("");
        }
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

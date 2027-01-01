(function () {
  const NATIVE_APP = "beesurf_cookies";
  let port = null;

  function connectPort() {
    try {
      port = browser.runtime.connectNative(NATIVE_APP);
      port.onMessage.addListener(handleMessage);
      port.onDisconnect.addListener(() => {
        port = null;
        setTimeout(connectPort, 1500);
      });
    } catch (e) {
      port = null;
      setTimeout(connectPort, 2000);
    }
  }

  function safePost(msg) {
    if (!port) {
      connectPort();
    }
    try {
      if (port) port.postMessage(msg);
    } catch (e) {
      // ignore send errors
    }
  }

  function normalizeUrlForCookie(c) {
    const scheme = c.secure ? "https://" : "http://";
    let host = (c.domain || "").replace(/^\./, "");
    if (!host) return null;
    const path = c.path && c.path.startsWith("/") ? c.path : "/";
    return scheme + host + path;
  }

  function serializeCookie(c) {
    const obj = {
      name: c.name || "",
      value: c.value || "",
      domain: c.domain || "",
      path: c.path || "/",
      secure: !!c.secure,
      httpOnly: !!c.httpOnly,
      hostOnly: !!c.hostOnly,
      session: !!c.session,
      storeId: c.storeId || "firefox-default"
    };
    if (c.sameSite && c.sameSite !== "unspecified") {
      obj.sameSite = c.sameSite;
    }
    if (!c.session && typeof c.expirationDate === "number" && c.expirationDate > 0) {
      obj.expirationDate = c.expirationDate;
    }
    if (c.firstPartyDomain) {
      obj.firstPartyDomain = c.firstPartyDomain;
    }
    return obj;
  }

  async function handleExport(requestId) {
    try {
      const all = await browser.cookies.getAll({});
      const serialized = (all || []).map(serializeCookie);
      safePost({
        type: "export_cookies_result",
        requestId,
        ok: true,
        count: serialized.length,
        cookies: serialized
      });
    } catch (e) {
      safePost({
        type: "export_cookies_result",
        requestId,
        ok: false,
        error: String(e),
        cookies: []
      });
    }
  }

  async function handleImport(requestId, cookies) {
    let imported = 0;
    let failed = 0;
    const list = Array.isArray(cookies) ? cookies : [];
    const nowSec = Math.floor(Date.now() / 1000);

    for (const c of list) {
      try {
        if (!c || !c.name) {
          failed++;
          continue;
        }
        const url = normalizeUrlForCookie(c);
        if (!url) {
          failed++;
          continue;
        }
        const details = {
          url,
          name: String(c.name),
          value: String(c.value ?? ""),
          path: c.path && String(c.path).startsWith("/") ? String(c.path) : "/",
          secure: !!c.secure,
          httpOnly: !!c.httpOnly
        };
        // Host-only cookies (including __Host-* used by Google) MUST omit domain.
        if (!c.hostOnly && c.domain && !String(c.name).startsWith("__Host-")) {
          details.domain = String(c.domain);
        }
        if (c.sameSite === "no_restriction" || c.sameSite === "lax" || c.sameSite === "strict") {
          details.sameSite = c.sameSite;
          if (c.sameSite === "no_restriction") {
            details.secure = true;
          }
        }
        if (!c.session && typeof c.expirationDate === "number" && c.expirationDate > nowSec) {
          details.expirationDate = c.expirationDate;
        }
        if (c.firstPartyDomain) {
          details.firstPartyDomain = String(c.firstPartyDomain);
        }
        const res = await browser.cookies.set(details);
        if (res) {
          imported++;
        } else {
          failed++;
        }
      } catch (e) {
        failed++;
      }
    }

    safePost({
      type: "import_cookies_result",
      requestId,
      ok: true,
      imported,
      failed
    });
  }

  function handleMessage(msg) {
    if (!msg || typeof msg !== "object") return;
    if (msg.cmd === "export_cookies") {
      handleExport(msg.requestId);
    } else if (msg.cmd === "import_cookies") {
      handleImport(msg.requestId, msg.cookies);
    } else if (msg.cmd === "ping") {
      safePost({ type: "pong", requestId: msg.requestId, ok: true });
    }
  }

  connectPort();
})();

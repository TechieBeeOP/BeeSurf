(function () {
  const NATIVE_APP = 'beesurf_web3';
  let nativePort = null;
  const pendingPortRequests = new Map();

  function ensurePort() {
    if (nativePort) return nativePort;
    try {
      const port = browser.runtime.connectNative(NATIVE_APP);
      port.onMessage.addListener((msg) => {
        if (!msg || !msg.requestId) return;
        const entry = pendingPortRequests.get(String(msg.requestId));
        if (entry) {
          clearTimeout(entry.timer);
          pendingPortRequests.delete(String(msg.requestId));
          entry.resolve(msg);
        }
      });
      port.onDisconnect.addListener(() => {
        nativePort = null;
        for (const [id, entry] of pendingPortRequests.entries()) {
          clearTimeout(entry.timer);
          entry.resolve(null);
          pendingPortRequests.delete(id);
        }
      });
      nativePort = port;
      return port;
    } catch (_) {
      nativePort = null;
      return null;
    }
  }

  function sendViaPort(payload, timeoutMs) {
    return new Promise((resolve) => {
      const port = ensurePort();
      if (!port) { resolve(null); return; }
      const reqId = String(payload.requestId || '');
      const timer = setTimeout(() => {
        pendingPortRequests.delete(reqId);
        resolve(null);
      }, timeoutMs || 15000);
      pendingPortRequests.set(reqId, { resolve, timer });
      try {
        port.postMessage(payload);
      } catch (_) {
        clearTimeout(timer);
        pendingPortRequests.delete(reqId);
        nativePort = null;
        resolve(null);
      }
    });
  }

  browser.runtime.onMessage.addListener((message, sender) => {
    if (!message || message.type !== 'dapp_request') return;
    const payload = {
      type: 'dapp_request',
      requestId: String(message.requestId || ''),
      method: String(message.method || ''),
      paramsJson: String(message.paramsJson || '[]'),
      originHost: String(message.originHost || (sender && sender.url) || '')
    };

    return sendViaPort(payload, 12000).then((portRes) => {
      if (portRes && ((portRes.resultJson !== undefined && portRes.resultJson !== null) || portRes.errorMessage)) {
        return portRes;
      }
      return browser.runtime.sendNativeMessage(NATIVE_APP, payload)
        .then((res) => {
          if (res && ((res.resultJson !== undefined && res.resultJson !== null) || res.errorMessage)) {
            return res;
          }
          return { resultJson: null, errorMessage: 'No response from BeeSurf native wallet bridge' };
        })
        .catch((err) => ({
          resultJson: null,
          errorMessage: (err && err.message) ? err.message : 'Native wallet bridge failed'
        }));
    });
  });

  // Pre-warm port on extension start
  ensurePort();
})();

(function () {
  if (window.__beeSurfWeb3ContentLoaded) return;
  window.__beeSurfWeb3ContentLoaded = true;

  try {
    const script = document.createElement('script');
    script.src = browser.runtime.getURL('inpage.js');
    script.async = false;
    (document.head || document.documentElement).appendChild(script);
    script.onload = () => script.remove();
  } catch (_) {}

  window.addEventListener('message', async (event) => {
    if (event.source !== window) return;
    const data = event.data;
    if (!data || data.source !== 'beesurf-web3-page') return;

    const { requestId, method, params } = data;
    const payload = {
      type: 'dapp_request',
      requestId: String(requestId || ''),
      method: String(method || ''),
      paramsJson: JSON.stringify(params || []),
      originHost: window.location.host || window.location.origin || ''
    };

    try {
      let response = null;
      // Call native bridge directly first for lowest latency and zero background-page drops
      try {
        response = await browser.runtime.sendNativeMessage('beesurf_web3', payload);
      } catch (_) {}
      const hasValidResult = response && (
        (response.resultJson !== undefined && response.resultJson !== null) ||
        Boolean(response.errorMessage)
      );
      if (!hasValidResult) {
        try {
          response = await browser.runtime.sendMessage(payload);
        } catch (bgErr) {
          response = {
            resultJson: null,
            errorMessage: bgErr && bgErr.message ? bgErr.message : 'Native wallet bridge unavailable'
          };
        }
      }
      window.postMessage({
        source: 'beesurf-web3-native',
        requestId,
        resultJson: response && response.resultJson !== undefined ? response.resultJson : null,
        errorMessage: response && response.errorMessage ? response.errorMessage : null
      }, '*');
    } catch (err) {
      window.postMessage({
        source: 'beesurf-web3-native',
        requestId,
        resultJson: null,
        errorMessage: err && err.message ? err.message : 'Wallet bridge error'
      }, '*');
    }
  });
})();

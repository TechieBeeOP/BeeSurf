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
    try {
      const response = await browser.runtime.sendNativeMessage('beesurf_web3', {
        type: 'dapp_request',
        requestId: String(requestId || ''),
        method: String(method || ''),
        paramsJson: JSON.stringify(params || []),
        originHost: window.location.host || window.location.origin || ''
      });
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

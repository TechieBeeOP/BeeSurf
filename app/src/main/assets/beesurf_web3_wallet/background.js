(function () {
  const NATIVE_APP = 'beesurf_web3';

  browser.runtime.onMessage.addListener((message, sender) => {
    if (!message || message.type !== 'dapp_request') return;
    const payload = {
      type: 'dapp_request',
      requestId: String(message.requestId || ''),
      method: String(message.method || ''),
      paramsJson: String(message.paramsJson || '[]'),
      originHost: String(message.originHost || (sender && sender.url) || '')
    };
    return browser.runtime.sendNativeMessage(NATIVE_APP, payload)
      .then((res) => {
        if (res && (res.resultJson !== undefined && res.resultJson !== null || res.errorMessage)) {
          return res;
        }
        return {
          resultJson: null,
          errorMessage: 'No response from BeeSurf native wallet bridge'
        };
      })
      .catch((err) => ({
        resultJson: null,
        errorMessage: (err && err.message) ? err.message : 'Native wallet bridge failed'
      }));
  });
})();

(function () {
  if (window.__beeSurfWalletInjected) return;
  window.__beeSurfWalletInjected = true;

  let nextId = 1;
  const pending = new Map();
  const listeners = new Map();
  let currentChainId = '0x1';
  let currentAccounts = [];

  function emit(event, payload) {
    const arr = listeners.get(event);
    if (!arr) return;
    arr.forEach((fn) => {
      try { fn(payload); } catch (_) {}
    });
  }

  window.addEventListener('message', (event) => {
    if (event.source !== window) return;
    const data = event.data;
    if (!data || data.source !== 'beesurf-web3-native') return;
    const entry = pending.get(data.requestId);
    if (!entry) return;
    pending.delete(data.requestId);
    if (data.errorMessage) {
      const err = new Error(data.errorMessage);
      err.code = 4001;
      entry.reject(err);
    } else {
      let parsed = null;
      try { parsed = data.resultJson != null ? JSON.parse(data.resultJson) : null; } catch (_) { parsed = data.resultJson; }
      if (entry.method === 'eth_requestAccounts' || entry.method === 'eth_accounts') {
        if (Array.isArray(parsed)) {
          currentAccounts = parsed;
          emit('accountsChanged', parsed);
        }
      }
      entry.resolve(parsed);
    }
  });

  const provider = {
    isBeeSurf: true,
    isMetaMask: false,
    get chainId() { return currentChainId; },
    get selectedAddress() { return currentAccounts[0] || null; },
    isConnected() { return true; },
    on(event, fn) {
      if (!listeners.has(event)) listeners.set(event, []);
      listeners.get(event).push(fn);
      return provider;
    },
    removeListener(event, fn) {
      const arr = listeners.get(event);
      if (!arr) return provider;
      const i = arr.indexOf(fn);
      if (i >= 0) arr.splice(i, 1);
      return provider;
    },
    request({ method, params } = {}) {
      if (method === 'eth_chainId') return Promise.resolve(currentChainId);
      if (method === 'net_version') return Promise.resolve(String(parseInt(currentChainId, 16) || 1));
      if (method === 'eth_accounts' && currentAccounts.length > 0) {
        return Promise.resolve(currentAccounts);
      }
      const requestId = 'bs_' + (nextId++) + '_' + Date.now();
      return new Promise((resolve, reject) => {
        pending.set(requestId, { resolve, reject, method });
        window.postMessage({
          source: 'beesurf-web3-page',
          requestId,
          method,
          params: params || []
        }, '*');
      });
    }
  };

  // Non-destructive fallback: only claim window.ethereum if no other wallet extension owns it
  if (!window.ethereum) {
    try {
      Object.defineProperty(window, 'ethereum', {
        value: provider,
        writable: true,
        configurable: true
      });
    } catch (_) {
      window.ethereum = provider;
    }
  }

  // EIP-6963 multi-wallet discovery so DApps list BeeSurf Wallet alongside MetaMask/Rabby
  const info = Object.freeze({
    uuid: 'beesurf-wallet-eip6963-v1',
    name: 'BeeSurf Wallet',
    icon: 'data:image/svg+xml,<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64"><defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1"><stop offset="0%25" stop-color="%2322D3A6"/><stop offset="100%25" stop-color="%230A84FF"/></linearGradient></defs><circle cx="32" cy="32" r="30" fill="url(%23g)"/><circle cx="32" cy="32" r="16" fill="none" stroke="white" stroke-width="4" opacity="0.9"/><circle cx="32" cy="32" r="7" fill="white"/></svg>',
    rdns: 'app.beesurf.wallet'
  });

  function announce() {
    window.dispatchEvent(new CustomEvent('eip6963:announceProvider', {
      detail: Object.freeze({ info, provider })
    }));
  }

  window.addEventListener('eip6963:requestProvider', announce);
  announce();
})();

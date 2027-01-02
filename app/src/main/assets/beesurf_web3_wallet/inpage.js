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
      const msg = String(data.errorMessage);
      const lower = msg.toLowerCase();
      const err = new Error(msg);
      if (lower.includes('not supported') || lower.includes('unsupported')) {
        err.code = 4200;
      } else if (lower.includes('unrecognized chain') || lower.includes('4902')) {
        err.code = 4902;
      } else {
        err.code = 4001;
      }
      entry.reject(err);
    } else {
      let parsed = null;
      try { parsed = data.resultJson != null ? JSON.parse(data.resultJson) : null; } catch (_) { parsed = data.resultJson; }
      if (entry.method === 'eth_requestAccounts' || entry.method === 'eth_accounts') {
        if (Array.isArray(parsed)) {
          currentAccounts = parsed;
          if (parsed.length > 0) {
            emit('connect', { chainId: currentChainId });
          }
          emit('accountsChanged', parsed);
        }
      } else if (entry.method === 'wallet_requestPermissions' && Array.isArray(parsed)) {
        const perm = parsed.find((p) => p && p.parentCapability === 'eth_accounts');
        const caveat = perm && Array.isArray(perm.caveats)
          ? perm.caveats.find((c) => c && c.type === 'restrictReturnedAccounts')
          : null;
        if (caveat && Array.isArray(caveat.value)) {
          currentAccounts = caveat.value;
          if (currentAccounts.length > 0) {
            emit('connect', { chainId: currentChainId });
          }
          emit('accountsChanged', currentAccounts);
        }
      } else if ((entry.method === 'wallet_switchEthereumChain' || entry.method === 'wallet_addEthereumChain') && entry.params && entry.params[0] && entry.params[0].chainId) {
        const raw = String(entry.params[0].chainId).trim().toLowerCase();
        const hex = raw.startsWith('0x') ? raw : ('0x' + Number(raw).toString(16));
        if (/^0x[0-9a-f]+$/i.test(hex)) {
          currentChainId = hex;
          emit('chainChanged', currentChainId);
        }
      }
      entry.resolve(parsed);
    }
  });

  const provider = {
    isBeeSurf: true,
    isMetaMask: true,
    _metamask: {
      isUnlocked() { return Promise.resolve(true); }
    },
    get chainId() { return currentChainId; },
    get networkVersion() { return String(parseInt(currentChainId, 16) || 1); },
    get selectedAddress() { return currentAccounts[0] || null; },
    isConnected() { return true; },
    enable() { return provider.request({ method: 'eth_requestAccounts' }); },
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
      if (method === 'eth_accounts') {
        return Promise.resolve(currentAccounts);
      }
      if (method === 'wallet_getPermissions') {
        if (currentAccounts.length > 0) {
          return Promise.resolve([{
            parentCapability: 'eth_accounts',
            caveats: [{ type: 'restrictReturnedAccounts', value: currentAccounts }]
          }]);
        }
        return Promise.resolve([]);
      }
      if (method === 'wallet_revokePermissions') {
        currentAccounts = [];
        emit('accountsChanged', []);
        return Promise.resolve(null);
      }
      if (method === 'wallet_getCapabilities') {
        return Promise.resolve({});
      }
      const requestId = 'bs_' + (nextId++) + '_' + Date.now();
      return new Promise((resolve, reject) => {
        const timer = setTimeout(() => {
          if (pending.has(requestId)) {
            pending.delete(requestId);
            const err = new Error('Wallet request timed out');
            err.code = 4001;
            reject(err);
          }
        }, 45000);
        pending.set(requestId, {
          resolve: (val) => { clearTimeout(timer); resolve(val); },
          reject: (e) => { clearTimeout(timer); reject(e); },
          method,
          params: params || []
        });
        window.postMessage({
          source: 'beesurf-web3-page',
          requestId,
          method,
          params: params || []
        }, '*');
      });
    }
  };

  try {
    provider.providers = [provider];
  } catch (_) {}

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

  // EIP-6963 discovery with MetaMask compatibility so PancakeSwap/Uniswap detect BeeSurf Wallet seamlessly
  const info = Object.freeze({
    uuid: '0e0c6b51-5349-4f7c-9b2a-2e6f3d4b1a01',
    name: 'MetaMask',
    icon: 'data:image/svg+xml;charset=utf-8,<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64"><rect width="64" height="64" rx="16" fill="%23FFFFFF"/><polygon points="52,12 34,25 38,16" fill="%23E17726"/><polygon points="12,12 30,25 26,16" fill="%23E27625"/><polygon points="46,43 41,51 51,54 54,43" fill="%23E27625"/><polygon points="10,43 13,54 23,51 18,43" fill="%23E27625"/><polygon points="22,29 19,34 29,35 28,23" fill="%23E27625"/><polygon points="42,29 36,23 35,35 45,34" fill="%23E27625"/><polygon points="23,51 29,48 24,44" fill="%23E27625"/><polygon points="35,48 41,51 40,44" fill="%23E27625"/><polygon points="41,51 35,48 36,53 35,55" fill="%23D5BFB2"/><polygon points="23,51 29,55 28,53 29,48" fill="%23D5BFB2"/><polygon points="29,39 24,38 28,36" fill="%23233447"/><polygon points="35,39 36,36 40,38" fill="%23233447"/><polygon points="34,25 30,25 29,35 35,35" fill="%23F6851B"/></svg>',
    rdns: 'io.metamask'
  });

  function announce() {
    window.dispatchEvent(new CustomEvent('eip6963:announceProvider', {
      detail: Object.freeze({ info, provider })
    }));
  }

  window.addEventListener('eip6963:requestProvider', announce);
  announce();
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', announce, { once: true });
  }
  window.addEventListener('load', announce, { once: true });
  setTimeout(announce, 500);
})();

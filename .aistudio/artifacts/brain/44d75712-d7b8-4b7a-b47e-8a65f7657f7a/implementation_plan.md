# BeeSurf Upgrade: Web3 Wallet Overhaul, reCAPTCHA/Cloudflare Optimization & True Desktop Mode

Delivers three coordinated upgrades to BeeSurf without removing any existing features: a MetaMask-compatible BIP-39/BIP-44 Web3 Wallet with live ERC-20 balances, Send/Receive/QR/+ Add Token flows, and high-contrast Light/Dark Glassmorphism UI; full WebView optimization for reCAPTCHA and Cloudflare with a floating popup challenge modal; and a genuine 1280px Desktop Mode that forces responsive sites into true desktop layouts.

## User Review & Critical Decisions

> [!IMPORTANT]
> The following decisions were confirmed during clarification and will govern the implementation:

- **Default Major ERC-20 Tokens (Confirmed)**: Each EVM network (Ethereum Mainnet, BNB Smart Chain, Polygon PoS, Arbitrum One, Base) automatically pre-populates verified major tokens (such as **USDT** and **USDC**) for live `balanceOf` RPC queries, alongside **+ Add Token** for any custom ERC-20 contract address.
- **Automatic BIP-44 Vault Upgrade (Confirmed)**: If a wallet is already saved in BeeSurf with a recovery phrase, unlocking automatically upgrades its derived addresses to the standard MetaMask/Trust Wallet BIP-44 path (`m/44'/60'/0'/0/{index}`) and re-encrypts the vault cleanly.
- **WebView Popup Windows (Confirmed)**: `onCreateWindow` popups triggered by Google reCAPTCHA, Cloudflare Turnstile, or OAuth sign-in open inside a lightweight **floating popup WebView modal overlay** sharing the active session cookies, then dismiss automatically when completed or closed.

---

## 1. Overview & Core Concept

- **What It Does**:
  - **Part A (Web3 Wallet)**: Fixes seed/private-key derivation to follow authentic BIP-39 (`PBKDF2-HMAC-SHA512`, 2048 rounds) + BIP-32/BIP-44 (`m/44'/60'/0'/0/0`), adds BNB Smart Chain alongside Ethereum/Polygon/Arbitrum/Base/Solana, queries real native and ERC-20 token balances via JSON-RPC, enables local offline EIP-155 transaction signing & broadcasting (`eth_sendRawTransaction`), generates crisp scannable Receive QR codes, and rebuilds the wallet screen in crisp adaptive Light/White and Dark glassmorphism.
  - **Part B (reCAPTCHA & Cloudflare)**: Eliminates WebView bot-detection flags by setting a clean standard Mobile Chrome User-Agent (no `; wv`), ensuring session & third-party cookie/DOM storage persistence, and supporting multi-window popups via a floating modal WebView so challenges never freeze or loop.
  - **Part C (True Desktop Mode)**: Combines a real Linux Chrome Desktop User-Agent, wide-viewport/overview zoom settings, active `<meta name="viewport" content="width=1280, initial-scale=0.35">` injection on page start and finish, and instant reload on toggle so websites render true desktop HTML & CSS instead of zoomed-out mobile views.
- **Key Value**: Full MetaMask/Trust Wallet address compatibility, reliable on-chain ERC-20 transfers, effortless passage through Cloudflare/reCAPTCHA verification, and genuine desktop web rendering inside BeeSurf.

---

## 2. User Experience & Visual Design

### Key User Flows
1. **Web3 Wallet Dashboard**:
   - **Top Bar**: Back arrow, interactive **Network Selector** pill (Ethereum, BNB Smart Chain, Polygon, Arbitrum, Base, Sepolia, Solana), **Account Switcher** pill (with `+ Derive Account`), Refresh, and Lock button.
   - **Main Balance Glass Card**: Large bold total native balance at the top, truncated address (`0x1234...5678`) with one-tap **Copy** icon directly below, and three prominent pill actions: **Send**, **Receive**, and **+ Add Token**.
   - **Token Portfolio List**: Vertical scrollable list showing the native coin plus major & custom ERC-20 tokens with circular symbol badges, token name, and live RPC balance (tapping a token pre-selects it in the Send sheet; custom tokens can be removed).
   - **+ Add Token Modal**: Enter any `0x...` ERC-20 contract address to auto-fetch `symbol()`, `name()`, and `decimals()` via live `eth_call` (with editable manual fallback) and save persistently per chain.
   - **Receive Modal**: Shows the active network badge, a crisp scannable **QR Code** of the full wallet address, the full monospace address, and one-tap **Copy** / **Explorer** buttons.
   - **Send Modal**: Pick Native coin or any ERC-20 token, enter recipient `0x...` address and amount (with a smart **Max** button that reserves estimated gas for native transfers), preview live estimated gas fee, sign locally using the decrypted key in memory, and broadcast via `eth_sendRawTransaction` with clickable transaction-hash feedback.
2. **reCAPTCHA & Cloudflare Challenge Popup**:
   - When a webpage invokes `window.open` / reCAPTCHA / Cloudflare verification, a compact Liquid Glass modal opens over the webpage hosting the live child WebView (complete with URL host header and Close button), shares the parent cookie jar, and dismisses cleanly when the challenge calls `window.close()`.
3. **True Desktop Mode Toggle**:
   - Toggling **Desktop View** in BeeSurf's menu immediately switches the User-Agent, applies the `width=1280, initial-scale=0.35` viewport override, and reloads the active webpage; toggling OFF restores the clean mobile Chrome User-Agent and mobile viewport and reloads immediately.

### Visual Identity & Theme (Web3 Wallet Adaptive Glassmorphism)
- **Light/White Mode** (active when BeeSurf is in Light Frost mode):
  - Canvas background: Soft off-white `#F5F7FA`.
  - Frosted glass cards: Translucent white `#FFFFFF` at **80% opacity** with crisp `1.dp` `#E2E8F0` border and subtle elevation shadow.
  - Typography: High-contrast charcoal `#0F172A` primary text, `#475569` secondary text, and tabular `JetBrainsMono` for balances & addresses—100% legible everywhere.
- **Dark Mode** (active when BeeSurf is in Dark Obsidian / System Dark mode):
  - Canvas background: Deep slate `#0B0E14`.
  - Frosted glass cards: Translucent dark `#161B26` at **80% opacity** with soft luminous border (`rgba(255,255,255,0.10)`).
  - Typography: Crisp `#F8FAFC` primary text and `#94A3B8` secondary text.
- **Interactive Feedback**: Tactile 48.dp touch targets, loading spinners during live RPC queries and gas estimation, inline validation errors for malformed `0x` addresses or insufficient balance, and snackbar confirmations for copies, token additions, and broadcast transaction hashes.

---

## 3. Key Product Decisions & Trade-Offs

- **Decision 1: Pure-Kotlin Authentic BIP-39 / BIP-32 / BIP-44 + RFC-6979 ECDSA + RLP Signer (Zero Heavy Crypto SDK Bloat)**
  - *Chosen Approach*: Implement standard BIP-39 seed stretching (`PBKDF2WithHmacSHA512`, 2048 rounds, salt `"mnemonic"`), BIP-32 child key derivation (`HMAC-SHA512("Bitcoin seed", seed)` along `m/44'/60'/0'/0/{index}`), RFC-6979 deterministic secp256k1 ECDSA signing (low-S canonicalized), EIP-155 RLP transaction encoding, and a pure-Kotlin ISO QR Code encoder directly inside the wallet engine—verified via local JUnit tests against official MetaMask/BIP-39 test vectors.
  - *Why*: Matches MetaMask and Trust Wallet addresses 100% identically while avoiding multi-megabyte BouncyCastle/Web3j JAR conflicts and keeping BeeSurf's APK lean and fast to build.
  - *Alternatives Considered*: Pulling `org.web3j:core` + `bcprov` + `zxing` (~15+ MB extra dependencies and common Android DEX/meta-inf conflicts).

- **Decision 2: Floating Child WebView Modal for `onCreateWindow`**
  - *Chosen Approach*: Attach `WebView.WebViewTransport` to an isolated overlay child WebView configured with the exact same clean Chrome UA and shared `CookieManager`, strictly blocking unsafe URI schemes (`file://`, `javascript:`, `intent://`) and restricting file/content access.
  - *Why*: Preserves the parent page's `window.opener` JavaScript bridge required by Google reCAPTCHA, Cloudflare Turnstile, and OAuth popups so challenges resolve on the first try without resetting the main tab.

---

## 4. Technical Architecture & Data Strategy *(Technical Reference)*

### Architecture & Component Diagram
```text
┌───────────────────────────────────────────────────────────────────────────┐
│                         PART A: WEB3 WALLET ENGINE                        │
│  ┌──────────────────────────┐     ┌────────────────────────────────────┐  │
│  │ BIP-39/BIP-44 Crypto Core│────▶│ Keystore AES-256-GCM Encrypted     │  │
│  │ • m/44'/60'/0'/0/{idx}   │     │ Vault (Auto-Upgrades Seed on Open) │  │
│  │ • RFC-6979 ECDSA & RLP   │     │ + Persistent Custom Token Store    │  │
│  └────────────┬─────────────┘     └──────────────────┬─────────────────┘  │
│               │                                      │                    │
│               ▼                                      ▼                    │
│  ┌─────────────────────────────────────────────────────────────────────┐  │
│  │ Multi-Chain Live EVM & Solana RPC Client (ETH, BNB, POL, ARB, BASE) │  │
│  │ • eth_getBalance  • eth_call (balanceOf / symbol / decimals / name) │  │
│  │ • eth_estimateGas • eth_gasPrice • eth_sendRawTransaction           │  │
│  └───────────────────────────────┬─────────────────────────────────────┘  │
│                                  ▼                                        │
│  ┌─────────────────────────────────────────────────────────────────────┐  │
│  │ Adaptive Glassmorphism Wallet UI (Light #F5F7FA / Dark #0B0E14)     │  │
│  │ • Network & Account Switchers   • Balance Card + Send/Receive/+Tok  │  │
│  │ • Live Native + ERC-20 List     • QR Receive Modal & Raw Tx Sender  │  │
│  └─────────────────────────────────────────────────────────────────────┘  │
└───────────────────────────────────────────────────────────────────────────┘

┌───────────────────────────────────────────────────────────────────────────┐
│             PARTS B & C: WEBVIEW ENGINE (RECAPTCHA + DESKTOP)             │
│  ┌──────────────────────────────────┐  ┌───────────────────────────────┐  │
│  │ Clean Chrome Mobile / Desktop UA │  │ WebChromeClient.onCreateWindow│  │
│  │ • Strips "; wv" WebView token    │  │ • Floating Modal Child WebView│  │
│  │ • 1st & 3rd-Party Cookie Sync    │  │ • Shared Cookies + window.open│  │
│  └────────────────┬─────────────────┘  └──────────────┬────────────────┘  │
│                   └─────────────────┬─────────────────┘                   │
│                                     ▼                                     │
│  ┌─────────────────────────────────────────────────────────────────────┐  │
│  │ True Desktop Mode Controller                                        │  │
│  │ • ON:  Linux Chrome UA + WideViewPort + JS viewport(1280, 0.35)     │  │
│  │ • OFF: Clean Mobile Chrome UA + Mobile Viewport Reset               │  │
│  │ • Auto-reloads active WebView immediately on every toggle           │  │
│  └─────────────────────────────────────────────────────────────────────┘  │
└───────────────────────────────────────────────────────────────────────────┘
```

### Data Model & Security Safeguards
- **Token & Balance State**: Represents each EVM asset (`symbol`, `name`, `contractAddress`—null for native coin, `decimals`, `isCustom`, `rawBalance`, `formattedBalance`) per chain, storing user-added custom ERC-20 tokens locally in encrypted/private app storage keyed by `chainId`.
- **Verified Cryptographic & WebView Safeguards**:
  - Private keys and recovery phrases remain encrypted at rest using Android Keystore AES-256-GCM, are never logged or transmitted, and all transaction signing happens strictly locally before broadcasting only the signed raw hex payload.
  - Recipient addresses, ERC-20 contract addresses, and numeric transfer amounts are strictly validated before encoding ABI calldata or signing, and Watch-Only accounts cannot trigger signing.
  - Both main and popup (`onCreateWindow`) WebViews explicitly disable `allowFileAccess` / `allowContentAccess` and enforce safe `http://` / `https://` navigation filtering.

### Interactive Component & State Mapping
- **Wallet Screen & Modals**: Switching network or account cancels stale RPC fetches and reloads native + all pre-populated/custom ERC-20 balances in parallel; adding a custom token validates the `0x` contract, auto-probes on-chain metadata, persists it locally, and immediately appends its live balance to the list; tapping **Send** validates inputs, estimates live gas, signs locally, broadcasts via `eth_sendRawTransaction`, refreshes balances, and surfaces the transaction hash with a one-tap Explorer shortcut.
- **Browser Popup Modal**: Observes the active popup WebView state from the engine adapter, renders a dismissible floating glass dialog over `BrowserScreen`, and cleans up/destroys the child WebView cleanly on close or back press.
- **Desktop Mode Switch**: Updating the Desktop Mode preference immediately updates WebView settings, injects/clears the 1280px viewport override, and triggers `webView.reload()` on the active tab.

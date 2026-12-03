<p align="center">
  <img src="beesurf.png" width="140" alt="BeeSurf Logo" />
</p>

<h1 align="center">BeeSurf</h1>

<p align="center">
  <strong>Liquid Glass browser for Android</strong><br/>
  A clean, translucent browser with Speed Dial, built-in tools and a floating glass interface.
</p>

<p align="center">
  <img alt="Platform" src="https://img.shields.io/badge/platform-Android-3DDC84?logo=android&logoColor=white" />
  <img alt="Min SDK" src="https://img.shields.io/badge/minSdk-24-blue" />
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white" />
  <img alt="Release" src="https://img.shields.io/github/v/release/TechieBeeOP/BeeSurf?label=latest" />
</p>

---

## ✨ Features

- 🫧 **Liquid Glass UI**: translucent frosted surfaces with live blur, reflection and adjustable translucency.
- 🌗 **Dark and Light themes**: switch between Dark Obsidian, Light Frost, or follow the system.
- ⚡ **Speed Dial**: quick access shortcuts in a bento grid layout.
- 🔍 **Search and URL bar**: choose your search engine, use voice or visual search.
- 🗂️ **Tabs popup**: switch, create, close and restore tabs without leaving the page.
- 🧰 **Apps & Power Tools**: wallet, bookmarks, downloads, extensions, ad-blocker, desktop mode and more.
- 🎬 **Video Grabber**: detect and save videos from web pages with the built-in media sniffer.
- 👛 **Built-in Web3 Wallet & Extensions**: manage a multi-chain crypto wallet and use browser extensions directly inside BeeSurf.
- 🛡️ **Ad-blocker** and DNS-over-HTTPS support.
- 🧩 **Widgets**: weather, battery, storage and quick events on the home screen.

## 📸 Screens

<p align="center">
  <img src="screenshots/1.png" width="260" alt="Screen 1" />
  <img src="screenshots/2.png" width="260" alt="Screen 2" />
  <img src="screenshots/3.png" width="260" alt="Screen 3" />
</p>

## 🚀 Installation

1. Open the **[Releases](../../releases)** page.
2. Download the latest `BeeSurf-vX.Y.Z.apk` file.
3. Install it on your Android device (allow installation from unknown sources if asked).

## 🛠️ Build from source

**Requirements**

- Android Studio (latest stable)
- JDK 17
- Gradle 9.3.1 (managed by the wrapper)

**Steps**

```bash
git clone https://github.com/TechieBeeOP/BeeSurf.git
cd BeeSurf
```

Create a `.env` file in the project root:

```env
GEMINI_API_KEY=your_api_key_here
```

Then open the project in Android Studio and run the `app` configuration.

## 🤖 Automated releases

Every release is built by GitHub Actions. Trigger it manually from **Actions → Release → Run workflow**, choose `patch`, `minor` or `major`, and the workflow will:

1. Bump the version and `versionCode`.
2. Build a signed release APK.
3. Create a tagged GitHub Release with the APK attached.

## 🔐 Security

- Keep your API keys and signing keys out of the repository.
- Store signing passwords only in GitHub Secrets.

## 👨‍💻 Developer

Developed by **TechieBeeOP**

📥 Telegram : https://t.me/techiebeeop

## 📄 License

Monirul Islam

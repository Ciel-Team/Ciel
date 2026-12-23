<div align="center">
  <picture>
    <source media="(prefers-color-scheme: light)" srcset="docs/assets/ciel-mark-black.svg">
    <img src="docs/assets/ciel-mark-white.svg" width="144" height="144" alt="Ciel wave mark">
  </picture>

  <h1>Ciel</h1>

  <p>Ciel is a music player for Android and Android TV, with music discovery, radio, and shared listening.</p>

  <p>
    <a href="https://github.com/diimhaze/Ciel/releases"><img src="https://img.shields.io/github/downloads/diimhaze/Ciel/total?style=for-the-badge&amp;label=Downloads" alt="Ciel downloads"></a>
    <a href="https://listen.ciel.party/api/stats/live"><img src="https://listen.ciel.party/api/stats/live/badge.svg" alt="Listening now"></a>
    <a href="https://github.com/diimhaze/Ciel/stargazers"><img src="https://img.shields.io/github/stars/diimhaze/Ciel?style=for-the-badge&amp;label=Stars" alt="GitHub stars"></a>
  </p>

  <p>
    <a href="https://github.com/diimhaze/Ciel/releases">Releases</a> ·
    <a href="https://ciel.party">Website</a> ·
    <a href="https://github.com/diimhaze/Ciel-PC">Desktop app</a>
  </p>
</div>

## Explore Ciel

- 🎵 Discover music through Home, Explore, Radio, Search, and Library.
- 🌍 Tailor recommendations to one or more countries.
- 🎧 Listen together with friends using a party code.
- 🎚️ Shape your sound with the equalizer and audio output settings.
- 📱 Pair with Ciel Desktop to control playback and transfer files.
- 📺 Enjoy Ciel on Android TV.
- 📚 Manage your music library and discover new artists, albums, and playlists.

The app is currently available in English.

## Get Ciel

Download Ciel for Android or Android TV from [GitHub Releases](https://github.com/diimhaze/Ciel/releases). Choose the APK for your device, or use the universal APK when available.

## Build from source

You need JDK 21 and the Android SDK.

```sh
git clone https://github.com/diimhaze/Ciel.git
cd Ciel
./gradlew :app:assembleProdDebug   # Android phone
./gradlew :tv:assembleProdDebug    # Android TV
```

On Windows, use `gradlew.bat`.

To run the shared and app unit tests:

```sh
./gradlew :shared:jvmTest :app:testProdDebugUnitTest :tv:testProdDebugUnitTest
```

To run Android lint:

```sh
./gradlew :app:lintProdDebug :tv:lintProdDebug
```

## Project links

- [Ciel Desktop](https://github.com/diimhaze/Ciel-PC) provides the Windows, macOS, and Linux companion app.
- [Ciel Website](https://github.com/diimhaze/Ciel-Website) contains the website and its Cloudflare Worker.
- [Ciel Backend](https://github.com/diimhaze/Ciel-Backend) supports Listen Together, accounts, and device codes.

## License

Ciel uses the [GNU General Public License version 3](LICENSE). See [third_party.md](third_party.md) for third-party code, models, fonts, assets, and their licence terms.

<div align="center">
  <picture>
    <source media="(prefers-color-scheme: light)" srcset="docs/assets/ciel-mark-black.svg">
    <img src="docs/assets/ciel-mark-white.svg" width="144" height="144" alt="Ciel wave mark">
  </picture>

  <h1>Ciel</h1>

  <p>A music player for Android and Android TV with music discovery, radio, and shared listening.</p>

  <p>
    <a href="https://github.com/diimhaze/Ciel/releases"><img src="https://img.shields.io/github/downloads/diimhaze/Ciel/total?style=for-the-badge&amp;label=Downloads" alt="Total downloads"></a>
    <a href="https://listen.ciel.party/api/stats/live"><img src="https://listen.ciel.party/api/stats/live/badge.svg" alt="Listening now"></a>
    <a href="https://github.com/diimhaze/Ciel/stargazers"><img src="https://img.shields.io/github/stars/diimhaze/Ciel?style=for-the-badge&amp;label=Stars" alt="GitHub stars"></a>
  </p>

  <p>
    <a href="https://github.com/diimhaze/Ciel/releases">Releases</a> ·
    <a href="https://ciel.party">Website</a> ·
    <a href="https://github.com/diimhaze/ciel-addon">Ciel addons</a> ·
    <a href="#build-from-source">Build from source</a>
  </p>
</div>

**Topics**  `android` · `android-tv` · `music-player` · `audio-player` · `kotlin` · `jetpack-compose` · `material3` · `music` · `radio` · `equalizer`

## Explore Ciel

- Browse Home, Explore, Radio, Library, and Search across enabled music sources.
- Choose one or more countries for regional music recommendations.
- Listen together with friends using shared party codes.
- Shape playback with the equalizer, audio settings, and output controls.
- Connect to a desktop player and manage playback from your phone.
- Personalize the interface and use Ciel on Android TV.

## Get Ciel

Visit [GitHub Releases](https://github.com/diimhaze/Ciel/releases) for available Android builds. Choose the APK matching your device architecture, or the universal APK when provided.

## Build from source

Install JDK 21 and the Android SDK, then clone the repository and run the Gradle wrapper from its root.

```sh
git clone https://github.com/diimhaze/Ciel.git
cd Ciel
./gradlew :app:assembleProdDebug
```

On Windows, use `gradlew.bat`. To build for Android TV, run `:tv:assembleProdDebug`.

Run the JVM and Android unit tests with

```sh
./gradlew :shared:jvmTest :app:testProdDebugUnitTest :tv:testProdDebugUnitTest
```

## Project links

- [Ciel Website](https://github.com/diimhaze/Ciel-Website) hosts the website and its Cloudflare Worker.
- [Ciel Backend](https://github.com/diimhaze/Ciel-Backend) provides Listen Together, accounts, and device codes.

## License

Ciel is distributed under the [GNU GPL version 3](LICENSE). See [THIRD_PARTY](THIRD_PARTY) for notices and component licenses.

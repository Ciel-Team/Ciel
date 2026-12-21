# Third-party notices, upstreams and licenses

Last reviewed: 2026-12-21

This file groups the third-party code, dependencies, models, fonts, artwork and online services identified in the **current Ciel source tree**. It is intended to be the project's central upstream and licensing index.

Ciel's own code is distributed under the GNU General Public License, version 3. See [LICENSE](LICENSE). Third-party components retain their own copyright and license terms; the project license does not replace those terms.

> **Scope:** this inventory was prepared from the current `main` tree, current Gradle/CMake manifests, in-tree notices and component source headers. No Git history, deleted history, commits, or restoration of deleted content was used. The Gradle list below records direct declarations; the complete resolved transitive dependency graph has not been generated, so this is not yet a machine-verified SBOM.

## 1. Items that need special care

### Orchard-derived audio analysis — AGPL-3.0-or-later

Ciel contains code explicitly marked as ported/adapted from [Orchard](https://github.com/SFG5453/Orchard), Copyright © 2026 SFG545 and Julian-FF2000. The affected Ciel files carry Orchard copyright and AGPL-3.0-or-later notices, and identify the BitChord adaptation copyright where applicable.

The current source headers explicitly identify these files:

- `shared/native/analyzer/`: `audio_analysis.cpp`, `audio_analysis.h`, `tempo_analysis.cpp`, `resampler.cpp`, `resampler.h`, `mel_spectrogram.cpp`, `mel_spectrogram.h`, `vocal_spectrogram.cpp`, `vocal_spectrogram.h`.
- `apps/android/src/main/cpp/jni/`: `analysis_jni.cpp`, `mel_jni.cpp`, `vocal_jni.cpp`.
- `shared/core/src/commonMain/kotlin/app/ciel/haze/playback/smart/`: `TrackAnalysis.kt`, `TransitionPolicy.kt`, `TransitionPlanner.kt`.
- `shared/core/src/jvmSharedMain/kotlin/app/ciel/haze/playback/smart/`: `TrackFeatures.kt`, `MelSpectrogram.kt`, `BeatTracker.kt`, `VocalTracker.kt`.

Upstream license: [Orchard LICENSE (AGPL-3.0-or-later)](https://github.com/SFG5453/Orchard/blob/main/LICENSE) · [GNU AGPL v3 text](https://www.gnu.org/licenses/agpl-3.0.txt).

The Ciel source headers describe the combination under GPLv3 using AGPLv3 section 13, while retaining the AGPL terms for the Orchard-derived part. Preserve those per-file notices and the modification attribution. Make sure binary distributions that contain these files also provide the applicable AGPL license text and corresponding-source information required by the license. Do not relabel these files as GPL-only.

### Mornye-derived bit-perfect audio — LGPL-3.0-only

Ciel's bit-perfect AAudio and direct USB implementations identify adaptations from [Mornye](https://github.com/mornyeapp/Mornye), Copyright © 2026 zarzet. The upstream repository is identified by GitHub as LGPL-3.0.

Adapted-source references include:

- `apps/android/src/main/cpp/bitperfect/exclusive_output.cpp`
- `apps/android/src/main/cpp/bitperfect/usb_transport.cpp`
- `apps/android/src/main/cpp/bitperfect/usb_stream.h`
- `apps/android/src/main/java/app/ciel/haze/playback/audio/bitperfect/` and its `usb/` subdirectory, where the corresponding Kotlin adaptation headers are present.

The Ciel source files carry LGPL-3.0-only SPDX notices and name the Mornye source files. Keep those notices, preserve the source modifications, and provide the LGPL license and the required relinking/source materials when distributing the combined application.

### DST decoder — DSD-Nexus / FFmpeg, LGPL-2.1-or-later

The decoder in `apps/android/src/main/cpp/dsd/dst/` derives from Peter Ross's FFmpeg DST decoder through [DSD-Nexus](https://github.com/wichers/dsd-nexus/tree/b3f443d4c42ccf52806eb57def3b3a34805714bd/libs/libdst), commit `b3f443d4c42ccf52806eb57def3b3a34805714bd`.

- License: LGPL-2.1-or-later.
- Existing attribution and modification notes: [NOTICE](apps/android/src/main/cpp/dsd/dst/NOTICE).
- Full license already present: [COPYING.LGPL-2.1](apps/android/src/main/cpp/dsd/dst/COPYING.LGPL-2.1).

Keep the notice and license with source and binary distributions.

### BitChord relationship and fork status

[BitChord](https://github.com/kushagrasinghx/BitChord) is a related project and is named in Ciel source copyright/adaptation notices. GitHub's repository metadata currently reports **BitChord as not a fork** (`fork: false`). GitHub also reports **Ciel as not a fork** (`fork: false`). This is a repository-metadata statement, not a claim that the projects have no shared or adapted code: Ciel's source contains explicit BitChord adaptation attribution.

BitChord's own current [third-party native-code index](https://github.com/kushagrasinghx/BitChord/blob/main/native/third_party/README.md) and [README credits](https://github.com/kushagrasinghx/BitChord#features) are useful cross-checks, but they do not replace the license notices in Ciel or grant Ciel additional rights.

### Bundled fonts and brand artwork — provenance must be completed

The current tree contains these assets without corresponding license/provenance files in Ciel:

- Apple **SF Pro Display**: `apps/android/src/main/res/font/sf_pro_display_*.otf`. Upstream information: [Apple Fonts](https://developer.apple.com/fonts/). No font license was found in the current Ciel tree. Confirm that the applicable Apple font license permits the intended Android/app redistribution before shipping these files.
- **Google Sans**: `apps/tv/src/main/res/font/google_sans_*.ttf`. No source URL or license text was found in the current Ciel tree. Confirm the exact font package and redistribution permission.
- **Minecraft** font files: `apps/tv/src/main/res/font/minecraft*.otf`. No source URL, copyright owner or license text was found in the current Ciel tree. Confirm provenance and redistribution rights.
- **Spotify logo**: `shared/ui/src/commonMain/composeResources/drawable/spotify_logo.webp`. The asset's source and permission are not documented in Ciel. Spotify names and marks are trademarks of Spotify AB; consult [Spotify's brand guidelines](https://developer.spotify.com/documentation/design). A brand guideline is not itself a license for an unverified image file.

Do not infer a font or logo license from the fact that a similar file also appears in BitChord. These items should remain flagged until the exact source and permitted use are documented.

## 2. Vendored native libraries and build-fetched native code

| Component | Upstream | Version / source in Ciel | License and notes |
|---|---|---|---|
| Chromaprint | [acoustid/chromaprint](https://github.com/acoustid/chromaprint) | CMake identifies 1.6.2; vendored at `shared/native/third_party/chromaprint/` | The in-tree [LICENSE](shared/native/third_party/chromaprint/LICENSE) says Chromaprint's own code is MIT, but the vendored FFmpeg-derived code makes the combined Chromaprint source LGPL-2.1 as a whole. Follow the more restrictive LGPL notice for this bundled copy. |
| KISS FFT | [mborgerding/kissfft](https://github.com/mborgerding/kissfft) | Vendored under Chromaprint's `src/3rdparty/kissfft/` | BSD-3-Clause. The source includes copyright and SPDX markers; license texts are in `COPYING` and `LICENSES/BSD-3-Clause`. An Unlicense text is also present in `LICENSES/Unlicense`; retain both in-tree notices as applicable. |
| Signalsmith Stretch | [Signalsmith-Audio/signalsmith-stretch](https://github.com/Signalsmith-Audio/signalsmith-stretch) | Vendored at `shared/native/third_party/signalsmith-stretch/`; Ciel does not pin a version/commit in a third-party manifest | MIT. Full text: [LICENSE](shared/native/third_party/signalsmith-stretch/LICENSE). |
| Signalsmith Linear | [Signalsmith-Audio/linear](https://github.com/Signalsmith-Audio/linear) | Vendored at `shared/native/third_party/signalsmith-linear/`; Ciel does not pin a version/commit in a third-party manifest | MIT. Full text: [LICENSE](shared/native/third_party/signalsmith-linear/LICENSE). |
| Oboe | [google/oboe](https://github.com/google/oboe) | CMake FetchContent tag 1.11.2, URL hash pinned in `apps/android/src/main/cpp/CMakeLists.txt` | Apache-2.0. Fetched at native build time; not stored as a source subdirectory in the repository. |
| libusb | [libusb/libusb](https://github.com/libusb/libusb) | CMake FetchContent release 1.0.30; SHA-256 pinned in `apps/android/src/main/cpp/CMakeLists.txt` | LGPL-2.1. Fetched at native build time; not stored as a source subdirectory in the repository. |
| DST decoder | [DSD-Nexus source](https://github.com/wichers/dsd-nexus/tree/b3f443d4c42ccf52806eb57def3b3a34805714bd/libs/libdst) | Adapted source under `apps/android/src/main/cpp/dsd/dst/` | LGPL-2.1-or-later; see the dedicated section above and the in-tree NOTICE/COPYING files. |

The Signalsmith upstream/version table in BitChord's current repository records Stretch 1.3.2 and Linear 0.6.6. Ciel does not currently pin those exact versions or commit IDs, so those version numbers are **not** asserted for Ciel.

## 3. ONNX Runtime and model files

| Component / asset | Upstream | Ciel location | License / provenance |
|---|---|---|---|
| ONNX Runtime | [microsoft/onnxruntime](https://github.com/microsoft/onnxruntime) · [Android Maven artifact](https://repo1.maven.org/maven2/com/microsoft/onnxruntime/onnxruntime-android/) | Active dependency is the locally rebuilt `apps/android/libs/onnxruntime-android-1.32.0-automix.aar`; JVM compile-only dependency is 1.32.0. The build script pins upstream tag/commit. | ONNX Runtime is MIT. Ciel rebuilds a reduced native runtime while retaining the official Java API/JNI library; document the build recipe and preserve upstream notices. |
| Legacy ONNX Runtime AAR | [microsoft/onnxruntime](https://github.com/microsoft/onnxruntime) | `apps/android/libs/onnxruntime-android-1.28.0-automix.aar` | The file exists in the tree but is not referenced by the current Android/TV Gradle dependency declarations. Confirm whether it is still needed; if retained in releases, it still needs its notices. |
| Beat This! beat/downbeat model | [CPJKU/beat_this](https://github.com/CPJKU/beat_this) | `apps/android/src/main/assets/beat_this_final0_q8.onnx` | MIT. Ciel's BeatTracker source identifies Beat This! and states that both code and trained weights are MIT. The exact export/checkpoint identifier and source checksum are not recorded alongside the ONNX file; record them when known. |
| Open-Unmix vocals model | [sigsep/open-unmix-pytorch](https://github.com/sigsep/open-unmix-pytorch) | `apps/android/src/main/assets/vocals_umxhq_int8.onnx` | MIT. Ciel's VocalTracker source identifies the Open-Unmix vocals target and states that the weights' MIT license was checked against the Zenodo deposit. Add the exact model DOI/deposit and checksum to the model metadata when available. |

The current source also contains a build script at `shared/native/onnxruntime/build.sh` that builds the 1.32.0 Android runtime from the upstream ONNX Runtime source. Keep it aligned with the bundled AAR and its pinned upstream commit.

## 4. Gradle dependencies

Versions below are the direct declarations found in the current root, Android, TV, shared-core and shared-UI Gradle files. Modules repeated across Android and TV are listed once.

| Dependency / artifacts | Version(s) in Ciel | Upstream | License / notice |
|---|---|---|---|
| Android Gradle Plugin | 9.5.3 | [Android Gradle Plugin](https://developer.android.com/build/releases/gradle-plugin) | Build tool; Apache-2.0. |
| Kotlin Gradle plugins / Kotlin | 2.5.0 | [Kotlin](https://github.com/JetBrains/kotlin) | Build/runtime toolchain. Retain the Kotlin distribution's license notices. |
| Compose Multiplatform plugin | 1.13.0 | [Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform) | Apache-2.0. |
| JetBrains Compose UI/runtime/foundation/animation/Material 3/resources/Desktop UI | 1.13.0; Compose Material icons 1.7.3 | [Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform) | Apache-2.0. |
| Kotlinx Coroutines (core, Guava, test) | 1.11.0 | [kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines) | Apache-2.0. |
| Kotlinx Serialization JSON | 1.13.0 | [kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization) | Apache-2.0. |
| AndroidX Compose BOM, UI, graphics, tooling preview, Material 3, Material icons | BOM 2026.12.00; BOM-managed modules | [AndroidX](https://developer.android.com/jetpack/androidx) | AndroidX components are Apache-2.0; preserve notices from resolved artifacts. |
| AndroidX Activity Compose, Navigation Compose, Lifecycle runtime/viewmodel/process, WorkManager, Core KTX, AppCompat, WebKit, Palette, Security Crypto, Startup Runtime | 1.13.0, 2.10.2, 2.11.1, 2.12.0, 1.19.1, 1.8.0, 1.18.0, 1.1.0, 1.1.0, 1.2.0 | [AndroidX](https://developer.android.com/jetpack/androidx) | Apache-2.0. |
| AndroidX TV Material / TV Foundation | 1.1.0 / 1.0.0 | [AndroidX TV](https://developer.android.com/training/tv/playback/compose) | Apache-2.0. |
| AndroidX Media3: ExoPlayer, Session, Common, DataSource OkHttp, Transformer, Effect, HLS, DASH | 1.11.1 | [AndroidX Media](https://github.com/androidx/media) | Apache-2.0. |
| AndroidX MediaRouter | 1.9.0 | [AndroidX](https://developer.android.com/jetpack/androidx) | Apache-2.0. |
| Coil 3 Compose, Network OkHttp, SVG | 3.7.0 | [coil-kt/coil](https://github.com/coil-kt/coil) | Apache-2.0. |
| Haze, Haze Blur, Haze Blur Materials | 2.2.0 | [chrisbanes/haze](https://github.com/chrisbanes/haze) | Apache-2.0. |
| ZXing core | 3.5.4 | [zxing/zxing](https://github.com/zxing/zxing) | Apache-2.0. |
| Compose RichText UI Material 3 / CommonMark | 0.20.0 | [Maven artifact search](https://search.maven.org/search?q=g%3Acom.halilibo.compose-richtext) | Confirm the exact published artifact's license/notice before release; retain its upstream license file. |
| Ktor client core/OkHttp/content negotiation/serialization/websockets and server CIO/websockets | 3.6.2 | [ktorio/ktor](https://github.com/ktorio/ktor) | Apache-2.0. |
| Java-WebSocket | 1.6.0 | [TooTallNate/Java-WebSocket](https://github.com/TooTallNate/Java-WebSocket) | MIT. |
| InnerTubeX Android and shared InnerTubeX | v0.14.0 | [MetrolistGroup/innertubex](https://github.com/MetrolistGroup/innertubex) | GitHub identifies GPL-3.0. Preserve the upstream GPL notices. |
| NewPipeExtractor | v0.27.1 | [TeamNewPipe/NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) | GitHub identifies GPL-3.0. Ciel builds a stripped JAR that excludes the extractor Utils classes; this does not remove the license obligations for the retained code. |
| nanojson (TeamNewPipe fork) | Commit `e9d656ddb49a412a5a0a5d5ef20ca7ef09549996` | [TeamNewPipe/nanojson](https://github.com/TeamNewPipe/nanojson) · [original mmastrac/nanojson](https://github.com/mmastrac/nanojson) | **This dependency is a fork.** TeamNewPipe's README says it is forked from mmastrac/nanojson. The original README describes dual MIT / Apache Public License terms; verify the fork's retained notices at the pinned commit and include them. |
| jsoup | 1.24.1 | [jhy/jsoup](https://github.com/jhy/jsoup) | MIT. |
| JSR 305 annotations | 3.0.2 | [Maven artifact](https://mvnrepository.com/artifact/com.google.code.findbugs/jsr305/3.0.2) | Confirm/retain the artifact's BSD-family license notice from the resolved artifact. |
| Protocol Buffers Java Lite | 4.37.0 | [protocolbuffers/protobuf](https://github.com/protocolbuffers/protobuf) | Retain the license text shipped by the exact resolved artifact; do not rely only on the repository's GitHub SPDX badge. |
| Mozilla Rhino / Rhino Engine | 1.9.3 | [mozilla/rhino](https://github.com/mozilla/rhino) | Preserve the license included with the exact published artifact. |
| QuickJS Kotlin Android wrapper | 1.1.3 | [Maven Central artifact search](https://search.maven.org/search?q=g%3Aio.github.dokar3%20AND%20a%3Aquickjs-kt-android) · [QuickJS upstream](https://github.com/bellard/quickjs) | Wrapper source/license not confirmed from the current Ciel tree. The QuickJS engine's license must not be assumed to cover the Android wrapper; verify both. |
| SMBJ | 0.15.0 | [hierynomus/smbj](https://github.com/hierynomus/smbj) | Preserve the license from the exact resolved artifact; GitHub did not expose an SPDX identifier in the repository metadata. |
| Google Play Services Cast Framework / Auth | 23.0.0 / 22.0.0 | [Google Cast Android](https://developers.google.com/cast/docs/android_sender) · [Google Sign-In / Identity](https://developers.google.com/identity) | Google Play Services SDK terms apply. These are not identified here as Apache-licensed open-source libraries; include the applicable Google SDK notices/terms. |
| JUnit 4 | 4.13.2 | [junit-team/junit4](https://github.com/junit-team/junit4) | EPL-1.0. |
| OkHttp MockWebServer | 5.5.1 | [square/okhttp](https://github.com/square/okhttp) | Apache-2.0. |
| AndroidX Test JUnit / Espresso | 1.3.0 / 3.7.0 | [AndroidX Test](https://developer.android.com/training/testing) | Apache-2.0. |

### Build repositories and tools

The current build resolves artifacts from Google Maven, Maven Central, Gradle Plugin Portal and JitPack. Repository availability is not a license grant.

- [Google Maven](https://maven.google.com/)
- [Maven Central](https://central.sonatype.com/)
- [Gradle Plugin Portal](https://plugins.gradle.org/)
- [JitPack](https://jitpack.io/)
- [Gradle Wrapper distribution 9.9.4](https://services.gradle.org/distributions/gradle-9.9.4-bin.zip) — Gradle is Apache-2.0; the wrapper JAR is present at `gradle/wrapper/gradle-wrapper.jar`.
- [CMake](https://cmake.org/) 4.1.2 and Android NDK 30.0.16248370 are build tools, not separately declared application libraries.

## 5. Fonts and other bundled visual assets

| Asset | Location | Upstream / license |
|---|---|---|
| Vazirmatn Regular | `shared/ui/src/commonMain/composeResources/font/vazirmatn_regular.ttf` | [Vazirmatn project](https://github.com/rastikerdar/vazirmatn); SIL Open Font License 1.1. Copyright © 2015 The Vazirmatn Project Authors. The current Ciel tree does not include the OFL text; add a copy to the project's distributed notices before shipping. BitChord's current repository has a copy at [licenses/Vazirmatn-OFL.txt](https://github.com/kushagrasinghx/BitChord/blob/main/licenses/Vazirmatn-OFL.txt). |
| SF Pro Display | `apps/android/src/main/res/font/sf_pro_display_*.otf` | [Apple Fonts](https://developer.apple.com/fonts/); no license copy/provenance found in Ciel. See special-care warning above. |
| Google Sans | `apps/tv/src/main/res/font/google_sans_*.ttf` | No source or license copy found in Ciel. See special-care warning above. |
| Minecraft font | `apps/tv/src/main/res/font/minecraft*.otf` | No source or license copy found in Ciel. See special-care warning above. |
| Spotify logo | `shared/ui/src/commonMain/composeResources/drawable/spotify_logo.webp` | Source/permission not recorded; Spotify branding is subject to Spotify's rights and brand guidance. |
| Ciel wave/logo assets | `apps/android/src/main/assets/Logo*.svg`, `docs/assets/ciel-mark-*.svg` | Appear to be project artwork; no third-party origin is recorded in the current source tree. |

## 6. Online music, lyrics and platform integrations

These are remote services/content providers, not libraries bundled by Gradle. Their names, artwork, lyrics, metadata, streams and APIs remain subject to the respective provider's terms, policies, copyrights and trademarks. Listing a provider here does not imply endorsement, affiliation, or a license to redistribute its content.

### Music sources, accounts and playback platforms

- [YouTube Music](https://music.youtube.com/) — music catalogue/stream integration; the current code uses InnerTube/NewPipe-related libraries. [YouTube API Services Terms](https://developers.google.com/youtube/terms/api-services-terms-of-service).
- [NetEase Cloud Music](https://music.163.com/) — catalogue, account and lyrics integration. Ciel's request-encoding implementation follows [NeteaseCloudMusicApiEnhanced](https://github.com/Mirakelor/NeteaseCloudMusicApiEnhanced); the MIT text currently present in Ciel is `apps/android/src/main/assets/licenses/NeteaseCloudMusicApiEnhanced-MIT`. Original notice names Binaryify.
- [JioSaavn](https://www.jiosaavn.com/) — optional streaming source referenced by Ciel's source-kind descriptions.
- [Spotify](https://www.spotify.com/) — account/library import and Canvas/artwork integration. [Spotify Developer Terms](https://developer.spotify.com/terms).
- [Last.fm](https://www.last.fm/) — scrobbling and related metadata. [Last.fm API](https://www.last.fm/api).
- [Google Cast](https://developers.google.com/cast) — casting support through Google Play Services.
- [SMB](https://www.samba.org/samba/what_is_samba.html) — network file-share access through SMBJ.
- User-provided addon/module URLs — Ciel supports user-configured addon or JavaScript module sources. Their operators, code, APIs and terms vary; these are not one Ciel-owned upstream.

### Lyrics and timed-text providers

Ciel's current lyric-provider code makes requests to the following external providers:

- [LRCLIB](https://lrclib.net/)
- [Genius](https://genius.com/)
- [BiniLyrics](https://github.com/binimum) — API endpoint: `lyrics-api.binimum.org`.
- [LRC.RED](https://lrc.red/)
- [KuGou](https://www.kugou.com/)
- [Megalobiz](https://www.megalobiz.com/)
- [Unison](https://unison.boidu.dev/)
- [SimpMusic lyrics API](https://api-lyrics.simpmusic.org/v1/) — related project: [maxrave-dev/SimpMusic](https://github.com/maxrave-dev/SimpMusic).
- NetEase Cloud Music lyrics — see the NetEase section above.

Lyrics and metadata are provider-supplied content. Do not treat an API endpoint or a provider name as permission to copy, host or redistribute its content.

## 7. License text and notice files already present in Ciel

The following license/notice files are present in the current tree. Keep them in source distributions and include the applicable texts in binary distributions:

- [Project GPLv3](LICENSE)
- [Apache-2.0 text](apps/android/src/main/assets/licenses/Apache-2.0)
- [NeteaseCloudMusicApiEnhanced MIT text](apps/android/src/main/assets/licenses/NeteaseCloudMusicApiEnhanced-MIT)
- [DST decoder LGPL-2.1 text](apps/android/src/main/cpp/dsd/dst/COPYING.LGPL-2.1)
- [DST decoder provenance and modifications](apps/android/src/main/cpp/dsd/dst/NOTICE)
- [Chromaprint license and combined LGPL/MIT explanation](shared/native/third_party/chromaprint/LICENSE)
- [KISS FFT notices](shared/native/third_party/chromaprint/src/3rdparty/kissfft/COPYING) and its `LICENSES/` directory
- [Signalsmith Linear MIT](shared/native/third_party/signalsmith-linear/LICENSE)
- [Signalsmith Stretch MIT](shared/native/third_party/signalsmith-stretch/LICENSE)

The Orchard AGPL, Mornye LGPL-3.0, Open Font License for Vazirmatn, and licenses/notices for external Gradle artifacts must also be made available to recipients as required by the applicable license. A link in this index is a pointer to the upstream source; it is not a replacement for shipping required license text.

## 8. Release and maintenance checklist

Before publishing an APK, TV APK, AAR or other binary:

1. Include all applicable license texts and NOTICE files in the distributed source/binary package or a clearly accessible open-source notices screen.
2. Include the AGPLv3 and LGPL license texts required by the Orchard-derived and Mornye/DST components, and provide the corresponding-source/relinking materials required by each applicable license.
3. Add the Vazirmatn OFL text. Confirm the exact SF Pro Display, Google Sans and Minecraft font licenses and the Spotify logo source/permission; replace or remove any asset that cannot be cleared.
4. Resolve and record the license for the SF Symbols Android library, QuickJS Android wrapper, Compose RichText artifact, SMBJ and any artifacts whose license is marked for verification above.
5. Decide whether the unused 1.28.0 ONNX Runtime AAR is necessary; remove it if not, or include its applicable notices if it is shipped.
6. Generate a release-time dependency/SBOM report for the actual resolved Gradle graph, including transitive dependencies for Android, TV and shared targets. Update this file whenever dependencies, versions, model weights, fonts or service integrations change.
7. Keep upstream versions, commits, checksums and model provenance pinned where possible. Record whether a component is vendored, fetched during build, bundled as a binary, or only accessed remotely.

This document is a source inventory and attribution aid, not legal advice. For commercial distribution or unresolved copyleft/proprietary asset questions, obtain a license review.

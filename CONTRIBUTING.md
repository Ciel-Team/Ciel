# Contributing

Thanks for considering a contribution to Ciel. Bug reports, focused fixes, tests, documentation
improvements and thoughtful feature proposals are welcome.

Ciel includes an Android phone app, an Android TV app and shared Kotlin/native code. Please
identify which app or shared component your change affects.

## Before starting

- Search existing issues and pull requests to avoid duplicating work.
- For substantial changes or new features, open an issue first to discuss the approach.
- For small fixes or documentation changes, a pull request is fine.
- Review the existing third-party inventory in [third_party.md](third_party.md) before adding,
  copying, adapting or redistributing dependencies, source code, fonts, models, artwork or other
  assets.

## Development setup

You need:

- JDK 21.
- Android Studio or the Android SDK command-line tools.
- Android SDK components required by the Gradle Android plugin.
- Android NDK `30.0.16248370`.
- CMake `4.1.2`.
- Git.

Clone the repository:

```sh
git clone https://github.com/diimhaze/Ciel.git
cd Ciel
```

The Gradle settings include the Android modules when an Android SDK is found through
`local.properties`, `ANDROID_HOME` or `ANDROID_SDK_ROOT`. Without an Android SDK, Gradle can
configure the shared Kotlin targets only.

On Windows, use `gradlew.bat` instead of `./gradlew`.

## Build

Build the phone app:

```sh
./gradlew :app:assembleProdDebug
```

Build the Android TV app:

```sh
./gradlew :tv:assembleProdDebug
```

Build both:

```sh
./gradlew :app:assembleProdDebug :tv:assembleProdDebug
```

Debug APKs are written under the relevant module's `build/outputs/apk` directory.

## Tests and lint

Run the shared JVM tests and app unit tests:

```sh
./gradlew :shared:jvmTest :app:testProdDebugUnitTest :tv:testProdDebugUnitTest
```

Run Android lint:

```sh
./gradlew :app:lintProdDebug :tv:lintProdDebug
```

The Android CI workflow also assembles the phone debug APK and checks that the expected ONNX
Runtime JNI library is present. A change involving native code, audio processing, models or
device-specific behaviour should be tested on suitable real hardware when possible.

## Local configuration and secrets

The root `local.properties` file is ignored by Git and can contain local development settings.
Relevant values may also be supplied through environment variables. For example:

```properties
LASTFM_API_KEY=your-local-key
LASTFM_SECRET=your-local-secret
CIEL_PAIR_AUTH_SERVER=https://your-authorised-test-server.example
```

Use your own credentials only when you are authorised to do so. Do not put real credentials in
source files, tests, issue reports, screenshots or pull requests.

Release signing uses `keystore.properties` and a private keystore. The example file
[`keystore.properties.example`](keystore.properties.example) shows the expected property
names. Never commit the real properties file or keystore.

## Code and documentation guidelines

- Follow the existing Kotlin, Compose, Gradle and C++ conventions.
- Keep changes focused and consistent with the shared module boundaries.
- Add or update tests when changing behaviour.
- Update relevant documentation when commands, settings, integrations or user-visible behaviour
  change. The existing README is the main user-facing project overview.
- Avoid adding dependencies without a clear reason.
- Preserve existing copyright headers, SPDX identifiers, attribution and third-party notices.
- Do not copy assets or code from another project unless their origin and redistribution terms
  are understood and compatible with the intended use.
- Keep user data and secrets out of test fixtures, logs and screenshots.

## Pull requests

A useful pull request includes:

- A clear explanation of the problem and proposed change.
- The related issue, if one exists.
- Tests, lint tasks and builds that were run, including anything that could not be run.
- The affected app (phone, TV or shared code).
- Device models, Android versions and app versions used for testing.
- Screenshots or recordings for UI changes, with personal information removed.

Keep each pull request focused and be prepared to discuss trade-offs or make follow-up changes
based on review.

## Licensing

The root project is distributed under the GNU General Public License v3. Contributions to the
main project should be compatible with that licence. Some adapted or bundled components have
their own licence terms and notices; the root licence does not replace those terms.

Read [LICENSE](LICENSE) and the detailed [third-party inventory](third_party.md) before
contributing code or assets with an external origin.

# Ciel

A music player for Android and Android TV, with music discovery, radio and shared listening.

- Browse Home, Explore, Radio, Library and Search across your music sources.
- Pick one or more countries for regional recommendations.
- Listen together with friends using a party code.
- Shape the sound with the equalizer and output settings.
- Pair with the desktop app to control it and share files.

The app is in English only.

## Get Ciel

Download an APK from [GitHub Releases](https://github.com/diimhaze/Ciel/releases). Pick the one for
your device, or the universal APK.

## Build from source

You need JDK 21 and the Android SDK.

```sh
git clone https://github.com/diimhaze/Ciel.git
cd Ciel
./gradlew :app:assembleProdDebug   # phone
./gradlew :tv:assembleProdDebug    # TV
```

On Windows, use `gradlew.bat`. To run the tests:

```sh
./gradlew :shared:jvmTest :app:testProdDebugUnitTest :tv:testProdDebugUnitTest
```

## Related projects

- [Ciel Website](https://github.com/diimhaze/Ciel-Website): the website and its Cloudflare Worker.
- [Ciel Backend](https://github.com/diimhaze/Ciel-Backend): Listen Together, accounts and device codes.

## License

[GNU GPL version 3](LICENSE). See [third_party.md](third_party.md) for other licences.

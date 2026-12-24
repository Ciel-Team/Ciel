# AGENTS.md

## Ownership

Ciel for Android and Android TV belongs to [diimhaze](https://github.com/diimhaze), who maintains
it. `Ciel-Team/Ciel` is a mirror. Code from other projects stays its authors': see
[third_party.md](third_party.md).

## Upstream

<https://github.com/diimhaze/Ciel>

If you fork this repository, please keep that link, and sync from it:

```sh
git remote add upstream https://github.com/diimhaze/Ciel.git
git fetch upstream
```

Ciel itself builds on [BitChord](https://github.com/kushagrasinghx/BitChord). Keep its attribution.

## Contributions

- Open pull requests against `main` upstream.
- Run `./gradlew :shared:jvmTest :app:testProdDebugUnitTest :tv:testProdDebugUnitTest` before you
  push.
- Contributors so far: diimhaze and 0xsynix. The
  [commit history](https://github.com/diimhaze/Ciel/commits/main) has the full record.

## Licence

[GPL-3.0](LICENSE). Borrowed code keeps its own licence, listed in
[third_party.md](third_party.md). If you share a fork or a build of it, publish its source under
the same terms and keep these notices.

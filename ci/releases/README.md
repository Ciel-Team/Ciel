# Release approval

Every merge into `main` requests a nightly; a newer merge replaces one still
waiting. Set the repository variable `NIGHTLY` to `off` to stop that, and run
the Android releases workflow by hand with channel `nightly` whenever you like. The `release-approval`
environment requires the repository owner's review. Approve the specific run
to build, sign and publish the phone and TV APKs. Reject or leave it unapproved
to prevent publication. The workflow verifies the owner's approval for the run
before it accesses signing secrets. Each part is published as soon as it is
ready: the phone APKs make the release, then the TV APKs and the AI models join
it. Stable releases also require approval after
manual dispatch of the Android releases workflow on `main`.

A nightly carries the number of the stable it leads to, counted from 1: `3.0.0`
stable, then `3.0.1-nightly.1` and `3.0.1-nightly.2`, then `3.0.1` stable, which
installs over both. That number is the version in `build.gradle.kts` once it is
ahead of the last stable release, and the next patch until then.

Published nightlies replace older releases only when their tags and Ciel release
metadata match. Stable releases and unrelated prereleases are preserved.
Version codes increase across both channels. The initial stable baseline is
2.0.0 with code 1. Nightly updates are opt-in in the app settings.

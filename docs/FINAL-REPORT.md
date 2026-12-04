# Repository status report

This report describes the checked-in source configuration, not a published release. `release/production.properties` currently sets versionCode 117, versionName 1.5.7 and tag `stage20`. Verify the matching GitHub release, APK, source archive and signing certificate before describing those assets as published.

## Included in this checkout

- Offline SAF library with paged tracks, albums, artists, folders, favorites and playlists.
- Track sorting by track number, title, artist or album; queue paging uses the same stable ordering.
- Media3 playback, cassette/vinyl displays, DSP, Audio Lab, OTA updates and Android USB mixer telemetry.
- DSD64/128/256 decoding through the native FIR to PCM for Android AudioTrack.

DSD is not sent as native DSD or DoP. USB mixer and decoder telemetry describe Android's reported route and format; they do not establish bit-perfect samples or measure the USB electrical signal.

## Verification status

The repository contains unit, Robolectric, native-host and release workflow checks. The library, playback and app unit-test command was attempted during this review, but Gradle stopped while configuring `:playback` because this host has no Android SDK configured; no suite ran. The checked-out tree has not been verified here on Xiaomi 14 Pro / Android 16, HyperOS or a physical USB DAC. Do not infer device behavior from host tests.

See [device verification](DEVICE-VERIFICATION.md) for the required device matrix and result fields. Record the commit, APK digest, device/build fingerprint and logs for each run before marking a row verified.

## Change history

Earlier stage reports under `docs/` describe the implementation and release state at those points in time. In particular, Stage 11's 298-test host gate and its APK hashes are historical results and do not describe this checkout.

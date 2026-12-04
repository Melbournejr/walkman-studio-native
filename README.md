# Mio Player

Mio Player is an offline Hi-Fi music player for Android 8 and later. Browse local tracks, albums, artists, folders, favorites and playlists, sort track collections by track number, title, artist or album, then listen with the modern player or the optional cassette and vinyl displays. Audio Lab shows the source, decoder, DSP and observed Android output.

- [Official Android releases](https://github.com/Melbournejr/walkman-studio-native/releases/latest)
- [Mio design audit, migration notes and interface previews](docs/mio-player-design.md)
- [Audio engine, supported signal paths and known limits](docs/audio-engine-upgrade.md)
- [Production signing and OTA release procedure](docs/production-signing.md)
- [Device and USB DAC verification checklist](docs/DEVICE-VERIFICATION.md)

## Build and test

Use JDK 21, Android SDK Platform 36, Build Tools 35.0.0, NDK 30.0.16248370 and CMake 3.22.1. The Gradle wrapper pins Gradle 8.13. Linux host checks also require Python 3 and a C++ compiler.

```sh
./gradlew :core:test :playback:hostNative :library:testDebugUnitTest \
  :playback:testDebugUnitTest :app:testDebugUnitTest :app:assembleRelease \
  :app:lintRelease :library:lintRelease :playback:lintRelease
```

The checked-in release metadata configures version 117 (`1.5.7`, tag `stage20`). This describes the checkout's release configuration; it does not claim that a matching public APK has been published or device-verified. Local release builds are unsigned. Official releases use the protected signing workflow and include ARM64 and x86_64 libraries. The app ID is `com.walkmanstudio.nativeplayer`. Production releases since Stage 12 use the pinned production certificate. Stage 11 used a different certificate and requires the documented one-time reinstall.

Mio reads music from folders you grant through Android's picker. It keeps the local library index and settings in its private data directory. DSD playback is converted to PCM for Android AudioTrack; the app does not provide native DSD/DoP output or claim hardware bit-perfect playback. See the audio and device verification documents for measured and unverified behavior. The playback log export is available under **Settings → About**.

Licensed under [GPL-3.0-or-later](LICENSE). See [NOTICE](NOTICE) and the corresponding source archive supplied with each release. Earlier stage reports remain in [docs](docs).

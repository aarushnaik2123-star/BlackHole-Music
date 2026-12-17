# BlackholeMusic

A lightweight native Android music-player foundation with a dark cosmic / glass-inspired interface.

## Current status

This is an early development scaffold, not a finished music service.

- Native Android app using Kotlin and Jetpack Compose.
- Minimum Android version: Android 8.0 (API 26).
- Local audio library discovery through Android MediaStore.
- Media3 ExoPlayer + MediaSession playback service foundation.
- CSV playlist metadata import/export utility.
- GitHub Actions workflow builds a debug APK and stores it as a workflow artifact.

## Build

Open this repository in Android Studio (JDK 17, Android SDK 35), or run:

```bash
gradle assembleDebug
```

The APK output is `app/build/outputs/apk/debug/app-debug.apk`.

GitHub Actions runs on pushes to `main` and can also be started manually from the Actions tab. Download the APK from the completed workflow's Artifacts section.

## Current limitations

- Playback is for audio files already available on the device. No media is downloaded by this app.
- Playlist CSV parsing/export is a foundation utility; playlist screens and file-picker workflows are not wired yet.
- Spotify, YouTube and YouTube Music integrations are not included. Any future integrations must use official, permitted APIs or supported links.
- The visual design is a first pass; blur-heavy effects are intentionally avoided to keep the app responsive on older devices.
- Builds have not yet been verified on a physical device. Check the Actions result before treating an APK as tested.

## Project

Application ID: `com.blackhole.music`  
Version: `0.1.0`

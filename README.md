# Navis Music Player

Android Studio project cho ung dung nghe nhac Navis.

## Modules

Project nay gom 3 module:

```text
mobile      - app mobile package com.navis.musicplayer
automotive  - app automotive package com.navis.musicplayer
shared      - MediaBrowserService/MediaSession va logic quet/phat nhac
```

Service phat nhac nam trong:

```text
shared/src/main/java/com/navis/musicplayer/shared/MyMusicService.kt
```

## Build

Mo branch nay bang Android Studio, hoac build bang terminal:

```bash
./gradlew assembleDebug
```

Build rieng automotive:

```bash
./gradlew :automotive:assembleDebug
```

Build rieng mobile:

```bash
./gradlew :mobile:assembleDebug
```

APK debug:

```text
automotive/build/outputs/apk/debug/automotive-debug.apk
mobile/build/outputs/apk/debug/mobile-debug.apk
```

## Runtime note

App nay la music player dung Android media APIs:

```text
MediaBrowserService
MediaSession
MediaPlayer
```

Khong phu thuoc vao native Binder services `navis_services` tren branch `main`.
Neu can dua app vao image AOSP thi co the tao Android.bp rieng trong
`packages/apps`, hoac install APK bang ADB de test nhanh.

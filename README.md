# Karaoke Songlist

Fast, lightweight Android songbook for Platinum Karaoke devices (KS, Junior and KBOX series). Unofficial, not affiliated with Platinum Karaoke.

## Features

- About 25,000 song numbers, searchable offline
- Search by title, artist or number; title matches come first
- YouTube shortcut for every song
- Random song from the current search or favorites
- Lyrics lookup and find-by-lyrics in the browser
- Favorites, sorting, CSV import (`number;title;artist`)
- English (default) and German
- Checks GitHub Releases for updates at startup
- About 2 MB, no third-party libraries, Android 5.0+

## Install

Download the APK from the [latest release](../../releases/latest) and open it on your phone.

## Build

Requires JDK 17, Python 3, Bash and the Android SDK (platform 35, build-tools 35.0.0).

```bash
export JAVA_HOME=/path/to/jdk-17 ANDROID_HOME=/path/to/Sdk
bash build.sh
```

The first build creates a signing key (`signing.p12`, `signing.pass`). Keep both files private and backed up: updates must be signed with the same key.

To publish an update, raise `versionCode` and `versionName` in `AndroidManifest.xml`, build, and attach the APK to a release tagged `v<versionName>`.

## Song data

Collected from the song lists published by Platinum Karaoke, completed with entries from [jimcan/platinum_karaoke_digital_songbook](https://github.com/jimcan/platinum_karaoke_digital_songbook). Not every song is available on every device.

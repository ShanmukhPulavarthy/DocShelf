<img width="3264" height="1632" alt="DocShelf Banner" src="https://github.com/user-attachments/assets/06f98f0f-416d-4377-bc9d-9c9231e12d6f" />
# DocShelf

**All your documents, beautifully organised.** DocShelf finds every PDF, Word, PowerPoint, Excel,
text, font and APK file on your Android phone and puts them on one tidy shelf, with smart folders,
quick previews and a design that follows Google's Material 3 Expressive style.

[![Latest release](https://img.shields.io/github/v/release/ShanmukhPulavarthy/DocShelf?label=download&sort=semver)](https://github.com/ShanmukhPulavarthy/DocShelf/releases/latest)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)
![No internet permission](https://img.shields.io/badge/internet-not%20used-success)

## Download

Get the latest **DocShelf-v4.0.apk** from the [Releases page](https://github.com/ShanmukhPulavarthy/DocShelf/releases/latest)
and open it on your phone. Android asks once to allow installs from your browser or file manager.
New versions install over the old one and keep your folders, stars and settings.

## Features

**Find everything**
- Tabs for PDF, Word, PowerPoint, Excel, Text, Fonts and APKs, plus All Docs and Starred, with live counts.
- Instant search, and sorting by name, date, size or recently opened. Each tab and folder remembers its own sort, or use one sort everywhere.
- Reorder the tabs by dragging, swipe sideways to switch, tap again to jump to the top.

**Organise without moving files**
- **Smart folders**: give a folder keywords and it fills itself with every matching file, now and in future.
- Normal folders, adding files by hand, keeping a file out of a folder, and pinning a folder as its own tab with a symbol.
- **Save to DocShelf**: share a document from any app straight into a folder.
- Folders are shortcuts. Your files never move.

**Work fast**
- **Quick look**: hold a PDF's icon to scroll its pages, pinch to zoom and jump with the scrubber, without leaving the app.
- Two-finger select, shake to act on selected files (and shake to undo), batch rename and Copy to….
- Rename, share, star, file info and delete with a 30-day trash and Undo, plus a Document cleaner that finds duplicates.
- Home-screen shortcuts for any file or folder, app-icon shortcuts and a home-screen widget.

**Share and back up**
- Back up your settings and folders to a small file, restore them, or send chosen folders to a friend.
- Shared folders find the same files on the other phone by **fingerprint**, even when they're named differently, including files downloaded later.

**Feels great**
- Material 3 Expressive shapes and motion, your wallpaper's colours, Light, Dark, System and pure **Black** themes, and a choice of app icon styles.
- Crisp, precise haptics throughout.
- Plus a little secret. Can you find it?

## Privacy

DocShelf **has no internet permission**: it can't send anything anywhere. Your files, folders and
settings stay on your phone. Backups are files you save or share yourself.

| Permission | Why |
|---|---|
| All files access (Android 11+) / storage (Android 8–10) | To list your documents, and to rename, move to trash or copy them when you ask |
| Vibrate | Haptic feedback |

## Requirements

Android 8.0 (API 26) or newer. Tested on Android 14–15 (Xiaomi HyperOS, realme UI, Nothing OS).

## Build it yourself

Requirements: JDK 17 and the Android SDK (platform 36, build-tools 36.0.0).

```bash
git clone https://github.com/ShanmukhPulavarthy/DocShelf.git
cd DocShelf
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
```

Release builds are signed with a private key that isn't part of this repository. To sign your
own, create a `keystore.properties` next to `settings.gradle.kts` with `storeFile`,
`storePassword`, `keyAlias` and `keyPassword`, then run `./gradlew assembleRelease`.

**Built with** Kotlin, Jetpack Compose, Material 3 (Expressive), Navigation Compose, DataStore,
AndroidX Graphics Shapes and Android's built-in PdfRenderer. There are no analytics, ads or
network libraries.

## What's new

See [CHANGELOG.md](CHANGELOG.md) for every release. The latest notes are in
[docs/releases](docs/releases).

## Feedback

Found a bug or have an idea? In the app: **Settings → Contact → Report a bug / Suggest a feature**,
or open an [issue](https://github.com/ShanmukhPulavarthy/DocShelf/issues).

---

Idea by **Shanmukh #2**.

## License

DocShelf is released under the [MIT License](LICENSE).

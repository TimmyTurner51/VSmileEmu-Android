# VSmileEmu for Android

An experimental Android emulator based on [sp1187’s veesem](https://github.com/sp1187/veesem). The Android interface uses Kotlin and Jetpack Compose. The console runs in a C++ core through JNI.

## Upgrading from v0.1 or v0.2

Version 0.3 uses a new release signing key. Android requires a one-time uninstall of the old app before you install v0.3. Back up your library first, including any saves, and make sure it lives in shared storage outside the app's private folders. Uninstalling clears private settings and files. Select the same library folder after installation and set up your controls again. The separate VSmile Preview app can stay installed.

## Get started

1. Install the signed **VSmileEmu v0.3 APK** from [Releases](https://github.com/TimmyTurner51/VSmileEmu-Android/releases). Android 8.0 or later is required.
2. Choose the parent folder containing `bios` and `roms`. An empty folder also works. The app creates missing `bios`, `roms`, `saves` and `screenshots` folders.
3. Put your own 2 MiB system BIOS in `bios/vsmile_bios.bin` and uncompressed cartridge files up to 8 MiB in `roms`. Use the refresh button to rescan. No ROMs or BIOS are included.

## Cartridge artwork

Cartridge view shows artwork above the game title. Tap the list icon for compact rows. The public build has **no default provider** and includes no scans. You can always add your own photo from a game's three-dot menu. Artwork is kept in private storage and removed when you uninstall.

1. Open **Settings → Cover provider** or use the photo icon in the library.
2. Paste an HTTPS folder URL for a server hosting the filenames in [the cartridge index](app/src/main/assets/cartridges.tsv), or paste a template with a single placeholder in its path.
   - `https://example.org/carts/{file}` uses the catalog's image filename. A plain folder URL works the same way.
   - `https://example.org/carts/{title}.png` uses the URL-encoded game title from the ROM filename, without the extension or trailing region and revision tags. This works for games outside the catalog too.
3. Save and use the photo icon to download missing images. Clearing the URL and saving disables future downloads. Existing images remain until removed through the game's menu.

These example URLs are illustrative. Use a trusted server you have permission to access. The app does not follow redirects, accept credentials or query strings, or support arbitrary website search pages. Saving a provider and rescanning the library make no network requests. When downloading, the selected server sees your IP address and the requested filename or game title. ROM contents and checksums stay on your device.

The 39-entry catalog is derived from LaunchBox Games Database VTech V.Smile **Cart - Front** metadata. Matching uses titles, skips existing images and asks before using other regional editions. For a manual correction, open a game's menu. To regenerate the index from a local metadata archive, run `python tools/cartridges.py /path/to/Metadata.zip`.

## Play

- Search by game name or region. Tap a game to launch it.
- Choose PAL (50 Hz) or NTSC (60 Hz) in library settings before launching a game. PAL remains the default.
- Drag or tap the stick, and press the orange Enter button to select. The four color buttons follow controller light signals from the console.
- Pause with the top-right button or Android Back. The Game tab has image size, pixel smoothing, audio and frame rate controls. The Controls tab has the classic, grid, row and diamond layouts, a left-handed option and hardware remapping.
- Resume returns to the same session. Exit to library ends the session. Automatic save states are not implemented.

## Build

Use JDK 17 or 21, Android SDK 34, CMake 3.22.1 and the project Gradle wrapper. Set ANDROID_HOME or use Android Studio’s local SDK configuration.

`gradlew.bat assembleDebug testDebugUnitTest`

The preview APK is written to `app/build/outputs/apk/debug/app-debug.apk`. It uses `com.vsmileemu.android.preview` and can coexist with production.

Run `gradlew.bat assembleRelease testReleaseUnitTest lintRelease` for the unsigned production APK. Sign it outside the repository with the release key. The production package remains `com.vsmileemu.android`. Never commit a keystore, password or private provider configuration.

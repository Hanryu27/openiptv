# OpenIPTV

**English** · [Español](README.es.md)

Native IPTV player for Android (phone and Android TV). The app **includes no content**: every user brings their own playlists.

Status: **F5** (Android Auto, radio mode) on top of **F4d** (optional FFmpeg extension for AC3, E-AC3 and MP2), **F4c** (catch-up), **F4b** (Xtream movies and series), **F4a** (DASH, RTSP and RTMP streams besides HLS and MPEG-TS, and backups) and **F3** (Xtream Codes and programme guide). On the phone you can add M3U playlists and Xtream accounts, browse, search, keep favorites and recents, watch and listen to channels and check the guide (current and next programme in the lists, and a schedule grid). The TV does the same with just the remote (side menu, channel list, zapping with up/down, channel overlay with OK, banner with the current programme and guide grid). See `docs/` (in Spanish) for requirements, architecture and the phase plan.

**Version 0.1.0 ships with the programme guide turned off**: the Guide tab, the current and next programme in the lists and catch-up (chosen from the guide). It doesn't load reliably with real playlists yet and will come back in a later version (D56). The steps below marked *(off in 0.1.0)* don't apply for now.

## Download

The signed APK of each version is in [GitHub Releases](https://github.com/Hanryu27/openiptv/releases), with its SHA-256. To check that an APK is genuine, `apksigner verify --print-certs openiptv-<version>.apk` (in the Android SDK's `build-tools`) must show this certificate SHA-256 digest:

```
13ac1a1258637c8a8a3c80803bb824ee4f5b73fec58f3ef9ea50b459f1916d45
```

A release APK cannot be installed over a development build (or the other way round) because they are signed with different keys: Android asks you to uninstall first, which deletes the app's data. Export a backup before switching.

## Quick start (phone)

1. **Sources → Add source**: from a URL (optionally with User-Agent, Referer and an automatic refresh interval) or from a local file.
2. **Channels** shows the playlist's groups; tap a channel to play it. Previous/next zap within the group.
3. **Xtream Codes account**: in Sources → Add source → Xtream Codes account, with server (`http://host:port`), username and password. The password is stored encrypted; the account status and expiry date are shown. The stream format (HLS or MPEG-TS) is chosen in the editor.
4. **Guide** *(off in 0.1.0)*: playlists with `url-tvg` and Xtream accounts import their XMLTV guide in the background. You can also type its URL in the editor, and "Update guide" (source menu) imports it again. The **Guide** tab shows the grid for your favorites or for a group.
5. **Backup**: in Sources, "Export backup" and "Import backup" save and restore your sources, favorites and settings as JSON. Xtream passwords are not included, but the file holds your playlist URLs, so keep it somewhere safe.
6. **Movies and series**: with an Xtream account, the **VOD** tab (on TV, "Movies" and "Series" in the side menu) shows its catalogue by category, with details, synopsis and playback; a series' episodes are queued. The catalogue is fetched from the server when each category is opened.
7. **Catch-up** *(off in 0.1.0)*: in the guide, a past programme on a channel with an archive (`catchup` in the playlist or `tv_archive` in Xtream) plays from the start: on the phone, tap it and choose "Watch from the start"; on TV, press OK on a finished programme. It only goes back as far as the guide does (one day).
8. **Android Auto**: the app shows up as a media app. In the car there are Favorites, Recent and Groups (from the source chosen on the phone, without movies or series), and only the channel's sound plays, with the current programme. "Play <channel> on OpenIPTV" plays the closest match. The first time on mobile data it warns that the video is downloaded too. Since the app is not on Google Play, enable developer mode and "Unknown sources" in Android Auto.
9. In the player: audio and subtitle tracks, favorite, **audio only** (video is still downloaded) and picture-in-picture. Pressing Home switches the video to picture-in-picture, and audio keeps playing in the background with a notification.

On Android 17 and later, a source on your local network (a NAS, Tvheadend, a server at `192.168.x.x`...) needs the local network permission, which Android shows as *Nearby devices*: the app asks for it when you save that source. If you deny it, allow it later in the app's permissions.

The app includes no content: every user brings their own playlists. Playlist URLs may contain credentials; the app never shows them in full or writes them to logs.

**About** (phone: Sources → ⋮ menu; TV: last item of the side menu) shows the version, a link to the source code, the licence and every open source library the app uses with its licence.

## Development requirements

- JDK 17 (the build uses toolchain 17; with another JDK, Gradle only needs it to start).
- Android SDK with the `android-37.0` platform (compileSdk 37). Point to it with `ANDROID_HOME` or `sdk.dir` in `local.properties` (not committed).
- NDK `26.3.11579264` and CMake `3.22.1`: the `:rtmp-client` module compiles C code (D48). If they are missing, Gradle downloads them on first build as long as you have accepted the SDK licences (`sdkmanager --licenses`).
- No need to install Gradle: use the wrapper (`./gradlew`).
- Data tests use Robolectric, which downloads the Android image it needs the first time (network required).

## Build and test

```bash
./gradlew assembleDebug                  # APK at app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease                # unsigned APK with R8 (CI builds it too)
./gradlew test                           # JVM tests
./gradlew lint ktlintCheck detekt        # static analysis
./gradlew ktlintFormat                   # fixes formatting automatically
tools/check-16kb.sh app/build/outputs/apk/release/app-release-unsigned.apk  # native libraries aligned to 16 KB
```

Before calling something done: `./gradlew assembleDebug test lint ktlintCheck detekt`. GitHub Actions runs the same command on every pull request.

## Quick start (TV)

1. In **Sources**, press OK on "Add source" → "From a URL" and fill in each field with OK (the on-screen keyboard opens; "Done" confirms).
2. In **Channels**, the focused group shows its channels on the right. OK plays; the right arrow reaches the favorite star.
3. **Guide** *(off in 0.1.0)*: in the grid, left/right move through a channel's programmes, up/down change channel and OK plays it; the bottom panel describes the programme. An Xtream account is added in Sources → "Xtream Codes account".
4. In the player: **up** next channel, **down** previous channel, **OK** channel list, **Back** closes the list or exits.

## Testing on a Google TV emulator

```bash
sdkmanager "system-images;android-34;google-tv;x86"
avdmanager create avd -n GoogleTV_34 -k "system-images;android-34;google-tv;x86" -d tv_1080p
emulator -avd GoogleTV_34 -no-window -no-audio -gpu swiftshader_indirect   # or without -no-window to see it
adb -s emulator-5554 install -r app/build/outputs/apk/debug/app-debug.apk
adb shell input keyevent KEYCODE_DPAD_CENTER   # the remote is simulated with key events
```

From the emulator, the host PC is `10.0.2.2` (e.g. `python3 -m http.server` on the PC and the URL `http://10.0.2.2:8000/list.m3u`).

To try Xtream and the guide without a real account: `python3 tools/fake_xtream_server.py 8780 400` starts a server with the fake account `demo` / `demo-pass`, 400 channels (performance tests use 10000) and an XMLTV guide generated at start-up; in the app, use server `http://10.0.2.2:8780`. The channels play public HLS test streams (the first three return 404 on purpose).

## AC3, E-AC3 and MP2 audio (optional)

If your device cannot decode these formats, build the FFmpeg extension before building the APK (`tools/build-ffmpeg.sh`, see `docs/ffmpeg.md`). Without it the app works the same using the device's decoders.

## Crash reports

If the app closes unexpectedly, a dialog appears right away asking whether you want to report the crash. If you accept, a new issue for this GitHub repository opens in the browser with the report already written, and you decide whether to post it (a GitHub account is required). The report only contains the version, device model, Android version, the error and your comment, with no URLs or credentials. The issue is public. There is no server and nothing is sent without your permission (D46).

It is enabled in release builds. Development builds leave it off so testing doesn't open issues; to enable it, add `openiptv.crashReports=true` to `local.properties` or build with `-Popeniptv.crashReports=true`.

## Installing on a phone

With USB debugging enabled:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Installing on a Chromecast with Google TV via `adb`

1. On the Chromecast: **Settings → System → About** and press **Android TV OS build** several times until it says you are a developer.
2. **Settings → System → Developer options** and enable **USB debugging** (on Google TV this also enables network debugging).
3. Find the Chromecast's IP address: **Settings → Network & Internet** → your Wi-Fi network. The PC and the Chromecast must be on the same network.
4. From the PC (`adb` is in the Android SDK's `platform-tools`):

   ```bash
   adb connect <CHROMECAST_IP>:5555
   ```

   The first time, the Chromecast asks you to accept the PC's RSA fingerprint: tick "Always allow" and accept.
5. Install the APK:

   ```bash
   adb -s <CHROMECAST_IP>:5555 install -r app/build/outputs/apk/debug/app-debug.apk
   ```

   (`-s` is only needed if more than one device is connected; `adb devices` lists them.)
6. The app appears in **Apps** on the home screen with the provisional banner. To open it from the PC:

   ```bash
   adb -s <CHROMECAST_IP>:5555 shell am start -n io.github.hanryu27.openiptv/.TvActivity
   ```

To uninstall: `adb uninstall io.github.hanryu27.openiptv`. To end the session: `adb disconnect <CHROMECAST_IP>:5555`.

If `adb connect` says "connection refused", check that USB debugging is still enabled (some models turn it off on reboot) and that the IP address hasn't changed.

## Modules

`:app` · `:feature:mobile` · `:feature:tv` · `:core:ui` · `:core:presentation` · `:core:domain` · `:core:playback` · `:core:data` · `:core:parser` · `:core:model` · `:decoder-ffmpeg` · `:rtmp-client`. See `docs/arquitectura.md`.

## License

Apache License 2.0: see `LICENSE` and, for the bundled third-party code (Media3, the RTMP client, librtmp and FFmpeg), `NOTICE`. librtmp and FFmpeg are LGPL 2.1 (`docs/ffmpeg.md`, `rtmp-client/README.md`). Decision D49.

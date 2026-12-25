# Fader TV

A small, remote-first Android TV app for a Philippine household. The same APK runs on Android TV and Google TV (Android 6.0 / API 23 or newer), including compatible Xiaomi boxes. It needs internet access, not an antenna, a PC server, or a Fader account.

![Fader TV channel guide on Android TV](docs/guide.png)

## Install on the Coocaa or Xiaomi

1. Download the signed APK from the [latest GitHub release](https://github.com/Susedge/fader-tv/releases/latest) while signed in to an account with access to the private repository. Copy just that file to a USB drive, or transfer it to the TV over your home network. You can also use the local build in `dist/Fader-TV.apk`.
2. On the TV, open the APK from a trusted file manager. If prompted, allow **Install unknown apps** for that file manager, install Fader TV, then turn that permission back off. Menu labels vary by device.
3. Open **Fader TV** under Apps. Move it to the front of the apps row so it is easy to find. A separate YouTube app is not needed. Keep Android System WebView updated for stations marked with the play icon.

**Upgrading from the signed 1.0 or 1.1 build?** Choose Update without uninstalling. The channel IDs, package name, and signing key are unchanged, so your favorites and last working direct TV station carry over. With an already authorized Android debugging connection, an alternative is `adb install -r dist/Fader-TV.apk`. A debug build and a personal release have different signatures.

## Watching TV

Fader opens straight into full-screen TV. It starts with the last working direct station, then a saved direct favorite or CLTV36 when no previous station is available. The channel banner disappears after three seconds. Video keeps its original proportions; some broadcasts include their own black bars.

| Remote | What happens |
| --- | --- |
| **Up / Down** or **CH+ / CH−** | Switch live broadcasts, skipping replay libraries and recently failed stations |
| **OK** while watching | Open the channel guide inside Fader |
| **Up / Down** in the guide | Browse without changing the current direct broadcast |
| **Left / Right** in the guide | Switch groups. From All channels, press Left once for Favorites. |
| **OK** in the guide | Watch the highlighted station full screen |
| **Back** | Close the guide or leave the embedded player and return to the last direct TV picture |
| **Back twice** on the direct TV picture | Exit Fader |
| **Hold OK** in the guide | Add or remove a favorite |
| **Number keys** | Tune directly, e.g. **02** Kapamilya, **05** TV5, **07** GMA, **36** CLTV36, **80** Cartoon Network Asia |
| **Page + / −** | Jump six rows at a time |
| **Menu** | Open the guide, or use the highlighted station's in-app backup if offered |

The side guide closes after 20 seconds of inactivity. The picture stays full size behind it. The app does not send the remote to a browser or the separate YouTube app. If a program is off air, unavailable in the viewer's region, or refuses embedding, the player returns to live TV instead of launching an external app.

## Sources and privacy

[View the numbered guide](docs/channels.md) for all 65 entries. **56** and **57** are US and Australian ABC news services, not the US ABC entertainment network.

- **40 direct TV stations:** one Media3 player runs at a time. A bounded 4 KiB playlist check helps prioritize working sources. It waits at most 750 ms before attempting playback and does not scan the lineup. Failures retry and switch mirrors where available, then try a previous or alternative station. An exclamation mark indicates a recent failure.
- **25 embedded entries:** the play icon indicates the official YouTube player in Fader. The app uses an Android System WebView only while watching an embedded program. Live entries use the broadcaster’s live embed or a specific video; replay entries use the channel’s uploads. Live links can change and a sports listing does not promise every match. The application never extracts YouTube media URLs.
- The YouTube player uses [privacy-enhanced embeds](https://support.google.com/youtube/answer/171780) and blocks third-party cookies. Loading and playing an embed contacts YouTube, which can receive network/device information and serve ads. See [Google's privacy policy](https://policies.google.com/privacy) and [YouTube's terms](https://www.youtube.com/t/terms). Direct channels connect to their respective providers. Fader adds no trackers or advertising, and stores viewing preferences locally.

The [channel catalog](app/src/main/assets/channels.json) contains the source URLs. Listings were checked against broadcaster pages and community directories, including [IPTV-org](https://github.com/iptv-org/iptv) and [public IPTV channels](https://github.com/searlsco/iptv). Links are not a guarantee of uninterrupted playback.

## Build

Use JDK 17 and Android SDK platform 35. Set `ANDROID_HOME` or configure the SDK through Android Studio. The Gradle wrapper is included. The app uses native Java views, one hardware-backed video surface and Media3 HLS. No bundled browser or codecs. The optional embedded player uses the system WebView.

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
# One-time setup only on a new signing machine:
.\tools\New-SigningKey.ps1
# Make a minified signed APK in dist (also runs the release checks):
.\gradlew.bat :app:personalApk
```

Back up the private signing directory `~/.android/fader-tv/` securely. Keep both files private and outside the repository. On subsequent builds reuse that key, increase the version code in [app/build.gradle](app/build.gradle), and run the personal APK task. The debug APK is in `app/build/outputs/apk/debug/`.

## Maintain the channel list

Edit [channels.json](app/src/main/assets/channels.json) and rebuild. Preserve IDs to keep favorites. Use unique channel numbers 1–99, a group of `Philippines`, `News`, `Movies`, `Sports`, `Entertainment`, `Cartoons` or `Documentaries`, and at least one HTTPS HLS URL or official YouTube link. For handle links provide the matching `youtubeChannel` ID (UC plus 22 characters). At least one direct TV channel is needed for startup and recovery. Legacy `Explore` entries are displayed under Documentaries. The app does not upload favorites or viewing history.

Optional checks with Node 18+:

```sh
node tools/check-channels.mjs
node tools/check-channels.mjs --live
node tools/check-channels.mjs --guide   # regenerate the numbered guide
```

The second check inspects public playlist text, not video. On a TV or Android TV emulator, check automatic full-screen startup, guide cancellation, switching 02 → 05 → 07, one-press Back from an embedded broadcast, and retaining favorites after an update. Test embedded channels with a current Android System WebView.

For automatic list updates, host a copy of the same JSON at an HTTPS address you control. Build with `./gradlew :app:personalApk -PcatalogUrl=https://your-host.example/channels.json`. The app checks it in the background at startup. A valid update takes effect on the next fresh launch. A failed update leaves the last good catalog intact. The included build works without a remote catalog.

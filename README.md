# Fader TV

A small, remote-first Android TV app for a Philippine household. The same APK runs on Android TV and Google TV (Android 6.0 / API 23 or newer), including compatible Xiaomi boxes. It needs internet access, not an antenna, a PC server, or a Fader account.

![Fader TV channel guide on Android TV](docs/guide.png)

## Install on the Coocaa or Xiaomi

1. Use the signed [Fader-TV.apk](dist/Fader-TV.apk) from the local build. Copy just that file to a USB drive, or transfer it to the TV over your home network. It is a build output, not part of a source clone.
2. On the TV, open the APK from a trusted file manager. If prompted, allow **Install unknown apps** for that file manager, install Fader TV, then turn that permission back off. Menu labels vary by device.
3. Open **Fader TV** under Apps. Move it to the front of the apps row so it is easy to find. Keep the official YouTube app installed for stations marked with the play icon.

With an already authorized Android debugging connection, an alternative is `adb install -r dist/Fader-TV.apk`. Updates must use the same signing key. A debug build and a personal release have different signatures.

## Remote

| Button | Action |
| --- | --- |
| Up / Down | Browse the current group; in full screen, switch channels |
| Left / Right | Change groups in the guide. From **All**, press Left once for favorites. |
| OK | Watch the highlighted station, or bring up the guide during playback |
| Hold OK | Add or remove a favorite |
| Back | Cancel a pending action, return from full screen to the guide, resume a previous stream if browsing over it, or exit from the main guide |
| Number keys, if present | Enter one or two digits, e.g. **36** for CLTV36 or **02** for Kapamilya |
| Channel + / − | Move to the next / previous station |

The first launch opens the guide. Native channels preview after a short pause. Once watched full screen, the last working native station resumes on launch. YouTube selections reopen on their guide row instead of launching another app automatically. While YouTube is on screen, **YouTube** controls playback and Back behavior.

## What plays where

- **In-app:** CLTV36, INC TV, FilAmTV, Hope Channel PH, Al Jazeera English, DW, CNA, France 24, NHK World Japan, Bloomberg TV Asia, Living Asia, WildEarth, CGTN Documentary and Red Bull TV.
- **YouTube:** Kapamilya Online Live, PTV Philippines, TV5 Kapatid, GMA Kapuso Stream, DZRH News TV, GMA News, UNTV and NET25. These are broadcaster pages or live programs, not guaranteed 24-hour simulcasts. PTV and GMA News open their live/replay sections.
- Only one stream runs at a time. Failed streams retry, use the next listed source when present, and offer YouTube where available. The app reconnects after the network returns. A missing channel may be off air, region-limited or temporarily down.
- Fader TV has no ads, trackers, hosted video or paid backend. Broadcasters, CDNs and YouTube may show ads, apply location restrictions, or require login. Channel availability and rights are controlled by their providers. No keys, account sessions or subscription workarounds are bundled.

The [channel catalog](app/src/main/assets/channels.json) contains the source URLs. Listings were checked against broadcaster pages and community directories, including [IPTV-org](https://github.com/iptv-org/iptv) and [public IPTV channels](https://github.com/searlsco/iptv). Links are not a guarantee of uninterrupted playback.

## Build

Use JDK 17 and Android SDK platform 35. Set `ANDROID_HOME` or configure the SDK through Android Studio. The Gradle wrapper is included. The app uses native Java views, one hardware-backed video surface and Media3 HLS. No embedded browser or bundled codecs.

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
# One-time setup only on a new signing machine:
.\tools\New-SigningKey.ps1
# Make a minified signed APK in dist (also runs the release checks):
.\gradlew.bat :app:personalApk
```

Back up the private signing directory `~/.android/fader-tv/` securely. Keep both files private and outside the repository. On subsequent builds reuse that key, increase the version code in [app/build.gradle](app/build.gradle), and run the personal APK task. The debug APK is in `app/build/outputs/apk/debug/`.

## Maintain the channel list

Edit [channels.json](app/src/main/assets/channels.json) and rebuild. Preserve IDs to keep favorites. Use unique channel numbers 1–99, a group of `Philippines`, `News` or `Explore`, and at least one HTTPS HLS URL or an official YouTube link. The app does not send the viewing history or favorites to a server.

Optional checks with Node 18+:

```sh
node tools/check-channels.mjs
node tools/check-channels.mjs --live
```

The second check reads public playlist text and page metadata, not media. To validate decoded video, use a TV or Android TV emulator: open a native channel, switch to full screen, save it, restart, and test network recovery. Test YouTube on a device with its TV app installed.

For automatic list updates, host a copy of the same JSON at an HTTPS address you control. Build with `./gradlew :app:personalApk -PcatalogUrl=https://your-host.example/channels.json`. The app checks it in the background at startup. A valid update takes effect on the next fresh launch. A failed update leaves the last good catalog intact. The included build works without a remote catalog.

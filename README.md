# Fader TV

A small, remote-first Android TV app for a Philippine household. The same APK runs on Android TV and Google TV (Android 6.0 / API 23 or newer), including compatible Xiaomi boxes. It needs internet access, not an antenna, a PC server, or a Fader account.

![Fader TV channel guide on Android TV](docs/guide.png)

## Install on the Coocaa or Xiaomi

1. Download the signed APK from the [latest GitHub release](https://github.com/Susedge/fader-tv/releases/latest). Copy just that file to a USB drive, or transfer it to the TV over your home network. You can also use the local build in `dist/Fader-TV.apk`.
2. On the TV, open the APK from a trusted file manager. If prompted, allow **Install unknown apps** for that file manager, install Fader TV, then turn that permission back off. Menu labels vary by device.
3. Open **Fader TV** under Apps. Move it to the front of the apps row so it is easy to find. The app plays TV streams directly. No browser or companion player is needed.

**Upgrading from an earlier signed release?** Choose Update without uninstalling. This build uses the same package and signing key. Favorites for stations still in the catalog carry over. If the last station is gone, Fader tunes an available favorite or a default station. With an already authorized Android debugging connection, an alternative is `adb install -r dist/Fader-TV.apk`. A debug build and a personal release have different signatures.

## Watching TV

Fader Remote can open or resume this app with `fadertv://open`. To go straight to a station, send `fadertv://open?channel=7` or `fadertv://open?channel=07` for GMA 7, for example. Only one or two digits matching a channel in this TV's guide are accepted. An unknown number or malformed link leaves the current station alone. A shortcut never supplies a stream address.

Fader opens straight into full-screen TV. It starts with the last working direct station, then a saved direct favorite or CLTV36 when no previous station is available. The channel banner disappears after three seconds. Video keeps its original proportions; some broadcasts include their own black bars.

![Channel-change controls while tuning](docs/banner.png)

| Remote | What happens |
| --- | --- |
| **Up / Down** or **CH+ / CH−** | Switch live broadcasts, skipping recently failed stations |
| **OK** while watching | Open the channel guide inside Fader |
| **Up / Down** in the guide | Browse without changing the current direct broadcast |
| **Left / Right** in the guide | Switch groups. From All channels, press Left once for Favorites. |
| **OK** in the guide | Watch the highlighted station full screen |
| **Back** | Dismiss the guide and keep watching the same channel |
| **Back twice** on the direct TV picture | Exit Fader |
| **Hold OK** in the guide | Add or remove a favorite |
| **Number keys** | Tune directly, e.g. **07** GMA 7, **17** The Filipino Channel, **18** Cinema One Global, **36** CLTV36, **41** NBA TV, **80** Cartoon Network Asia |
| **Page + / −** | Jump six rows at a time |
| **Menu** | Open or close the channel guide |

The guide highlights the station you’re browsing. The equalizer marks the station playing behind it. Hold **OK** until the ring around the star fills to save or remove a favorite. With a pointer remote you can also click the station rows, group arrows, Watch, Favorite and Back controls directly. Clicking outside the guide dismisses it.

**On a touchscreen**, tap the picture to open the guide. Drag up or down on the station list to scroll while the current channel keeps playing. Flick to move farther. Tap a moving list to stop it, then tap a station to watch. The arrows beside the group name switch groups.

The floating glass guide closes after 20 seconds of inactivity. The picture stays full size behind it. A small, blurred sample of the app's own video surface colors the controls on supported TVs. Samples stay in memory, are never saved or uploaded, and stop updating when the controls disappear.

The guide uses [locally packaged station artwork](docs/station-art.md) with a small in-memory cache and text fallbacks for custom stations. Its [Manrope font](app/src/main/assets/fonts/OFL.txt) is the Latin variable subset from Fontsource 6.0.0, packaged as TrueType under the SIL Open Font License. Devices without variable font support use system typefaces. No additional network requests are made for logos or fonts.

## TV-only lineup

See the [numbered guide](docs/channels.md) and [source catalog](app/src/main/assets/channels.json). **41** tunes NBA TV with a second feed for automatic failover. This is scheduled programming, not on-demand access to every game. **35** is ABC US; **56** and **57** are the US and Australian ABC news channels.

**07** is GMA 7 (Kapuso). Press **7** and wait a moment, or enter **07** to tune immediately. On remotes without number keys, press **OK**, select **Philippines** with Left/Right and choose **GMA 7**. Hold **OK** on the station to save it to Favorites.

The Philippines group also has **23** Abante News TV, **24** Bilyonaryo News, **26** MUX Juan, **27** INC Radio TV (video simulcast), and **28** MUX Sports.

In Sports, look for **40** Premier Sports PH, **48** Premier Sports 2 PH and **49** TAP Sports PH. MUX Juan and MUX Sports are community channels, not simulcasts of GMA or TV5. An opening ad can play before a station's regular programming.

The 77-station lineup uses direct HLS and MPEG-DASH streams. Try **61** HBO Asia, **62** Cinemax Asia or **69** BBC News (Africa feed) for DASH. The player prefers Filipino, Tagalog and then English audio when a DASH station offers multiple languages. Availability and language tracks can change.

GMA 7 uses a direct HLS feed listed in [quervo/my-playlists](https://github.com/quervo/my-playlists/blob/main/owniptvlist.m3u), not the account-bound entry in IPHTV. TV5 is not included: no working direct feed without a login, playback license or YouTube was verified. Fader has no embedded web player, link launcher, or replay library. The Filipino Channel is a separate international station, not a simulcast of Kapamilya. The [older web-player release](https://github.com/Susedge/fader-tv/releases/tag/v1.2.0) remains available.

- Fader plays one station at a time. A check of the selected playlist reads up to 4 KiB and waits at most 750 ms. It never scans the whole lineup in the background. Mirrors are tried automatically. Recent failures appear with an exclamation mark; selecting one with **OK** retries it.
- Direct streams connect to their respective providers and can carry ads, blackouts, language differences and regional schedules. The catalog includes third-party links from [IPTV-org](https://github.com/iptv-org/iptv); listings and availability do not establish broadcast rights. Fader does not host, record or redistribute video.
- HTTPS is the default. Some legacy feeds in this catalog, including NBA TV, use unencrypted HTTP. The [network policy](app/src/main/res/xml/network_security_config.xml) permits only four specific legacy hosts. These connections lack transport confidentiality and integrity. Android 6 ignores per-host rules, so the app hides HTTP-only stations there. The full lineup needs Android 7 or later.

## Build

Use JDK 17 and Android SDK platform 35. Set `ANDROID_HOME` or configure the SDK through Android Studio. The Gradle wrapper is included. The app uses native Java views, one hardware-backed video surface and Media3 HLS and DASH. No browser or third-party codec bundle is included.

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
# One-time setup only on a new signing machine:
.\tools\New-SigningKey.ps1
# Make a minified signed APK in dist (also runs the release checks):
.\gradlew.bat :app:personalApk
```

Back up the private signing directory `~/.android/fader-tv/` securely. Keep both files private and outside the repository. On subsequent builds reuse that key, increase the version code in [app/build.gradle](app/build.gradle), and run the personal APK task. The debug APK is in `app/build/outputs/apk/debug/`.

## Maintain the channel list

Edit [channels.json](app/src/main/assets/channels.json) and rebuild. Preserve IDs to keep favorites. Use unique channel numbers 1–99, a group of `Philippines`, `News`, `Movies`, `Sports`, `Entertainment`, `Cartoons` or `Documentaries`, and one to five direct HLS (`.m3u8`) or live DASH (`.mpd`) manifest URLs. Mirrors may mix both formats. Use HTTPS for new stations. Do not put logins, tokens, or device-specific session values into a catalog. Keep just the six catalog fields: `id`, `number`, `name`, `group`, `description`, and `streams`. Legacy `Explore` entries are displayed under Documentaries. The app does not upload favorites or viewing history.

Optional checks with Node 18+:

```sh
node tools/check-channels.mjs
node tools/check-channels.mjs --live
node tools/check-channels.mjs --guide   # regenerate the numbered guide
```

The second check inspects public playlist text, not video. On a TV or Android TV emulator, check automatic full-screen startup, guide cancellation, switching 41 → 61 → 69 → 80, one-press Back from the guide, and retaining favorites after an update.

For automatic list updates, host a copy of the same JSON at an HTTPS address you control. Build with `./gradlew :app:personalApk -PcatalogUrl=https://your-host.example/channels.json`. The app checks it in the background at startup. A valid update takes effect on the next fresh launch. A failed update leaves the last good catalog intact. The included build works without a remote catalog.

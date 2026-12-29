# Gen5W YouTube App

YouTube on the screen of Hyundai, Kia and Genesis cars with a Gen5W head unit, as a NEMESIS package. In NEMESIS it's **Gen5W YouTube App**; on the car it's called **YouTube**. It shows YouTube's mobile site with big buttons, its own keyboard and the car's day and night colours. Video only when parked; the sound keeps playing while you drive.

> [!CAUTION]
> $\color{red}{\textsf{\textbf{No video while driving.}}}$ When the car's driving restriction is on, the video is covered by a "now playing" screen and only the sound plays.

- **YouTube's own site and player:** the app shows m.youtube.com in its own web engine (GeckoView, the engine of Firefox for Android), so sign-in, subscriptions, playlists and YouTube's quality settings work as they do on a phone's browser.
- **Full screen by itself:** when parked, a video you open goes full screen. Tap the video for a Back button; the car's Back button works too.
- **While driving:** the video is covered by a **now playing** screen with the title, a progress bar and big previous, play/pause and next buttons. The sound keeps going. Shift to Park and the video comes back, full screen, at the same spot.
- **Keeps playing after you close it,** until you pick another source (radio, CarPlay, a call...). See [Good to know](#good-to-know) for YouTube's own limit on this.
- **Sound through the car's speakers,** with the volume knob, plus **YouTube's own volume** from 0 to 200% of the car's level (the speaker button, and on the now-playing screen).
- **Its own keyboard;** the car's keyboard stays away.
- **Day and night:** the app and YouTube's site follow the car's day and night.
- **Sign-ins stay through updates.**

By DeFlight, LLC.

[![Donate with PayPal](https://img.shields.io/badge/Donate-PayPal-0070BA?logo=paypal&logoColor=white)](https://paypal.me/deflight) [![Sponsor on GitHub](https://img.shields.io/badge/Sponsor-GitHub-EA4AAA?logo=githubsponsors&logoColor=white)](https://github.com/sponsors/DeFlight)

## Contents

- [Using it](#using-it)
- [Good to know](#good-to-know)
- [Requirements](#requirements) · [Compatibility](#compatibility) · [Install](#install)
- [How it works](#how-it-works) · [Building](#building)
- [Support](#support)

## Using it

Open it with **Launch** on Gen5W YouTube App in NEMESIS Manager, or its **YouTube** card on the ccNC home screen if you use ccNC.

**The bar**, left to right:

| Button | Does |
|---|---|
| ‹ | Back |
| ⌂ | YouTube's home page |
| Subscriptions | Your subscriptions |
| Library | Your library: history, playlists, watch later |
| Search YouTube | Tap to type a search with the app's keyboard |
| Quality | YouTube's own quality menu (Auto picks the best for your signal) |
| Speaker | YouTube's own volume: − and + in steps of 10%, from 0 to 200% of the car's level. The car's knob still sets the car's volume; this one is kept through updates |
| Full screen | The video you're watching, full screen |
| Keyboard | The app's keyboard |
| ✕ | Close (while a video plays, the sound keeps going) |

- **Full screen:** a video goes full screen when it starts. Tap it to show YouTube's controls and the app's **Back** at the top left, or use the car's Back button. A video you took out of full screen stays out until you open another one.
- **Keyboard:** opens when you tap the search box or a text box on YouTube's page. **123** for numbers and symbols, ⇧ for one capital, **Search** to search.

## Good to know

- **Sound after closing the app:** YouTube only allows sound to keep playing in the background for **YouTube Premium** members. Signed in with Premium, the sound keeps going when you close the app or switch screens. Without Premium, YouTube stops it; open the app again to continue.
- **Internet:** the head unit needs Wi-Fi (a phone's hotspot works) or a phone's Bluetooth connection. **The app never uses the car's built-in mobile data:** while that's the head unit's only connection, the page is covered with "No Wi-Fi or phone connection" and nothing goes out; it reloads by itself when Wi-Fi or the phone is back.
- **While driving:** the app follows the car's own driving restriction, the one that blocks the car's video player while you drive. The car decides when it's on.
- **Sound:** when a video plays, the app takes over the car's media source, like switching to Bluetooth or radio. If another source takes over (radio, CarPlay, a call), the video pauses. Closing the app with nothing playing gives the previous source back.
- **Your sign-in stays through updates:** sign-ins and YouTube's settings are kept in `/data/nemesis/yt.app` on the head unit, which NEMESIS updates don't touch. Uninstalling leaves them there; delete that folder to sign out for good.
- **Size:** the web engine makes the package about 65 MB.
- **The log** is `/data/nemesis/logs/deflight.yt.app/youtube.log` on the head unit. It records what the app does (starting, audio, driving, full screen), not the videos you watch.

## Requirements

- A Hyundai, Kia or Genesis with a **Gen5W** navigation head unit (32-bit ARM, Android 4.4).
- **NEMESIS 1.17 or newer.** After a car firmware update, NEMESIS has to be installed again.
- **Wi-Fi or a phone connection** on the head unit; the car's built-in mobile data isn't used (see [Good to know](#good-to-know)).
- **[Wireless CarPlay and Improved Android Auto](https://github.com/xwtk/projection.carplay-aa)** (NEMESIS package `projection.carplay-aa`). NEMESIS won't install the app without it.

## Compatibility

**Tested:**

| Car | Firmware |
|---|---|
| 2025 Hyundai Ioniq 6 Limited (US) | CEEV.USA.0000.V015.012.260507 |

**Should work on** other Gen5W cars, but that's unconfirmed.

Tried it on your car, or something doesn't work? Please [report a bug](../../issues/new?template=bug-report.yml) or [say it works on your car](../../issues/new?template=works-on-my-car.yml).

## Install

Download the files from [Releases](../../releases).

| File | For |
|---|---|
| `gen5w-youtube-app-v<version>-usb.zip` | installing from NEMESIS with a USB drive |
| `gen5w-youtube-app-v<version>-nemesis-package.zip` | the NEMESIS package itself, for the Package Store or `nemesis install`. Not for unzipping onto a drive |

1. Unzip `gen5w-youtube-app-v<version>-usb.zip` onto the top level of a FAT32 or exFAT USB drive, so the drive has `NEMESIS.data` and the `packages` folder at its top level.
2. Once Android is up, plug the drive into the car and confirm the install of "Gen5W YouTube App".
3. Open it with **Launch** in NEMESIS Manager (or from the ccNC home screen if you use ccNC).

Updates install the same way; your sign-in stays. To remove it, uninstall Gen5W YouTube App in NEMESIS Manager.

## How it works

- **Web engine:** Mozilla GeckoView 118 (32-bit ARM), the last GeckoView that runs on Android 4.4, as in [Gen5W Web Browser](https://github.com/DeFlight/gen5w-web-browser). Its engine settings are passed the same way (GeckoView skips its settings file on Android 4.4): partial redraw off for the head unit's Mali graphics driver, and `full-screen-api.allow-trusted-requests-only` off so a video can go full screen without a tap.
- **YouTube:** the app loads YouTube's mobile site; it doesn't download or extract YouTube's video streams. A small add-on built into the app (`app/assets/yt`) runs in YouTube's page: it keeps video from being stretched (`object-fit: contain`), puts a video that starts on a watch page into full screen, and opens YouTube's own quality menu. It talks to the app through GeckoView's native messaging.
- **While driving:** the car's `RegulationActivityManager.getStatus()` and its `ACTION_ENTER_REGULATION` / `ACTION_EXIT_REGULATION` broadcasts. Driving covers the page with the app's now-playing screen; the page stays active, so the sound continues. Title and position come from the page's media session (GeckoView `MediaSession`), and the buttons control it.
- **Sound:** audio focus with the Music Streaming mode (130), the car's media output unmuted (`MicomAudioManager.setMute(3)`) and the app's audio sessions let through (`track_exclusive=50`), as [cabinwright](https://github.com/cabinwright/menu/blob/main/docs/audio.md) found on a Gen5W EV6. Losing focus pauses the video.
- **Its name inside:** the app is `com.deflight.yt.app` (NEMESIS package `deflight.yt.app`). The head unit refuses to install an app with "youtube" in its package name: Android reports `INSTALL_PARSE_FAILED_INCONSISTENT_CERTIFICATES` and logs nothing more, whatever the signature. Only the names you see say YouTube.
- **Full screen and the car's header:** the activity is full screen from the start (`Theme.Holo.NoActionBar.Fullscreen`), so the car's status bar stays away.
- **Data:** the package's `postinstall` script (`pkg/scripts/setup.sh`, runs as root) makes `/data/nemesis/yt.app` and `/data/nemesis/logs/deflight.yt.app` and gives them to the app, adding only the "search" (pass-through) permission for others on `/data/nemesis` and `/data/nemesis/logs`. The engine's profile is `/data/nemesis/yt.app/engine`.

Files, in `gen5w-youtube-app/`: `app/java/com/deflight/yt/app/Player.java` (the app), `App.java` (where the engine keeps its files), `app/assets/yt/` (the page add-on), `pkg/` (the NEMESIS package and its setup script).

## Building

`gen5w-youtube-app/build.sh` makes both zips and `SHA256SUMS` in `out/`. It needs JDK 17, Gradle 8, an Android SDK with platform 34 and build-tools 34.0.0, and the app's signing keystore; the variables are listed at the top of the script. Gradle fetches GeckoView from Mozilla's Maven repository. Keys never go in this repository.

## Support

Gen5W YouTube App is free. If it's useful to you, you can leave a tip to support DeFlight's work on it and future mods: **[PayPal](https://paypal.me/deflight)** (one-time, no account needed) or **[GitHub Sponsors](https://github.com/sponsors/DeFlight)** (one-time or monthly, with a GitHub account). Tips are optional and don't unlock anything.

[![Donate with PayPal](https://img.shields.io/badge/Donate-PayPal-0070BA?logo=paypal&logoColor=white)](https://paypal.me/deflight) [![Sponsor on GitHub](https://img.shields.io/badge/Sponsor-GitHub-EA4AAA?logo=githubsponsors&logoColor=white)](https://github.com/sponsors/DeFlight)

## Credits

- [Mozilla GeckoView](https://mozilla.github.io/geckoview/), the web engine.
- [xwtk/hmg_nemesis](https://github.com/xwtk/hmg_nemesis), NEMESIS, which installs and runs it.
- [cabinwright/menu](https://github.com/cabinwright/menu), whose notes on the Gen5W audio path showed how an app's sound reaches the car's speakers.
- [JacobPantuso/ccnc-gen5w](https://github.com/JacobPantuso/ccnc-gen5w), whose apps showed how a screen stays clear of the car's status bar.

Gen5W YouTube App contains no code from them. Third-party libraries in the package and their licenses: [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).

## Disclaimer

Not affiliated with or endorsed by YouTube, Google, Hyundai, Kia, Genesis or Mozilla. "YouTube" is a trademark of Google LLC. Modifying your car's head unit is at your own risk. Don't watch video while driving.

## License

MIT, see [LICENSE](LICENSE). The bundled libraries keep their own licenses ([THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md)).

<p align="center">
  <img src="docs/lake.gif" width="576" alt="KHPlay — a cat in headphones watches the northern lights from a snowy lakeside pier">
</p>

<p align="center">
  An unofficial Android player for video game soundtracks from <a href="https://downloads.khinsider.com/">KHInsider</a>.<br>
  <a href="https://github.com/BigFabe/KHPlay/releases/latest"><strong>Download the latest APK</strong></a> · Android 8.0+ · <a href="README.de.md">Deutsch</a>
</p>

# Start listening

Open the latest release, download the signed `.apk` under **Assets** and open it on your phone. The matching `.sha256` file contains its checksum. KHPlay follows your system language and falls back to English. You can also choose German or English under **Settings → Language**.

Search for a game or soundtrack, browse new albums and two Top 100 charts, or follow the related albums on a soundtrack page.

- **Mix** shows the first track, its album and the track count. Tap the card to see the list. Play starts the track on the card, even with shuffle on.
- **Recently played** keeps your last 50 distinct albums on this device. Tap a cover to open the album. The cover in the mini player takes you back to the current album, too.
- **Playback** continues in the background with lock screen controls. Set a minimum duration to skip short jingles during autoplay and shuffle. You can still play them by hand.
- **Audio** defaults to FLAC when available. Choose MP3 to use less data. The audio cache defaults to 4 GB. KHPlay clears older audio as it fills up. It streams music and doesn't save downloads.

You can sign in to KHInsider to sync favorite albums. KHInsider may ask you to confirm access in the in-app browser. For optional Last.fm scrobbling, enter your [API key and shared secret](https://www.last.fm/api/account/create) in Settings.

# A year at the lake

![Spring blossoms at sunrise, a cat fishing in summer and a warm cabin on an autumn evening](docs/seasons.png)

The lake changes with the time of day, the seasons and the weather. Rain ripples the water, fog drifts past the cabin and heat shimmers above the shore. At night, the cat watches the stars or curls up on the windowsill. The northern lights are part of the artwork.

## Use local weather

1. Set up your current location in [Breezy Weather](https://github.com/breezy-weather/breezy-weather).
2. In Breezy Weather’s data sharing settings, enable Gadgetbridge sharing for KHPlay, then refresh the weather.
3. Check **Lakeside weather** in KHPlay for the time of the latest update.

KHPlay uses the location marked as current, falling back to the first place Breezy Weather sends. On older versions, put your current location first. KHPlay needs no location permission and stores no place names or coordinates. Without a report, or when the last one is over three hours old, the scene follows the calendar and device clock.

# Build and release

Install JDK 21, Android SDK Platform 37 and Build Tools 37.0.0. Point `ANDROID_HOME` or `sdk.dir` in `local.properties` to the SDK.

```sh
./gradlew :app:test :app:lintRelease :app:assembleDebug
```

The artwork is checked in. To regenerate the lake and sprites, install Pillow and run [`python3 tools/art.py`](tools/art.py).

> [!WARNING]
> Debug and release APKs use different signing keys. Switching from debug to release requires uninstalling the debug app, which erases local settings, sign-ins and listening history. You can install subsequent releases as updates.

<details>
<summary>Publishing a signed release</summary>

Publish a GitHub release with a new tag such as `v0.2.1`. The [release workflow](.github/workflows/release.yml) tests and builds that revision. The tag supplies the version name. The Android version code is the workflow run number plus one.

A separate job signs the APK, checks its certificate and attaches the APK and SHA-256 checksum. It reads the Actions secrets `ANDROID_KEYSTORE_BASE64` and `ANDROID_KEYSTORE_PASSWORD` and uses the key alias `khplay`. If you sign your own builds with another key, update the expected certificate fingerprint in the workflow.

</details>

---

Catalog availability depends on KHInsider. Music and cover art belong to their respective rights holders. Nunito is licensed under the [SIL Open Font License](app/src/main/assets/Nunito-OFL.txt).

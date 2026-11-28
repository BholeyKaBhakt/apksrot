# ApkSrot

ApkSrot (*srot*, स्रोत: source) gets original APKs straight from Google Play.

It is built for people who patch apps. Installed patched apps are signed with a different key,
so app stores hide their updates and refuse to download them. ApkSrot tracks apps by package
name and never installs anything, so signatures don't matter.

## Features

- **Morphe Manager helper.** Morphe Manager (1.25 and later) can ask ApkSrot for the original
  APK of the app you are patching. ApkSrot downloads it from Google Play and hands it back, with
  no browser and no APK sites.
- **Update tracker.** Pick installed apps (system apps are hidden by default) and see the
  installed version next to Google Play's. A background check notifies you once for each new
  version.
- **Downloads.** Download any free app's latest version, or an older one by version code. Split
  apps are saved as one `.apks` archive. Files go to `Download/ApkSrot` or a folder you choose.
- **Search.** Search Google Play or open any package name.

## Using it with Morphe Manager

1. Install ApkSrot.
2. In Morphe Manager, open **Settings → APK download helper** and trust ApkSrot.
3. When Morphe asks for the APK, choose **Use a helper app**.

Morphe sends the package and the version it needs. ApkSrot fetches that version when it can:

- Google Play's latest version, when it is the one asked for.
- An older version, when its version code is known. Google Play serves older versions only by
  version code and keeps no version history, so ApkSrot uses, in order:
  1. Version codes the patch bundle declares, which Morphe passes along.
  2. Version codes ApkSrot has seen on this device: every Google Play version it looked up,
     installed apps (which covers re-patching the version you already have), and finished
     downloads.
- Otherwise it says which version Google Play has and lets you download that one, enter a
  version code, or fall back to the web.

## Privacy

- No account. ApkSrot checks in with Google Play as an anonymous device built from this
  phone's own profile, the way Aurora Store's anonymous mode does, so Play serves the splits
  that fit it.
- The only servers it talks to are Google Play's and Google's image servers.
- Using an unofficial Play client is against Google Play's terms of service, as with any such
  client. No account is involved, so there is none to lose.

## Permissions

| Permission | Why |
| --- | --- |
| Internet | Google Play |
| Query all packages | Listing installed apps and reading their versions |
| Notifications | Download progress and new-version alerts |
| Foreground service (data sync) | Downloads that keep going when you leave the app |

## Building

Requires JDK 21 and the Android SDK.

```sh
./gradlew assembleDebug        # app/build/outputs/apk/debug
./gradlew testDebugUnitTest
./gradlew assembleRelease      # signing: see below
```

Release builds are signed with the key from these environment variables, else from a
`keystore.properties` file in the project root (git-ignored), else with the debug key:

| Variable | `keystore.properties` key |
| --- | --- |
| `APKSROT_KEYSTORE` (path to the keystore) | `storeFile` |
| `APKSROT_KEYSTORE_PASSWORD` | `storePassword` |
| `APKSROT_KEY_ALIAS` (default `apksrot`) | `keyAlias` |
| `APKSROT_KEY_PASSWORD` (default: the keystore password) | `keyPassword` |

In CI, store the keystore as a base64 secret and decode it to a file before building.

## License

GPL-3.0-or-later. See [LICENSE](LICENSE).

Google Play access uses [gplayapi](https://gitlab.com/AuroraOSS/gplayapi) by Aurora OSS,
licensed GPL-3.0-or-later.

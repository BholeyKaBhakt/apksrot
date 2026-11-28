# ApkSrot

ApkSrot (*srot*, स्रोत: source) gets original APKs straight from Google Play, without an account.

Built for people who patch apps: patched apps carry a different signature, so app stores hide
their updates. ApkSrot tracks apps by package name and never installs anything.

## Features

- **Morphe Manager helper**: hands Morphe (1.25+) the original APK it asks for, straight from Google Play.
- **Version code lookup**: finds a version's code on APKMirror or APKCube when the patches don't name one.
- **Update tracker**: installed version next to Google Play's, and a notification for each new one.
- **Downloads**: latest or any version code of free apps; split apps saved as one `.apks`.
- **Browse**: search Google Play, open a package name, or see a publisher's other apps.

## With Morphe Manager

Trust ApkSrot under **Settings → APK download helper**, then pick **Use a helper app** when
Morphe asks for the APK. Google Play serves older versions only by version code, so ApkSrot uses
codes the patches declare, then codes it has seen on this device (installed apps, earlier lookups
and downloads). Without one, it finds the code on APKMirror or APKCube in a built-in browser and
fetches that version from Google Play.

## License

GPL-3.0-or-later. Google Play access uses [gplayapi](https://gitlab.com/AuroraOSS/gplayapi) by
Aurora OSS.

# ApkSrot

ApkSrot (*srot*, स्रोत: source) gets original APKs straight from Google Play, without an account.

Built for people who patch apps: patched apps carry a different signature, so app stores hide
their updates. ApkSrot tracks apps by package name and never installs them; the only app it
installs is a new version of itself.

## Features

- **Morphe Manager helper**: hands Morphe (1.25+) the original APK it asks for, straight from Google Play.
- **Version code lookup**: finds a version's code on APKMirror or APKCube when the patches don't name one.
- **Update tracker**: installed version next to Google Play's, a notification for each new one,
  and a one-tap download of the new version.
- **Downloads**: latest or any version code of free apps; split apps saved as one `.apks`.
- **Browse**: search Google Play, open a package name, or see a publisher's other apps.
- **Updates itself**: checks this repository's releases once a day (can be turned off in
  settings), checks the APK against the SHA-256 GitHub publishes, and installs it over itself.

## With Morphe Manager

Trust ApkSrot under **Settings → APK download helper**, then pick **Use a helper app** when
Morphe asks for the APK. Google Play serves older versions only by version code, so ApkSrot uses
codes the patches declare (the build for this device's ABI first), then codes it has seen on this
device (installed apps, earlier lookups and downloads). Without one, it finds the code on APKMirror
or APKCube in a built-in browser, then follows the web-search link Morphe sent, and fetches that
version from Google Play.

When the patches are for an Android TV app, ApkSrot asks Google Play as a TV, so it gets the TV
build. It can't fetch Wear OS or Android Automotive builds, and says so. Morphe sends the details
this needs from helper protocol 3 on; requests from older Morphe versions are treated as phone
requests.

## License

GPL-3.0-or-later. Google Play access uses [gplayapi](https://gitlab.com/AuroraOSS/gplayapi) by
Aurora OSS.

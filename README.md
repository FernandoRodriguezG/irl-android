# Pata de Perro

An Android port of [Moblin](https://github.com/eerimoq/moblin), the IRL live streaming app for iOS.

> **Unofficial project.** It is not affiliated with or endorsed by Moblin or its author.
> In Mexico, a *pata de perro* is someone who is always out and about.

## Status

Early development. The app streams the camera and microphone over RTMP and RTMPS, also in the background.
See [docs/STATUS.md](docs/STATUS.md) for the current state and what was tested, and [docs/BRIEF.md](docs/BRIEF.md) for the full project brief (in Spanish).

## Preview versions

Every change on `main` is published as a [prerelease](https://github.com/FernandoRodriguezG/irl-android/releases)
for testers. To get updates, add this repository to [Obtainium](https://github.com/ImranR98/Obtainium) and turn on
"Include prereleases". These versions can be broken.

## Build

Needs JDK 21 and the Android SDK. On Linux, `scripts/setup-android-sdk.sh` installs the SDK in
`/opt/android-sdk`, or in `ANDROID_HOME` if it is set. It accepts the Android SDK licenses.

```sh
./gradlew detekt test :app:lintDebug :app:assembleDebug
```

## Credits

Moblin is created by Erik Moqvist and contributors and is released under the MIT License,
Copyright (c) 2023 Erik Moqvist. Any code derived from Moblin keeps that copyright and
license notice.

## License

[MIT](LICENSE)

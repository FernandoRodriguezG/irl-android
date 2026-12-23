# irl-android

Android port of [Moblin](https://github.com/eerimoq/moblin), the IRL live streaming app for iOS.

> **Unofficial project.** It is not affiliated with or endorsed by Moblin or its author.
> `irl-android` is a working title; the final app name and icon are still to be chosen.

## Status

Phase 0: a placeholder app that builds, with no streaming features yet. See [docs/STATUS.md](docs/STATUS.md) for the current state
and [docs/BRIEF.md](docs/BRIEF.md) for the full project brief (in Spanish).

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

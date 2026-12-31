# Architecture

Status: approved by the owner on 2026-12-28. `:app`, `:media`, `:streaming`,
`:core:protocol`, `:protocol:rtmp`, `:protocol:mpegts` and `:protocol:srt` exist so far.

## What the Moblin code shows

- Moblin has one central `Model` class, split into 86 files in `Various/Model/`. We will not copy that
  shape: Android can recreate the UI at any time, so stream state has to live outside it.
- Its media engine is a modified HaishinKit in `Media/HaishinKit`, about 90 files.
- It has its own SRT sender (`SrtSender.swift`, 619 lines) next to libsrt, so a pure Kotlin port has a
  readable reference.
- Protocol messages are Swift `Codable` enums. See "Wire compatibility".

## Modules

| Module | Type | Responsibility | Phase |
|---|---|---|---|
| `:app` | Android | Compose UI, navigation, dependency wiring | 0 |
| `:core:protocol` | Kotlin | Moblin wire formats: authentication, links, remote control, Moblink | 0 |
| `:protocol:rtmp`, `:protocol:mpegts`, `:protocol:srt`, `:protocol:srtla` | Kotlin | Streaming protocols | 1-2 |
| `:media` | Android | Camera2, GL compositor, MediaCodec, audio | 1 |
| `:streaming` | Android | Foreground service, session state machine, networks | 1 |
| `:data` | Android | Settings, Keystore-backed secrets | 1 |
| `:chat` | Kotlin | Twitch, Kick, YouTube | 3 |

A module is created when its first feature needs it. Kotlin modules must not depend on Android.
They receive sockets, clocks and randomness as parameters so tests are deterministic.

```
Camera2 -> SurfaceTexture -> GL compositor -> MediaCodec -> FLV    -> RTMP(S)
                                  |                      -> MPEG-TS -> SRT -> SRTLA -> networks
                                  -> preview             -> MP4 recording
```

## Decisions

| Decision | Why |
|---|---|
| Camera2, not CameraX | We need manual controls, physical lenses and concurrent cameras. CameraX hides part of that behind use cases |
| OpenGL ES, not Vulkan | Camera and encoder surfaces plug into it directly, and shaders are simple to port from Metal |
| `StreamEngine` owns camera and stream, one per process. The foreground service only keeps the process allowed to use them | The stream must survive when the activity is destroyed, and the preview must not depend on a service. Android requires the service to start while the app is visible |
| `StateFlow` with one-way data flow | Close to React state: the UI renders state and sends events |
| Manual dependency injection at first | Fewer concepts while learning Kotlin. Hilt can be added when the wiring hurts |
| `minSdk` 29 (Android 10) | TLS 1.3 by default and thermal status APIs. |
| Bonding with `ConnectivityManager.requestNetwork` | Keeps cellular up while on Wi-Fi; each UDP socket is bound to one `Network` |
| RTMP messages always start with a full chunk header | Absolute timestamps cannot drift. It costs 4 bytes per message compared with Moblin's time deltas |
| `RtmpSession` does no networking: bytes in, bytes out | The whole conversation can be unit tested and fuzzed without sockets. `RtmpClient` adds the socket, TLS and timeouts |
| `Camera.capture` runs until its coroutine is cancelled | Same shape as `RtmpClient.publish`. The camera is always closed before the next one uses the surface |
| Picture and sound use the clock of `System.nanoTime()` | They only stay together with one clock. Camera times are converted if needed, and audio times follow what the microphone reports |
| The preview follows the screen, the stream follows the motion sensor | With automatic rotation off the screen does not turn, and viewers would see the picture sideways |
| Video is horizontal unless the user asks for vertical | As in Moblin. Taking the shape from how the phone was held at the start left a tiny picture after turning it |
| A slow network drops video until the next key frame | Later frames depend on the dropped ones. Adaptive bitrate makes this rare, so far only for SRT |
| Emulator tests in CI | They prove that Camera2 and OpenGL work together. They say nothing about real sensors, lenses or speed |
| Jazzer for fuzzing | Guided by coverage and runs as a JUnit test, so saved crashes become regression tests |

## Wire compatibility

- **Swift enums in JSON.** A case is an object keyed by its name: `{"hello":{"apiVersion":"0.1",...}}`, and
  a case without values is `{"ok":{}}`. kotlinx.serialization does not produce this by default, so it
  needs a custom serializer with fixtures taken from the Swift behavior.
- **Authentication.** Remote control and Moblink both use
  `base64(sha256(base64(sha256(password + salt)) + challenge))`.
- **Links.** `moblin://?<percent-encoded JSON>`, keys `streams`, `quickButtons`, `webBrowser`,
  `remoteControl`, `moblinCloud`. A non-empty path is rejected.
- **Moblink discovery.** Bonjour service `_moblink._tcp`.

## Licenses

- Moblin is MIT, Copyright (c) 2023 Erik Moqvist. Ported files name the original file and that notice.
- NexusIRL and Vivid are MIT. Nothing has been copied from them.
- BELABOX's belacoder is GPL-3.0 and its srtla is AGPL-3.0 (license field of the original repositories on
  GitHub, checked on 2026-12-31). Neither can be copied into an MIT project.
  - `AdaptiveBitrateSrtBelabox.swift` says its algorithm comes from belacoder. We do not port that file.
    `AdaptiveBitrateSrtFight.swift` names no such origin.
  - SRTLA: do not read BELABOX's code to write ours. Moblin's client is published as MIT and names no other
    origin. Ask its author about that before porting it.
- Moblin's sounds have their own terms (`AboutAttributionsSettingsView.swift` lists CC0 and CC BY).
  No image, sound or icon has been copied.

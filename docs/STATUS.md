# Status

Phase 0 is approved by the owner. Phase 1 is in progress, starting with RTMP.

## Done

- Moblin analyzed at `31ec941`: `PARITY.md`, `ARCHITECTURE.md`, `ROADMAP.md`, `THREAT_MODEL.md`.
- `scripts/setup-android-sdk.sh` installs the SDK in about 20 seconds in a cloud session.
- `:protocol:rtmp`: publishes H.264 or H.265 with AAC over RTMP and RTMPS. Unit tests, 3 fuzz targets, and
  `scripts/test-rtmp-interop.sh`, which publishes to MediaMTX and compares every recorded frame.
- `:media`: Camera2 to OpenGL to screen and to the video encoder, and microphone to AAC. Unit tests, and
  device tests that CI runs on emulators with Android 10 and 15.
- `:streaming`: joins camera, microphone and RTMP in `StreamEngine`, which does not depend on any screen.
  `scripts/test-device-stream.sh` streams from an emulator to MediaMTX and checks the recordings.
- `:app`: permissions, preview, camera switch, pinch zoom, and "Go live" with server and stream key. The
  stream is H.264 at 720p, 30 fps and 3 Mbit/s, horizontal or vertical. A foreground service
  keeps it running when the user leaves the app or the screen is off.
- `:core:protocol` (Moblin challenge authentication), 3 unit tests.

## Evidence

| What | Compiled | Tested in CI | Tested on a phone |
|---|---|---|---|
| `:core:protocol` | Yes | See the checks of the pull request | Not applicable |
| `:protocol:rtmp`, RTMP | Yes | See the checks of the pull request, includes a real server | Used through the app, see below |
| `:protocol:rtmp`, RTMPS | Yes | Only against our own test server | Not recorded whether the Twitch test used it |
| `:media` and `:app`, camera preview | Yes | See the checks of the pull request, on emulators with a simulated camera | Works on the Pixel Fold (owner, 2026-12-28) |
| Encoding and streaming from the app | Yes | See the checks of the pull request, 10 seconds from an emulator, without the "Go live" screen | Live on Twitch from the Pixel Fold, with sound in sync, also after switching cameras, zooming and turning (owner, 2026-12-28). Upright with automatic rotation off, horizontal and vertical video, and works again after Stop. A wrong key shows an error without the key. Longest test: a few minutes |
| Streaming with the app hidden and the screen off | Yes | See the checks of the pull request, 7 seconds each on emulators | Not yet |

## Owner decisions

Decided on 2026-12-28:

- Continue as an independent project, although NexusIRL is already an Android port of Moblin.
- `minSdk` 29 (Android 10).
- Name: Pata de Perro, applicationId `io.github.fernandorodriguezg.patadeperro`. The repository keeps
  the name `irl-android`. Check Google Play and the IMPI trademark register before publishing.
- The architecture in `ARCHITECTURE.md`, including Camera2 instead of CameraX.

Open:

- Whether to ask Moblin's author about Moblin Cloud and about compatibility.

## Next

Phase 1: encrypted storage for the stream key, and a settings screen. Then `moblin://` links.

## Phone checklist

Test phone: Pixel Fold (first generation), Android 17.

1. While live, go to the home screen, use another app, and come back. The stream must go on.
2. While live, turn the screen off for a few minutes. Sound and picture must go on.
3. While live, open another camera app and come back. The picture may stop meanwhile, but must return.
4. Stop from the notification.
5. While live, remove the app from the recent apps. The stream goes on until Stop in the notification.
6. While live, fold and unfold the phone.
7. Stream for 30 minutes. Clap near the end: sound and picture must still match. Note whether the phone gets hot.

# Status

Phase 0 is approved by the owner. Phase 1 is in progress, starting with RTMP.

## Done

- Moblin analyzed at `31ec941`: `PARITY.md`, `ARCHITECTURE.md`, `ROADMAP.md`, `THREAT_MODEL.md`.
- `scripts/setup-android-sdk.sh` installs the SDK in about 20 seconds in a cloud session.
- `:protocol:rtmp`: publishes H.264 or H.265 with AAC over RTMP and RTMPS. Unit tests, 3 fuzz targets, and
  `scripts/test-rtmp-interop.sh`, which publishes to MediaMTX and compares every recorded frame.
- `:media`: Camera2 to OpenGL to screen and to the video encoder, and microphone to AAC. Unit tests, and
  device tests that CI runs on emulators with Android 10 and 15.
- `:streaming`: joins camera, microphone and RTMP. `scripts/test-device-stream.sh` streams from an emulator
  to MediaMTX and checks the recording.
- `:app`: permissions, preview, camera switch, pinch zoom, and "Go live" with server and stream key. The
  stream is H.264 at 720p, 30 fps and 3 Mbit/s, and ends when the user leaves the app.
- `:core:protocol` (Moblin challenge authentication), 3 unit tests.

## Evidence

| What | Compiled | Tested in CI | Tested on a phone |
|---|---|---|---|
| `:core:protocol` | Yes | See the checks of the pull request | Not applicable |
| `:protocol:rtmp`, RTMP | Yes | See the checks of the pull request, includes a real server | Not yet |
| `:protocol:rtmp`, RTMPS | Yes | Only against our own test server | Not yet |
| `:media` and `:app`, camera preview | Yes | See the checks of the pull request, on emulators with a simulated camera | Works on the Pixel Fold (owner, 2026-12-28) |
| Encoding and streaming from the app | Yes | See the checks of the pull request, 10 seconds from an emulator, without the "Go live" screen | Live on Twitch from the Pixel Fold, with sound in sync, also after switching cameras, zooming and turning (owner, 2026-12-28). The picture was sideways, fixed but not tried again |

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

Phase 1: foreground service, so that the stream survives leaving the app. Then encrypted storage for the
stream key and a settings screen.

## Phone checklist

Test phone: Pixel Fold (first generation), Android 17.

1. Stream to a private or unlisted broadcast for five minutes. Use the `rtmps://` address of the platform.
2. Clap after some minutes too. Sound and picture must still match.
3. Turn the phone while live. The picture must stay upright, with black bars if the shape does not fit.
4. With automatic rotation off, start with the phone upright, and again sideways. The video must have that
   shape and be upright.
5. Enter a wrong stream key. The app must show an error and must not show the key.
6. Press Stop. The platform must end the broadcast, and a second one must work.
7. Note whether the phone gets hot.

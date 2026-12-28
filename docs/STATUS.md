# Status

Phase 0 is approved by the owner. Phase 1 is in progress, starting with RTMP.

## Done

- Moblin analyzed at `31ec941`: `PARITY.md`, `ARCHITECTURE.md`, `ROADMAP.md`, `THREAT_MODEL.md`.
- `scripts/setup-android-sdk.sh` installs the SDK in about 20 seconds in a cloud session.
- `:protocol:rtmp`: publishes H.264 or H.265 with AAC over RTMP and RTMPS. Unit tests, 3 fuzz targets, and
  `scripts/test-rtmp-interop.sh`, which publishes to MediaMTX and compares every recorded frame.
- `:media`: Camera2 to OpenGL to screen. 7 unit tests, and device tests that CI runs on emulators with
  Android 10 and 15.
- `:app`: camera permission, preview, camera switch and pinch zoom.
- `:core:protocol` (Moblin challenge authentication), 3 unit tests.

## Evidence

| What | Compiled | Tested in CI | Tested on a phone |
|---|---|---|---|
| `:core:protocol` | Yes | See the checks of the pull request | Not applicable |
| `:protocol:rtmp`, RTMP | Yes | See the checks of the pull request, includes a real server | The app does not use it yet |
| `:protocol:rtmp`, RTMPS | Yes | Only against our own test server | The app does not use it yet |
| `:media` and `:app`, camera preview | Yes | See the checks of the pull request, on emulators with a simulated camera | Not yet. Name and icon confirmed (owner, 2026-12-28) |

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

Phase 1: the video and audio encoders, with one shared clock, which feed `RtmpClient`. Not yet
tried: Twitch, YouTube and Kick, which need a stream key of the owner and the app on a phone.

## Phone checklist

Test phone: Pixel Fold (first generation), Android 17.

1. Allow the camera. The preview must be upright, sharp and not stretched.
2. Turn the phone to each side and upside down. The picture must stay upright.
3. Open and close the phone while the preview runs, on both screens.
4. Pinch to zoom, also below 1x for the wide lens. Watch for a jump when the lens changes.
5. Switch to the front camera and back. It must look like a mirror.
6. Leave the app for another one that uses the camera, and come back.

# Status

Phase 0 is approved by the owner. Phase 1 is in progress, starting with RTMP.

## Done

- Moblin analyzed at `31ec941`: `PARITY.md`, `ARCHITECTURE.md`, `ROADMAP.md`, `THREAT_MODEL.md`.
- `scripts/setup-android-sdk.sh` installs the SDK in about 20 seconds in a cloud session.
- `:protocol:rtmp`: publishes H.264 or H.265 with AAC over RTMP and RTMPS. Unit tests, 3 fuzz targets, and
  `scripts/test-rtmp-interop.sh`, which publishes to MediaMTX and compares every recorded frame.
- `:app` (placeholder) and `:core:protocol` (Moblin challenge authentication, 3 unit tests).

## Evidence

| What | Compiled | Tested in CI | Tested on a phone |
|---|---|---|---|
| `:core:protocol` | Yes | See the checks of the pull request | Not applicable |
| `:protocol:rtmp`, RTMP | Yes | See the checks of the pull request, includes a real server | The app does not use it yet |
| `:protocol:rtmp`, RTMPS | Yes | Only against our own test server | The app does not use it yet |
| `:app` | Yes | No tests yet, only build and lint | Opens, with the right name and icon (owner, 2026-12-28) |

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

Phase 1: camera to OpenGL to preview, then the video and audio encoders, which feed `RtmpClient`. Not yet
tried: Twitch, YouTube and Kick, which need a stream key of the owner and the app on a phone.

## Phone checklist

Test phone: Pixel Fold (first generation), Android 17.

Nothing pending until the camera preview exists.

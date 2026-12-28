# Status

Phase 0 is approved by the owner. Phase 1 is in progress, starting with RTMP.

## Done

- Moblin analyzed at `31ec941`: `PARITY.md`, `ARCHITECTURE.md`, `ROADMAP.md`, `THREAT_MODEL.md`.
- `scripts/setup-android-sdk.sh` installs the SDK in about 20 seconds in a cloud session.
- `:protocol:rtmp`: AMF0 and chunk streams, 14 unit tests and 2 fuzz targets.
- `:app` (placeholder) and `:core:protocol` (Moblin challenge authentication, 3 unit tests).

## Evidence

| What | Compiled | Tested in CI | Tested on a phone |
|---|---|---|---|
| `:core:protocol` | Yes | See the checks of the pull request | Not applicable |
| `:protocol:rtmp` (no networking yet) | Yes | See the checks of the pull request | Not applicable |
| `:app` | Yes | No tests yet, only build and lint | Opens and shows the placeholder (owner, 2026-12-28, before the rename) |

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

Phase 1: FLV tags for H.264, H.265 and AAC. Then the RTMP handshake and publish session, tested against a
local server in CI.

## Phone checklist

1. Uninstall the old `irl-android` app, install the new `app-debug.apk` and check its name and icon.

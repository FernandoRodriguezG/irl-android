# Status

Phase 0 is in review. Its open points are the app name, the phone check and merging pull request 1.
Do not start phase 1 before the owner approves the merge.

## Done

- Moblin analyzed at `31ec941`: `PARITY.md`, `ARCHITECTURE.md`, `ROADMAP.md`, `THREAT_MODEL.md`.
- `scripts/setup-android-sdk.sh` installs the SDK in about 20 seconds in a cloud session.
- `:app` (placeholder) and `:core:protocol` (Moblin challenge authentication, 3 unit tests).

## Evidence

| What | Compiled | Tested in CI | Tested on a phone |
|---|---|---|---|
| `:core:protocol` | Yes | See the checks of the pull request | Not applicable |
| `:app` | Yes | No tests yet, only build and lint | No |

## Owner decisions

Decided on 2026-12-28:

- Continue as an independent project, although NexusIRL is already an Android port of Moblin.
- `minSdk` 29 (Android 10).
- The architecture in `ARCHITECTURE.md`, including Camera2 instead of CameraX.

Open:

- App name and applicationId. The owner wants a colloquial Mexican name. `irl-android` and
  `io.github.fernandorodriguezg.irlandroid` are placeholders.
- Whether to ask Moblin's author about Moblin Cloud and about compatibility.

## Next

Phase 1, first item: RTMP chunk, AMF0 and FLV in pure Kotlin.

## Phone checklist

1. Install `app-debug.apk` from the CI artifacts. It should open and show the placeholder text.

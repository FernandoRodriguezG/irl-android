# Status

Phase 0 is in review: its pull request waits for the owner's approval. Do not start phase 1 before that.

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

- App name and applicationId. `irl-android` and `io.github.fernandorodriguezg.irlandroid` are placeholders.
- `minSdk` 29 (Android 10).
- Whether to continue as a new project, given that NexusIRL is already an Android port of Moblin.
- Whether to ask Moblin's author about Moblin Cloud and about compatibility.

## Next

Phase 1, first item: RTMP chunk, AMF0 and FLV in pure Kotlin.

## Phone checklist

1. Install `app-debug.apk` from the CI artifacts. It should open and show the placeholder text.

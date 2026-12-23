# Status

Phase 0 in progress on branch `claude/nifty-goldberg-11s5h2`.

## Done

- Moblin analyzed at `31ec941`; `PARITY.md`, `ARCHITECTURE.md`, `ROADMAP.md`, `THREAT_MODEL.md` written.
- `:core:protocol` compiles, its 3 unit tests and detekt pass in a cloud session. Not yet run in CI.
- CI, CodeQL and Dependabot configured. Not yet run.

## Pending

- Allow `dl.google.com` in the cloud environment. It serves the Android SDK and the Android Gradle
  plugin (`maven.google.com` redirects there).
- `scripts/setup-android-sdk.sh`: write, run and time it (limit: 5 minutes).
- Compile `:app`. It has never been compiled.
- Open the phase 0 pull request and wait for approval.
- Owner decisions: app name and applicationId, `minSdk`.

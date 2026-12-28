# CLAUDE.md

## At the start of every session

1. Read `docs/BRIEF.md` (goals, rules, stack and phases).
2. Read `docs/STATUS.md` (current state and next step).

## Before ending every session

1. Update `docs/STATUS.md` with what was done, what is pending and the next step.
2. Commit the changes.
3. Push, and check that the push succeeded. Cloud sessions are ephemeral: unpushed work is lost.

## Build and check

Run `./gradlew detekt test :app:lintDebug :app:assembleDebug`, the same command as CI. If the Android SDK
is missing, run `scripts/setup-android-sdk.sh` and set `ANDROID_HOME=/opt/android-sdk`.

## Language

Talk to the user in Spanish. Write code, commits and technical documentation in English.

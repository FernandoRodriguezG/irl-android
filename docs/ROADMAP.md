# Roadmap

Every feature is a small pull request with tests. Parsers of external data are also fuzzed.
A phase ends when its exit criteria hold and the owner has run the phone checklist.

| Phase | Scope | Exit criteria |
|---|---|---|
| 0 | Environment, analysis, documents, minimal project, CI | CI green; pull request approved by the owner |
| 1 | Camera, microphone, H.264/H.265, RTMP(S), secret storage, `moblin://` links | One hour RTMPS stream from a real phone, in background, without desync |
| 2 | MPEG-TS, SRT, SRTLA bonding, adaptive bitrate, reconnection | Stream survives losing Wi-Fi or cellular while bonded |
| 3 | Twitch, Kick and YouTube chat | Chat reconnects by itself during a one hour stream |
| 4 | Scenes, widgets, effects, recording | Scene change without a dropped connection; playable recording after a crash |
| 5 | OBS WebSocket, remote control, Moblink | Interoperates with Moblin on iOS in both directions |
| 6 | RIST, WHIP, ingests, multicamera, rest of `PARITY.md` | Each protocol tested against a reference server |
| 7 | Wear OS, accessories, polish | Every row of `PARITY.md` is phone-tested or has a documented reason |

## Order inside phase 1

1. RTMP chunk, AMF0 and FLV writers in pure Kotlin, tested against byte fixtures and a local server in CI.
2. Camera to GL to preview.
3. Video and audio encoders, with one shared clock.
4. Foreground service and stream state machine.
5. Keystore-backed secrets and the settings screen.
6. `moblin://` import with confirmation.

Protocol work goes first because it can be fully verified in CI. Camera and encoder behavior depends
on the device and needs a real phone early.

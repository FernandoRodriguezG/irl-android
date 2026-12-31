# Status

Phase 0 is approved by the owner. Phase 1 is in progress, starting with RTMP.

## Done

- Moblin analyzed at `31ec941`: `PARITY.md`, `ARCHITECTURE.md`, `ROADMAP.md`, `THREAT_MODEL.md`.
- `scripts/setup-android-sdk.sh` installs the SDK in about 20 seconds in a cloud session.
- `:protocol:mpegts`: packs H.264 or H.265 and AAC for SRT.
  `scripts/test-mpegts-interop.sh` decodes its output with FFmpeg and compares every frame.
- `:protocol:srt`: sends data over SRT and resends lost packets. Encrypts with a passphrase.
  Unit tests, a fuzz target, and `scripts/test-srt-interop.sh`, which publishes to MediaMTX, also while
  losing 10% of the packets, and compares every recorded frame. It also checks that the bitrate follows a
  network that gets slower and faster.
- `:protocol:rtmp`: publishes H.264 or H.265 with AAC over RTMP and RTMPS. Unit tests, 3 fuzz targets, and
  `scripts/test-rtmp-interop.sh`, which publishes to MediaMTX and compares every recorded frame.
- `:media`: Camera2 to OpenGL to screen and to the video encoder, and microphone to AAC. Unit tests, and
  device tests that CI runs on emulators with Android 10 and 15.
- `:streaming`: joins camera, microphone and RTMP in `StreamEngine`, which does not depend on any screen.
  `scripts/test-device-stream.sh` streams from an emulator to MediaMTX and checks the recordings.
- `:app`: permissions, preview, camera switch, pinch zoom, zoom buttons, torch, manual focus,
  stabilization, mute, and "Go live" with server and stream key. The
  stream is H.264 up to 1080p, 60 fps and 9 Mbit/s, horizontal or vertical. The default is 720p, 30 fps and
  3 Mbit/s. A foreground service
  keeps it running when the user leaves the app or the screen is off.
- Reconnection: after a lost connection the stream tries again every 5 seconds until the user stops it. A first
  connection that fails shows the error instead.
- Adaptive bitrate for SRT, "fast" or "slow", ported from Moblin. The screen shows what is really sent and the
  round trip time.
- `:data`: remembers server, stream key, orientation and video quality in a file encrypted with a key from Android Keystore.
  A damaged file or a lost key means starting over with empty settings.
- `:core:protocol`: Moblin challenge authentication, and `moblin://` links with unit tests and a fuzz target.
  The app shows the server and asks before it uses a link. It takes server, key, resolution, frame rate and
  bitrate, and lists what it ignores.

## Evidence

| What | Compiled | Tested in CI | Tested on a phone |
|---|---|---|---|
| `:core:protocol` | Yes | See the checks of the pull request | Not applicable |
| `:protocol:rtmp`, RTMP | Yes | See the checks of the pull request, includes a real server | Used through the app, see below |
| `:protocol:rtmp`, RTMPS | Yes | Only against our own test server | Not recorded whether the Twitch test used it |
| `:media` and `:app`, camera preview | Yes | See the checks of the pull request, on emulators with a simulated camera | Works on the Pixel Fold (owner, 2026-12-28) |
| Encoding and streaming from the app | Yes | See the checks of the pull request, 10 seconds from an emulator, without the "Go live" screen | Live on Twitch from the Pixel Fold, with sound in sync, also after switching cameras, zooming and turning (owner, 2026-12-28). Upright with automatic rotation off, horizontal and vertical video, and works again after Stop. A wrong key shows an error without the key. Longest test: a few minutes |
| Streaming with the app hidden and the screen off | Yes | See the checks of the pull request, 7 seconds each on emulators | Works on the Pixel Fold (owner, 2026-12-30) |
| Encrypted settings | Yes | See the checks of the pull request, with the Keystore of the emulators, without the "Go live" screen | Not yet |
| Quality settings | Yes | See the checks of the pull request: the screen, and that the choice reaches the stream settings. Not a stream at 1080p or 60 fps | 1080p at 60 fps arrives as chosen (owner, 2026-12-31) |
| Reconnection | Yes | See the checks of the pull request: the connection is cut on emulators, and both recordings are checked | Comes back after turning mobile data off and on (owner, 2026-12-31). Not recorded: changing from Wi-Fi to mobile data |
| SRT from the app | Yes | See the checks of the pull request, streams to a real server on emulators, encrypted | Not yet |
| Adaptive bitrate | Yes | See the checks of the pull request: the algorithm over a slowed down connection to a real server, and that the encoder of the emulators obeys. Not both together | Not yet |
| `moblin://` links | Yes | See the checks of the pull request, opened through Android on emulators | Not yet |
| Zoom buttons and mute | Yes | See the checks of the pull request: the buttons, and that a muted recording is silent | Not yet |
| Torch | Yes | Only that the camera accepts it | Works on the Pixel Fold (owner, 2026-12-31) |
| Manual focus, stabilization | Yes | Only that the camera accepts them | Not yet |

## Owner decisions

Decided on 2026-12-28:

- Continue as an independent project, although NexusIRL is already an Android port of Moblin.
- `minSdk` 29 (Android 10).
- Name: Pata de Perro, applicationId `io.github.fernandorodriguezg.patadeperro`. The repository keeps
  the name `irl-android`. Check Google Play and the IMPI trademark register before publishing.
- The architecture in `ARCHITECTURE.md`, including Camera2 instead of CameraX.

Decided on 2026-12-30:

- Pull requests are merged as soon as their checks pass. The owner tests several features together afterwards.
- Every version of `main` is published as a signed prerelease for Obtainium. The owner has to run
  `scripts/create-preview-key.sh` once. Until then the workflow publishes nothing.

Open:

- Whether to ask Moblin's author about Moblin Cloud and about compatibility.

## Next

Phase 1: the one hour test on the phone. All features of the phase are in place, except tap to focus.

Phase 2: SRTLA. First ask Moblin's author where its client comes from, see the licenses in `ARCHITECTURE.md`.
RTMP has no adaptive bitrate yet. There a slow network drops video until the next key frame.

## Phone checklist

Test phone: Pixel Fold (first generation), Android 17.

1. Go live, stop, and remove the app from the recent apps. After opening it again, "Go live" must have the
   server and the key filled in, with the key hidden.
2. Restart the phone and look again.
3. "Delete server and key" must empty both fields, also after opening the app again.
4. Choose 1080p, 60 fps and 6 Mbit/s in Settings, and stream. The platform must report that resolution and rate.
5. Switch to the front camera while live at 60 fps. The stream must go on.
6. Reopen the app. The settings must be the same.
7. Open a `moblin://` link from another app. The dialog must show the server. Try Cancel, and then accept.
8. Try every zoom button. Turn the torch on, also while live, and switch cameras. The torch must go off.
9. While live, mute, talk, unmute and talk again. The recording must have only the second part.
10. Turn on "Manual focus" and move the slider. Near and far things must become sharp in turn.
11. Turn on "Stabilization" in Settings and walk while streaming, also at 60 fps. Sound and picture must match.
12. While live, turn on airplane mode for 20 seconds. The stream must come back by itself. Also change from
    Wi-Fi to mobile data.
13. Stream for one hour over `rtmps://` in the background. Clap near the end: sound and picture must still
    match. Note whether the phone gets hot.
14. Stream to an SRT server, for example OBS with a media source `srt://0.0.0.0:5000?mode=listener`. Stopping
    takes about 3 seconds. Try it with a passphrase too.
15. Stream over SRT with adaptive bitrate from a place with bad mobile coverage. The number next to "LIVE" must
    go down and come back, without long freezes.

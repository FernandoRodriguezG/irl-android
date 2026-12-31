# Feature parity with Moblin

Reference: [`eerimoq/moblin@31ec941`](https://github.com/eerimoq/moblin/tree/31ec941d79dc778f53f5b8bd5d21254abbb09c69)
(2026-12-23, 932 Swift files, about 218,000 lines). Built from the source tree, not only the README.
Rows are refined when their phase starts.

- **Priority**: P0 needed to stream, P1 core IRL experience, P2 valuable, P3 niche.
- **Difficulty**: S days, M about a week, L several weeks, XL a project of its own.
- **Status**: `Not started` → `Compiled` → `CI-tested` → `Phone-tested`. `Not viable` needs a reason.
  A status is only raised with evidence: "compiled" never implies "works on a phone".

Paths are relative to `Moblin/` unless they start with another top-level folder. `HK` = `Media/HaishinKit`.

## Phase 1: capture, encoding and RTMP

| Feature | Swift source | Android equivalent | Prio | Diff | Status |
|---|---|---|---|---|---|
| Camera capture, lens switch, zoom, torch, focus. Missing: tap to focus, custom zoom presets, choice of stabilization mode | `HK/Media/Video/VideoCaptureSession.swift`, `Various/Model/ModelCamera.swift`, `ModelZoom.swift` | Camera2 | P0 | L | Phone-tested |
| Video pipeline and preview | `HK/Media/Video/VideoUnit.swift`, `PreviewView.swift` | OpenGL ES + `SurfaceTexture` | P0 | L | Phone-tested (preview) |
| H.264 / H.265 encoding, ABR/CBR/VBR. Missing: a way to choose | `HK/Codec/Video/VideoEncoder.swift` | `MediaCodec` with surface input | P0 | M | H.264 CI-tested (emulator), H.265 compiled |
| Microphone capture, mute, mic selection. Missing: selection | `HK/Media/Audio/AudioUnit.swift`, `ModelAudio.swift` | `AudioRecord`, `AudioDeviceInfo` | P0 | M | CI-tested (emulator) |
| AAC and Opus encoding. Missing: Opus | `HK/Codec/Audio/AudioEncoder.swift` | `MediaCodec` | P0 | S | CI-tested (emulator) |
| RTMP: AMF0 and chunk streams | `HK/Rtmp/Amf/Amf.swift`, `RtmpChunk.swift` | `:protocol:rtmp` | P0 | M | CI-tested |
| RTMP(S): FLV tags, handshake, publish session | `HK/Rtmp/RtmpStream.swift`, `RtmpSocket.swift`, `HK/Flv/Flv.swift` | `:protocol:rtmp`, `SSLSocket`. Missing: Adobe login in the URL (`authmod=adobe`) and Opus | P0 | L | CI-tested |
| Stream settings (resolution, FPS, bitrate, codec) | `Various/Settings/SettingsStream.swift` | DataStore + Compose. Up to 1080p60 so far, without a choice of codec | P0 | M | CI-tested (emulator), in part |
| Streaming in background | `UIBackgroundModes` in `Info.plist` | Foreground service, types `camera` and `microphone` | P0 | M | CI-tested (emulator) |
| Secret storage | `Various/Keychain.swift` | Android Keystore (AES-GCM) | P0 | S | CI-tested (emulator) |
| `moblin://` settings links | `Various/MoblinSettingsUrl.swift`, `ModelSettingsUrl.swift` | Intent filter + pure Kotlin parser. RTMP(S) and SRT streams, other sections are listed as ignored | P1 | M | Done locally, in part |
| Multi streaming | `SettingsStreamMultiStreaming` | Several RTMP outputs, one encoder | P2 | M | Not started |

## Phase 2: SRT, bonding and resilience

| Feature | Swift source | Android equivalent | Prio | Diff | Status |
|---|---|---|---|---|---|
| MPEG-TS muxing | `HK/Mpeg/MpegTsWriter.swift` and siblings | `:protocol:mpegts`, H.264, H.265 and AAC. Missing: Opus, timecodes | P0 | M | In progress |
| SRT publish | `HK/Srt/SrtSender.swift` ("Moblin"), `SrtStreamOfficial.swift` (libsrt) | `:protocol:srt`, a Kotlin port of the Swift sender. Statistics: round trip time, packets in flight and bitrate; libsrt through the NDK stays the fallback | P0 | XL | In progress |
| SRTLA bonding | `Media/Srtla/Client/`, `Media/Srtla/Common/` | Pure Kotlin logic; sockets bound with `Network.bindSocket` | P0 | L | Not started |
| Connection priorities | `SettingsStreamSrtConnectionPriorities` | Same logic | P1 | S | Not started |
| Adaptive bitrate (BELABOX, fast, slow, custom) | `Media/AdaptiveBitrate/` | `AdaptiveBitrate` in `:core:protocol`. Fast and slow, only for SRT. Missing: custom, RTMP. Not the BELABOX one, whose origin is GPL-3.0, see `ARCHITECTURE.md` | P0 | M | CI-tested, in part |
| Reconnection and disconnect protection | `ModelStream.swift`, `ModelDisconnectProtection.swift` | Coroutines. Missing: `NetworkCallback` to react faster, and disconnect protection | P0 | M | In progress |

## Phase 3: chat and platforms

| Feature | Swift source | Android equivalent | Prio | Diff | Status |
|---|---|---|---|---|---|
| Twitch chat, EventSub, API, login | `StreamingPlatforms/Twitch/` | WebSocket + OAuth in Custom Tabs | P1 | L | Not started |
| Kick chat, API, login | `StreamingPlatforms/Kick/` | Same | P1 | M | Not started |
| YouTube chat, API, login | `StreamingPlatforms/YouTube/` | AppAuth for Android | P1 | M | Not started |
| SOOP, Doink, Open Streaming Platform | `StreamingPlatforms/{Soop,Doink,OpenStreamingPlatform}/` | Same approach | P3 | M | Not started |
| BTTV, FFZ and 7TV emotes | `Integrations/Emotes/` | HTTP + animated image decoder | P2 | M | Not started |
| Chat overlay, filters, moderation | `View/Chat/`, `ModelChat.swift` | Compose | P1 | M | Not started |
| Chat bot commands | `Various/ChatBotCommand.swift`, `ModelChatBot.swift` | Pure Kotlin parser | P2 | M | Not started |
| Chat text to speech | `Various/ChatTextToSpeech.swift`, `Integrations/{ElevenLabs,TtsMonster}/` | `TextToSpeech` + the same web APIs | P2 | M | Not started |

## Phase 4: scenes, widgets, effects and recording

| Feature | Swift source | Android equivalent | Prio | Diff | Status |
|---|---|---|---|---|---|
| Scenes, switching, auto scene switcher | `ModelScene.swift`, `ModelAutoSceneSwitcher.swift` | GL compositor | P1 | L | Not started |
| Quick buttons and control bar | `View/ControlBar/`, `SettingsQuickButtons.swift` | Compose | P1 | M | Not started |
| Text, image, slideshow, QR code widgets | `VideoEffects/{Text/,ImageEffect,SlideshowEffect,QrCodeEffect}` | Bitmap to GL texture | P1 | M | Not started |
| Browser widget | `VideoEffects/Browser/` | Off-screen `WebView` to texture | P1 | L | Not started |
| Alerts | `VideoEffects/Alerts/` | GL + audio mixer | P1 | L | Not started |
| Map widget | `VideoEffects/MapEffect.swift` | MapKit is Apple only: MapLibre with a tile provider to choose | P2 | M | Not started |
| Weather text variables | `Various/Managers/WeatherManager.swift` | WeatherKit is Apple only: another weather API | P3 | S | Not started |
| Chat, snapshot, poll, bingo, pomodoro, wheel of luck widgets | `VideoEffects/` | GL compositor | P2 | L | Not started |
| Scoreboards | `VideoEffects/Scoreboard/` | GL compositor | P3 | L | Not started |
| VTuber (VRM, Live2D) and PNGTuber | `VideoEffects/VTuber/`, `PngTuberEffect.swift` | Filament for VRM; Live2D SDK license to be checked | P3 | XL | Not started |
| Color and distortion effects, LUTs | `VideoEffects/*.swift` | GLSL shaders | P2 | L | Not started |
| Face effects, blur faces and text, beauty | `FaceEffect.swift`, `BeautyEffect.swift`, `Various/Detection.swift` | Vision is Apple only: MediaPipe or ML Kit | P2 | L | Not started |
| Background removal by color | `RemoveBackgroundEffect.swift` | GLSL chroma key | P2 | S | Not started |
| Recording to MP4 | `HK/Media/Recorder.swift`, `ModelRecording.swift` | `MediaMuxer` / Media3 muxer | P1 | M | Not started |
| Replay and instant replay | `VideoEffects/Replay/`, `ModelReplay.swift` | Encoded ring buffer | P2 | L | Not started |
| Audio mixer and sound board | `HK/Media/Audio/AudioMixer.swift`, `ModelSoundBoard.swift` | Kotlin mixer, C++ if profiling asks for it | P2 | M | Not started |
| Subtitles and translation | `ModelSpeechToText.swift`, `Various/Subtitles/` | `SpeechRecognizer`, ML Kit translation | P3 | L | Not started |

## Phase 5: remote control

| Feature | Swift source | Android equivalent | Prio | Diff | Status |
|---|---|---|---|---|---|
| Challenge authentication | `remoteControlHashPassword` in `RemoteControl/RemoteControl.swift` | `ChallengeAuthentication` in `:core:protocol` | P1 | S | CI-tested |
| OBS WebSocket | `Obs/ObsWebSocket.swift` | OkHttp WebSocket | P1 | M | Not started |
| Remote control streamer and assistant | `RemoteControl/RemoteControl{Streamer,Assistant}.swift` | WebSocket client and server | P1 | L | Not started |
| Remote control relay and web page | `RemoteControl/RemoteControl{Relay,Web}.swift` | Same protocol | P2 | L | Not started |
| Moblink streamer, relay and discovery | `Moblink/` | WebSocket + `NsdManager` (`_moblink._tcp`) | P1 | L | Not started |
| Macros | `ModelMacros.swift` | Pure Kotlin | P2 | M | Not started |
| Moblin Cloud | `ModelMoblinCloud.swift` | Third-party service: ask its owner first | P3 | M | Not started |

## Phase 6: other protocols, ingests and multicamera

| Feature | Swift source | Android equivalent | Prio | Diff | Status |
|---|---|---|---|---|---|
| RIST publish and server | `HK/Rist/RistStream.swift`, `Media/RistServer/` | librist through the NDK | P2 | L | Not started |
| WHIP publish, WHIP server, WHEP client | `HK/Whip/WhipStream.swift`, `Media/Webrtc/` | libdatachannel or libwebrtc | P2 | L | Not started |
| RTMP server | `Media/RtmpServer/` | Pure Kotlin | P1 | L | Not started |
| SRT(LA) server, SRT client | `Media/Srtla/Server/`, `Media/SrtClient/` | Shares the phase 2 modules | P2 | L | Not started |
| RTSP client | `Media/RtspClient/` | Pure Kotlin | P2 | M | Not started |
| Mobcam | `Media/MobcamStream/` | Network mode is portable; its USB mode uses Apple's usbmux, see below | P3 | M | Not started |
| Multicamera on the device | `backDualLowEnergy`, `backTripleLowEnergy` | Camera2 concurrent and physical cameras, device dependent | P2 | L | Not started |
| Screen capture | `Moblin Screen Recording/`, `ModelScreenCapture.swift` | `MediaProjection` | P2 | M | Not started |
| Wi-Fi Aware | `Media/WiFiAware/` | `WifiAwareManager`, device dependent | P3 | L | Not started |
| USB (UVC) cameras | `external` camera position | Camera2 external cameras or a UVC library | P2 | L | Not started |

## Phase 7: wearables, accessories and polish

| Feature | Swift source | Android equivalent | Prio | Diff | Status |
|---|---|---|---|---|---|
| Watch app | `Moblin Watch/` | Wear OS app, Data Layer API | P2 | L | Not started |
| Live Activity | `Moblin Live Activity/` | Ongoing notification | P2 | S | Not started |
| Home screen widget | `Moblin Widget/` | Jetpack Glance | P3 | S | Not started |
| Siri shortcuts | `Intents/` | App shortcuts | P3 | S | Not started |
| Picture in picture | `ModelPictureInPicture.swift` | Android picture in picture | P2 | M | Not started |
| DJI and GoPro control | `Integrations/{Dji,GoPro}/` | `BluetoothGatt` | P2 | L | Not started |
| Heart rate, cycling and running sensors | `Integrations/WorkoutDevice/` | `BluetoothGatt` | P2 | M | Not started |
| Workout data | `ModelWorkout.swift` (HealthKit) | Health Services on Wear OS | P3 | M | Not started |
| Tesla, cat printer, Black Shark cooler | `Integrations/{Tesla,CatPrinter,BlackSharkCooler}/` | `BluetoothGatt` | P3 | L | Not started |
| Gimbal | `Various/Gimbal.swift` | DockKit is Apple only: needs research per vendor over Bluetooth | P3 | L | Not started |
| Game controllers, keyboard, selfie stick | `ModelGameController.swift`, `ModelKeyboard.swift` | `KeyEvent`, `MotionEvent` | P2 | S | Not started |
| Location, RealtimeIRL, navigation | `Various/Managers/Location.swift`, `Integrations/RealtimeIrl/` | `LocationManager` | P2 | M | Not started |
| External display | `View/ExternalDisplay/` | `Presentation` | P3 | S | Not started |
| Settings import and export | `ModelSettingsImportExport.swift` | JSON through the Storage Access Framework | P2 | M | Not started |
| Localization | `Common/Localizable.xcstrings` | Android string resources | P2 | M | Not started |

## Not viable

| Feature | Swift source | Reason |
|---|---|---|
| macOS app (status item, global hotkeys, updater) | `Moblin Mac/`, `ModelMac*.swift` | Desktop only, outside an Android phone app |
| Mobcam over USB | `Media/MobcamStream/Usbmux.swift` | usbmux is Apple's USB protocol. Possible equivalent: Mobcam over USB tethering |
| Stream Deck through StreamDeckKit | `ModelStreamDeck.swift` | The SDK is for iPad. Possible equivalent: control the app through the web remote control |
| Apple Music | `ModelMusic.swift` | Tied to Apple's framework. Possible equivalent: control the active `MediaSession` |
| App Store purchases | `ModelStore.swift` | StoreKit only. No purchases are planned |

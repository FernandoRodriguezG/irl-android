#!/bin/bash
# Streams the camera and microphone of a running emulator to MediaMTX, a real server, and checks the
# recordings with FFmpeg. Needs ffmpeg, curl and the Android SDK. Extra arguments go to Gradle.
set -euo pipefail

root=$(cd "$(dirname "$0")/.." && pwd)
source "$root/scripts/mediamtx.sh"
start_server

# The emulator reaches this computer at 10.0.2.2.
(cd "$root" && ./gradlew :streaming:connectedDebugAndroidTest :app:connectedDebugAndroidTest --continue --console=plain \
  -Pandroid.testInstrumentationRunnerArguments.rtmpServer=rtmp://10.0.2.2:19350 "$@") \
  || { cat "$work/server.log"; exit 1; }
stop_server

# Arguments: name of the recording, shortest and longest duration in seconds.
check_recording() {
  local file errors
  file=$(ls "$work/recordings/$1"-*.mp4)
  # Counting frames decodes them all, so this also reports damaged ones. "ffmpeg -f null" would not do: it
  # rounds times to a fixed frame rate and then complains about the irregular frames of a slow emulator.
  ffprobe -v error -count_frames -show_packets -show_streams -of json "$file" \
    > "$work/recording.json" 2> "$work/errors"
  errors=$(cat "$work/errors")
  if [ -n "$errors" ]; then
    echo "The recording $1 has errors: $errors"
    return 1
  fi
  python3 - "$work/recording.json" "$@" << 'PY'
import json, sys

path, name, shortest, longest = sys.argv[1:]
recording = json.load(open(path))
video, audio = (next(s for s in recording["streams"] if s["codec_type"] == t) for t in ("video", "audio"))
assert video["codec_name"] == "h264" and (video["width"], video["height"]) == (640, 360), video
assert (audio["codec_name"], audio["sample_rate"], audio["channels"]) == ("aac", "48000", 1), audio
for stream in (video, audio):
    kind = stream["codec_type"]
    times = [float(p["pts_time"]) for p in recording["packets"] if p["codec_type"] == kind]
    gaps = [b - a for a, b in zip(times, times[1:])]
    print(f"{name} {kind}: {stream['duration']} s, {stream['nb_read_frames']} frames, longest gap {max(gaps):.3f} s")
    assert min(gaps) > 0, "Time does not advance"
    assert max(gaps) < 2, "The stream paused"
    assert float(shortest) < float(stream["duration"]) < float(longest), "Wrong duration"
# The emulator is slow, so this asks for less than the full frame rate.
assert int(video["nb_read_frames"]) > 5 * float(video["duration"]), "Too few frames"
for key in ("start_time", "duration"):
    assert abs(float(video[key]) - float(audio[key])) < 0.5, f"Picture and sound differ in {key}"
PY
}

check_recording h264 8 13
check_recording hidden 18 45

# Prints the loudest sample in dB. Extra arguments select a part of the recording.
loudness() {
  ffmpeg -nostdin -hide_banner "$@" -i "$work"/recordings/hidden-*.mp4 -vn -af volumedetect -f null - 2>&1 \
    | sed -n 's/.*max_volume: \(.*\) dB/\1/p'
}
whole=$(loudness)
muted=$(loudness -sseof -2)
echo "Loudest sample: $whole dB in all, $muted dB while muted"
# AAC with 16 bits shows silence as -91 dB.
awk -v muted="$muted" 'BEGIN { exit !(muted != "" && muted < -80) }' || { echo "Muting does not work"; exit 1; }
echo "Device stream OK"

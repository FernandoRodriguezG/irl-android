#!/bin/bash
# Streams the camera and microphone of a running emulator to MediaMTX, a real server, and checks the
# recording with FFmpeg. Needs ffmpeg, curl and the Android SDK. Extra arguments go to Gradle.
set -euo pipefail

root=$(cd "$(dirname "$0")/.." && pwd)
source "$root/scripts/mediamtx.sh"
start_server

# The emulator reaches this computer at 10.0.2.2.
(cd "$root" && ./gradlew :streaming:connectedDebugAndroidTest --console=plain \
  -Pandroid.testInstrumentationRunnerArguments.rtmpUrl=rtmp://10.0.2.2:19350/h264 "$@") \
  || { cat "$work/server.log"; exit 1; }
stop_server

file=$(ls "$work"/recordings/h264-*.mp4)
errors=$(ffmpeg -nostdin -v error -i "$file" -f null - 2>&1)
ffprobe -v error -count_frames -of json \
  -show_entries stream=codec_name,profile,width,height,sample_rate,channels,start_time,duration,nb_read_frames "$file" \
  | tee "$work/streams.json"
if [ -n "$errors" ]; then
  echo "The recording has errors: $errors"
  exit 1
fi
python3 - "$work/streams.json" << 'PY'
import json, sys

video, audio = sorted(json.load(open(sys.argv[1]))["streams"], key=lambda s: s["codec_name"], reverse=True)
assert video["codec_name"] == "h264" and {video["width"], video["height"]} == {640, 360}, video
assert (audio["codec_name"], audio["sample_rate"], audio["channels"]) == ("aac", "48000", 1), audio
# The test streams for 10 seconds. The emulator is slow, so this asks for less than the full frame rate.
assert int(video["nb_read_frames"]) > 50, "Too few frames"
for stream in (video, audio):
    assert 8 < float(stream["duration"]) < 13, "Wrong duration"
for key in ("start_time", "duration"):
    assert abs(float(video[key]) - float(audio[key])) < 0.5, f"Picture and sound differ in {key}"
PY
echo "Device stream OK"

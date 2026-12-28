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
# Counting frames decodes them all, so this also reports damaged ones. "ffmpeg -f null" would not do: it
# rounds times to a fixed frame rate and then complains about the irregular frames of a slow emulator.
ffprobe -v error -count_frames -of json \
  -show_entries stream=codec_name,profile,width,height,sample_rate,channels,start_time,duration,nb_read_frames \
  "$file" 2> "$work/errors" | tee "$work/streams.json"
errors=$(cat "$work/errors")
if [ -n "$errors" ]; then
  echo "The recording has errors: $errors"
  exit 1
fi
for stream in v a; do
  ffprobe -v error -select_streams $stream -show_entries packet=pts -of csv=p=0 "$file" | tr -d , \
    | awk -v s=$stream 'NR > 1 && $1 <= last { print "Time does not advance in stream " s " at " $1; bad = 1 }
        { last = $1 } END { exit bad }'
done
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

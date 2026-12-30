#!/bin/bash
# Publishes generated video with our RTMP client to MediaMTX, a real server, and decodes its recording
# with FFmpeg. Every frame must be identical to the original. Needs ffmpeg, curl and the Android SDK.
# Extra arguments go to Gradle.
set -euo pipefail

root=$(cd "$(dirname "$0")/.." && pwd)
source "$root/scripts/mediamtx.sh"
source "$root/scripts/test-media.sh"

start_server

(cd "$root" && RTMP_INTEROP_MEDIA=$work ./gradlew :protocol:rtmp:test --tests '*RtmpInteropTest' \
  --rerun --console=plain "$@") || { cat "$work/server.log"; exit 1; }
stop_server

for codec in h264 hevc; do
  name=${codec/hevc/h265}
  file=$(ls "$work"/recordings/"$name"-*.mp4)
  # Fails on any decoding error, not only on a missing file.
  errors=$(ffmpeg -nostdin -v error -i "$file" -f null - 2>&1)
  video=$(ffprobe -v error -select_streams v -show_entries stream=codec_name,width,height -of csv=p=0 "$file")
  audio=$(ffprobe -v error -select_streams a -show_entries stream=codec_name,sample_rate,channels -of csv=p=0 "$file")
  echo "$name: video $video, audio $audio"
  if [ -n "$errors" ] || [ "$video" != "$codec,640,360" ] || [ "$audio" != "aac,48000,2" ]; then
    echo "Unexpected recording. $errors"
    exit 1
  fi
  # MediaMTX never records the last frame, also when FFmpeg publishes, because it cannot know its duration.
  frame_hashes "$work/video.$name" | head -n -1 > "$work/expected"
  frame_hashes "$file" > "$work/actual"
  if [ "$(wc -l < "$work/actual")" -ne $((FRAMES - 1)) ] || ! cmp "$work/expected" "$work/actual"; then
    echo "The recorded frames differ from the original"
    exit 1
  fi
done
echo "RTMP interop OK"

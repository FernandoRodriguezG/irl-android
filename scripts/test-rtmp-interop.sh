#!/bin/bash
# Publishes generated video with our RTMP client to MediaMTX, a real server, and decodes its recording
# with FFmpeg. Every frame must be identical to the original. Needs ffmpeg, curl and the Android SDK.
# Extra arguments go to Gradle.
set -euo pipefail

FRAMES=90

root=$(cd "$(dirname "$0")/.." && pwd)
source "$root/scripts/mediamtx.sh"

ff() { timeout 60 ffmpeg -nostdin -v error -y "$@"; }
pattern=(-f lavfi -i "testsrc2=size=640x360:rate=30")
ff "${pattern[@]}" -frames:v $FRAMES -c:v libx264 -preset veryfast -pix_fmt yuv420p \
  -x264-params "aud=1:keyint=30:scenecut=0:bframes=0" "$work/video.h264"
ff "${pattern[@]}" -frames:v $FRAMES -c:v libx265 -preset ultrafast -pix_fmt yuv420p \
  -x265-params "log-level=none:aud=1:keyint=30:scenecut=0:bframes=0:repeat-headers=1" "$work/video.h265"
ff -f lavfi -i "sine=frequency=440:sample_rate=48000" -t 3 -ac 2 -c:a aac "$work/audio.aac"

start_server

(cd "$root" && RTMP_INTEROP_MEDIA=$work ./gradlew :protocol:rtmp:test --tests '*RtmpInteropTest' \
  --rerun --console=plain "$@") || { cat "$work/server.log"; exit 1; }
stop_server

frame_hashes() { ff -i "$1" -map 0:v -f framemd5 - | awk -F, '!/^#/ { print $NF }'; }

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

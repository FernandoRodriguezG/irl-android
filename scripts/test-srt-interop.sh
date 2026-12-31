#!/bin/bash
# Packs generated video as MPEG-TS and publishes it with our SRT client to MediaMTX, a real server. One of
# the streams loses 10% of its packets on the way, and two are encrypted. Every recorded frame must be identical to the original.
# Needs ffmpeg, curl and the Android SDK. Extra arguments go to Gradle.
set -euo pipefail

root=$(cd "$(dirname "$0")/.." && pwd)
source "$root/scripts/mediamtx.sh"
source "$root/scripts/test-media.sh"

run_test() {
  (cd "$root" && INTEROP_MEDIA=$work ./gradlew "$1" --tests "$2" --rerun --info --console=plain "${@:3}") \
    > "$work/gradle.log" 2>&1 || { tail -80 "$work/gradle.log"; cat "$work/server.log"; exit 1; }
}

run_test :protocol:mpegts:test '*MpegTsInteropTest' "$@"
start_server
run_test :protocol:srt:test '*SrtInteropTest' "$@"
grep -oE 'Lost [0-9]* packets|Adaptive bitrate: .*' "$work/gradle.log"
sleep 1 # The server holds packets back for the latency.
stop_server

for name in h264 h265 lossy encrypted encrypted256; do
  case $name in
    *265 | *256) original=h265 ;;
    *) original=h264 ;;
  esac
  file=$(ls "$work"/recordings/"$name"-*.mp4)
  errors=$(ffmpeg -nostdin -v error -i "$file" -f null - 2>&1)
  # MediaMTX never records the last frame, because it cannot know its duration.
  frame_hashes "$work/video.$original" | head -n -1 > "$work/expected"
  frame_hashes "$file" > "$work/actual"
  echo "$name: $(wc -l < "$work/actual") frames"
  if [ -n "$errors" ] || ! cmp "$work/expected" "$work/actual"; then
    echo "The recorded frames differ from the original. $errors"
    exit 1
  fi
done
echo "SRT interop OK"

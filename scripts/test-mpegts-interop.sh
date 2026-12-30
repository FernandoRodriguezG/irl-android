#!/bin/bash
# Packs generated video with our MPEG-TS writer and decodes it with FFmpeg. Every frame must be identical to
# the original. Needs ffmpeg and the Android SDK. Extra arguments go to Gradle.
set -euo pipefail

root=$(cd "$(dirname "$0")/.." && pwd)
work=$(mktemp -d)
trap 'rm -rf "${work:?}"' EXIT
source "$root/scripts/test-media.sh"

(cd "$root" && INTEROP_MEDIA=$work ./gradlew :protocol:mpegts:test --tests '*MpegTsInteropTest' \
  --rerun --console=plain "$@")

for codec in h264 hevc; do
  name=${codec/hevc/h265}
  file=$work/$name.ts
  # Lost packets are only a warning for FFmpeg.
  problems=$(ffmpeg -nostdin -v warning -i "$file" -f null - 2>&1)
  streams=$(ffprobe -v error -show_entries stream=codec_name -of csv=p=0 "$file" | sort -u | xargs)
  echo "$name: $streams"
  if [ -n "$problems" ] || [ "$streams" != "aac $codec" ]; then
    echo "Unexpected file. $problems"
    exit 1
  fi
  frame_hashes "$work/video.$name" > "$work/expected"
  frame_hashes "$file" > "$work/actual"
  if [ "$(wc -l < "$work/actual")" -ne $FRAMES ] || ! cmp "$work/expected" "$work/actual"; then
    echo "The frames differ from the original"
    exit 1
  fi
done
echo "MPEG-TS interop OK"

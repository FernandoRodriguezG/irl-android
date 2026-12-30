# Sourced by the interop test scripts, after $work is set. Generates video.h264, video.h265 and audio.aac there.

FRAMES=90

ff() { timeout 60 ffmpeg -nostdin -v error -y "$@"; }
pattern=(-f lavfi -i "testsrc2=size=640x360:rate=30")
ff "${pattern[@]}" -frames:v $FRAMES -c:v libx264 -preset veryfast -pix_fmt yuv420p \
  -x264-params "aud=1:keyint=30:scenecut=0:bframes=0" "$work/video.h264"
ff "${pattern[@]}" -frames:v $FRAMES -c:v libx265 -preset ultrafast -pix_fmt yuv420p \
  -x265-params "log-level=none:aud=1:keyint=30:scenecut=0:bframes=0:repeat-headers=1" "$work/video.h265"
ff -f lavfi -i "sine=frequency=440:sample_rate=48000" -t 3 -ac 2 -c:a aac "$work/audio.aac"

# Prints a checksum for every decoded frame.
frame_hashes() { ff -i "$1" -map 0:v -f framemd5 - | awk -F, '!/^#/ { print $NF }'; }

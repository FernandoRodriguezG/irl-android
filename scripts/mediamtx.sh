# Sourced by the test scripts. Provides start_server and stop_server for MediaMTX, a real media server, which
# accepts rtmp://127.0.0.1:19350/h264, /h265, /hidden and /reconnect and records them in
# $work/recordings. The same names and /lossy work over SRT: srt://127.0.0.1:18890?streamid=publish:h264
# So do /srt, /encrypted and /encrypted256, with the passphrase "test passphrase".

MEDIAMTX_VERSION=v1.23.0
MEDIAMTX_SHA256=cd82c51ba450f2a495a54e3a2780c63cfe06fc2686ef453171b71759f1c30bbc

work=$(mktemp -d)
server=

stop_server() {
  if [ -n "$server" ]; then
    kill "$server" 2> /dev/null || true
    wait "$server" 2> /dev/null || true
    server=
  fi
}

cleanup() {
  stop_server
  rm -rf "${work:?}"
}
trap cleanup EXIT

start_server() {
  curl -fsSL --retry 3 -o "$work/server.tar.gz" \
    "https://github.com/bluenviron/mediamtx/releases/download/$MEDIAMTX_VERSION/mediamtx_${MEDIAMTX_VERSION}_linux_amd64.tar.gz"
  echo "$MEDIAMTX_SHA256  $work/server.tar.gz" | sha256sum -c -
  tar xzf "$work/server.tar.gz" -C "$work" mediamtx
  cat > "$work/server.yml" << YML
rtmpAddress: 127.0.0.1:19350
rtsp: false
hls: false
webrtc: false
srt: true
srtAddress: 127.0.0.1:18890
moq: false
authInternalUsers:
  - user: any
    permissions:
      - action: publish
        path: h264
      - action: publish
        path: h265
      - action: publish
        path: hidden
      - action: publish
        path: reconnect
      - action: publish
        path: lossy
      - action: publish
        path: srt
      - action: publish
        path: slow
      - action: publish
        path: encrypted
      - action: publish
        path: encrypted256
pathDefaults:
  record: true
  recordPath: $work/recordings/%path-%s-%f
  recordFormat: fmp4
paths:
  encrypted:
    srtPublishPassphrase: test passphrase
  encrypted256:
    srtPublishPassphrase: test passphrase
  srt:
    srtPublishPassphrase: test passphrase
  all_others:
YML
  "$work/mediamtx" "$work/server.yml" > "$work/server.log" 2>&1 &
  server=$!
  for _ in $(seq 50); do
    if grep -q '\[RTMP\].*listener' "$work/server.log"; then return; fi
    sleep 0.1
  done
  cat "$work/server.log"
  return 1
}

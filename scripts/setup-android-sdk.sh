#!/bin/bash
# Installs the Android SDK for this project. Safe to run again: installed parts are kept.
# Running it accepts the Android SDK licenses.
set -euo pipefail

export ANDROID_HOME="${ANDROID_HOME:-/opt/android-sdk}"
TOOLS_ZIP=commandlinetools-linux-17093898_latest.zip
TOOLS_SHA256=c71a5ad028f8cd0ed744b0876beb0007f93d082a7ba3e215685bb2b6420da9d3
ANDROID_CLI="$ANDROID_HOME/cmdline-tools/latest/bin/android"

if [ ! -x "$ANDROID_CLI" ]; then
  tmp=$(mktemp -d)
  curl -fsSL --retry 3 -o "$tmp/tools.zip" "https://dl.google.com/android/repository/$TOOLS_ZIP"
  echo "$TOOLS_SHA256  $tmp/tools.zip" | sha256sum -c -
  unzip -q "$tmp/tools.zip" -d "$tmp"
  mkdir -p "$ANDROID_HOME/cmdline-tools"
  rm -rf "$ANDROID_HOME/cmdline-tools/latest"
  mv "$tmp/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
  rm -rf "$tmp"
fi

# Installing through the CLI accepts the licenses and records them in $ANDROID_HOME/licenses,
# where the Android Gradle plugin looks for them.
"$ANDROID_CLI" --no-metrics --sdk="$ANDROID_HOME" sdk install \
  platform-tools "platforms;android-37.2" "build-tools;36.0.0" > /dev/null
test -s "$ANDROID_HOME/licenses/android-sdk-license"

"$ANDROID_HOME/platform-tools/adb" version
"$ANDROID_HOME/build-tools/36.0.0/aapt2" version
echo "Android SDK ready in $ANDROID_HOME"

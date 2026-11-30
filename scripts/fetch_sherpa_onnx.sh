#!/usr/bin/env bash
set -euo pipefail

VERSION="${SHERPA_ONNX_VERSION:-1.13.8}"
DESTINATION="${1:-app/libs}"
FILE="$DESTINATION/sherpa-onnx-$VERSION.aar"
URL="https://github.com/k2-fsa/sherpa-onnx/releases/download/v$VERSION/sherpa-onnx-$VERSION.aar"

mkdir -p "$DESTINATION"
if [[ -s "$FILE" ]]; then
  echo "Using existing $FILE"
else
  echo "Downloading pinned sherpa-onnx Android runtime $VERSION"
  curl --fail --location --retry 3 --retry-delay 2 --output "$FILE.part" "$URL"
  mv "$FILE.part" "$FILE"
fi

unzip -t "$FILE" >/dev/null
CONTENTS="$(unzip -l "$FILE")"
grep -q 'classes.jar' <<< "$CONTENTS"
grep -q 'libsherpa-onnx-jni.so' <<< "$CONTENTS"
echo "Verified sherpa-onnx AAR archive structure: $FILE"

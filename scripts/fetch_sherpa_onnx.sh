#!/usr/bin/env bash
set -euo pipefail

VERSION="2.0.3"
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

EXPECTED_SHA256="4c766e2e74c9d33d595338c21fe3b305c73ba45d47e96a235675c33142a2ec50"
ACTUAL_SHA256="$(sha256sum "$FILE" | awk '{print $1}')"
[[ "$ACTUAL_SHA256" == "$EXPECTED_SHA256" ]] || { echo "sherpa-onnx AAR SHA-256 mismatch" >&2; exit 1; }
unzip -t "$FILE" >/dev/null

# Check the exact JNI paths required by Gradle's ABI filters. A generic grep
# could pass even if only one CPU architecture were actually packaged.
CONTENTS="$(unzip -Z1 "$FILE")"
grep -Fxq 'classes.jar' <<< "$CONTENTS"
for ABI in arm64-v8a armeabi-v7a; do
  JNI_LIBRARY="jni/$ABI/libsherpa-onnx-jni.so"
  grep -Fxq "$JNI_LIBRARY" <<< "$CONTENTS" || {
    echo "Required sherpa-onnx JNI library is missing: $JNI_LIBRARY" >&2
    exit 1
  }
done

echo "Verified sherpa-onnx AAR checksum, ZIP integrity, classes.jar and both Android JNI ABIs: $FILE"

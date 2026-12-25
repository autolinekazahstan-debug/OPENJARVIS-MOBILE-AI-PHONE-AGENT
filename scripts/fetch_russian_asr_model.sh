#!/usr/bin/env bash
set -euo pipefail
MODEL="sherpa-onnx-small-zipformer-ru-2024-09-18"
ROOT="$MODEL"
ASSET_DIR="app/src/main/assets/models/asr/$MODEL"
WORK_DIR="/tmp/car-jarvis-russian-asr"
ARCHIVE="$WORK_DIR/$MODEL.tar.bz2"
VAD="$ASSET_DIR/silero_vad.onnx"
URL="https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/$MODEL.tar.bz2"
VAD_URL="https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/silero_vad.onnx"
rm -rf "$WORK_DIR" "$ASSET_DIR"
mkdir -p "$WORK_DIR" "$ASSET_DIR"
echo "Downloading pinned Russian Zipformer ASR model for APK assets..."
curl --fail --location --retry 3 --retry-delay 2 --output "$ARCHIVE" "$URL"
ACTUAL_SIZE="$(stat -c '%s' "$ARCHIVE")"
EXPECTED_SIZE=109906654
[[ "$ACTUAL_SIZE" == "$EXPECTED_SIZE" ]] || { echo "Unexpected Russian ASR archive size: $ACTUAL_SIZE (expected $EXPECTED_SIZE)" >&2; exit 1; }
bzip2 -t "$ARCHIVE"
tar -tjf "$ARCHIVE" > "$WORK_DIR/archive.list"
for FILE in encoder.int8.onnx decoder.onnx joiner.int8.onnx tokens.txt; do
  grep -Fx "$ROOT/$FILE" "$WORK_DIR/archive.list" >/dev/null
done
tar -xjf "$ARCHIVE" -C "$WORK_DIR" --no-same-owner --no-same-permissions \
  "$ROOT/encoder.int8.onnx" "$ROOT/decoder.onnx" "$ROOT/joiner.int8.onnx" "$ROOT/tokens.txt"
for FILE in encoder.int8.onnx decoder.onnx joiner.int8.onnx tokens.txt; do
  test -s "$WORK_DIR/$ROOT/$FILE"
  cp "$WORK_DIR/$ROOT/$FILE" "$ASSET_DIR/$FILE"
done
echo "Downloading Silero VAD model..."
curl --fail --location --retry 3 --retry-delay 2 --output "$VAD" "$VAD_URL"
[[ "$(stat -c '%s' "$VAD")" == "643854" ]]
echo "9e2449e1087496d8d4caba907f23e0bd3f78d91fa552479bb9c23ac09cbb1fd6  $VAD" | sha256sum --check -
test "$(stat -c '%s' "$ASSET_DIR/encoder.int8.onnx")" -gt 10485760
test "$(stat -c '%s' "$ASSET_DIR/decoder.onnx")" -gt 512000
test "$(stat -c '%s' "$ASSET_DIR/joiner.int8.onnx")" -gt 102400
test "$(stat -c '%s' "$ASSET_DIR/tokens.txt")" -gt 1000
echo "Bundled Russian ASR assets:"
du -h "$ASSET_DIR"/*

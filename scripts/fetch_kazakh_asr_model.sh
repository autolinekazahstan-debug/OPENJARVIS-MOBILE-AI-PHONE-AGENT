#!/usr/bin/env bash
set -euo pipefail

MODEL="sherpa-onnx-whisper-tiny"
ASSET_DIR="app/src/main/assets/models/asr/sherpa-onnx-whisper-tiny-kk"
WORK_DIR="/tmp/car-jarvis-kazakh-asr"
ARCHIVE="$WORK_DIR/$MODEL.tar.bz2"
URL="https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/$MODEL.tar.bz2"
CHECKSUM_URL="https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/checksum.txt"
CHECKSUM_SHA256="719e99e8605cf3f4546b08bfea569a7184c1085d3c2e8e2c25a6ed7f663f1295"

rm -rf "$WORK_DIR" "$ASSET_DIR"
mkdir -p "$WORK_DIR" "$ASSET_DIR"

echo "Downloading official multilingual Whisper-tiny ONNX model for offline Kazakh ASR..."
curl --fail --location --retry 3 --retry-delay 2 --output "$ARCHIVE" "$URL"
test "$(stat -c '%s' "$ARCHIVE")" = "116204861"
bzip2 -t "$ARCHIVE"
tar -tjf "$ARCHIVE" > "$WORK_DIR/archive.list"

# Pin the official release checksum manifest itself. The manifest lists extracted
# model files, not the .tar.bz2 archive, so verify the ONNX payloads after extraction.
curl --fail --location --retry 3 --retry-delay 2 --output "$WORK_DIR/checksum.txt" "$CHECKSUM_URL"
echo "$CHECKSUM_SHA256  $WORK_DIR/checksum.txt" | sha256sum --check -

ROOT="$(head -n 1 "$WORK_DIR/archive.list" | cut -d/ -f1)"
test -n "$ROOT"
for FILE in tiny-encoder.int8.onnx tiny-decoder.int8.onnx tiny-tokens.txt; do
  grep -Fx "$ROOT/$FILE" "$WORK_DIR/archive.list" >/dev/null
done

tar -xjf "$ARCHIVE" -C "$WORK_DIR" --no-same-owner --no-same-permissions "$ROOT/tiny-encoder.int8.onnx" "$ROOT/tiny-decoder.int8.onnx" "$ROOT/tiny-tokens.txt"
MODEL_DIR="$WORK_DIR/$ROOT"

for FILE in tiny-encoder.int8.onnx tiny-decoder.int8.onnx tiny-tokens.txt; do
  grep -E "[[:space:]]$FILE$" "$WORK_DIR/checksum.txt" > "$WORK_DIR/$FILE.checksum.source"
  test "$(wc -l < "$WORK_DIR/$FILE.checksum.source")" -eq 1
  awk -v file="$FILE" '{ print $1 "  " file }' "$WORK_DIR/$FILE.checksum.source" > "$WORK_DIR/$FILE.checksum"
  (cd "$MODEL_DIR" && sha256sum --check "$WORK_DIR/$FILE.checksum")
done

test "$(stat -c '%s' "$MODEL_DIR/tiny-encoder.int8.onnx")" -gt 5000000
test "$(stat -c '%s' "$MODEL_DIR/tiny-decoder.int8.onnx")" -gt 20000000
test "$(stat -c '%s' "$MODEL_DIR/tiny-tokens.txt")" -gt 100000

cp "$MODEL_DIR/tiny-encoder.int8.onnx" "$ASSET_DIR/"
cp "$MODEL_DIR/tiny-decoder.int8.onnx" "$ASSET_DIR/"
cp "$MODEL_DIR/tiny-tokens.txt" "$ASSET_DIR/"
echo "Bundled Kazakh Whisper-tiny ONNX ASR assets:"
du -sh "$ASSET_DIR"

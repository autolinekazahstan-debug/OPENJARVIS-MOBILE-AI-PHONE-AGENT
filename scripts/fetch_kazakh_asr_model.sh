#!/usr/bin/env bash
set -euo pipefail

MODEL="sherpa-onnx-whisper-tiny"
ASSET_DIR="app/src/main/assets/models/asr/sherpa-onnx-whisper-tiny-kk"
WORK_DIR="/tmp/car-jarvis-kazakh-asr"
ARCHIVE="$WORK_DIR/$MODEL.tar.bz2"
URL="https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/$MODEL.tar.bz2"
CHECKSUM_URL="https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/checksum.txt"

rm -rf "$WORK_DIR" "$ASSET_DIR"
mkdir -p "$WORK_DIR" "$ASSET_DIR"

echo "Downloading official multilingual Whisper-tiny ONNX model for offline Kazakh ASR..."
curl --fail --location --retry 3 --retry-delay 2 --output "$ARCHIVE" "$URL"
test "$(stat -c '%s' "$ARCHIVE")" = "116204861"
bzip2 -t "$ARCHIVE"
tar -tjf "$ARCHIVE" > "$WORK_DIR/archive.list"

# Verify against the checksum manifest published with the official Sherpa-ONNX model release.
curl --fail --location --retry 3 --retry-delay 2 --output "$WORK_DIR/checksum.txt" "$CHECKSUM_URL"
grep -E "[[:space:]]$MODEL\.tar\.bz2$" "$WORK_DIR/checksum.txt" > "$WORK_DIR/model-checksum.txt"
test "$(wc -l < "$WORK_DIR/model-checksum.txt")" -eq 1
(cd "$WORK_DIR" && sha256sum --check model-checksum.txt)

ROOT="$(head -n 1 "$WORK_DIR/archive.list" | cut -d/ -f1)"
test -n "$ROOT"
for FILE in tiny-encoder.int8.onnx tiny-decoder.int8.onnx tiny-tokens.txt; do
  grep -Fx "$ROOT/$FILE" "$WORK_DIR/archive.list" >/dev/null
done

tar -xjf "$ARCHIVE" -C "$WORK_DIR" --no-same-owner --no-same-permissions "$ROOT/tiny-encoder.int8.onnx" "$ROOT/tiny-decoder.int8.onnx" "$ROOT/tiny-tokens.txt"
MODEL_DIR="$WORK_DIR/$ROOT"
test "$(stat -c '%s' "$MODEL_DIR/tiny-encoder.int8.onnx")" -gt 5000000
test "$(stat -c '%s' "$MODEL_DIR/tiny-decoder.int8.onnx")" -gt 20000000
test "$(stat -c '%s' "$MODEL_DIR/tiny-tokens.txt")" -gt 100000

cp "$MODEL_DIR/tiny-encoder.int8.onnx" "$ASSET_DIR/"
cp "$MODEL_DIR/tiny-decoder.int8.onnx" "$ASSET_DIR/"
cp "$MODEL_DIR/tiny-tokens.txt" "$ASSET_DIR/"
echo "Bundled Kazakh Whisper-tiny ONNX ASR assets:"
du -sh "$ASSET_DIR"

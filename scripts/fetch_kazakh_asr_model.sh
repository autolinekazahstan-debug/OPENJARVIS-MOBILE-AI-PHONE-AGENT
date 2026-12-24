#!/usr/bin/env bash
set -euo pipefail

MODEL="sherpa-onnx-whisper-tiny"
ASSET_DIR="app/src/main/assets/models/asr/sherpa-onnx-whisper-tiny-kk"
WORK_DIR="/tmp/car-jarvis-kazakh-asr"
ARCHIVE="$WORK_DIR/$MODEL.tar.bz2"
URL="https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/$MODEL.tar.bz2"

rm -rf "$WORK_DIR" "$ASSET_DIR"
mkdir -p "$WORK_DIR" "$ASSET_DIR"

echo "Downloading official multilingual Whisper-tiny ONNX model for offline Kazakh ASR..."
curl --fail --location --retry 3 --retry-delay 2 --output "$ARCHIVE" "$URL"
test "$(stat -c '%s' "$ARCHIVE")" = "116204861"
echo "c46116994e539aa165266d96b325252728429c12535eb9d8b6a2b10f129e66b1  $ARCHIVE" | sha256sum --check -
bzip2 -t "$ARCHIVE"
tar -tjf "$ARCHIVE" > "$WORK_DIR/archive.list"

# Resolve the three required model paths from the actual archive listing.
ENCODER_PATH="$(grep -E '(^|/)tiny-encoder.int8.onnx$' "$WORK_DIR/archive.list" | head -n 1 || true)"
DECODER_PATH="$(grep -E '(^|/)tiny-decoder.int8.onnx$' "$WORK_DIR/archive.list" | head -n 1 || true)"
TOKENS_PATH="$(grep -E '(^|/)tiny-tokens.txt$' "$WORK_DIR/archive.list" | head -n 1 || true)"
test -n "$ENCODER_PATH" || { echo "Missing tiny-encoder.int8.onnx in archive"; exit 1; }
test -n "$DECODER_PATH" || { echo "Missing tiny-decoder.int8.onnx in archive"; exit 1; }
test -n "$TOKENS_PATH" || { echo "Missing tiny-tokens.txt in archive"; exit 1; }

MODEL_DIR="$WORK_DIR/$(dirname "$ENCODER_PATH")"
test "$(dirname "$ENCODER_PATH")" = "$(dirname "$DECODER_PATH")"
test "$(dirname "$ENCODER_PATH")" = "$(dirname "$TOKENS_PATH")"
echo "Whisper archive model directory: $(dirname "$ENCODER_PATH")"

tar -xjf "$ARCHIVE" -C "$WORK_DIR" --no-same-owner --no-same-permissions "$ENCODER_PATH" "$DECODER_PATH" "$TOKENS_PATH"

test "$(stat -c '%s' "$MODEL_DIR/tiny-encoder.int8.onnx")" -gt 5000000
test "$(stat -c '%s' "$MODEL_DIR/tiny-decoder.int8.onnx")" -gt 20000000
test "$(stat -c '%s' "$MODEL_DIR/tiny-tokens.txt")" -gt 100000

cp "$MODEL_DIR/tiny-encoder.int8.onnx" "$ASSET_DIR/"
cp "$MODEL_DIR/tiny-decoder.int8.onnx" "$ASSET_DIR/"
cp "$MODEL_DIR/tiny-tokens.txt" "$ASSET_DIR/"
echo "Bundled Kazakh Whisper-tiny ONNX ASR assets:"
du -sh "$ASSET_DIR"

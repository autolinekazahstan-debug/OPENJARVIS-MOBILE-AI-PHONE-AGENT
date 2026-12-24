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

# Pin the official release checksum manifest itself. The manifest lists extracted
# model files, not the .tar.bz2 archive, so verify the ONNX payloads after extraction.
curl --fail --location --retry 3 --retry-delay 2 --output "$WORK_DIR/checksum.txt" "$CHECKSUM_URL"

# Resolve model paths from the archive listing instead of assuming a fixed
# top-level directory. Release archives may include a leading "./" component.
ENCODER_PATH="$(grep -E '(^|/)tiny-encoder.int8.onnx

test "$(stat -c '%s' "$MODEL_DIR/tiny-encoder.int8.onnx")" -gt 5000000
test "$(stat -c '%s' "$MODEL_DIR/tiny-decoder.int8.onnx")" -gt 20000000
test "$(stat -c '%s' "$MODEL_DIR/tiny-tokens.txt")" -gt 100000

cp "$MODEL_DIR/tiny-encoder.int8.onnx" "$ASSET_DIR/"
cp "$MODEL_DIR/tiny-decoder.int8.onnx" "$ASSET_DIR/"
cp "$MODEL_DIR/tiny-tokens.txt" "$ASSET_DIR/"
echo "Bundled Kazakh Whisper-tiny ONNX ASR assets:"
du -sh "$ASSET_DIR"
 "$WORK_DIR/archive.list" | head -n 1)"
DECODER_PATH="$(grep -E '(^|/)tiny-decoder.int8.onnx

test "$(stat -c '%s' "$MODEL_DIR/tiny-encoder.int8.onnx")" -gt 5000000
test "$(stat -c '%s' "$MODEL_DIR/tiny-decoder.int8.onnx")" -gt 20000000
test "$(stat -c '%s' "$MODEL_DIR/tiny-tokens.txt")" -gt 100000

cp "$MODEL_DIR/tiny-encoder.int8.onnx" "$ASSET_DIR/"
cp "$MODEL_DIR/tiny-decoder.int8.onnx" "$ASSET_DIR/"
cp "$MODEL_DIR/tiny-tokens.txt" "$ASSET_DIR/"
echo "Bundled Kazakh Whisper-tiny ONNX ASR assets:"
du -sh "$ASSET_DIR"
 "$WORK_DIR/archive.list" | head -n 1)"
TOKENS_PATH="$(grep -E '(^|/)tiny-tokens.txt

test "$(stat -c '%s' "$MODEL_DIR/tiny-encoder.int8.onnx")" -gt 5000000
test "$(stat -c '%s' "$MODEL_DIR/tiny-decoder.int8.onnx")" -gt 20000000
test "$(stat -c '%s' "$MODEL_DIR/tiny-tokens.txt")" -gt 100000

cp "$MODEL_DIR/tiny-encoder.int8.onnx" "$ASSET_DIR/"
cp "$MODEL_DIR/tiny-decoder.int8.onnx" "$ASSET_DIR/"
cp "$MODEL_DIR/tiny-tokens.txt" "$ASSET_DIR/"
echo "Bundled Kazakh Whisper-tiny ONNX ASR assets:"
du -sh "$ASSET_DIR"
 "$WORK_DIR/archive.list" | head -n 1)"
test -n "$ENCODER_PATH" || { echo "Missing tiny-encoder.int8.onnx in archive"; exit 1; }
test -n "$DECODER_PATH" || { echo "Missing tiny-decoder.int8.onnx in archive"; exit 1; }
test -n "$TOKENS_PATH" || { echo "Missing tiny-tokens.txt in archive"; exit 1; }
ROOT="$(dirname "$ENCODER_PATH")"
test "$ROOT" = "$(dirname "$DECODER_PATH")"
test "$ROOT" = "$(dirname "$TOKENS_PATH")"
echo "Whisper archive model directory: $ROOT"

tar -xjf "$ARCHIVE" -C "$WORK_DIR" --no-same-owner --no-same-permissions "$ENCODER_PATH" "$DECODER_PATH" "$TOKENS_PATH"
MODEL_DIR="$WORK_DIR/$ROOT"

for FILE in tiny-encoder.int8.onnx tiny-decoder.int8.onnx tiny-tokens.txt; do
  echo "Verifying official SHA-256 entry for $FILE..."
  grep -E "[[:space:]]$FILE$" "$WORK_DIR/checksum.txt" > "$WORK_DIR/$FILE.checksum.source" || {
    echo "No SHA-256 manifest entry found for $FILE"
    grep -F "$FILE" "$WORK_DIR/checksum.txt" | head -n 3 || true
    exit 1
  }
  test "$(wc -l < "$WORK_DIR/$FILE.checksum.source")" -eq 1 || {
    echo "Expected exactly one SHA-256 manifest entry for $FILE"
    cat "$WORK_DIR/$FILE.checksum.source"
    exit 1
  }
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

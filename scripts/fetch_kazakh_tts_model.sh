#!/usr/bin/env bash
set -euo pipefail

MODEL="vits-piper-kk_KZ-iseke-x_low"
ROOT="$MODEL"
ASSET_DIR="app/src/main/assets/models/tts/$MODEL"
WORK_DIR="/tmp/car-jarvis-kazakh-tts"
ARCHIVE="$WORK_DIR/$MODEL.tar.bz2"
URL="https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/$MODEL.tar.bz2"
EXPECTED_SIZE=26517675
EXPECTED_SHA256="1a995dd9a0e0760942af5c7a3d84a688344ddb17dc51e95942848f855c9347eb"

rm -rf "$WORK_DIR" "$ASSET_DIR"
mkdir -p "$WORK_DIR" "$ASSET_DIR"
echo "Downloading pinned official Kazakh Piper/Sherpa-ONNX voice..."
curl --fail --location --retry 3 --retry-delay 2 --output "$ARCHIVE" "$URL"
ACTUAL_ARCHIVE_SIZE="$(stat -c '%s' "$ARCHIVE")"
echo "Kazakh TTS archive size: $ACTUAL_ARCHIVE_SIZE bytes (expected $EXPECTED_SIZE)"
[[ "$ACTUAL_ARCHIVE_SIZE" == "$EXPECTED_SIZE" ]] || {
  echo "Unexpected Kazakh TTS archive size: $ACTUAL_ARCHIVE_SIZE" >&2
  exit 1
}
echo "$EXPECTED_SHA256  $ARCHIVE" | sha256sum --check -
bzip2 -t "$ARCHIVE"
tar -tjf "$ARCHIVE" > "$WORK_DIR/archive.list"
echo "Kazakh TTS archive entries:"
sed -n '1,25p' "$WORK_DIR/archive.list"

for FILE in "$ROOT/kk_KZ-iseke-x_low.onnx" "$ROOT/tokens.txt"; do
  grep -Fx "$FILE" "$WORK_DIR/archive.list" >/dev/null
done
grep -E "^$ROOT/espeak-ng-data/" "$WORK_DIR/archive.list" >/dev/null

tar -xjf "$ARCHIVE" -C "$WORK_DIR" --no-same-owner --no-same-permissions
MODEL_DIR="$WORK_DIR/$ROOT"
test -s "$MODEL_DIR/kk_KZ-iseke-x_low.onnx"
test -s "$MODEL_DIR/tokens.txt"
test -d "$MODEL_DIR/espeak-ng-data"
echo "Extracted Kazakh TTS file sizes:"
stat -c '%n %s bytes' "$MODEL_DIR/kk_KZ-iseke-x_low.onnx" "$MODEL_DIR/tokens.txt"
test "$(stat -c '%s' "$MODEL_DIR/kk_KZ-iseke-x_low.onnx")" -gt 20000000
test "$(stat -c '%s' "$MODEL_DIR/tokens.txt")" -gt 1000
cp -aL "$MODEL_DIR/." "$ASSET_DIR/"
test -s "$ASSET_DIR/kk_KZ-iseke-x_low.onnx"
test -s "$ASSET_DIR/tokens.txt"
test -d "$ASSET_DIR/espeak-ng-data"
echo "Bundled Kazakh offline voice assets:"
du -sh "$ASSET_DIR"

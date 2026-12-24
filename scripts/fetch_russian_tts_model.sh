#!/usr/bin/env bash
set -euo pipefail
set -x

MODEL="vits-piper-ru_RU-denis-medium"
WORK_DIR="/tmp/car-jarvis-russian-tts"
ARCHIVE="$WORK_DIR/$MODEL.tar.bz2"
ASSET_DIR="app/src/main/assets/models/tts/$MODEL"
URL="https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/$MODEL.tar.bz2"
EXPECTED_ARCHIVE_SIZE=67190991
EXPECTED_ARCHIVE_SHA256="efa4c18e0b5e32b81d1b6df36b9d312831e5d545200e27848ef926a4cd930300"

rm -rf "$WORK_DIR" "$ASSET_DIR"
mkdir -p "$WORK_DIR" "$ASSET_DIR"
echo "Downloading and verifying the pinned Russian Denis offline voice..."
curl --fail --location --retry 3 --retry-delay 2 --output "$ARCHIVE" "$URL"
[[ "$(stat -c '%s' "$ARCHIVE")" == "$EXPECTED_ARCHIVE_SIZE" ]] || {
  echo "Unexpected Russian TTS archive size" >&2
  exit 1
}
echo "$EXPECTED_ARCHIVE_SHA256  $ARCHIVE" | sha256sum --check -
bzip2 -t "$ARCHIVE"
echo "Russian TTS archive compression check passed"
tar -tjf "$ARCHIVE" > "$WORK_DIR/archive.list"
echo "Russian TTS archive entries:"
sed -n '1,25p' "$WORK_DIR/archive.list"
for FILE in "$MODEL/ru_RU-denis-medium.onnx" "$MODEL/tokens.txt" "$MODEL/MODEL_CARD"; do
  if ! grep -Fx "$FILE" "$WORK_DIR/archive.list" >/dev/null; then
    echo "Required Russian TTS file missing from archive: $FILE" >&2
    exit 1
  fi
done
echo "Russian TTS archive contents verified"
tar -xjf "$ARCHIVE" -C "$WORK_DIR" --no-same-owner --no-same-permissions \
  "$MODEL/ru_RU-denis-medium.onnx" "$MODEL/tokens.txt" "$MODEL/MODEL_CARD"
SOURCE_DIR="$WORK_DIR/$MODEL"
test "$(stat -c '%s' "$SOURCE_DIR/ru_RU-denis-medium.onnx")" = "63149192"
echo "Actual Russian model checksum:"
md5sum "$SOURCE_DIR/ru_RU-denis-medium.onnx"
echo "bfef04702bf6e5a28daa7d81c4d883a3  $SOURCE_DIR/ru_RU-denis-medium.onnx" | md5sum --check -
test "$(stat -c '%s' "$SOURCE_DIR/MODEL_CARD")" = "275"
echo "Actual Russian model card checksum:"
md5sum "$SOURCE_DIR/MODEL_CARD"
echo "73e83feade9efaf4a342c62c0d84cae0  $SOURCE_DIR/MODEL_CARD" | md5sum --check -
grep -qi "rdh base model" "$SOURCE_DIR/MODEL_CARD"
grep -qi "CC0" "$SOURCE_DIR/MODEL_CARD"
test "$(stat -c '%s' "$SOURCE_DIR/tokens.txt")" -gt 1000
cp "$SOURCE_DIR/ru_RU-denis-medium.onnx" "$ASSET_DIR/"
cp "$SOURCE_DIR/tokens.txt" "$ASSET_DIR/"
cp "$SOURCE_DIR/MODEL_CARD" "$ASSET_DIR/"
echo "Bundled Russian offline voice assets:"
du -sh "$ASSET_DIR"

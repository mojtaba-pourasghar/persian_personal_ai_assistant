#!/usr/bin/env bash
# Downloads the three base models from their original sources into <dir> and verifies them
# against the SHA-256 values that were tested with Alita. Then builds + signs the manifest.
#
# Usage: ./fetch_models.sh <dir> [signing-key.pem]
set -euo pipefail
DIR=${1:?output dir}; KEY=${2:-}
HERE=$(cd "$(dirname "$0")" && pwd)
mkdir -p "$DIR"

get() { # file url sha256
  local f="$DIR/$1"
  if [ -f "$f" ] && echo "$3  $f" | sha256sum -c --status; then echo "ok (cached) $1"; return; fi
  echo "downloading $1 ..."
  curl -fL --retry 3 -o "$f" "$2"
  echo "$3  $f" | sha256sum -c - >/dev/null || { echo "SHA-256 MISMATCH for $1" >&2; rm -f "$f"; exit 1; }
  echo "ok $1"
}

# Persian speech recognition (Vosk, Apache-2.0). small-fa-0.42 is the mobile model and is more accurate than small-fa-0.5.
get vosk-model-small-fa-0.42.zip https://alphacephei.com/vosk/models/vosk-model-small-fa-0.42.zip 977cb5faa538f3a835ccfd35f5f6d8284b5c450b89c700b9bd4736b66536ad46
# Speaker embedding (WeSpeaker ResNet34, Apache-2.0)
get speaker-embedding.onnx https://huggingface.co/Wespeaker/wespeaker-voxceleb-resnet34/resolve/main/voxceleb_resnet34.onnx 9fea6516d7ad6bf0a76c7689f5a49b65d330fad6dde96c91bb4435ffbfe056a1

# Silero VAD 6.3 (MIT) comes inside the PyPI wheel
if [ ! -f "$DIR/silero_vad.onnx" ] || ! echo "f6f4407b41e05e277e7f5cfd9b9ae957b1dfe763c6076a934734c0b448e09b31  $DIR/silero_vad.onnx" | sha256sum -c --status; then
  TMP=$(mktemp -d)
  python3 -m pip download silero-vad==6.3 --no-deps -d "$TMP" -q
  python3 -I -c "import zipfile,glob,shutil,sys; z=zipfile.ZipFile(glob.glob(sys.argv[1]+'/*.whl')[0]); open(sys.argv[2],'wb').write(z.read('silero_vad/data/silero_vad.onnx'))" "$TMP" "$DIR/silero_vad.onnx"
  rm -rf "$TMP"
  echo "f6f4407b41e05e277e7f5cfd9b9ae957b1dfe763c6076a934734c0b448e09b31  $DIR/silero_vad.onnx" | sha256sum -c - >/dev/null || { echo "SHA-256 MISMATCH for silero_vad.onnx" >&2; exit 1; }
fi
echo "ok silero_vad.onnx"

if [ -n "$KEY" ]; then
  python3 "$HERE/alita_models.py" build "$HERE/models.base.json" "$DIR" "$KEY"
  echo
  echo "Upload the contents of $DIR to your HTTPS server."
else
  echo
  echo "Files are ready. To create the signed manifest run:"
  echo "  python3 $HERE/alita_models.py build $HERE/models.base.json $DIR <signing-key.pem>"
fi

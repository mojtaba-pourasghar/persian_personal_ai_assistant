#!/usr/bin/env bash
# Exports the best checkpoint to ONNX and builds the model package for the server.
# Usage: ./export_and_package.sh <work_dir> <checkpoint.ckpt> <server_models_dir>
set -euo pipefail
WORK=${1:?}; CKPT=${2:?}; OUT=${3:?}
mkdir -p "$WORK/export/alita-fa-female"
python -m piper_train.export_onnx "$CKPT" "$WORK/export/alita-fa-female/model.onnx"
cp "$WORK/train/config.json" "$WORK/export/alita-fa-female/model.onnx.json"
(cd "$WORK/export" && rm -f alita-fa-female.zip && zip -r alita-fa-female.zip alita-fa-female)
cp "$WORK/export/alita-fa-female.zip" "$OUT/"
echo "Now run: python tools/model-server/alita_models.py build models.json $OUT <signing-key.pem>"

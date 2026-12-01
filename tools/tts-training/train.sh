#!/usr/bin/env bash
# Trains Alita's female Persian voice (Piper/VITS) on ManaTTS with Alita's own G2P.
# Usage: ./train.sh <work_dir>   (see README.md for prerequisites)
set -euo pipefail
WORK=${1:?work dir}
REPO_ROOT=$(cd "$(dirname "$0")/../.." && pwd)

# 1) Alita G2P: text → phonemes (identical to the on-device front-end)
(cd "$REPO_ROOT" && ./gradlew -q :tools:g2p-cli:installDist)
"$REPO_ROOT/tools/g2p-cli/build/install/g2p-cli/bin/g2p-cli" \
  "$WORK/dataset/metadata.csv" "$WORK/dataset/metadata_phonemes.csv" ${LEXICON:-}
mv "$WORK/dataset/metadata.csv" "$WORK/dataset/metadata_text.csv"
cp "$WORK/dataset/metadata_phonemes.csv" "$WORK/dataset/metadata.csv"

# 2) Piper preprocessing: every phoneme character becomes one model symbol
python -m piper_train.preprocess \
  --language fa \
  --input-dir "$WORK/dataset" \
  --output-dir "$WORK/train" \
  --dataset-format ljspeech \
  --single-speaker \
  --sample-rate 22050 \
  --phoneme-type text

# 3) Training (from scratch: our symbol set differs from espeak-based checkpoints)
python -m piper_train \
  --dataset-dir "$WORK/train" \
  --accelerator gpu --devices 1 \
  --batch-size ${BATCH:-24} \
  --validation-split 0.01 --num-test-examples 8 \
  --max_epochs ${EPOCHS:-1000} \
  --checkpoint-epochs 10 \
  --precision 32 \
  --quality medium

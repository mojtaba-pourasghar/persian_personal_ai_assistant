#!/usr/bin/env python3
"""
Converts a Hugging Face Whisper checkpoint into the files Alita loads on the phone and zips them.

    pip install torch "transformers<4.50" "optimum[onnxruntime]"
    HF_HUB_DISABLE_XET=1 python3 export_whisper.py out/ [C1Tech/whisper_base_persian]

Output: out/whisper-base-fa-1.zip with
    encoder.onnx     encoder, int8 (MatMul only: ONNX Runtime 1.20 on Android has no ConvInteger)
    decoder.onnx     merged decoder with KV cache (use_cache_branch), int8 MatMul/Gather
    whisper.json     special token ids, suppress lists, decoder shapes
    mel_filters.bin  80 x 201 float32 mel filter bank (little endian)
    tokens.txt       one base64 line per token id: the token's UTF-8 bytes
whisper_reference.py is the Python decoder the Kotlin port (core/audio WhisperDecoder) is tested against.
"""
import base64, json, os, subprocess, sys, zipfile

out = sys.argv[1]
model = sys.argv[2] if len(sys.argv) > 2 else "C1Tech/whisper_base_persian"
pkg = os.path.join(out, "whisper-base-fa")
raw = os.path.join(out, "raw")
os.makedirs(pkg, exist_ok=True)

subprocess.run(["optimum-cli", "export", "onnx", "--model", model, "--task", "automatic-speech-recognition-with-past", raw], check=True)

from onnxruntime.quantization import QuantType, quantize_dynamic
quantize_dynamic(f"{raw}/encoder_model.onnx", f"{pkg}/encoder.onnx", weight_type=QuantType.QInt8, op_types_to_quantize=["MatMul"])
quantize_dynamic(f"{raw}/decoder_model_merged.onnx", f"{pkg}/decoder.onnx", weight_type=QuantType.QInt8,
                 op_types_to_quantize=["MatMul", "Gather"], extra_options={"EnableSubgraph": True})

from transformers import AutoConfig, GenerationConfig, WhisperProcessor
from transformers.models.gpt2.tokenization_gpt2 import bytes_to_unicode
proc = WhisperProcessor.from_pretrained(model)
tok = proc.tokenizer
cfg = AutoConfig.from_pretrained(model)
try:
    gen = GenerationConfig.from_pretrained(model)
except Exception:
    gen = GenerationConfig.from_pretrained("openai/whisper-base")

proc.feature_extractor.mel_filters.T.astype("<f4").tofile(f"{pkg}/mel_filters.bin")
byte_of = {v: k for k, v in bytes_to_unicode().items()}
with open(f"{pkg}/tokens.txt", "w") as f:
    for i in range(len(tok)):
        piece = tok.convert_ids_to_tokens(i)
        try:
            b = bytes(byte_of[ch] for ch in piece)
        except KeyError:
            b = b""  # special tokens are never printed
        f.write(base64.b64encode(b).decode() + "\n")

t = tok.convert_tokens_to_ids
conf = dict(
    sot=t("<|startoftranscript|>"), lang=t("<|fa|>"), transcribe=t("<|transcribe|>"), notimestamps=t("<|notimestamps|>"),
    eot=t("<|endoftext|>"), timestamp_begin=t("<|notimestamps|>") + 1,
    suppress=list(gen.suppress_tokens or []), begin_suppress=list(gen.begin_suppress_tokens or [220, t("<|endoftext|>")]),
    layers=cfg.decoder_layers, heads=cfg.decoder_attention_heads, head_dim=cfg.d_model // cfg.decoder_attention_heads,
    vocab=len(tok), source=model,
)
json.dump(conf, open(f"{pkg}/whisper.json", "w"), indent=1)
with open(f"{pkg}/NOTICE.txt", "w") as f:
    f.write(f"{model} (Apache-2.0), based on OpenAI Whisper (MIT). Converted by tools/model-server/export_whisper.py.\n")

zpath = os.path.join(out, "whisper-base-fa-1.zip")
with zipfile.ZipFile(zpath, "w", zipfile.ZIP_DEFLATED) as z:
    for name in sorted(os.listdir(pkg)):
        z.write(os.path.join(pkg, name), f"whisper-base-fa/{name}")
print("written", zpath, os.path.getsize(zpath) // 1048576, "MB")

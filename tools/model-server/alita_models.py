#!/usr/bin/env python3
"""
Alita model-server tool.

  keygen   <dir>                      create an ECDSA P-256 signing key (keep it SECRET) and print
                                      the public key to put in gradle.properties (alita.modelPublicKey)
  build    <models.json> <dir> <key>  compute sha256/size for every file in <dir>, write
                                      <dir>/manifest.json and sign it to <dir>/manifest.json.sig
  package  <dir> <out.zip>            offline package (manifest + sig + files) for «نصب از فایل»
  verify   <dir> <public_key_b64>     check signature and hashes like the app does

Requires: pip install cryptography
"""
import base64
import hashlib
import json
import os
import sys
import zipfile

from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec

KINDS = {"stt", "speaker", "vad", "tts", "lexicon"}
FORMATS = {"zip", "gz", "file"}


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def keygen(out_dir):
    os.makedirs(out_dir, exist_ok=True)
    key = ec.generate_private_key(ec.SECP256R1())
    priv = os.path.join(out_dir, "alita-models-signing-key.pem")
    with open(priv, "wb") as f:
        f.write(key.private_bytes(serialization.Encoding.PEM, serialization.PrivateFormat.PKCS8, serialization.NoEncryption()))
    os.chmod(priv, 0o600)
    pub = key.public_key().public_bytes(serialization.Encoding.DER, serialization.PublicFormat.SubjectPublicKeyInfo)
    print("Private key (keep secret, never commit):", priv)
    print("Add to gradle.properties / local gradle properties:")
    print("alita.modelPublicKey=" + base64.b64encode(pub).decode())


def build(spec_path, models_dir, key_path):
    spec = json.load(open(spec_path, encoding="utf-8"))
    out = {"schema": 1, "models": []}
    for m in spec["models"]:
        assert m["kind"] in KINDS, f"unknown kind {m['kind']}"
        assert m.get("format", "file") in FORMATS, f"unknown format {m.get('format')}"
        path = os.path.join(models_dir, m["file"])
        if not os.path.exists(path):
            sys.exit(f"missing file: {path}")
        entry = dict(m)
        entry["sha256"] = sha256(path)
        entry["size"] = os.path.getsize(path)
        out["models"].append(entry)
        print(f"  {m['id']:<20} {entry['size'] / 1048576:8.1f} MB  {entry['sha256'][:16]}…")
    data = json.dumps(out, ensure_ascii=False, indent=2).encode("utf-8")
    with open(os.path.join(models_dir, "manifest.json"), "wb") as f:
        f.write(data)
    key = serialization.load_pem_private_key(open(key_path, "rb").read(), password=None)
    sig = key.sign(data, ec.ECDSA(hashes.SHA256()))
    with open(os.path.join(models_dir, "manifest.json.sig"), "w") as f:
        f.write(base64.b64encode(sig).decode())
    print("manifest.json and manifest.json.sig written to", models_dir)


def package(models_dir, out_zip):
    manifest = json.load(open(os.path.join(models_dir, "manifest.json"), encoding="utf-8"))
    with zipfile.ZipFile(out_zip, "w", zipfile.ZIP_STORED) as z:
        z.write(os.path.join(models_dir, "manifest.json"), "manifest.json")
        if os.path.exists(os.path.join(models_dir, "manifest.json.sig")):
            z.write(os.path.join(models_dir, "manifest.json.sig"), "manifest.json.sig")
        for m in manifest["models"]:
            z.write(os.path.join(models_dir, m["file"]), m["file"])
    print("offline package:", out_zip)


def verify(models_dir, pub_b64):
    data = open(os.path.join(models_dir, "manifest.json"), "rb").read()
    sig = base64.b64decode(open(os.path.join(models_dir, "manifest.json.sig")).read())
    pub = serialization.load_der_public_key(base64.b64decode(pub_b64))
    pub.verify(sig, data, ec.ECDSA(hashes.SHA256()))
    for m in json.loads(data)["models"]:
        assert sha256(os.path.join(models_dir, m["file"])) == m["sha256"], m["id"]
    print("OK: signature and all hashes valid")


if __name__ == "__main__":
    cmds = {"keygen": (keygen, 1), "build": (build, 3), "package": (package, 2), "verify": (verify, 2)}
    if len(sys.argv) < 2 or sys.argv[1] not in cmds or len(sys.argv) - 2 != cmds[sys.argv[1]][1]:
        print(__doc__)
        sys.exit(2)
    cmds[sys.argv[1]][0](*sys.argv[2:])

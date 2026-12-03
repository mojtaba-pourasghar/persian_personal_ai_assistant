#!/usr/bin/env bash
# Alita LLM server: llama.cpp + Qwen3-4B on a CPU-only VPS (8 GB RAM, 4 vCPU is enough).
#
#   sudo bash setup.sh ai.example.com          # domain whose DNS A record points to this server
#
# Idempotent: run it again to update llama.cpp or after changing settings.
# Environment overrides: MODEL_URL, MODEL_FILE, THREADS, CTX, SKIP_TLS=1 (local test only).
set -euo pipefail

DOMAIN="${1:-}"
[[ $EUID -eq 0 ]] || { echo "Run as root (sudo)."; exit 1; }
[[ -n "$DOMAIN" || "${SKIP_TLS:-0}" == 1 ]] || { echo "Usage: sudo bash setup.sh <domain>"; exit 1; }

BASE=/opt/alita-llm
CONF=/etc/alita-llm
MODEL_FILE="${MODEL_FILE:-Qwen3-4B-Instruct-2507-Q4_K_M.gguf}"
MODEL_PATH="$BASE/models/$MODEL_FILE"
HF_PATH="unsloth/Qwen3-4B-Instruct-2507-GGUF/resolve/main/$MODEL_FILE"
THREADS="${THREADS:-$(nproc)}"
CTX="${CTX:-4096}"

echo "==> Packages"
export DEBIAN_FRONTEND=noninteractive
apt-get update -y
apt-get install -y build-essential cmake git curl ca-certificates openssl ufw
if [[ "${SKIP_TLS:-0}" != 1 ]]; then apt-get install -y caddy; fi

echo "==> Service user and folders"
id alita-llm >/dev/null 2>&1 || useradd --system --home "$BASE" --shell /usr/sbin/nologin alita-llm
mkdir -p "$BASE/models" "$CONF"

echo "==> llama.cpp (build takes ~10 minutes on 4 cores)"
if [[ -d "$BASE/llama.cpp/.git" ]]; then
  git -C "$BASE/llama.cpp" pull --ff-only || true
else
  git clone --depth 1 https://github.com/ggml-org/llama.cpp "$BASE/llama.cpp"
fi
cmake -S "$BASE/llama.cpp" -B "$BASE/llama.cpp/build" -DCMAKE_BUILD_TYPE=Release -DGGML_NATIVE=ON -DLLAMA_CURL=OFF -DLLAMA_BUILD_TESTS=OFF
cmake --build "$BASE/llama.cpp/build" --target llama-server -j "$(nproc)"

echo "==> Model ($MODEL_FILE, ~2.5 GB)"
if [[ ! -s "$MODEL_PATH" ]]; then
  ok=0
  for url in ${MODEL_URL:-} "https://huggingface.co/$HF_PATH" "https://hf-mirror.com/$HF_PATH"; do
    echo "    trying $url"
    if curl -fL --retry 5 --retry-delay 5 -C - -o "$MODEL_PATH.part" "$url"; then ok=1; break; fi
  done
  if [[ $ok != 1 ]]; then
    echo
    echo "!! Could not download the model (Hugging Face may be blocked from this network)."
    echo "   Download $MODEL_FILE on another computer and copy it here:"
    echo "     scp $MODEL_FILE root@<server-ip>:$MODEL_PATH"
    echo "   then run this script again."
    exit 2
  fi
  mv "$MODEL_PATH.part" "$MODEL_PATH"
fi

echo "==> Access token"
if [[ ! -s "$CONF/token" ]]; then openssl rand -hex 24 > "$CONF/token"; fi
chmod 640 "$CONF/token"
chown -R alita-llm:alita-llm "$BASE" "$CONF"

echo "==> systemd service"
cat > /etc/systemd/system/alita-llm.service <<UNIT
[Unit]
Description=Alita LLM server (llama.cpp + Qwen)
After=network-online.target
Wants=network-online.target

[Service]
User=alita-llm
ExecStart=$BASE/llama.cpp/build/bin/llama-server -m $MODEL_PATH --host 127.0.0.1 --port 8080 \\
  -t $THREADS -c $CTX -np 1 --api-key-file $CONF/token --alias alita --no-webui
Restart=always
RestartSec=3
Nice=-5
MemoryMax=7G

[Install]
WantedBy=multi-user.target
UNIT
systemctl daemon-reload
systemctl enable --now alita-llm
systemctl restart alita-llm

if [[ "${SKIP_TLS:-0}" != 1 ]]; then
  echo "==> HTTPS (Caddy + Let's Encrypt for $DOMAIN)"
  cat > /etc/caddy/Caddyfile <<CADDY
$DOMAIN {
	encode gzip
	@api path /v1/chat/completions /health
	handle @api {
		reverse_proxy 127.0.0.1:8080
	}
	respond 404
}
CADDY
  systemctl enable caddy
  systemctl reload caddy || systemctl restart caddy
  ufw allow OpenSSH >/dev/null; ufw allow 80/tcp >/dev/null; ufw allow 443/tcp >/dev/null
  ufw --force enable >/dev/null
fi

echo "==> Waiting for the model to load"
for _ in $(seq 1 90); do
  curl -fs http://127.0.0.1:8080/health >/dev/null 2>&1 && break
  sleep 2
done

TOKEN=$(cat "$CONF/token")
echo
echo "==> Test (first answer is slower: the prompt is being cached)"
time curl -s http://127.0.0.1:8080/v1/chat/completions \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"messages":[{"role":"system","content":"Reply in short colloquial Persian as JSON {\"reply\":\"...\"}."},{"role":"user","content":"سلام، حالت چطوره؟"}],"max_tokens":60,"response_format":{"type":"json_object"}}' \
  | sed -e 's/.*"content":"\(.*\)"}.*/\1/' ; echo
echo
echo "================================================================"
echo " Done. In the app project, add these two lines to local.properties"
echo " (that file is git-ignored; never commit the token):"
echo
echo "   alita.llmServerUrl=https://${DOMAIN:-<your-domain>}"
echo "   alita.llmToken=$TOKEN"
echo
echo " Logs:    journalctl -u alita-llm -f"
echo "================================================================"

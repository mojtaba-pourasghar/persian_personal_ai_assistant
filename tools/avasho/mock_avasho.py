#!/usr/bin/env python3
"""Local stand-in for the Avasho service (for tests; same 3-step flow, real WAV audio)."""
import json, math, struct, sys, threading, wave, io
from http.server import BaseHTTPRequestHandler, HTTPServer

JOBS = {}

def tone_wav(seconds=0.6, rate=22050):
    buf = io.BytesIO()
    with wave.open(buf, "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(rate)
        w.writeframes(b"".join(struct.pack("<h", int(9000 * math.sin(2 * math.pi * 220 * i / rate))) for i in range(int(rate * seconds))))
    return buf.getvalue()

class H(BaseHTTPRequestHandler):
    def log_message(self, *a): pass
    def _send(self, code, body, ctype="application/json"):
        self.send_response(code); self.send_header("Content-Type", ctype); self.send_header("Content-Length", str(len(body))); self.end_headers(); self.wfile.write(body)
    def do_POST(self):
        if self.headers.get("gateway-token") != "TEST": return self._send(401, b'{"error":"bad token"}')
        body = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        jid = str(len(JOBS) + 1); JOBS[jid] = body
        long_ = "avasho-large" in self.path
        data = {"status": "pending" if long_ else "success", "message": "ok", "data": {"id": jid, "estimationTime": 0.1,
                "aiResponse": {"result": {} if long_ else {"filename": f"f{jid}.wav"}}}}
        self._send(200, json.dumps({"data": data, "meta": {"status": "fail"}}).encode())
    def do_GET(self):
        if self.headers.get("gateway-token") != "TEST": return self._send(401, b"{}")
        if "/track/" in self.path:
            jid = self.path.rsplit("/", 1)[1]
            return self._send(200, json.dumps({"data": {"status": "success", "data": {"id": jid, "aiResponse": {"result": {"filename": f"f{jid}.wav"}}}}}).encode())
        if "/download/" in self.path:
            return self._send(200, tone_wav(), "audio/wav")
        self._send(404, b"{}")

if __name__ == "__main__":
    HTTPServer(("127.0.0.1", int(sys.argv[1]) if len(sys.argv) > 1 else 9911), H).serve_forever()

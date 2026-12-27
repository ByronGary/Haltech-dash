#!/usr/bin/env python3
"""Shows the emulator's screen in a browser and passes clicks through as taps.

Start the emulator first (tools/emulator/run.sh), then run this and open
http://localhost:8765. Stdlib only. Bench tool: it listens on localhost only.
"""
import http.server
import os
import subprocess
import sys
import urllib.parse

PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 8765
ADB = ["docker", "exec", "z32emu", os.path.expanduser("~/Android/Sdk/platform-tools/adb")]

PAGE = b"""<!doctype html>
<title>Z32 Dash (emulator)</title>
<style>
  body { margin: 0; background: #111; color: #b8c0cc; font: 14px sans-serif; text-align: center; }
  img { max-width: 100vw; max-height: calc(100vh - 30px); cursor: pointer; display: block; margin: 0 auto; }
  p { margin: 6px; }
</style>
<img id="s" alt="waiting for the emulator">
<p>Click the screen to tap. Click the status text at the bottom right to switch car / demo / replay.</p>
<script>
  const img = document.getElementById('s');
  function next() {
    const n = new Image();
    n.onload = () => { img.src = n.src; setTimeout(next, 50); };
    n.onerror = () => setTimeout(next, 1000);
    n.src = '/screen.png?t=' + Date.now();
  }
  next();
  img.addEventListener('click', e => {
    const r = img.getBoundingClientRect();
    const x = Math.round((e.clientX - r.left) * img.naturalWidth / r.width);
    const y = Math.round((e.clientY - r.top) * img.naturalHeight / r.height);
    fetch('/tap?x=' + x + '&y=' + y);
  });
</script>
"""


class Handler(http.server.BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def reply(self, code, kind, body):
        self.send_response(code)
        self.send_header("Content-Type", kind)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        url = urllib.parse.urlparse(self.path)
        if url.path == "/":
            self.reply(200, "text/html", PAGE)
        elif url.path == "/screen.png":
            shot = subprocess.run(ADB + ["exec-out", "screencap", "-p"], capture_output=True)
            if shot.returncode == 0 and shot.stdout.startswith(b"\x89PNG"):
                self.reply(200, "image/png", shot.stdout)
            else:
                self.reply(503, "text/plain", b"emulator not ready")
        elif url.path == "/tap":
            q = urllib.parse.parse_qs(url.query)
            try:
                x, y = int(q["x"][0]), int(q["y"][0])
            except (KeyError, ValueError):
                self.reply(400, "text/plain", b"bad tap")
                return
            subprocess.run(ADB + ["shell", "input", "tap", str(x), str(y)], capture_output=True)
            self.reply(200, "text/plain", b"ok")
        else:
            self.reply(404, "text/plain", b"not found")


if __name__ == "__main__":
    print("http://localhost:%d" % PORT)
    http.server.ThreadingHTTPServer(("127.0.0.1", PORT), Handler).serve_forever()

"""Emülatör testi için sahte servis: Apps Script yanıtlarını taklit eder."""
import json, os, sys
from http.server import BaseHTTPRequestHandler, HTTPServer
from urllib.parse import urlparse, parse_qs

MOCK = os.path.join(os.path.dirname(os.path.abspath(__file__)), "mock")

class H(BaseHTTPRequestHandler):
    def do_GET(self):
        q = parse_qs(urlparse(self.path).query)
        action = q.get("action", [""])[0]
        if action == "months":
            name = "months.json"
        elif action == "month":
            name = "month-aralik.json"
        else:
            name = None
        body = open(os.path.join(MOCK, name), "rb").read() if name else b'{"ok":false,"error":"bad"}'
        self.send_response(200)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

HTTPServer(("0.0.0.0", int(sys.argv[1]) if len(sys.argv) > 1 else 8080), H).serve_forever()

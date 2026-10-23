"""Servidor Xtream de pruebas para desarrollar sin una cuenta real.

Uso: python3 tools/fake_xtream_server.py [puerto=8780] [canales=400]

Cuenta ficticia demo / demo-pass. Sirve player_api.php (login, categorías y canales en directo), xmltv.php (una guía
generada al arrancar, de -24 h a +60 h) y /live/<usuario>/<contraseña>/<id>.<ext>, que redirige a streams HLS públicos
de prueba (los tres primeros canales devuelven 404 para probar el error de reproducción). Desde el emulador, el PC es
10.0.2.2. No es una réplica de ningún servicio real ni incluye contenido.
"""
import gzip, json, sys, time
from datetime import datetime, timezone, timedelta
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs

N = int(sys.argv[2]) if len(sys.argv) > 2 else 400
PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 8780
USER, PASS = "demo", "demo-pass"
STREAMS = [
    "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
    "https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8",
]
CATS = [("1", "Nacionales"), ("2", "Deportes"), ("3", "Cine"), ("4", "Infantil")]

def streams():
    out = []
    for i in range(1, N + 1):
        out.append({"num": i, "name": f"Canal Xtream {i:04d}" + (" HD" if i % 3 == 0 else ""), "stream_type": "live",
                    "stream_id": i, "stream_icon": "", "epg_channel_id": f"x{i}.test" if i % 10 else "",
                    "added": "1700000000", "category_id": CATS[i % 4][0], "tv_archive": 0})
    return out

def xmltv():
    now = datetime.now(timezone.utc).replace(minute=0, second=0, microsecond=0)
    parts = ['<?xml version="1.0" encoding="UTF-8"?>\n<!DOCTYPE tv SYSTEM "xmltv.dtd">\n<tv generator-info-name="test">\n']
    for i in range(1, N + 1):
        parts.append(f'<channel id="x{i}.test"><display-name>Canal Xtream {i:04d}</display-name></channel>\n')
    # canales de la guía que ninguna lista tiene
    for i in range(N + 1, N + 200):
        parts.append(f'<channel id="x{i}.test"><display-name>Otro {i}</display-name></channel>\n')
    fmt = lambda d: d.strftime("%Y%m%d%H%M%S +0000")
    for i in range(1, N + 200):
        t = now - timedelta(hours=24)
        k = 0
        while t < now + timedelta(hours=60):
            length = 30 if (i + k) % 3 == 0 else 60 if (i + k) % 3 == 1 else 90
            end = t + timedelta(minutes=length)
            parts.append(f'<programme start="{fmt(t)}" stop="{fmt(end)}" channel="x{i}.test"><title lang="es">Programa {i}-{k}</title>'
                         f'<desc lang="es">Descripción de prueba del programa {k} del canal {i}.</desc><category lang="es">Prueba</category></programme>\n')
            t = end; k += 1
    parts.append("</tv>\n")
    return "".join(parts).encode()

CATS_JSON = json.dumps([{"category_id": c, "category_name": n, "parent_id": 0} for c, n in CATS]).encode()
STREAMS_JSON = json.dumps(streams()).encode()
XML = gzip.compress(xmltv())
print(f"listo: {N} canales, guía {len(XML)//1024} KB gz", flush=True)

class H(BaseHTTPRequestHandler):
    def log_message(self, *a): pass
    def send(self, code, body, ctype="application/json", extra=None):
        self.send_response(code); self.send_header("Content-Type", ctype); self.send_header("Content-Length", str(len(body)))
        for k, v in (extra or {}).items(): self.send_header(k, v)
        self.end_headers(); self.wfile.write(body)
    def do_GET(self):
        u = urlparse(self.path); q = {k: v[0] for k, v in parse_qs(u.query).items()}
        if u.path == "/player_api.php":
            if q.get("username") != USER or q.get("password") != PASS:
                return self.send(200, b'{"user_info":{"auth":0}}')
            a = q.get("action")
            if a is None:
                exp = int((datetime.now(timezone.utc) + timedelta(days=200)).timestamp())
                return self.send(200, json.dumps({"user_info": {"username": USER, "auth": 1, "status": "Active", "exp_date": str(exp),
                    "is_trial": "0", "active_cons": "0", "max_connections": "2", "allowed_output_formats": ["m3u8", "ts"]},
                    "server_info": {"url": "10.0.2.2", "port": str(PORT)}}).encode())
            if a == "get_live_categories": return self.send(200, CATS_JSON)
            if a == "get_live_streams": return self.send(200, STREAMS_JSON)
            return self.send(200, b"[]")
        if u.path == "/xmltv.php":
            if q.get("username") != USER or q.get("password") != PASS: return self.send(403, b"")
            return self.send(200, XML, "application/gzip")
        if u.path.startswith("/live/"):
            _, _, user, pw, name = u.path.split("/", 4)
            if user != USER or pw != PASS: return self.send(403, b"")
            sid = int(name.split(".")[0])
            if sid <= 3: return self.send(404, b"")
            return self.send(302, b"", extra={"Location": STREAMS[sid % 2] + f"?c={sid}"})
        self.send(404, b"")

ThreadingHTTPServer(("0.0.0.0", PORT), H).serve_forever()

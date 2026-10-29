"""Servidor Xtream de pruebas para desarrollar sin una cuenta real.

Uso: python3 tools/fake_xtream_server.py [puerto=8780] [canales=400]

Cuenta ficticia demo / demo-pass. Sirve player_api.php (login, categorías y canales en directo), xmltv.php (una guía
generada al arrancar, de -24 h a +60 h) y /live/<usuario>/<contraseña>/<id>.<ext>, que redirige a streams HLS públicos
de prueba (los pares tienen archivo de catch-up: /timeshift/ imprime lo que se le pide y redirige a un MP4; los tres primeros canales devuelven 404 para probar el error de reproducción). También sirve un catálogo de
películas y series de prueba (get_vod_*, get_series*) con /movie/ y /series/ redirigiendo a vídeos MP4 públicos. Desde el emulador, el PC es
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
VOD_CATS = [("10", "Acción"), ("11", "Drama"), ("12", "Comedia")]
SERIES_CATS = [("20", "Series de prueba"), ("21", "Documentales")]
MOVIE_FILE = "https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/720/Big_Buck_Bunny_720_10s_5MB.mp4"
EPISODE_FILE = "https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/360/Big_Buck_Bunny_360_10s_1MB.mp4"
MOVIES = 120
SERIES = 20
SEASONS, EPISODES = 3, 6

def streams():
    out = []
    for i in range(1, N + 1):
        out.append({"num": i, "name": f"Canal Xtream {i:04d}" + (" HD" if i % 3 == 0 else ""), "stream_type": "live",
                    "stream_id": i, "stream_icon": "", "epg_channel_id": f"x{i}.test" if i % 10 else "",
                    "added": "1700000000", "category_id": CATS[i % 4][0], "tv_archive": 1 if i % 2 == 0 else 0, "tv_archive_duration": 1 if i % 2 == 0 else 0})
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

def vod_streams():
    return [{"num": i, "name": f"Película de prueba {i:03d}", "stream_type": "movie", "stream_id": 5000 + i, "stream_icon": "",
             "rating": f"{5 + i % 5}.{i % 10}", "added": "1700000000", "category_id": VOD_CATS[i % 3][0],
             "container_extension": "mp4"} for i in range(1, MOVIES + 1)]

def series_list():
    return [{"num": i, "name": f"Serie de prueba {i:02d}", "series_id": 9000 + i, "cover": "", "plot": f"Trama de la serie {i}.",
             "cast": "Actriz Uno, Actor Dos", "genre": "Comedia", "releaseDate": "2020-01-01", "rating": "8",
             "category_id": SERIES_CATS[i % 2][0]} for i in range(1, SERIES + 1)]

def series_info(sid):
    episodes = {}
    for season in range(1, SEASONS + 1):
        episodes[str(season)] = [{"id": str(sid * 100 + season * 10 + e), "episode_num": e, "title": f"Episodio {e}",
                                  "container_extension": "mp4", "season": season,
                                  "info": {"plot": f"Resumen del episodio {e} de la temporada {season}.", "duration": "00:00:10"}}
                                 for e in range(1, EPISODES + 1)]
    return {"seasons": [], "info": {"name": f"Serie de prueba {sid - 9000:02d}", "cover": "", "plot": f"Trama de la serie {sid - 9000}.",
            "cast": "Actriz Uno, Actor Dos", "genre": "Comedia", "releaseDate": "2020-01-01", "rating": "8"}, "episodes": episodes}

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
                    "server_info": {"url": "10.0.2.2", "port": str(PORT), "timezone": "Europe/Madrid"}}).encode())
            if a == "get_live_categories": return self.send(200, CATS_JSON)
            if a == "get_live_streams": return self.send(200, STREAMS_JSON)
            if a == "get_vod_categories":
                return self.send(200, json.dumps([{"category_id": c, "category_name": n, "parent_id": 0} for c, n in VOD_CATS]).encode())
            if a == "get_series_categories":
                return self.send(200, json.dumps([{"category_id": c, "category_name": n, "parent_id": 0} for c, n in SERIES_CATS]).encode())
            if a == "get_vod_streams":
                items = [m for m in vod_streams() if "category_id" not in q or m["category_id"] == q["category_id"]]
                return self.send(200, json.dumps(items).encode())
            if a == "get_series":
                items = [x for x in series_list() if "category_id" not in q or x["category_id"] == q["category_id"]]
                return self.send(200, json.dumps(items).encode())
            if a == "get_vod_info":
                vid = int(q.get("vod_id", "5001"))
                return self.send(200, json.dumps({"info": {"movie_image": "", "plot": f"Sinopsis de prueba de la película {vid}.",
                    "cast": "Actor Uno, Actriz Dos", "director": "Directora de prueba", "genre": "Drama",
                    "releasedate": "2019-05-01", "duration": "00:00:10", "rating": "7.5"},
                    "movie_data": {"stream_id": vid, "name": f"Película de prueba {vid - 5000:03d}", "container_extension": "mp4"}}).encode())
            if a == "get_series_info":
                return self.send(200, json.dumps(series_info(int(q.get("series_id", "9001")))).encode())
            return self.send(200, b"[]")
        if u.path == "/xmltv.php":
            if q.get("username") != USER or q.get("password") != PASS: return self.send(403, b"")
            return self.send(200, XML, "application/gzip")
        if u.path.startswith("/timeshift/"):
            # /timeshift/<usuario>/<contraseña>/<minutos>/<AAAA-MM-DD:HH-MM>/<id>.ts (catch-up de Xtream)
            print("timeshift", u.path.split("/", 3)[-1].split("/", 1)[-1], flush=True)
            return self.send(302, b"", extra={"Location": MOVIE_FILE})
        if u.path.startswith("/movie/") or u.path.startswith("/series/"):
            kind, user, pw, name = u.path.strip("/").split("/", 3)
            if user != USER or pw != PASS: return self.send(403, b"")
            return self.send(302, b"", extra={"Location": MOVIE_FILE if kind == "movie" else EPISODE_FILE})
        if u.path.startswith("/live/"):
            _, _, user, pw, name = u.path.split("/", 4)
            if user != USER or pw != PASS: return self.send(403, b"")
            sid = int(name.split(".")[0])
            if sid <= 3: return self.send(404, b"")
            return self.send(302, b"", extra={"Location": STREAMS[sid % 2] + f"?c={sid}"})
        self.send(404, b"")

ThreadingHTTPServer(("0.0.0.0", PORT), H).serve_forever()

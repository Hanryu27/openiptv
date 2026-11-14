# Especificación de formatos

## 1. M3U / M3U8 extendido (fase 1)

### Ejemplo

```
#EXTM3U url-tvg="https://example.com/epg.xml.gz" tvg-shift="0"
#EXTINF:-1 tvg-id="la1.es" tvg-name="La 1" tvg-logo="https://example.com/la1.png" tvg-chno="1" group-title="Nacionales",La 1 HD
#EXTVLCOPT:http-user-agent=Mozilla/5.0
#EXTVLCOPT:http-referrer=https://example.com/
https://example.com/live/la1/index.m3u8
#EXTINF:-1 tvg-id="" group-title="Radio",Radio Ejemplo
#EXTGRP:Radio
http://example.com:8000/stream.mp3
```

### Reglas del parser

- Codificación UTF-8; quitar BOM si existe. Aceptar finales de línea `\n` y `\r\n`. Ignorar líneas vacías.
- La cabecera `#EXTM3U` es opcional en la práctica: si falta, intentar parsear igualmente.
- Atributos de cabecera: `url-tvg` o `x-tvg-url` (puede contener varias URLs separadas por comas), `tvg-shift`.
- `#EXTINF:<duración> <atributos>,<nombre visible>`:
    - La duración (`-1` o `0`) se ignora.
    - Atributos `clave="valor"`. Tolerar comillas simples, valores sin comillas y comas dentro de valores entrecomillados.
    - El nombre visible es todo lo que hay tras la **última coma que está fuera de comillas**.
    - Atributos conocidos: `tvg-id`, `tvg-name`, `tvg-logo`, `tvg-chno`, `tvg-shift`, `group-title`, `catchup`, `catchup-days`, `catchup-source`, `user-agent`, `http-user-agent`, `http-referrer`. Los desconocidos se ignoran sin error.
- `#EXTGRP:<grupo>` asigna grupo si no hay `group-title`.
- `#EXTVLCOPT:http-user-agent=` y `#EXTVLCOPT:http-referrer=` se aplican al siguiente stream.
- `#KODIPROP:` y otras directivas desconocidas se ignoran.
- La primera línea no comentario tras un `#EXTINF` es la URL del stream. Una URL sin `#EXTINF` previo crea un canal con la URL como nombre.
- Un `#EXTINF` sin URL detrás se descarta.
- El parser trabaja en streaming (línea a línea sobre un `Source`/`BufferedReader`), sin cargar el fichero entero, y emite canales como `Sequence` o `Flow`.
- Distinguir lista de canales y playlist HLS: si el contenido tiene `#EXT-X-` (p. ej. `#EXT-X-STREAM-INF`, `#EXT-X-TARGETDURATION`), no es una lista de canales sino un stream; tratarla como un único canal.

### Tests mínimos (fixtures en `core/parser/src/test/resources/m3u/`)

1. Lista básica con 3 canales y grupos.
2. Comas y comillas dentro de atributos y del nombre.
3. CRLF + BOM.
4. `#EXTGRP` y `#EXTVLCOPT`.
5. Entradas rotas mezcladas con válidas (se saltan las rotas).
6. Sin cabecera `#EXTM3U`.
7. Playlist HLS maestra (debe detectarse como stream).
8. Lista sintética de 50.000 entradas (generada en el test) para medir rendimiento.

## 2. Xtream Codes API (fase 3)

Base: `{server}` = `http(s)://host:puerto` introducido por el usuario. Credenciales: `username`, `password`.

| Uso | Petición |
| --- | --- |
| Login e información de cuenta | `GET {server}/player_api.php?username=U&password=P` → `user_info` (estado, `exp_date`, `max_connections`, `allowed_output_formats`) y `server_info` |
| Categorías en directo | `&action=get_live_categories` |
| Canales en directo | `&action=get_live_streams` (opcional `&category_id=`) |
| Categorías / lista VOD | `&action=get_vod_categories`, `&action=get_vod_streams` |
| Ficha de película | `&action=get_vod_info&vod_id=` |
| Series | `&action=get_series_categories`, `&action=get_series`, `&action=get_series_info&series_id=` |
| EPG corta | `&action=get_short_epg&stream_id=&limit=` (título y descripción en Base64) |
| EPG completa | `GET {server}/xmltv.php?username=U&password=P` (XMLTV) |
| Lista M3U equivalente | `GET {server}/get.php?username=U&password=P&type=m3u_plus&output=ts` |

URLs de reproducción:

- Directo: `{server}/live/U/P/{stream_id}.{ts|m3u8}`
- Película: `{server}/movie/U/P/{stream_id}.{container_extension}`
- Episodio: `{server}/series/U/P/{episode_id}.{container_extension}`
- Catch-up: `{server}/timeshift/U/P/{duración_min}/{YYYY-MM-DD:HH-MM}/{stream_id}.ts`

Notas:

- La API no está documentada oficialmente y varía entre servidores. Los campos numéricos llegan a veces como string y a veces como número, y pueden ser `null`: usar deserializadores tolerantes (`isLenient`, `coerceInputValues`, `ignoreUnknownKeys`).
- Nunca registrar URLs completas en logs: contienen usuario y contraseña.

## 3. EPG XMLTV (fase 3)

```xml
<tv>
  <channel id="la1.es">
    <display-name>La 1</display-name>
    <icon src="https://example.com/la1.png"/>
  </channel>
  <programme start="20261022150000 +0200" stop="20261022160000 +0200" channel="la1.es">
    <title lang="es">Telediario</title>
    <desc lang="es">Informativo.</desc>
    <category lang="es">Noticias</category>
  </programme>
</tv>
```

- Parsear con `XmlPullParser` (streaming). En `:core:parser` (JVM) usar una implementación de pull parser que funcione en JVM y en Android, por ejemplo `kxml2` o la API StAX en tests, detrás de una interfaz.
- Ficheros `.gz`: detectar por extensión o por los bytes mágicos `1F 8B` y envolver en `GZIPInputStream`.
- Fechas `yyyyMMddHHmmss Z`; si falta la zona, asumir UTC y aplicar `tvg-shift`. Guardar en UTC.
- Emparejamiento canal M3U ↔ EPG: `tvg-id` == `channel@id` (exacto, luego sin distinguir mayúsculas); si no hay, `tvg-name` o nombre visible normalizado contra `display-name`.
- Descartar programas fuera de la ventana [-1 día, +7 días].

## 4. Streams soportados

| Tipo | Fase | Soporte |
| --- | --- | --- |
| HLS | F1 | `media3-exoplayer-hls` |
| MPEG-TS por HTTP | F1 | Media3 nativo (`TsExtractor`) |
| MP3 / AAC (Icecast, Shoutcast) | F1 | Media3 nativo; metadatos ICY con `IcyHeaders` |
| DASH | F4a | `media3-exoplayer-dash` |
| RTSP | F4a | `media3-exoplayer-rtsp` (prueba UDP y pasa a TCP si el servidor no lo admite) |
| RTMP | F4a | `media3-datasource-rtmp`, con su cliente nativo compilado en `:rtmp-client` (D48) |
| UDP/RTP multicast | Sin fase | Fuera de alcance salvo petición expresa |

## 5. Copia de seguridad (F4a)

Fichero JSON con `app` (`openiptv`), `version` (1), `exportedAt`, `sources`, `favorites` y `settings`. Los favoritos y la fuente activa se refieren a las fuentes por su posición en `sources`. Cada fuente lleva tipo, nombre, dirección, User-Agent, Referer, intervalo, usuario, formato Xtream, URL de guía y grupos ocultos; **no** lleva contraseñas. Los campos desconocidos y los tipos de fuente desconocidos se ignoran; una `version` mayor que la que conoce la app se rechaza.

## 6. Catch-up (F4c)

Atributos M3U (en cada `#EXTINF`, o como valor por defecto en `#EXTM3U`): `catchup` (tipo), `catchup-days` (días de archivo) y `catchup-source` (plantilla).

| Tipo | URL del programa |
| --- | --- |
| `default` | La plantilla `catchup-source` completa. |
| `append` | URL del canal + la plantilla. |
| `shift` | URL del canal + `?utc={inicio}&lutc={ahora}` (`&` si ya hay `?`). |
| `flussonic`, `fs` | HLS: `…/index-{inicio}-{duración}.m3u8`; MPEG-TS: `…/archive-{inicio}-{duración}.ts`. |
| `xc` | `http://h/live/U/P/ID.ext` → `http://h/timeshift/U/P/{minutos}/{AAAA-MM-DD:HH-MM}/ID.ts` (UTC). |
| `xtream` | Cuentas importadas: `{server}/timeshift/U/P/{minutos}/{AAAA-MM-DD:HH-MM}/{stream_id}.ts`, hora en la zona del servidor. |

Plantillas: `{utc}` o `${start}` (inicio, segundos Unix), `{utcend}` o `${end}`, `{lutc}`, `${now}` o `${timestamp}` (ahora), `{duration}` o `${duration}` (segundos), `{duration:60}` (minutos), `${offset}` (ahora − inicio) y `{Y}{m}{d}{H}{M}{S}` (el inicio en UTC).

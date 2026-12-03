# Requisitos de OpenIPTV

Cada requisito tiene un ID, la fase en la que se implementa (F0 a F5, ver `plan-fases.md`) y un criterio de aceptación comprobable.

## 1. Fuentes y listas

| ID | Fase | Requisito | Criterio de aceptación |
| --- | --- | --- | --- |
| REQ-SRC-01 | F1 | Añadir una lista M3U por URL (http/https) con un nombre. | Se introduce URL y nombre, se descarga, se parsea y aparecen sus canales agrupados. |
| REQ-SRC-02 | F1 | Añadir una lista M3U desde un fichero local. | Selector del sistema (`ACTION_OPEN_DOCUMENT`); se guarda el permiso persistente (`takePersistableUriPermission`) para poder refrescarla tras reiniciar. |
| REQ-SRC-03 | F1 | Varias fuentes a la vez. | Se pueden tener al menos 5 fuentes; la UI permite filtrar por fuente o ver todas. |
| REQ-SRC-04 | F1 | Editar, refrescar y borrar una fuente. | Borrar elimina sus canales, EPG y favoritos asociados. |
| REQ-SRC-05 | F1 | User-Agent y Referer configurables por fuente. | Se aplican a la descarga de la lista y a todas las peticiones de sus streams. |
| REQ-SRC-06 | F1 | Refresco automático periódico. | Intervalo por fuente (desactivado, 6 h, 12 h, 24 h) con WorkManager, solo con red. |
| REQ-SRC-07 | F3 | Añadir una cuenta Xtream Codes (servidor, usuario, contraseña). | Se valida con `player_api.php`; se muestran estado de la cuenta y fecha de caducidad. |
| REQ-SRC-08 | F1 | Errores de lista comprensibles. | URL inaccesible, HTTP 4xx/5xx, fichero vacío o no-M3U muestran un mensaje claro, sin cerrar la app. |

## 2. Navegación de canales

| ID | Fase | Requisito | Criterio de aceptación |
| --- | --- | --- | --- |
| REQ-CH-01 | F1 | Lista de canales por grupo (`group-title`). | Grupos en el orden de la lista; canales sin grupo en "Sin grupo". |
| REQ-CH-02 | F1 | Logo, nombre y número de canal. | Logos con caché (Coil); placeholder con iniciales si no hay logo o falla. |
| REQ-CH-03 | F1 | Búsqueda por nombre. | Insensible a mayúsculas y tildes; resultados en < 300 ms con 20.000 canales. |
| REQ-CH-04 | F1 | Favoritos. | Marcar/desmarcar desde la lista y desde el reproductor; reordenables; sobreviven a un refresco de la lista (emparejados por `tvg-id` + nombre o, si falta el `tvg-id`, por nombre + URL; así cada variante de calidad, p. ej. FHD/HD/SD, tiene su propio favorito). |
| REQ-CH-05 | F1 | Recientes. | Últimos 20 canales reproducidos. |
| REQ-CH-06 | F1 | Ocultar grupos. | El usuario puede ocultar grupos que no le interesan. |

## 3. Reproducción

| ID | Fase | Requisito | Criterio de aceptación |
| --- | --- | --- | --- |
| REQ-PLAY-01 | F1 | Reproducir HLS (`.m3u8`) y MPEG-TS por HTTP. | Canales de prueba de ambos tipos se reproducen en móvil y Chromecast. |
| REQ-PLAY-02 | F1 | Reproducción a pantalla completa con controles. | Play/pausa, canal anterior/siguiente, selección de pista de audio y subtítulos si existen. |
| REQ-PLAY-03 | F1 | Reproducción en segundo plano y controles del sistema. | Notificación multimedia y controles en pantalla de bloqueo vía `MediaSession`. |
| REQ-PLAY-04 | F1 | Picture-in-Picture en móvil. | Al salir de la app durante un vídeo, pasa a PiP. |
| REQ-PLAY-05 | F1 (FFmpeg: F4d) | Audio AC3/E-AC3/MP2. | Se usa el decodificador del dispositivo; si no lo hay, la extensión FFmpeg de Media3 (opcional al compilar, ver `docs/ffmpeg.md`). |
| REQ-PLAY-06 | F1 | Reconexión automática. | Si el stream se corta, reintenta hasta 3 veces con espera creciente antes de mostrar error. |
| REQ-PLAY-07 | F1 | Errores de reproducción claros. | Mensaje distinto para: red, 403/404, canal que no envía vídeo, formato no soportado. |
| REQ-PLAY-08 | F1 | Modo solo audio. | Opción en el reproductor que desactiva la pista de vídeo y mantiene el sonido con la pantalla apagada. Aviso: el vídeo se sigue descargando. |
| REQ-PLAY-09 | F4c | Catch-up / timeshift. | Para canales con `catchup` (M3U) o `tv_archive` (Xtream), reproducir programas pasados desde la EPG. Alcance: lo que guarda la guía (hasta 1 día atrás, REQ-EPG-03) y, como mucho, los días de archivo del canal. |

## 4. Android TV

| ID | Fase | Requisito | Criterio de aceptación |
| --- | --- | --- | --- |
| REQ-TV-01 | F2 | La app aparece en el lanzador de Google TV. | `LEANBACK_LAUNCHER`, banner 320×180, `touchscreen` y `leanback` con `required="false"`. |
| REQ-TV-02 | F2 | Toda la app usable con mando. | Foco visible en todos los elementos; ninguna pantalla requiere tocar. |
| REQ-TV-03 | F2 | Zapping. | En el reproductor, arriba/abajo cambia de canal dentro del grupo actual; OK muestra la lista de canales superpuesta; Atrás la oculta o sale. |
| REQ-TV-04 | F2 | Banner de información. | Al cambiar de canal, se muestra nombre, número, logo y programa actual (si hay EPG) durante 4 s. |
| REQ-TV-05 | F2 | Introducir URLs en la TV. | Campo de texto usable con el teclado en pantalla; además, opción de añadir la fuente desde el móvil sería deseable (no obligatorio). |
| REQ-TV-06 | F2 | Rendimiento en Chromecast con Google TV 4K. | Lista de 20.000 canales navegable sin tirones; cambio de canal HLS en < 2 s con buena red. |

## 5. EPG (guía de programación)

| ID | Fase | Requisito | Criterio de aceptación |
| --- | --- | --- | --- |
| REQ-EPG-01 | F3 | Importar XMLTV (`.xml` y `.xml.gz`) desde URL. | URL tomada de `url-tvg`/`x-tvg-url` de la lista o introducida a mano. |
| REQ-EPG-02 | F3 | Importación sin agotar memoria. | Parseo en streaming; un fichero de 200 MB se importa en el Chromecast sin `OutOfMemoryError`. |
| REQ-EPG-03 | F3 | Ventana de datos limitada. | Se guardan desde hace 1 día hasta +7 días; lo demás se descarta. |
| REQ-EPG-04 | F3 | Emparejar canales. | Por `tvg-id` = `channel id`; si falta, por nombre normalizado; respetar `tvg-shift`. |
| REQ-EPG-05 | F3 | "Ahora / A continuación" en la lista de canales. | Título y barra de progreso del programa actual. |
| REQ-EPG-06 | F3 | Rejilla de guía en TV (y en móvil). | Canales en filas, tiempo en columnas, navegable con mando; en el móvil, con desplazamiento táctil. |
| REQ-EPG-07 | F3 | EPG de Xtream. | Para fuentes Xtream, usar `xmltv.php` (la misma importación en streaming que las listas M3U; `get_short_epg` no se usa). |

## 6. Xtream Codes

| ID | Fase | Requisito | Criterio de aceptación |
| --- | --- | --- | --- |
| REQ-XT-01 | F3 | Canales en directo y categorías. | `get_live_categories` + `get_live_streams`. |
| REQ-XT-02 | F4b | Películas (VOD). | Categorías, ficha con póster y sinopsis, reproducción. |
| REQ-XT-03 | F4b | Series. | Temporadas y episodios con `get_series_info`. |
| REQ-XT-04 | F3 | Formato de salida. | Usar `m3u8` o `ts` según `allowed_output_formats`; opción por cuenta en el editor (por defecto `m3u8`); si el servidor no permite la elegida, se usa la otra. |

## 7. Android Auto (modo radio)

| ID | Fase | Requisito | Criterio de aceptación |
| --- | --- | --- | --- |
| REQ-AUTO-01 | F5 | La app aparece en Android Auto como app multimedia. | `automotive_app_desc.xml` con `<uses name="media"/>`; probado en el Desktop Head Unit y en un coche con "fuentes desconocidas" activado. |
| REQ-AUTO-02 | F5 | Árbol de navegación. | Raíz con pestañas: Favoritos, Recientes, Grupos; listas de canales con logo. Respeta los límites de Android Auto. |
| REQ-AUTO-03 | F5 | Reproducción solo audio. | En Auto nunca se renderiza vídeo; metadatos: nombre del canal y programa actual (EPG). |
| REQ-AUTO-04 | F5 | Búsqueda por voz. | "Pon <canal> en OpenIPTV" reproduce el canal más parecido. |
| REQ-AUTO-05 | F5 | Aviso de consumo de datos. | Primera vez que se usa en datos móviles, aviso de que se descarga también el vídeo. |
| REQ-AUTO-06 | F5 | Sin configuración en el coche. | Todo se configura en el móvil; en el coche solo se navega y reproduce. |

## 8. No funcionales

| ID | Requisito | Criterio de aceptación |
| --- | --- | --- |
| REQ-NF-01 | Sin dependencias no libres ni telemetría. | El build no incluye GMS, Firebase ni SDKs de analítica; compatible con F-Droid. |
| REQ-NF-02 | Parseo M3U rápido y tolerante. | Lista de 50.000 entradas en < 5 s en el Chromecast; líneas inválidas se saltan sin abortar. |
| REQ-NF-03 | Arranque. | Arranque en frío < 2 s en el Chromecast con datos ya cargados. |
| REQ-NF-04 | Privacidad. | Credenciales cifradas; nunca en logs ni en informes de error. |
| REQ-NF-05 | Idiomas. | Español e inglés. |
| REQ-NF-06 | Copias de seguridad (F4a). | Exportar/importar fuentes, favoritos y ajustes a un fichero JSON; sin las contraseñas de Xtream, que se vuelven a escribir al importar. |
| REQ-NF-07 | Calidad. | CI en GitHub Actions: compilación, tests y lint en cada PR. |

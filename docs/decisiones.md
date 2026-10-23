# Decisiones

Tomadas con Alejandro el 22 de octubre de 2026. Si algo de aquí parece equivocado durante el desarrollo, pregunta antes de cambiarlo.

| # | Decisión | Motivo |
| --- | --- | --- |
| D1 | App nativa en Kotlin, una sola APK para móvil y Android TV. | Compartir lógica y reproductor; publicación más simple. |
| D2 | Compose + Compose for TV; Media3 ExoPlayer con `MediaLibraryService`. | Librerías oficiales; el mismo servicio sirve a Android Auto. |
| D3 | Sin Google Play; distribución por sideload y quizá F-Droid. Sin GMS ni Firebase. | Uso personal; F-Droid exige software libre. |
| D4 | Formatos de inicio: M3U por URL y por fichero local, HLS, MPEG-TS. Después Xtream Codes y XMLTV. | Es lo que usa Alejandro hoy. |
| D5 | Portales Stalker/MAC fuera de alcance. | API no documentada y asociada a piratería. |
| D6 | Modo radio = sonido de los canales de vídeo, con aviso de que se descarga también el vídeo. | Petición explícita; en MPEG-TS no se puede bajar solo el audio. |
| D7 | Dispositivo de TV de referencia: Chromecast con Google TV 4K. | Es el que tiene Alejandro. |
| D8 | Prioridad: TV antes que Android Auto; Auto en la última fase. | Petición explícita. |
| D9 | Nombre provisional: OpenIPTV. | Se puede cambiar el nombre visible más adelante. |
| D10 | Repositorio privado en la cuenta de GitHub `hanryu27`; se hará público si el proyecto convence. | Petición explícita. |
| D11 | LibVLC no se incluye de entrada; solo si ExoPlayer no abre streams relevantes. | Peso (~20-30 MB por arquitectura) y licencia LGPL. |
| D12 | API mínima 26 (Android 8). | Cubre más dispositivos con poco coste; Auto exige Android 9 en el móvil y se comprueba en tiempo de ejecución. |
| D13 | Paquete `io.github.hanryu27.openiptv` (definitivo). | Sin dominio propio; convención de proyectos libres en GitHub. |
| D14 | Se permite el tráfico HTTP sin cifrar (`usesCleartextTraffic`). | La mayoría de listas y streams IPTV usan `http://`; sin esto no funcionarían. Decidido con Alejandro al empezar F1. |
| D15 | La extensión FFmpeg de Media3 se aplaza a F4d; hasta entonces solo se usan los decodificadores del dispositivo. | No se publica en Maven y hay que compilarla; el Chromecast decodifica AC3 y E-AC3 por hardware, así que solo se hará si una prueba real demuestra que falta un códec. REQ-PLAY-05 queda parcial. |
| D16 | Navegación móvil con Navigation 3 (`androidx.navigation3`). | Librería de navegación actual de AndroidX para Compose; estado de pila propio y sencillo. |
| D17 | Tests de la capa de datos con Robolectric (Room real en memoria, WorkManager de pruebas). | Software libre y corre en CI sin emulador; los parsers siguen siendo JVM puros. |
| D18 | Se bloquean las redirecciones de https a http (las de http a https se siguen). | El tráfico http sin cifrar (D14) es necesario, pero una URL https con credenciales no debe degradarse por una redirección. |
| D19 | La clave estable de un canal (favoritos, recientes) es `tvg-id` + nombre, no solo `tvg-id`. | Las variantes FHD/HD/SD de un canal comparten `tvg-id` y marcar una marcaba las tres. Cambia REQ-CH-04; la migración de Room v1→v2 descarta favoritos y recientes antiguos y reimporta las listas. |
| D20 | En el reproductor de TV, arriba es el canal siguiente y abajo el anterior (como CH+ y CH-). | Convención de los mandos de televisión; se cambia con `UP_IS_NEXT` en `TvPlayerScreen`. |
| D21 | En TV, cada campo de texto es una fila que abre un diálogo con un único campo y el teclado en pantalla. | Con varios campos juntos el teclado saltaba solo y atrapaba el foco del D-pad. |
| D22 | La opción de añadir una fuente desde el móvil (REQ-TV-05, opcional) no se implementa; solo teclado en pantalla. | Cumple el requisito obligatorio sin añadir un servidor HTTP en la TV. |
| D23 | La contraseña de una cuenta Xtream va cifrada (AES-GCM, clave en el Android Keystore) fuera de Room. Los canales de Xtream guardan solo `xtream://live/<id>`; el servicio de reproducción construye la URL real. | REQ-NF-04: ni la base de datos, ni la UI, ni los logs ven nunca la contraseña ni una URL con ella. Si la contraseña se pierde (p. ej. el Keystore se invalida), la cuenta pide escribirla de nuevo. |
| D24 | El formato de emisión de Xtream (`m3u8` o `ts`) es una opción de cada cuenta, en su editor, y no un ajuste global. | Se ve y se cambia igual en móvil y TV (la TV no tiene pantalla de ajustes) y cada proveedor se comporta distinto. Por defecto `m3u8`; si el servidor no lo permite se usa el otro. Cambia lo que decía `arquitectura.md` (DataStore). |
| D25 | La guía solo guarda los canales de XMLTV que emparejan con un canal de la lista y los programas entre −1 y +7 días. La importación nueva sustituye a la anterior solo si termina bien. | Una guía puede traer miles de canales que el usuario no tiene; así la base de datos y la importación son mucho menores y un fallo a medias no deja al usuario sin guía. |
| D26 | El `tvg-shift` se aplica al consultar la guía, no al importarla. | Las variantes de un canal comparten canal de guía pero pueden tener desfases distintos. |
| D27 | La guía se importa en segundo plano (WorkManager, solo con red) al añadir o refrescar la fuente (también el refresco periódico) y con el botón «Actualizar guía». Si una lista declara varias `url-tvg`, se importan todas y una que falle no impide las demás. | Pedido por Alejandro al empezar F3. La descarga y el análisis de una guía grande no deben depender de la pantalla abierta. |
| D28 | El emparejado canal ↔ guía es por `tvg-id` exacto, luego sin distinguir mayúsculas y, si no hay, por nombre normalizado (sin tildes, signos ni etiquetas de calidad como HD o FHD). | REQ-EPG-04; las guías suelen nombrar el canal sin la etiqueta de calidad que sí lleva la lista. |
| D29 | La rejilla de guía también existe en el móvil. | Petición de Alejandro al empezar F3 (el plan solo la pedía en TV). |
| D30 | La copia de seguridad no incluye las contraseñas de las cuentas Xtream, pero sí las direcciones de las listas tal como están. Al exportar se avisa de ello y al importar hay que escribir de nuevo cada contraseña. | Un fichero que se comparte o se sube a la nube no debe llevar secretos de Xtream (REQ-NF-04). Las URLs M3U pueden llevar credenciales dentro, así que se avisa en lugar de ocultarlas. Opciones descartadas: cifrar con una clave (más código y más cosas que recordar) y exportar en claro. |
| D31 | La fase F4 se divide en F4a (streams y copia), F4b (películas y series), F4c (catch-up) y F4d (FFmpeg), cada una en su rama y PR, encadenadas. | La fase era demasiado grande para revisarla de una vez. |
| D32 | El catálogo de películas y series de Xtream no se guarda en Room: se pide al servidor al abrir cada categoría o ficha y se recuerda 10 minutos en memoria. | Los catálogos tienen decenas de miles de títulos y cambian a menudo; una importación completa sería pesada y quedaría desfasada. Contrapartida: sin conexión no se pueden explorar, y la búsqueda solo filtra la categoría abierta. |
| D33 | Las películas y los episodios se piden al servicio de reproducción con un `mediaId` `vod:<tipo>:<fuente>:<id>:<extensión>`, no con una URL. | Como con los canales (D23), la contraseña solo existe en el servicio. La extensión se valida (`[A-Za-z0-9]{1,5}`) antes de ir a la URL. |
| D34 | Al reproducir un episodio, la cola son todos los episodios de la serie. | Pasar al siguiente episodio, también de otra temporada, sin volver a la ficha. |
| D35 | El catch-up solo llega hasta donde llega la guía: un día atrás (REQ-EPG-03), aunque el canal declare más días de archivo. Un programa se puede ver desde el principio si ya empezó y su canal tiene un tipo de catch-up conocido. | Los programas pasados se eligen desde la EPG y la guía solo guarda un día hacia atrás. Ampliarlo cambiaría REQ-EPG-03 y el tamaño de la base de datos. |
| D36 | En el `timeshift` de Xtream la hora de inicio va en la zona horaria del servidor (`server_info.timezone`, guardada en la fuente; Room v4). Si no la informa, se toma UTC. En las plantillas M3U, `{Y}{m}{d}{H}{M}{S}` y `{utc}` son UTC. | El servidor interpreta esa hora en su zona; si no se tuviera en cuenta, el programa saldría desplazado. UTC es la única hora sin ambigüedad cuando no hay zona. |
| D37 | Tipos de catch-up M3U admitidos: `default`, `append`, `shift`, `flussonic` (y `fs`, `flussonic-hls`, `flussonic-ts`) y `xc`, más `xtream` para cuentas importadas. Un `catchup-source` sin tipo cuenta como `default`. | Son los que usan `pvr.iptvsimple` de Kodi y los reproductores IPTV habituales. El resto (`vod`, etc.) se ignora. `flussonic` es una aproximación a su patrón de archivo y no se ha probado contra un servidor real. |
| D40 | Cine también muestra los grupos de una lista M3U cuyas URLs son `/movie/` o `/series/`, y el usuario puede marcar otros grupos desde «Gestionar grupos». Se reproducen como canales, sin ficha ni temporadas, y la marca vive en DataStore. | Muchos proveedores Xtream entregan sus películas y series como una lista M3U; la ruta de la URL es una señal fiable y la marca manual cubre el resto sin adivinar. En Canales esos grupos van al final, plegados bajo «Canales VOD». Contrapartidas: las series salen como lista plana (sin agrupar en temporadas), la marca no entra en la copia de seguridad y solo se cambia desde el móvil. |
| D41 | La pestaña «Cine» pasa a llamarse «VOD». En las listas M3U, los episodios cuyo nombre es `Serie S01 E01` (también `S01E01` o `Serie - S01.E01 - Título`) se agrupan por serie dentro de su grupo: la rejilla muestra la serie y su ficha, las temporadas y episodios. | Una lista trae miles de episodios sueltos; en la lista real de Alejandro 3130 episodios con ese formato son 55 series. Un nombre sin ese formato cuenta como una serie de un episodio. Contrapartidas: la ficha no tiene sinopsis ni carátula propia (usa la del primer episodio con logo) y la agrupación es por nombre dentro de cada grupo, no entre grupos. |

## Pendientes de confirmar

| # | Tema | Propuesta actual |
| --- | --- | --- |
| P3 | Licencia del código | Se decidirá más adelante, antes de hacer público el repo. Opciones: GPL-3.0 (habitual en F-Droid, compatible con FFmpeg/libVLC) o Apache-2.0. |

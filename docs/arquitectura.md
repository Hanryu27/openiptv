# Arquitectura de OpenIPTV

Una sola APK con dos interfaces (móvil y TV) sobre la misma lógica, y un servicio de reproducción (`MediaLibraryService`) que atienden por igual el móvil, la TV y Android Auto.

```
 App móvil (Compose)   App TV (Compose for TV)   Android Auto (UI del coche)
          \                  /                            |
       Capa común (ViewModels, casos de uso)              |
                    |  MediaController                    |  MediaBrowser
                    +-------------> PlaybackService <-----+
                                 (MediaLibraryService + ExoPlayer)
                    |                       |
                Capa de datos: repositorios, Room, DataStore, OkHttp, WorkManager
                    |
                Parsers (Kotlin puro): M3U, Xtream JSON, XMLTV
```

## Módulos Gradle

| Módulo | Tipo | Contiene | Depende de |
| --- | --- | --- | --- |
| `:app` | Android app | `Application`, Hilt, `MainActivity` (móvil) y `TvActivity` (TV), manifiesto con Leanback y Auto, informes de fallos (ACRA), datos de «Acerca de» (AboutLibraries) | todos los `:feature` y `:core` |
| `:feature:mobile` | Android lib | Pantallas Compose de móvil | `:core:ui`, `:core:presentation` |
| `:feature:tv` | Android lib | Pantallas Compose for TV | `:core:ui`, `:core:presentation` |
| `:core:ui` | Android lib | Tema, componentes comunes, carga de logos | `:core:model` |
| `:core:presentation` | Android lib | ViewModels compartidos por móvil y TV | `:core:domain` |
| `:core:domain` | Android lib | Casos de uso, interfaces de los repositorios y de `PlaybackController` | `:core:model`, Media3 `common` |
| `:core:playback` | Android lib | `PlaybackService`, configuración de ExoPlayer, `MediaControllerPlaybackController` (implementa `PlaybackController` con un `MediaController`), árbol de navegación para Auto | `:core:domain`, `:core:data`, `:core:model` |
| `:core:data` | Android lib | Implementaciones de los repositorios, Room, DataStore, red, workers | `:core:domain`, `:core:parser`, `:core:model` |
| `:core:parser` | Kotlin/JVM | Parsers M3U, XMLTV, modelos de la API Xtream | `:core:model` |
| `:core:model` | Kotlin/JVM | Modelos de dominio puros | nada |
| `:decoder-ffmpeg` | Android lib (opcional, nativo) | Extensión FFmpeg de Media3 (`docs/ffmpeg.md`) | Media3 |
| `:rtmp-client` | Android lib (nativo) | Cliente RTMP de Media3 (`librtmp-jni`) compilado a 16 KB, sin cambios en el código (D48, `rtmp-client/README.md`) | nada |

Las dependencias siguen la regla de Clean Architecture (D47): `:feature:*` → `:core:presentation` → `:core:domain` ← `:core:data`, y `:core:model` lo usan todos.

- `:core:domain` declara una interfaz por repositorio (`core.domain.repository`) con solo los métodos que usan sus casos de uso, y la interfaz `PlaybackController` (`core.domain.playback`).
- `:core:data` las implementa con `Default<Nombre>Repository` y las une en `RepositoryModule` con `@Binds`. Las implementaciones son `@Singleton`: `:core:playback` y `:app`, que usan métodos fuera de las interfaces (p. ej. `rescheduleAll` o `cinemaGroups`), inyectan la clase concreta y reciben la misma instancia.
- `:core:presentation` solo ve los casos de uso. Sus tests son de integración y montan Room y los repositorios reales, así que dependen de `:core:data` solo en `testImplementation`.
- `:core:domain` sigue siendo librería Android y no Kotlin/JVM puro: `PlaybackController.player` expone el `Player` de Media3 (un AAR) para pintar el vídeo. Sacarlo de esa interfaz queda pendiente.

Selección de interfaz: el manifiesto declara `MainActivity` con `LAUNCHER` y `TvActivity` con `LEANBACK_LAUNCHER`. Cada lanzador abre la suya; no se decide en tiempo de ejecución.

## Modelo de datos (Room)

| Entidad | Campos principales | Notas |
| --- | --- | --- |
| `SourceEntity` | `id`, `type` (M3U_URL, M3U_FILE, XTREAM), `name`, `location` (URL, URI del fichero o servidor Xtream), `username`, `credentialRef`, `outputFormat`, `userAgent`, `referer`, `epgUrl` (a mano), `detectedEpgUrls` (`url-tvg`), `refreshIntervalHours`, `lastRefreshAt`, `lastError`, estado de la cuenta (`accountStatus`, `accountExpiresAt`, `accountTrial`, `accountMaxConnections`, `accountFormats`), `epgRefreshedAt`, `epgError` | La contraseña no va en Room: `credentialRef` apunta a un secreto cifrado con Android Keystore (D23). |
| `ChannelEntity` | `id`, `sourceId`, `streamUrl`, `name`, `number`, `tvgId`, `tvgName`, `logoUrl`, `groupTitle`, `sortIndex`, `catchupType`, `catchupDays`, `catchupSource`, `headersJson`, `stableKey`, `epgChannelId`, `epgShiftMinutes` | `epgChannelId` es el canal de la guía emparejado y `epgShiftMinutes` el `tvg-shift`. Los canales de Xtream guardan `xtream://live/<stream_id>` en `streamUrl`. `stableKey` = `tvgId` + hash del nombre, o hash de nombre + URL si no hay `tvgId`; sirve para conservar favoritos al refrescar y distingue las variantes de calidad de un canal. Índices en `sourceId`, `groupTitle`, `name`. |
| `GroupEntity` | `sourceId`, `title`, `sortIndex`, `hidden` | |
| `FavoriteEntity` | `stableKey`, `sourceId`, `position` | |
| `RecentEntity` | `stableKey`, `sourceId`, `lastPlayedAt` | |
| `EpgChannelEntity` | `id`, `sourceId`, `xmltvId`, `displayName` (los nombres, uno por línea), `iconUrl`, `batch` | Solo los canales de la guía que emparejan con uno de la lista. `batch` identifica la importación que los creó. |
| `ProgrammeEntity` | `id`, `epgChannelId`, `start`, `stop`, `title`, `description`, `category` | Índice compuesto (`epgChannelId`, `start`). Horas en UTC (epoch millis), sin `tvg-shift`. Borrado en cascada con su canal de guía. |

Búsqueda de canales: tabla FTS4 sobre el nombre normalizado (sin tildes, minúsculas).

Ajustes en DataStore: tema, fuente activa, modo solo audio por defecto, aviso de datos ya mostrado. El formato `ts`/`m3u8` de Xtream es una opción de cada fuente (D24).

## Reproducción

- `PlaybackService` extiende `MediaLibraryService` y crea un `ExoPlayer` y una `MediaLibrarySession`.
- `DataSource` basado en OkHttp con las cabeceras de la fuente/canal (User-Agent, Referer, `#EXTVLCOPT`).
- `DefaultRenderersFactory` con `EXTENSION_RENDERER_MODE_ON`: se usan los decodificadores del dispositivo y el de FFmpeg solo como respaldo para audio (AC3, E-AC3, MP2). La extensión FFmpeg de Media3 no se publica en Maven: se compila con `tools/build-ffmpeg.sh` y vive en el módulo opcional `:decoder-ffmpeg` (F4d, ver `docs/ffmpeg.md`).
- Modo solo audio: `trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)`.
- La cola (`MediaItem` list) es el grupo actual, para que anterior/siguiente haga zapping.
- Reconexión: en `onPlayerError` con error de red, reintentar `prepare()` hasta 3 veces (1 s, 3 s, 8 s).
- Las UIs se conectan con `MediaController`; la vista de vídeo usa `PlayerSurface`/`ContentFrame` enlazado al controlador.

Detalles de la implementación de F1:

- Los ViewModels solo conocen la interfaz `PlaybackController` (`:core:domain`, implementada en `:core:playback`): órdenes de reproducción y un `StateFlow<PlaybackState>`. Su implementación `MediaControllerPlaybackController` es la única que toca el `MediaController`; el `Player` conectado se expone solo para pintar el vídeo.
- La UI envía únicamente ids de canal. El servicio los resuelve a URL y cabeceras (`MediaSession.Callback.onAddMediaItems`), así que las URLs de stream, que pueden llevar credenciales, no viajan por la UI.
- Las cabeceras (User-Agent, Referer, `#EXTVLCOPT`) se aplican por canal con una `MediaSource.Factory` propia (`HeaderAwareMediaSourceFactory`), de modo que llegan también a los segmentos HLS. Las del canal tienen prioridad sobre las de la fuente.
- La cola es el grupo de donde se eligió el canal, limitada a 100 canales a cada lado del actual para no cargar miles de elementos en el reproductor.
- La reconexión (`ConnectionRecovery`) reintenta solo los fallos de red; el estado (intento en curso, fallo definitivo) viaja a las UIs en los extras de la sesión. Los canales reproducidos se anotan en Recientes desde el servicio.
- El servicio solo acepta controladores de la app o de confianza del sistema. En F1 no estaba exportado; desde F5 lo está, para Android Auto (ver más abajo).
- La cola de zapping (`QueueWindow`) es una ventana deslizante de 201 canales sobre la lista completa: al acercarse el canal actual a un extremo se añaden los siguientes 100 por ese lado y se descartan los más lejanos del otro. `PlaybackController.queue` expone la lista completa para que las pantallas la muestren y elijan cualquier canal.
- El refresco periódico usa un trabajo único de WorkManager por fuente (`refresh-source-<id>`); la app lo reprograma al arrancar.

## Android Auto (fase 5)

- Manifiesto (de `:core:playback`): `<meta-data android:name="com.google.android.gms.car.application" android:resource="@xml/automotive_app_desc"/>`. Es solo metadatos; no añade dependencias de Google.
- `PlaybackService` está exportado. `ControllerPolicy.accepts` solo deja conectarse a la propia app y a los controladores de confianza del sistema (`ControllerInfo.isTrusted`: Android Auto en el móvil es app de sistema); no puede pedir un permiso propio porque Auto no lo tendría (D45).
- `AutoLibrary` (`:core:playback/auto`) construye el árbol a partir de `AutoCatalog` (`RepositoryAutoCatalog`, una foto de los repositorios): raíz `auto:root` con `auto:favorites`, `auto:recents` y `auto:groups`; cada grupo es `auto:group:<título>`. Los canales usan su id como `mediaId`, igual que en el móvil y la TV, así que `onAddMediaItems` los resuelve como siempre y el coche nunca ve una URL. Los grupos son los de la fuente activa (o todos), sin ocultos ni VOD (D42, D43); favoritos, recientes y búsqueda tampoco muestran VOD.
- `onGetChildren` pagina como pide Auto y respeta `EXTRAS_KEY_ROOT_CHILDREN_LIMIT`. `onSubscribe` acepta las suscripciones a los nodos del árbol (el de Media3 por defecto exige `onGetItem` y las anulaba) y el servicio llama a `notifyChildrenChanged` cuando `AutoCatalog.changes()` emite (favoritos, recientes, fuente activa, grupos marcados para VOD o grupos).
- `onSetMediaItems`: un canal elegido en el coche se pone en cola con la lista de donde salió (`AutoLibrary.queueFor`, hasta 100 a cada lado), para que anterior y siguiente cambien de canal. Una petición con `requestMetadata.searchQuery` (voz) se resuelve con `AutoLibrary.bestMatch`: nombre exacto, luego que empiece igual, luego que lo contenga, luego el primer resultado de la búsqueda FTS; sin texto, el último canal visto. Si no hay nada, `sendError` muestra un mensaje en el coche y la petición falla sin tocar lo que suena. `onSearch`/`onGetSearchResult` sirven la búsqueda de la pantalla del coche.
- Solo audio (`CarAudioOnly`): `onPostConnect` y `onDisconnected` de un controlador del coche (`ControllerPolicy.isCar`) desactivan la pista de vídeo y, al irse el último, la dejan como estaba.
- Programa actual: al cambiar de canal, el servicio sigue `EpgRepository.observeNowNext` y sustituye el `MediaItem` actual (`replaceMediaItem`, misma URL) con el programa como artista y subtítulo; una sustitución del mismo `mediaId` no cuenta como cambio de canal.
- Aviso de datos (`CarDataWarning`): la primera vez que el coche pide reproducir con una red de pago (`ConnectivityManager.isActiveNetworkMetered`), `sendError` muestra el aviso y se anota en DataStore (`car_data_warning_shown`, distinto del aviso del móvil) (D44).

## Informes de fallos

`OpenIptvApp.attachBaseContext` arranca ACRA (`crash/CrashReports`) si `BuildConfig.CRASH_REPORTS` es cierto: siempre en release y en debug solo con `openiptv.crashReports=true` (D46). Tras un cierre inesperado, ACRA guarda el informe y enseña su diálogo en el momento, en un proceso aparte (`:acra`), en el que `OpenIptvApp.onCreate` no arranca nada más. Si el usuario acepta, `GitHubIssueSender` (registrado en `META-INF/services` como `ReportSenderFactory`) abre en el navegador `github.com/Hanryu27/openiptv/issues/new` con el título y el cuerpo en la URL (`GitHubIssueReport`); una traza que no cabe en unos 7,5 KB de URL se recorta por el final.

- Contenido limitado a versión, Android, marca, modelo, fecha, traza y comentario: sin logcat, preferencias, ajustes ni identificadores.
- `RedactingAdministrator` (registrado en `META-INF/services` para el `ServiceLoader` de ACRA) pasa la traza por `CrashReportRedactor` antes de guardarla: quita URLs, parámetros de credenciales, rutas de Xtream (`/live/<user>/<pass>/`), servidores e IPs. El comentario del usuario pasa por el mismo filtro al montar la incidencia. Así ni el fichero pendiente ni la incidencia los llevan.

## Acerca de y licencias

Pantalla «Acerca de» (D51): en el móvil, desde el menú ⋮ de Fuentes; en la TV, último elemento del panel lateral.

- `AboutViewModel` (`:core:presentation`) carga una vez `AboutInfo` (`:core:model`) con `GetAboutInfoUseCase`. La interfaz `AboutRepository` (`:core:domain`) la implementa `:app` (`about/DefaultAboutRepository`), porque es quien conoce la versión y empaqueta las licencias.
- El plugin AboutLibraries (`com.mikepenz.aboutlibraries.plugin.android`, en `:app`) genera al compilar `res/raw/aboutlibraries.json` con las dependencias de la variante release y su licencia, sin red (`offlineMode`). Las librerías que no vienen de Maven (FFmpeg, librtmp, el cliente RTMP y la extensión FFmpeg de Media3) y los textos de MIT, BSD-3-Clause y LGPL-2.1 están en `app/aboutlibraries/`. Sin red el plugin no trae el texto de Apache-2.0; se usa el de `LICENSE`, que es el mismo.
- La tarea `copyLegalFiles` copia `LICENSE` y `NOTICE` de la raíz a `assets/legal/` del APK: hay una sola copia de cada uno en el repositorio.
- Móvil: lista con versión, enlace al código, licencia, avisos y librerías; cada una abre su texto en un diálogo. TV: la misma lista; OK abre el texto a pantalla completa, arriba/abajo lo recorren y Atrás vuelve. La dirección del código solo se muestra, porque la TV no suele tener navegador.

## Refresco en segundo plano

- `SourceRefreshWorker` (WorkManager, periódico por fuente, requiere red): refresca la lista y, si lo consigue, programa la guía.
- `EpgImportWorker` (trabajo único `epg-source-<id>`, requiere red): descarga a fichero temporal, parsea en streaming e inserta en lotes de 1.000 dentro de transacciones; al terminar borra la EPG antigua de esa fuente y empareja los canales. Si falla o se cancela, descarta lo escrito y conserva la guía anterior.

## Xtream Codes y guía (F3)

- **Parsers** (`:core:parser`, sin Android): `XtreamParser` (`user_info`, categorías y canales en streaming, con `JsonElement` para tolerar números como texto y `null`) y `XmlTvParser`, que lee a través de la interfaz `XmlReader` (en la app, sobre el `XmlPullParser` de Android; en los tests, sobre StAX).
- **Cuentas**: `XtreamImporter` valida con `player_api.php` (guarda estado, caducidad y formatos permitidos aunque la cuenta esté caducada), importa las categorías y `get_live_streams` y los escribe con `ChannelWriter`, compartido con el importador M3U. `StreamUrlResolver` construye la URL real (`/live/U/P/id.ext`) solo dentro del servicio de reproducción, con la contraseña descifrada por `SecretStore` (`KeystoreSecretStore`: AES-GCM con clave en el Keystore, cifrado en un fichero de preferencias fuera de las copias de seguridad).
- **Guía**: `EpgImporter` obtiene las URLs de la fuente (la de Xtream es `xmltv.php`; en M3U, la escrita a mano o, si no hay, las `url-tvg` de la cabecera, todas), filtra con `EpgMatcher` los canales que interesan y guarda solo la ventana de −1 a +7 días. `EpgLinker` guarda en cada canal su canal de guía (`EpgLinking`: `tvg-id`, `tvg-id` sin mayúsculas, nombre normalizado) y se vuelve a ejecutar tras cada importación de lista o de guía.
- **Consultas**: `EpgRepository.observeNowNext` agrupa los canales por `tvg-shift`, resuelve «ahora» y «a continuación» por lotes de 400 canales y se actualiza cada minuto y tras importar; `programmes` da los de un canal en un intervalo para la rejilla.
- **UI**: `GuideViewModel` (favoritos o un grupo de la fuente activa) alimenta la rejilla de móvil y de TV: filas de canales y un `horizontalScroll` compartido con la regla de tiempo; cada fila pide sus programas cuando se dibuja. En TV, un panel inferior detalla el programa enfocado y OK reproduce el canal.

## Interfaz de Android TV (F2)

`:feature:tv` usa los mismos ViewModels y casos de uso que el móvil; solo cambia la UI (Compose for TV, `tv-material`). Los textos compartidos (errores de importación y reproducción, intervalos) viven en `:core:ui`; los recursos de TV llevan el prefijo `tv_` (`resourcePrefix`) porque los de todos los módulos se fusionan en el APK.

- `TvActivity` (`LEANBACK_LAUNCHER`) conecta el `PlaybackController` en `onStart` y lo suelta en `onStop`, como `MainActivity`.
- Pantalla principal: `NavigationDrawer` plegable con Canales, Favoritos, Recientes y Fuentes. La flecha izquierda abre el panel aunque el foco esté arriba (el panel está centrado, y la búsqueda de foco no lo encontraría).
- Canales: grupos a la izquierda y canales del grupo enfocado a la derecha; las filas son un elemento de foco más botones propios (estrella, subir, bajar).
- Entrada de texto: `TvTextField` es una fila que abre `TvTextInputDialog` con un único campo; «Hecho» del teclado confirma (D21).
- Reproductor: arriba/abajo (o CHANNEL_UP/DOWN) zapping, OK lista superpuesta, Atrás cierra la lista o sale, banner de 4 s al cambiar de canal. Con EPG (F3) el banner mostrará el programa actual.
- Opción de fichero en Fuentes solo si el dispositivo tiene selector de ficheros (muchas TV no lo traen).

## Copia de seguridad (F4a)

`BackupRepository` (`:core:data`) exporta a un `OutputStream` e importa de un `InputStream` el formato de `formatos.md` (sección 5). Importar añade: las fuentes que ya existen (mismo tipo, dirección y usuario) se conservan, las nuevas se crean con `SourceRepository.add` sin contraseña y sus grupos ocultos se anotan antes de descargar la lista (el `ChannelWriter` los respeta), y los favoritos nuevos van al final. `ImportBackupUseCase` descarga después las listas nuevas. La UI elige el fichero con el selector del sistema (`CreateDocument` y `OpenDocument`) y solo lo ofrece si el dispositivo lo tiene.

## Películas y series de Xtream (F4b)

- `XtreamCatalogParser` (`:core:parser`) lee `get_vod_streams` y `get_series` en streaming y las fichas (`get_vod_info`, `get_series_info`), tolerando los formatos distintos de cada servidor.
- `XtreamCatalogRepository` (`:core:data`) pide el catálogo bajo demanda con `XtreamOpener` (que ahora admite parámetros como `category_id`, `vod_id` y `series_id`) y lo recuerda 10 minutos. Los modelos de UI (`Movie`, `SeriesSummary`, `Episode`...) están en `:core:model` y no llevan nunca una URL de reproducción.
- Reproducción: `PlaybackController.playVod` pone en cola `VodRequest`s; el servicio los resuelve en `onAddMediaItems` con `StreamUrlResolver.resolveVod` (`/movie/U/P/id.ext`, `/series/U/P/id.ext`). `PlaybackState` añade `isVod`, `title`, `positionMs` y `durationMs` (el controlador refresca la posición cada medio segundo mientras suena un título) y el controlador admite `seekTo` y `seekBy`.
- Listas M3U con vídeos (D40): `ListVideosRepository` (`:core:data`) agrupa los canales de una lista cuyas URLs son `/movie/` o `/series/` (`catalogKindOfUrl`) y los grupos que el usuario marca en «Gestionar grupos» (DataStore, `cinema_groups`); sin tablas nuevas. `CatalogViewModel` los trata como una cuenta más (`isList`) y los reproduce con `PlayChannelsUseCase`. Las series se agrupan con `parseEpisodeName` (`:core:model`) en `ListVideosRepository.series` y su ficha (`SeriesDetailViewModel`) lista temporadas y episodios (D41). `PlaybackState.isVod` también es cierto para un canal que no es directo, se puede mover y tiene duración.
- `CatalogViewModel` (cuenta, categoría, búsqueda en memoria), `MovieDetailViewModel` y `SeriesDetailViewModel` son comunes; móvil y TV pintan su propia UI.

## Catch-up (F4c)

- `CatchupUrls` (`:core:model`, Kotlin puro) construye las URLs a partir de la del canal en directo y decide si un programa está al alcance (`isAvailable`; `Channel.canCatchUp`). `server_info.timezone` se guarda en la fuente (`accountTimezone`, Room v4).
- `CatchupRequest` viaja como `mediaId` (`catchup:<canal>:<inicio>:<fin>`); `PlaybackController.playCatchup` lo pone en cola y el servicio lo resuelve en `onAddMediaItems` con `StreamUrlResolver.resolveCatchup` (la contraseña de Xtream solo existe allí). Las cabeceras propias del canal se aplican también al catch-up.
- La rejilla de guía lo ofrece en los programas que ya han empezado (móvil: diálogo del programa; TV: OK sobre un programa terminado).

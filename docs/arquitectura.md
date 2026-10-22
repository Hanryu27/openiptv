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
| `:app` | Android app | `Application`, Hilt, `MainActivity` (móvil) y `TvActivity` (TV), manifiesto con Leanback y Auto | todos los `:feature` y `:core` |
| `:feature:mobile` | Android lib | Pantallas Compose de móvil | `:core:ui`, `:core:domain` |
| `:feature:tv` | Android lib | Pantallas Compose for TV | `:core:ui`, `:core:domain` |
| `:core:ui` | Android lib | Tema, componentes comunes, carga de logos | `:core:model` |
| `:core:domain` | Android lib | Casos de uso, ViewModels compartidos | `:core:data`, `:core:playback`, `:core:model` |
| `:core:playback` | Android lib | `PlaybackService`, configuración de ExoPlayer, `PlaybackController` (cliente `MediaController` que usan los ViewModels), árbol de navegación para Auto | `:core:data`, `:core:model` |
| `:core:data` | Android lib | Repositorios, Room, DataStore, red, workers | `:core:parser`, `:core:model` |
| `:core:parser` | Kotlin/JVM | Parsers M3U, XMLTV, modelos de la API Xtream | `:core:model` |
| `:core:model` | Kotlin/JVM | Modelos de dominio puros | nada |

Selección de interfaz: el manifiesto declara `MainActivity` con `LAUNCHER` y `TvActivity` con `LEANBACK_LAUNCHER`. Cada lanzador abre la suya; no se decide en tiempo de ejecución.

## Modelo de datos (Room)

| Entidad | Campos principales | Notas |
| --- | --- | --- |
| `SourceEntity` | `id`, `type` (M3U_URL, M3U_FILE, XTREAM), `name`, `url` o `fileUri`, `xtreamServer`, `xtreamUser`, `credentialRef`, `userAgent`, `referer`, `epgUrl`, `refreshInterval`, `lastRefreshAt`, `lastError` | La contraseña no va en Room: `credentialRef` apunta a un secreto cifrado con Android Keystore. |
| `ChannelEntity` | `id`, `sourceId`, `streamUrl`, `name`, `number`, `tvgId`, `tvgName`, `logoUrl`, `groupTitle`, `sortIndex`, `catchupType`, `catchupDays`, `catchupSource`, `headersJson`, `stableKey` | `stableKey` = `tvgId` + hash del nombre, o hash de nombre + URL si no hay `tvgId`; sirve para conservar favoritos al refrescar y distingue las variantes de calidad de un canal. Índices en `sourceId`, `groupTitle`, `name`. |
| `GroupEntity` | `sourceId`, `title`, `sortIndex`, `hidden` | |
| `FavoriteEntity` | `stableKey`, `sourceId`, `position` | |
| `RecentEntity` | `stableKey`, `sourceId`, `lastPlayedAt` | |
| `EpgChannelEntity` | `sourceId`, `xmltvId`, `displayName`, `iconUrl` | |
| `ProgrammeEntity` | `epgChannelId`, `start`, `stop`, `title`, `description`, `category` | Índice compuesto (`epgChannelId`, `start`). Horas en UTC (epoch millis). |

Búsqueda de canales: tabla FTS4 sobre el nombre normalizado (sin tildes, minúsculas).

Ajustes en DataStore: tema, fuente activa, preferencia `ts`/`m3u8` para Xtream, modo solo audio por defecto, aviso de datos ya mostrado.

## Reproducción

- `PlaybackService` extiende `MediaLibraryService` y crea un `ExoPlayer` y una `MediaLibrarySession`.
- `DataSource` basado en OkHttp con las cabeceras de la fuente/canal (User-Agent, Referer, `#EXTVLCOPT`).
- `DefaultRenderersFactory` con `EXTENSION_RENDERER_MODE_ON`: se usan los decodificadores del dispositivo y el de FFmpeg solo como respaldo para audio (AC3, E-AC3, MP2). La extensión FFmpeg de Media3 no se publica en Maven: hay que compilarla desde el código de Media3 (documentar el proceso en el repo); si complica la F1, dejarla para F2 y anotarlo.
- Modo solo audio: `trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)`.
- La cola (`MediaItem` list) es el grupo actual, para que anterior/siguiente haga zapping.
- Reconexión: en `onPlayerError` con error de red, reintentar `prepare()` hasta 3 veces (1 s, 3 s, 8 s).
- Las UIs se conectan con `MediaController`; la vista de vídeo usa `PlayerSurface`/`ContentFrame` enlazado al controlador.

Detalles de la implementación de F1:

- Los ViewModels solo conocen la interfaz `PlaybackController` (`:core:playback`): órdenes de reproducción y un `StateFlow<PlaybackState>`. Su implementación `MediaControllerPlaybackController` es la única que toca el `MediaController`; el `Player` conectado se expone solo para pintar el vídeo.
- La UI envía únicamente ids de canal. El servicio los resuelve a URL y cabeceras (`MediaSession.Callback.onAddMediaItems`), así que las URLs de stream, que pueden llevar credenciales, no viajan por la UI.
- Las cabeceras (User-Agent, Referer, `#EXTVLCOPT`) se aplican por canal con una `MediaSource.Factory` propia (`HeaderAwareMediaSourceFactory`), de modo que llegan también a los segmentos HLS. Las del canal tienen prioridad sobre las de la fuente.
- La cola es el grupo de donde se eligió el canal, limitada a 100 canales a cada lado del actual para no cargar miles de elementos en el reproductor.
- La reconexión (`ConnectionRecovery`) reintenta solo los fallos de red; el estado (intento en curso, fallo definitivo) viaja a las UIs en los extras de la sesión. Los canales reproducidos se anotan en Recientes desde el servicio.
- El servicio no está exportado en F1 (solo lo usa la propia app) y solo acepta controladores de la app o de confianza del sistema; en F5 se exportará para Android Auto.
- La cola de zapping (`QueueWindow`) es una ventana deslizante de 201 canales sobre la lista completa: al acercarse el canal actual a un extremo se añaden los siguientes 100 por ese lado y se descartan los más lejanos del otro. `PlaybackController.queue` expone la lista completa para que las pantallas la muestren y elijan cualquier canal.
- El refresco periódico usa un trabajo único de WorkManager por fuente (`refresh-source-<id>`); la app lo reprograma al arrancar.

## Android Auto (fase 5)

- Manifiesto: `<meta-data android:name="com.google.android.gms.car.application" android:resource="@xml/automotive_app_desc"/>`. Es solo metadatos; no añade dependencias de Google.
- `onGetLibraryRoot` devuelve la raíz; hijos: Favoritos, Recientes, Grupos (navegables), con `MediaMetadata.isBrowsable`/`isPlayable`.
- Cuando el controlador conectado es Android Auto (`controllerInfo.packageName`), forzar modo solo audio.
- `onSearch`/`onGetSearchResult` para búsqueda por voz.

## Refresco en segundo plano

- `SourceRefreshWorker` (WorkManager, periódico por fuente, requiere red).
- `EpgImportWorker`: descarga a fichero temporal, parsea en streaming e inserta en lotes de 1.000 dentro de transacciones; borra la EPG antigua de esa fuente al final.

## Interfaz de Android TV (F2)

`:feature:tv` usa los mismos ViewModels y casos de uso que el móvil; solo cambia la UI (Compose for TV, `tv-material`). Los textos compartidos (errores de importación y reproducción, intervalos) viven en `:core:ui`; los recursos de TV llevan el prefijo `tv_` (`resourcePrefix`) porque los de todos los módulos se fusionan en el APK.

- `TvActivity` (`LEANBACK_LAUNCHER`) conecta el `PlaybackController` en `onStart` y lo suelta en `onStop`, como `MainActivity`.
- Pantalla principal: `NavigationDrawer` plegable con Canales, Favoritos, Recientes y Fuentes. La flecha izquierda abre el panel aunque el foco esté arriba (el panel está centrado, y la búsqueda de foco no lo encontraría).
- Canales: grupos a la izquierda y canales del grupo enfocado a la derecha; las filas son un elemento de foco más botones propios (estrella, subir, bajar).
- Entrada de texto: `TvTextField` es una fila que abre `TvTextInputDialog` con un único campo; «Hecho» del teclado confirma (D21).
- Reproductor: arriba/abajo (o CHANNEL_UP/DOWN) zapping, OK lista superpuesta, Atrás cierra la lista o sale, banner de 4 s al cambiar de canal. Con EPG (F3) el banner mostrará el programa actual.
- Opción de fichero en Fuentes solo si el dispositivo tiene selector de ficheros (muchas TV no lo traen).

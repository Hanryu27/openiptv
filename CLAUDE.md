# OpenIPTV

Reproductor IPTV nativo para Android (móvil + Android TV), con modo radio para Android Auto en una fase posterior. La app **no incluye contenido**: el usuario aporta sus listas.

Documentación de referencia (léela antes de cada fase):

- `docs/requisitos.md`: qué debe hacer la app, con IDs y criterios de aceptación.
- `docs/arquitectura.md`: módulos, modelo de datos, reproducción.
- `docs/formatos.md`: especificación de M3U, Xtream Codes y XMLTV.
- `docs/plan-fases.md`: orden de trabajo y definición de "hecho" por fase.
- `docs/decisiones.md`: decisiones tomadas y su motivo. No las cambies sin preguntar.

## Datos fijos

- Paquete / applicationId: `io.github.hanryu27.openiptv`.
- minSdk 26, targetSdk y compileSdk: la última estable.
- Una sola APK para móvil y TV.
- Distribución: fuera de Google Play (sideload, posible F-Droid). **Prohibido** añadir Google Play Services, Firebase, Crashlytics, analíticas o cualquier dependencia no libre.

## Stack

Kotlin, Coroutines/Flow, Jetpack Compose + Material 3 (móvil), Compose for TV (`androidx.tv:tv-material`), Media3 (ExoPlayer, HLS, session), Room, DataStore, WorkManager, Hilt, OkHttp, Coil, kotlinx.serialization. Gradle con Kotlin DSL y version catalog (`gradle/libs.versions.toml`). Usa las últimas versiones estables en el momento de añadir cada dependencia.

## Convenciones

- Código, identificadores y commits en inglés; documentación en español. Excepción: `README.md` está en inglés y `README.es.md` es su traducción; los cambios van en los dos (D50).
- Arquitectura por capas: UI (Compose) → ViewModel → casos de uso → repositorios → fuentes de datos. Las pantallas nunca hablan con ExoPlayer directamente: siempre vía `MediaController` contra el servicio de reproducción.
- Los parsers (`:core:parser`) son Kotlin puro sin dependencias de Android, con tests JVM.
- Todo parser lleva tests con ficheros de ejemplo en `src/test/resources/`. Nunca subas listas reales con credenciales o URLs privadas: anonimízalas.
- Nada de credenciales en logs. Las contraseñas de Xtream se guardan cifradas (Android Keystore).
- Strings de UI en `strings.xml`: inglés por defecto (`values/`) y español en `values-es/` (D50). Cada texto nuevo va en los dos.

## Comandos

- Compilar: `./gradlew assembleDebug`
- Tests: `./gradlew test`
- Lint: `./gradlew lint ktlintCheck detekt`
- Publicar una versión: `tools/release.sh` (D53).
- Antes de dar una tarea por terminada: compila, pasa tests y lint.

## Forma de trabajar

- Una rama y un pull request por fase o por bloque de requisitos. Referencia los IDs de requisito (p. ej. `REQ-M3U-03`) en el PR.
- Si un requisito es ambiguo o choca con otro, pregunta antes de inventar comportamiento.
- Al terminar una fase, marca los requisitos cumplidos en `docs/plan-fases.md`.

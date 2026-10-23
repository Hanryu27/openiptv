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
| D15 | La extensión FFmpeg de Media3 se aplaza a F4; hasta entonces solo se usan los decodificadores del dispositivo. | No se publica en Maven y hay que compilarla; el Chromecast decodifica AC3 y E-AC3 por hardware, así que solo se hará si una prueba real demuestra que falta un códec. REQ-PLAY-05 queda parcial. |
| D16 | Navegación móvil con Navigation 3 (`androidx.navigation3`). | Librería de navegación actual de AndroidX para Compose; estado de pila propio y sencillo. |
| D17 | Tests de la capa de datos con Robolectric (Room real en memoria, WorkManager de pruebas). | Software libre y corre en CI sin emulador; los parsers siguen siendo JVM puros. |
| D18 | Se bloquean las redirecciones de https a http (las de http a https se siguen). | El tráfico http sin cifrar (D14) es necesario, pero una URL https con credenciales no debe degradarse por una redirección. |
| D19 | La clave estable de un canal (favoritos, recientes) es `tvg-id` + nombre, no solo `tvg-id`. | Las variantes FHD/HD/SD de un canal comparten `tvg-id` y marcar una marcaba las tres. Cambia REQ-CH-04; la migración de Room v1→v2 descarta favoritos y recientes antiguos y reimporta las listas. |
| D20 | En el reproductor de TV, arriba es el canal siguiente y abajo el anterior (como CH+ y CH-). | Convención de los mandos de televisión; se cambia con `UP_IS_NEXT` en `TvPlayerScreen`. |
| D21 | En TV, cada campo de texto es una fila que abre un diálogo con un único campo y el teclado en pantalla. | Con varios campos juntos el teclado saltaba solo y atrapaba el foco del D-pad. |
| D22 | La opción de añadir una fuente desde el móvil (REQ-TV-05, opcional) no se implementa; solo teclado en pantalla. | Cumple el requisito obligatorio sin añadir un servidor HTTP en la TV. |

## Pendientes de confirmar

| # | Tema | Propuesta actual |
| --- | --- | --- |
| P3 | Licencia del código | Se decidirá más adelante, antes de hacer público el repo. Opciones: GPL-3.0 (habitual en F-Droid, compatible con FFmpeg/libVLC) o Apache-2.0. |

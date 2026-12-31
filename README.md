# VibeDLNA Player

[![Android CI](https://github.com/SPxMM3R1/vibedlna-player/actions/workflows/android-ci.yml/badge.svg)](https://github.com/SPxMM3R1/vibedlna-player/actions/workflows/android-ci.yml)

Reproductor DLNA para Android TV. La versión **0.5.0 (versionCode 27)** estrena la interfaz **«Sala de proyección»**, una extensión de «Bahía de señal» / marca «Emisora» del servidor VibeDLNA (paleta grafito/crema/naranja de señal, Chivo y Chivo Mono, foco D-pad como señal), y las correcciones de navegación, actualizaciones y Opciones. Release: [v0.5.0](https://github.com/SPxMM3R1/vibedlna-player/releases/tag/v0.5.0).

La propuesta web interactiva y su evidencia están en [`design/player-tv/`](design/player-tv/README.md) (ignorada por git): 31 capturas 1920×1080, 113 comprobaciones de interacción, revisión independiente y plan de port.

## Funcionamiento

- Descubre automáticamente los MediaServers DLNA/UPnP anunciados en la red local y permite elegir uno; si el único servidor guardado está en línea, entra directo a su biblioteca.
- Navega las carpetas virtuales mediante `ContentDirectory:Browse` (jUPnP): rail de carpetas con «‹ Inicio» y selector de raíz para 0, 1 o N carpetas; si la raíz mezcla carpetas y videos directos, abre el contenedor raíz con ambos accesibles.
- Muestra los videos en una grilla 4×3 de tarjetas 16:9 con título, año y tamaño; el foco es un marco crema con elevación y la tarjeta enfocada ilumina el ambiente. El héroe superior resume carpeta, orden, título, datos técnicos y avance guardado.
- Guarda en almacenamiento privado solo las miniaturas que el servidor anuncia; si no hay imagen, usa un fondo de sala, nunca una miniatura inventada.
- Reproduce con Media3; el OSD (marca, reloj/fecha, ruta, título, datos técnicos, barra de avance, tiempos, restante, ayuda y «Después») se oculta solo a los 4,5 s mientras reproduce y permanece en pausa o en error.
- Recuerda la posición de cada video durante el tiempo elegido en Opciones (1 hora por defecto, 1 día o siempre; hasta 200 videos en «Siempre»); no mantiene un historial permanente.

## Controles

**Servidores**

- `▲`/`▼` y `OK`: elegir un servidor. `▲` en la primera emisora enfoca el botón **Menú**; `▼` desde Menú vuelve a la lista.
- Estados «Buscando señal.» y «No hay señal.» con «Volver a buscar» enfocado; `▲`/`◀` desde el botón van a Menú y `▼` desde Menú vuelve al botón.
- `Atrás`: volver a la biblioteca si ya hay servidor; si no, abrir el aviso de salida.

**Biblioteca**

- `◀`/`▶`/`▲`/`▼`: recorrer rail, fichas de raíz y grilla 4×3. `◀` en la primera columna real vuelve a la carpeta activa; `▶` desde el rail entra a la grilla. `▲` desde la primera fila, el rail o una ficha de raíz enfoca **Menú**; `▼` desde Menú vuelve al contenido.
- «‹ Inicio»: ir al selector de raíz. Con una o varias raíces se muestran fichas grandes; con ninguna se abren directamente los videos del contenedor raíz. Si hay videos directos en la raíz junto a carpetas, se muestra el contenedor raíz con las carpetas en el rail.
- `OK` en una carpeta: abrirla y mostrar sus videos; si tiene subcarpetas, el rail las despliega bajo la carpeta abierta. La biblioteca recuerda la ruta y la vuelve a abrir al entrar.
- Vacío, todos ocultos o error: el botón «Volver a leer» es enfocable; `◀`/`▲` van al rail (o a Menú si no hay rail), `▶` vuelve al botón. La relectura funciona también en la raíz.
- `OK` en un video: con avance guardado abre Detalle; sin avance reproduce desde el inicio. Aviso ámbar si la lectura quedó incompleta y contador honesto de archivos ocultos por códec.
- `Atrás`: subir un nivel; en la raíz o en el selector de raíz, abrir el aviso de salida.

**Detalle**

- Foco inicial en **Reanudar**; `◀`/`▶` recorren Reanudar, Desde el inicio y Volver a la carpeta; `◀` en Reanudar enfoca Menú.
- `Atrás` o «Volver a la carpeta» regresan a la biblioteca con el foco en la tarjeta de origen.

**Reproductor**

- `◀`/`▶`: retroceder o adelantar 10 s (30 s al mantener).
- `OK`: pausar o reanudar. En **error de reproducción**, `OK` reintenta y `Atrás` vuelve a la biblioteca; el OSD muestra la causa y qué revisar.
- `▲`: abrir **Audio y subtítulos**; `◀`/`▶` cambian de grupo, `▲`/`▼` de pista, `OK` elige y `Atrás` cierra devolviendo el foco al reproductor. Las filas tienen foco real y estado seleccionado accesible.
- `Atrás`: cerrar pistas, ocultar el OSD y, otra vez, cerrar el video.
- Al terminar, encadena el siguiente video de la carpeta; si no hay, vuelve a la biblioteca con el foco en ese video.

**Menú**

- Se abre con el botón **Menú** de la barra superior o con la tecla `Menú`/`Configuración` en cualquier pantalla, también en Opciones. Es una lista D-pad sin buscador: `▲`/`▼` navegan, `OK` ejecuta y `Atrás` cierra devolviendo el foco al origen.
- Acciones: Volver a leer la carpeta (o Buscar emisoras en Recepción), Biblioteca, Cambiar de servidor, Opciones, Buscar actualizaciones y Salir de VibeDLNA Player.

**Opciones**

- Pestañas Biblioteca, Reproducción, Servidores y Acerca de. `◀`/`▶` cambian de pestaña también desde una fila; `▲` desde la primera fila va a la pestaña y desde la pestaña enfoca Menú; `▼` entra a la primera fila o vuelve desde Menú. `OK` cambia un valor o ejecuta una acción; el foco se conserva.
- Biblioteca: orden de los videos, mostrar u ocultar archivos que la TV no puede abrir, miniaturas y borrar las guardadas; orden y filtro se aplican al instante sobre la carpeta abierta.
- Reproducción: retención del avance (1 hora, 1 día, siempre).
- Servidores: abrir en el último servidor o elegir cada vez; cambiar de servidor.
- Acerca de: versión, búsqueda de actualización y stack.

**Aviso de salida**

- Foco inicial en **«Seguir explorando»**; `◀`/`▶`/`▲`/`▼` recorren los dos botones; `OK` activa y `Atrás` equivale a seguir explorando.

## Actualizaciones

La app consulta la última Release pública de GitHub al abrirse (en silencio). «Buscar actualizaciones» en el menú u Opciones consulta de nuevo y avisa con un Toast si está al día o si falla la red. Si hay una versión nueva, el diálogo muestra cuatro estados: disponible (notas y acciones), descargando (progreso), comprobando (paquete y firma) y error (con «Reintentar» enfocado). La descarga se verifica siempre con las comprobaciones de paquete, versión y firma antes de pedir instalar; «Más tarde» no reabre el aviso automáticamente, y si hay un APK pendiente la búsqueda manual permite reintentar la instalación.

## Desarrollo y validación

Entorno usado en este workspace: JDK 17, Android SDK local en `.gradle/android-sdk` (ignorado) y cachés Gradle locales.

```powershell
.\gradlew.bat --no-daemon --offline testDebugUnitTest lintDebug assembleDebug
```

Resultado de la versión 0.5.0 (2026-12-30):

- **162 pruebas JVM / 21 suites, 0 fallos**; lint **0 errores** (126 avisos, en su mayoría recursos heredados sin uso, textos hardcodeados y avisos de dependencias/versión); `assembleDebug` correcto.
- APK debug de ~7,5 MB en `app/build/outputs/apk/debug/`.
- **Pendiente de validación en dispositivo:** no se pudo probar en emulador/TV física en el entorno de desarrollo (matriz D-pad, lectura a 3 m, contraste real, fuentes/rendimiento, flujo completo de instalación de actualización). `contrato_vibedlna_player.md` no se tocó.

GitHub Actions ejecuta las pruebas, Android Lint y la compilación. Las etiquetas `vX.Y.Z` publican automáticamente una APK firmada en Releases.

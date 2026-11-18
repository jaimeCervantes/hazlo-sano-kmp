# El mapa sirve donde no hay señal

## Encuadre

- **Problem:** el uso principal del pilar de Movimiento es subir cerros, y arriba no hay datos. El
  mapa necesita internet para su estilo y sus imágenes, y sin estilo no dibuja ni el recorrido ni la
  ruta ni el punto propio: la pantalla queda en blanco justo donde más se necesita.
- **Savings:** no perderse ni depender de la señal en el cerro; no tener que bajar para saber por
  dónde se iba.
- **Why:** un app para moverse al aire libre tiene que servir donde la gente se mueve, en cualquier
  estado o país, no sólo donde hay cobertura.

## Lo que se encontró antes de empezar

| Qué | Dónde | Efecto sin señal |
|---|---|---|
| El estilo del mapa se descarga cada vez que se abre: un JSON en GitHub | `MapConstants.OSM_STYLE_URL`, `MovementMap.android.kt` | Si no hay copia en la caché de MapLibre, no carga |
| Las capas del recorrido, la ruta y el punto propio se crean **dentro** del callback del estilo | `MovementMap.android.kt`, `MapLayers.setup` | Sin estilo no hay capas: no se dibuja nada, aunque la grabación siga bien |
| La falla sólo se anota en el log | `addOnDidFailLoadingMapListener` | Nadie se entera de por qué el mapa está en blanco |
| Las imágenes salen de `tile.openstreetmap.org` (calles) y de Esri (satélite) | `osm_style.json`, `sat_style.json` | Sus condiciones no permiten descargarlas para uso sin conexión: el slice 3 necesita otra fuente |
| La grabación no usa la red: GPS y base local | `AndroidLocationRepository`, SQLDelight | Nada: grabar ya funciona sin señal |
| `hazlosano-tracker` descargaba la zona de cada ruta, en dos estilos | `MapLibreOfflineRepository.kt` | Referencia para el slice 3, no código a copiar |

## Slices

### Slice 1 — el recorrido se ve siempre, haya o no mapa de fondo

**Alcance.**
- Un estilo mínimo **dentro del app** (sólo un fondo liso) para cuando el de internet no carga.
- Si el estilo de internet falla, el mapa pasa a ese estilo y monta encima las mismas capas: recorrido,
  ruta seguida, punto propio, marcas de inicio y fin.
- Un aviso sobre el mapa que diga por qué no hay calles, para que el fondo liso no parezca un error.
- Al volver a abrir la pantalla con señal, vuelve a intentar el estilo de internet.

**Decisiones.**
- **Respaldo, no reemplazo:** con señal, o con el estilo ya en la caché de MapLibre, todo queda como
  hoy. Sólo cambia lo que pasa cuando hoy no se ve nada.
- **Las capas se montan igual con cualquier estilo:** el código que hoy vive en el callback del estilo
  de internet pasa a una sola función que usan los dos.
- **Lo que decide qué estilo usar es lógica pura** (cargando, de internet, de respaldo), probada con
  pruebas unitarias. MapLibre no corre en Robolectric: el resto se prueba en el emulador con los datos
  apagados.
- El mapa existe sólo en Android; las otras plataformas siguen con su texto.

**Criterios de aceptación.**
- Sin red y sin caché (app recién instalada), el tracker muestra el aviso y, al grabar, el recorrido.
- Con red, el mapa sale como hoy y sin aviso.
- El texto del aviso viene de `strings.xml`, en español y en inglés.
- Prueba E2E en el emulador con los datos apagados.

### Slice 2 — vuelve el mapa al volver la señal

Mientras el tracker está abierto con el estilo de respaldo, el app escucha cuándo vuelve la red y
carga el de internet sin que haya que salir y entrar. El recorrido no se pierde al cambiar de estilo.

**Decisiones.**
- **Sólo con internet comprobado** (`NET_CAPABILITY_VALIDATED`): Android prueba que la red llega de
  verdad a internet. Una antena sin datos o un Wi-Fi con portal no disparan el reintento, que dejaría
  el mapa sin estilo mientras MapLibre espera.
- **Si el reintento falla, se vuelve a pedir el respaldo.** Cambiar de estilo quita el anterior: sin
  esto, un reintento fallido dejaría el mapa en blanco.
- **El aviso sigue hasta que el estilo de internet carga**, no hasta que vuelve la red.
- Lo que escucha la red (`InternetWatcher`) se prueba con Robolectric; la lógica, con pruebas
  unitarias; el cambio de estilo de verdad, en el emulador quitando el modo avión.

**Criterios de aceptación.**
- Con el aviso de sin señal en pantalla, quitar el modo avión carga el estilo de internet y quita el
  aviso sin salir del tracker.
- Una red sin internet comprobado no dispara nada.
- Un reintento fallido deja el fondo de respaldo, no el mapa en blanco.

### Slice 3 — el mapa de una región, descargado una vez

Un archivo PMTiles de una región de 50 km de radio, recortado con `pmtiles extract` del mapa de
OpenStreetMap que publica Protomaps y puesto como *release* de `HazloSano-MapStyles`. El app lo baja
entero, con señal, y lo guarda. Sin señal, el mapa sale de ese archivo con calles y veredas.

- **MapLibre sólo lee PMTiles desde la 11.8** (el proyecto usa la 11.5.1), y su gestor sin conexión no
  descarga desde un PMTiles: por eso se baja el archivo entero en vez de pedazos.
- **Sin conexión tiene que ser local todo lo que pide el estilo:** el archivo del mapa, el estilo, las
  fuentes de las etiquetas y los íconos.
- Un archivo en el repositorio no puede pasar de 100 MB; uno en una *release* puede pesar hasta 2 GB.
- MapLibre lee un PMTiles guardado en el teléfono (`pmtiles://file:///ruta/absoluta`), no uno dentro
  del APK: los assets no permiten leer por pedazos, que es como se lee un PMTiles.

**Cuánto pesa** (medido el 2026-11-18 con `pmtiles extract --dry-run`, que calcula sin descargar, sobre
el mapa de Protomaps del 2026-11-17; llega hasta el zoom 15 y MapLibre amplía de ahí en adelante):

| Área | Pedazos | Archivo |
|---|---|---|
| Región de 50 km de radio | 9 920 | **14 MB** |
| Región de 100 km de radio | 36 224 | 42 MB |
| Un estado completo (unos 540 × 600 km) | 162 217 | 177 MB |

Una región de 50 km pesa menos que un minuto de video grabado con el teléfono: bajarla entera con
señal es razonable, y cabe de sobra en una *release*.

**A qué versión de MapLibre subir** (revisado el 2026-11-17; el proyecto usa la 11.5.1):

| Versión | Qué cambia para este app |
|---|---|
| 11.13.0, la última de la 11 | Trae PMTiles. Sin cambios que rompan dentro de la 11 |
| 12.x | Sube el mínimo de Android a la API 23; el app pide 24, así que no le afecta |
| 13.x (13.7.1) | El paquete `android-sdk` dibuja con Vulkan; OpenGL queda en `android-sdk-opengl`. Cambian los métodos síncronos de `GeoJsonSource` (el app no los usa). Trae relieve con sombras y por color, y desde la 13.3 caché para PMTiles |

Recomendación: **11.13 para este slice**, el salto más corto que trae PMTiles. Pasar a la 13 con
`android-sdk-opengl` cuando el slice 5 necesite el relieve: Vulkan en un teléfono económico es un
riesgo que no hace falta correr para leer un archivo.

### Slice 4 — cualquier zona, en cualquier país

Que quien use el app en otro estado o país baje su propia zona: el área de una ruta más un margen, o
lo que se ve en el mapa. Como MapLibre no descarga pedazos de un PMTiles, el app tendría que armar su
propio archivo pidiendo sólo los pedazos de la zona a un mapa del mundo en un servidor propio
(Cloudflare R2 o parecido), o elegir entre regiones ya recortadas.

Antes de empezar:
- **Decisión del usuario:** abrir la cuenta del almacenamiento. Cuesta unos pocos dólares al mes.

### Slice 5 — elegir el estilo del mapa

Calles y relieve, con curvas de nivel, desde los mismos datos. Satélite sólo con un proveedor cuya
licencia lo permita.

## Fuera de alcance

- Mapa en iOS, escritorio y web.
- Satélite sin conexión sin una licencia que lo permita.
- Navegación giro a giro.

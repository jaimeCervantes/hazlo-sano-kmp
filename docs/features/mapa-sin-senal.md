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

### Slice 3 — el mapa de una región, descargado una vez

Un archivo PMTiles de una región de 50 km de radio, recortado con `pmtiles extract` del mapa de
OpenStreetMap que publica Protomaps y puesto como *release* de `HazloSano-MapStyles`. El app lo baja
entero, con señal, y lo guarda. Sin señal, el mapa sale de ese archivo con calles y veredas.

- **MapLibre sólo lee PMTiles desde la 11.8** (el proyecto usa la 11.5.1), y su gestor sin conexión no
  descarga desde un PMTiles: por eso se baja el archivo entero en vez de pedazos.
- **Sin conexión tiene que ser local todo lo que pide el estilo:** el archivo del mapa, el estilo, las
  fuentes de las etiquetas y los íconos.
- Un archivo en el repositorio no puede pasar de 100 MB; uno en una *release* puede pesar hasta 2 GB.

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

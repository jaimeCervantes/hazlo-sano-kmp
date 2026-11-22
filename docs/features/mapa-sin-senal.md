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
- **Un estilo que no carga en 10 s cuenta como falla** (`MapBackgroundState.LOAD_TIMEOUT`). Sin red,
  MapLibre 11.13 no avisa que falló: guarda la petición hasta que vuelva la red. Lo descubrió la E2E
  del 2026-11-20. El plazo cubre también la red que dice tener internet y no trae nada.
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
- Un reintento fallido deja el fondo de respaldo, no el mapa en blanco. Un reintento que no carga en
  10 s también.

### Slice 3 — el mapa de una región, descargado una vez

Un archivo PMTiles de una región de 50 km de radio, recortado con `pmtiles extract` del mapa de
OpenStreetMap que publica Protomaps y puesto como *release* de `HazloSano-MapStyles`. El app lo baja
entero, con señal, y lo guarda. Sin señal, el mapa sale de ese archivo con calles y veredas.

**Decisiones.**
- **Publicado:** release `mapa-region-20261117` de `HazloSano-MapStyles`, archivo `region.pmtiles`
  (14 296 342 bytes). La URL y el tamaño van juntos en `MapConstants`; al publicar otra región, se
  cambian los dos.
- **Se baja desde Ajustes**, sección «Mapa sin señal»: es algo que se hace una vez, con señal, no en
  el tracker. Sólo sale donde hay mapa (Android).
- **Con el mapa de la región guardado, el mapa lo usa primero**, haya señal o no. Usarlo sólo cuando
  falla el de internet no sirve en el cerro: la red puede decir que hay internet sin traer nada, y la
  copia del estilo de internet en la caché carga igual, sin calles. Si el de la región no carga, se
  sigue como sin él.
- **Nunca queda un archivo a medias donde el mapa lo buscaría**: se baja a un `.part` y sólo se
  renombra si pesa exactamente lo publicado. Que el archivo pese eso es lo que dice «está guardado».
- **La descarga sigue al salir de Ajustes**: corre en un alcance que vive lo que el proceso.
- **El estilo y las fuentes vienen en el APK** (`app/shared/src/androidMain/assets/map/`): el estilo
  `light` de `@protomaps/basemaps` 5.7.2 en español, sin las capas que piden íconos (flechas de un
  sentido, escudos de carretera, puntos de interés), y tres pesos de Noto Sans en los rangos de
  latín y puntuación (812 KB, licencia OFL al lado).
- **MapLibre pasa a la 11.13.5** y se quita `android-plugin-annotation-v9`, que nada usaba.

**Cómo se regenera el estilo.** `npm install @protomaps/basemaps@5.7.2` en una carpeta aparte y un
script de Node que llama a `layers("protomaps", namedFlavor("light"), { lang: "es" })`, quita las capas
con `icon-image` o patrones (a `places_locality` sólo le quita el ícono, que sale por debajo del zoom
8), pone `"glyphs": "asset://map/fonts/{fontstack}/{range}.pbf"`, la fuente
`"url": "pmtiles://{{REGION_FILE_URL}}"` y renombra las fuentes sin espacios (`NotoSans-Regular`):
el nombre se vuelve parte de la ruta del asset.

**Criterios de aceptación.**
- Ajustes ofrece bajarlo diciendo cuánto pesa, enseña el avance, dice cuando está guardado y deja
  borrarlo; si falla, deja reintentar.
- Un corte a la mitad no deja nada que el mapa intente abrir.
- Con el archivo guardado, el tracker sin señal muestra calles y veredas, sin aviso.
- Prueba E2E en el emulador: bajarlo, cerrar el app, modo avión, abrir el tracker.

**Lo que este slice no resuelve.** Fuera de la región, con el archivo guardado, el mapa muestra el
fondo del estilo y el recorrido, sin calles, aunque haya señal. Elegir el mapa según la zona es del
slice 4. Mientras, borrar el mapa en Ajustes devuelve el de internet.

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

### Slice 4 — elegir entre regiones ya recortadas

Que quien use el app en otro estado o país baje su zona. Había dos caminos: que el app arme su propio
archivo pidiendo los pedazos de cualquier zona a un mapa del mundo en un servidor propio (Cloudflare
R2 o parecido, unos dólares al mes), o **elegir entre regiones ya recortadas y publicadas gratis como
*releases*. El usuario eligió las regiones ya recortadas** (2026-11-21).

**Decisiones.**
- **Un índice publicado**, `regiones.json` en la rama principal de `HazloSano-MapStyles` (junto a los
  estilos de internet): de cada región su id, su nombre, su caja y los enlaces y tamaños de sus calles
  y, si las tiene, de su relieve (altura y curvas). Sumar una región es publicarla y añadirla al índice,
  sin otra versión del app.
- **El app trae una copia del índice** (`assets/map/regiones.json`) y guarda la última que bajó: Ajustes
  nunca sale vacío, ni la primera vez sin red. El índice se pone al día al abrir Ajustes; sin red, o si
  llega mal, se queda el que había.
- **Una región que no cuadra se salta**: el id decide la carpeta donde se escribe en el teléfono y el
  índice viene de internet, así que sólo se aceptan minúsculas, números y guiones, enlaces https,
  tamaños positivos y cajas derechas.
- **Cada región en su carpeta**, `maps/<id>/`, con nombres fijos (`region.pmtiles`, `relieve.pmtiles`,
  `curvas.pmtiles`). Los archivos sueltos de antes del índice se mudan a la carpeta de la primera
  región, la que eran: no se vuelve a bajar nada.
- **El mapa usa la región donde se está**: la primera bajada (en el orden del índice) cuya caja
  contiene el punto que se mira (la ubicación en el tracker, el centro del recorrido en el detalle de
  una salida). **Fuera de todas, el de internet**, que sí tiene calles: antes, con la región bajada, el
  mapa salía de ella en cualquier lado, sin calles. Sin ubicación todavía, la primera bajada.
- **Ajustes:** una tarjeta por región, con su nombre, sus calles y, ya bajadas ellas, su relieve. El
  estilo «Relieve» se elige si alguna tiene su relieve bajado; cada región lo dibuja si tiene el suyo.
- **Publicadas** (con visto bueno del usuario):
  - «Tezonapa y Cosolapa»: las de los slices 3 y 5.
  - «Orizaba, Perote y Xalapa», release `orizaba-perote-xalapa-20261121`: la caja oeste -97.575, sur
    18.75, este -96.625, norte 19.65, que cubre Orizaba (sus 500 escalones y el cerro del Borrego), el
    Pico de Orizaba, el Cofre de Perote, Perote y Xalapa. Calles 19 183 264 bytes (Protomaps del
    2026-11-21), altura 24 639 572 y curvas 3 275 675.

**Cómo se suma una región** (fuera del repositorio, con el CLI `pmtiles`):
```
pmtiles extract https://build.protomaps.com/<fecha>.pmtiles region.pmtiles --bbox=<oeste,sur,este,norte> --maxzoom=15
pmtiles extract https://download.mapterhorn.com/planet.pmtiles relieve.pmtiles --bbox=<oeste,sur,este,norte>
python -I tools/map-data/contour_tiles.py relieve.pmtiles curvas.mbtiles
pmtiles convert curvas.mbtiles curvas.pmtiles
```
Se publican los tres en una *release* de `HazloSano-MapStyles`, y la región se añade a `regiones.json`
del repositorio y a la copia del app (`BundledRegionCatalogTest` comprueba que la copia trae lo
publicado).

**Criterios de aceptación.**
- Ajustes enseña las regiones del índice, cada una con su nombre, lo que pesa y su avance, y deja
  bajar y borrar cada una por separado.
- Sin red y recién instalado, Ajustes enseña las regiones que trae el app.
- El mapa usa la región donde se está; lejos de las bajadas, el de internet.
- Lo que ya estaba bajado antes del índice sigue funcionando sin volver a bajarlo.
- Prueba E2E: con la región bajada pero lejos de ella, el mapa pasa al de internet.

### Slice 5 — elegir el estilo del mapa: calles o relieve

Con el mapa de la región guardado, Ajustes ofrece bajar el relieve de la misma región: sombras del
terreno y curvas de nivel cada 20 m. Con él guardado, se elige el estilo del mapa, «Calles» o
«Relieve». Satélite queda fuera por ahora (decisión del usuario, 2026-11-21).

**Lo que había que corregir del plan.** Decía «desde los mismos datos», y no puede ser: el mapa de
Protomaps no trae alturas. El relieve sale de otra fuente, la altura del terreno. Tampoco hace falta
subir MapLibre a la 13: la capa de sombras (`hillshade`) con altura codificada «terrarium» ya está en
la 11.13. Lo que ninguna versión hace es sacar curvas de nivel de la altura (la propuesta para
MapLibre Native se cerró en mayo de 2026), así que las curvas se calculan antes y se publican ya
hechas.

**Decisiones.**
- **De dónde sale la altura:** el mapa de alturas del mundo que publica Mapterhorn como PMTiles (WebP
  «terrarium», 512 px, hasta el zoom 12), recortado con `pmtiles extract` igual que el de la región.
  En México viene de Copernicus GLO-30 (30 m), con licencia libre que permite redistribuirlo citando
  la fuente; el estilo lo cita como «© Mapterhorn · Copernicus GLO-30».
- **Las curvas, calculadas una vez en la computadora** con `tools/map-data/contour_tiles.py` (sólo
  numpy y Pillow): suaviza la altura, calcula las curvas de cada pedazo del zoom 12 con cuadrados
  marchantes, las simplifica y las guarda como teselas vectoriales (capa `contours`, propiedad `ele`
  en metros). MapLibre las amplía en los zooms de más cerca. Las cerradas de menos de unos 180 m de
  vuelta se descartan.
- **Dónde se publica:** release `relieve-region-20261121` de `HazloSano-MapStyles`, con
  `relieve.pmtiles` (21 797 239 bytes, la altura) y `curvas.pmtiles` (3 111 608 bytes). URL y tamaño
  de cada uno van juntos (desde el slice 4, en el índice de regiones).
- **Dos archivos, una sola descarga:** la altura es imagen y las curvas son vectores, y un PMTiles
  guarda un solo tipo. `FileOfflineMapRepository` baja una lista de archivos; cuenta como guardado con
  todos, y al reintentar baja sólo los que faltan.
- **El estilo de relieve es el de la región con capas añadidas** (`assets/map/relief_layers.json`):
  las sombras y las curvas justo encima del agua y debajo de calles y edificios; las alturas de las
  curvas debajo de todas las demás etiquetas. Se insertan al pedir el estilo, no en una copia entera,
  para que regenerar el de la región no deje al relieve con una copia vieja.
- **Qué curvas según el zoom:** desde el 12 las de cada 100 m; desde el 14 las de cada 20 m y la
  altura de las de cada 100 m.
- **Si el de relieve no carga, quedan las calles:** se pide el de la región, y de ahí sigue como
  siempre (`MapStyle.RELIEF` → `REGION` → `ONLINE` → `FALLBACK`).
- **El mapa cambia de estilo sin cerrarse** si termina una descarga o se elige otro estilo con el mapa
  abierto: el primer estilo sale de lo guardado y lo elegido, y si eso cambia se vuelve a empezar.
- **El estilo elegido se guarda** con los demás ajustes (`map_style`), sin migración.

**Cómo se regenera** (fuera del repositorio, con el CLI `pmtiles` de go-pmtiles):
```
pmtiles extract https://download.mapterhorn.com/planet.pmtiles relieve.pmtiles --bbox=<oeste,sur,este,norte>
python -I tools/map-data/contour_tiles.py relieve.pmtiles curvas.mbtiles
pmtiles convert curvas.mbtiles curvas.pmtiles
```
La misma caja que el mapa de la región: `pmtiles show region.pmtiles` la da en `bounds`.

**Criterios de aceptación.**
- Con el mapa de la región guardado, Ajustes ofrece el relieve diciendo cuánto pesa (24 MB), enseña
  el avance, dice cuando está guardado y deja borrarlo; si falla, deja reintentar.
- Con el relieve guardado, Ajustes deja elegir «Calles» o «Relieve», y la elección se recuerda.
- Con «Relieve», sin señal, el mapa muestra sombras y curvas debajo de calles, recorrido y ruta.
- Un corte en cualquiera de los dos archivos no deja nada que el mapa intente abrir.
- Prueba E2E en el emulador: bajar los dos mapas, elegir «Relieve», cerrar el app, modo avión, abrir
  el tracker.

**Lo que este slice no resuelve.** El relieve es sólo de la región publicada; el de otras zonas es
parte del slice 4, que tendrá que recortar también la altura y calcular las curvas de cada zona.
Elegir el estilo desde el mapa mismo, sin ir a Ajustes, queda para después.

**Publicado** (2026-11-21, con visto bueno del usuario): release `relieve-region-20261121`, con los dos
archivos con los tamaños y sha256 de arriba; los enlaces públicos responden sin cuenta. Para quitarla:
borrar la release y su etiqueta.

## Fuera de alcance

- Mapa en iOS, escritorio y web.
- Satélite sin conexión sin una licencia que lo permita.
- Navegación giro a giro.

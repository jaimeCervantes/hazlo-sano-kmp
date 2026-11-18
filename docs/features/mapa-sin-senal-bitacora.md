# Bitácora — el mapa sirve donde no hay señal

## 2026-11-17 — Slice 1: el recorrido se ve siempre, haya o no mapa de fondo

**Objective.** Que sin señal y sin copia del estilo de internet, el mapa no quede en blanco: que pase
a un fondo liso que viene dentro del app, dibuje encima el recorrido, la ruta y el punto propio, y
diga por qué no hay calles.

**Decisions + rationale.**
- **Respaldo, no reemplazo.** Con señal, o con el estilo ya en la caché de MapLibre, todo sigue como
  antes. Sólo cambia el caso que antes dejaba la pantalla en blanco.
- **La decisión es lógica común (`MapBackgroundState`)** y el código de Android sólo conecta MapLibre
  con ella: pide un estilo, avisa cuando carga y cuando falla. Las reglas:
  - se pide primero el de internet;
  - si falla **antes** de cargar, se pide el de respaldo;
  - una falla después de cargar no cambia nada (es la revalidación de la copia de la caché);
  - el respaldo se pide una sola vez.
- **Las capas se montan con el mismo callback sobre los dos estilos** (`showLoadedStyle`). El código
  que había dentro del callback del estilo de internet no se movió ni se reindentó: así el cambio en
  Android, que MapLibre no deja probar en la computadora, queda en ocho líneas.
- **El estilo de respaldo va escrito en `MapConstants`** (un fondo `#F2EFE9`, el tono de la tierra en
  el de calles), no en un archivo: no depende de la red ni de leer nada.
- **El aviso va arriba, debajo de las métricas**, y no abajo con los de desvío y «llevas parado»:
  arriba lo que describe el estado, abajo lo que pide hacer algo. Sólo el tracker lo muestra; el
  detalle de una salida o de una ruta también usa el respaldo, pero sin aviso.
- **`OverlayNotice`, componente atómico nuevo.** El aviso de desvío y el de «llevas parado» repetían
  la misma forma; con el de sin señal iban a ser tres copias, así que los tres lo usan.

**Hallazgos.**
- MapLibre sólo lee PMTiles desde la 11.8, y su gestor sin conexión no descarga de un PMTiles. Lee un
  PMTiles guardado en el teléfono (`pmtiles://file:///…`), no uno dentro del APK. El roadmap se
  ajustó: el slice 3 baja el archivo de una región entero.

**Files touched.**
- `app/shared/src/commonMain/`: `feature/movement/ui/MapBackgroundState.kt` (nuevo),
  `feature/movement/ui/MovementMap.kt`, `core/util/map/MapConstants.kt`,
  `core/ui/components/atomic/OverlayNotice.kt` (nuevo), `feature/movement/tracker/ui/TrackerScreen.kt`,
  `composeResources/values{,-en}/strings.xml`.
- `app/shared/src/androidMain/.../MovementMap.android.kt`; `jvmMain`, `jsMain`, `iosMain`: el
  parámetro nuevo.
- Pruebas: `commonTest/.../MapBackgroundStateTest.kt` (nuevo), `jvmTest/.../TrackerScreenTest.kt`,
  `app/e2e/.../OfflineMapTest.kt` (nuevo), `app/e2e/.../HazloSanoApp.kt` (prender y apagar la red,
  leer el registro del mapa).
- Docs: `docs/features/mapa-sin-senal.md`, `features/mapa_sin_senal.feature`, `docs/pruebas.md`.

**Key commands.**
```
.\gradlew.bat :app:shared:jvmTest --tests "*TrackerScreenTest" --tests "*MapBackgroundStateTest"
.\gradlew.bat :app:e2e:compileDebugKotlin :app:androidApp:compileDebugKotlin
.\gradlew.bat changeCoverage "-PchangeCoverage.base=chore/pruebas-y-cobertura"
.\gradlew.bat :app:shared:check
```

**Validation results.**
- 6 pruebas unitarias de `MapBackgroundState` y 3 de pantalla nuevas, en verde.
- `changeCoverage` contra `chore/pruebas-y-cobertura`: **81.3 %** (52 de 64). Sin cubrir: las 8 líneas
  de `MovementMap.android.kt` que hablan con MapLibre (las cubre la E2E) y las 4 del aviso de desvío,
  que ya no tenía prueba de pantalla.
- **Pendiente: la E2E `OfflineMapTest` en el emulador.** La primera corrida se cortó por falta de
  memoria en la computadora antes de empezar las pruebas. Además de comprobar el escenario, dirá si
  MapLibre avisa la falla sin red; si no avisara, hace falta un plazo de espera propio.

**Deviations.** El aviso sólo sale en el tracker, no en el detalle de una salida o de una ruta.

**Follow-ups.**
- Correr `OfflineMapTest` cuando haya memoria.
- `libs.maplibre.annotation` está en las dependencias de `app/shared` y nada lo usa.

**Recap.** Sin señal el mapa ya no queda en blanco: muestra un fondo liso con el recorrido, la ruta
y el punto propio encima, y el tracker dice por qué no hay calles. Falta confirmarlo en el emulador.

**Próximos pasos (opciones).**
- Slice 2: que el mapa vuelva al volver la señal.
- Correr la E2E del slice 1 (pendiente del usuario: memoria libre en la computadora).

## 2026-11-17 — Slice 2: vuelve el mapa al volver la señal

**Objective.** Con el fondo de respaldo en pantalla, que el mapa con calles vuelva solo cuando vuelve
internet, sin salir del tracker, y que el recorrido siga dibujado.

**Decisions + rationale.**
- **Sólo con internet comprobado** (`NET_CAPABILITY_VALIDATED`). Una antena sin datos o un Wi-Fi con
  portal están conectados pero no llegan a internet: reintentar ahí quitaría el respaldo y dejaría el
  mapa sin estilo mientras MapLibre espera.
- **`InternetWatcher`** escucha la red por defecto y avisa en el hilo principal, una vez por cada vez
  que una red vuelve a tener salida comprobada. Android entrega los cambios en un hilo suyo, y quien
  escucha toca el mapa. `InternetBackEffect` lo arranca y lo detiene con la pantalla.
- **Si el reintento falla, se vuelve a pedir el respaldo.** Pedir un estilo quita el anterior; la
  regla de "falla" pasó de "antes de cargar el primero" a "mientras no se vea el de internet".
- **El aviso sigue hasta que el estilo de internet carga**, no hasta que vuelve la red.
- Las capas se vuelven a montar con el mismo callback del slice 1, con los puntos que ya había: el
  recorrido no se pierde al cambiar de estilo.
- **`InternetBackEffect` se prueba componiéndolo sin pantalla** en Robolectric: una composición con
  un `AbstractApplier` que no dibuja basta para que corran sus efectos. No hizo falta añadir
  herramientas de prueba.

**Hallazgo (para el slice 3).** Revisadas las versiones de MapLibre: 11.13 trae PMTiles sin cambios
que rompan; 13.x cambia a Vulkan por defecto. Anotado en el roadmap, con la recomendación de 11.13.

**Files touched.**
- `app/shared/src/commonMain/.../feature/movement/ui/MapBackgroundState.kt` (`onInternetBack`, la
  regla de falla).
- `app/shared/src/androidMain/.../core/network/InternetWatcher.kt` (nuevo),
  `.../feature/movement/ui/MovementMap.android.kt` (una línea).
- Pruebas: `commonTest/.../MapBackgroundStateTest.kt` (6 nuevas),
  `androidHostTest/.../core/network/InternetWatcherTest.kt` (6, nuevo),
  `androidHostTest/.../core/network/InternetBackEffectTest.kt` (1, nuevo),
  `app/e2e/.../OfflineMapTest.kt` (quitar el modo avión).
- Docs: `features/mapa_sin_senal.feature`, `docs/features/mapa-sin-senal.md`.

**Key commands.**
```
.\gradlew.bat :app:shared:jvmTest --tests "*MapBackgroundStateTest"
.\gradlew.bat :app:shared:testAndroidHostTest --tests "*InternetWatcherTest"
.\gradlew.bat :app:shared:testAndroidHostTest --tests "*InternetBackEffectTest"
.\gradlew.bat :app:e2e:compileDebugKotlin :app:androidApp:compileDebugKotlin
.\gradlew.bat changeCoverage "-PchangeCoverage.base=HEAD"
.\gradlew.bat :app:shared:check
```

**Validation results.**
- 13 pruebas nuevas en verde (6 de la lógica, 7 de Robolectric).
- `changeCoverage` contra el commit del slice 1: **96.3 %** (26 de 27). Sin cubrir, la línea que
  conecta el escucha con el mapa, que cubre la E2E.
- La primera versión de las pruebas tenía comas en el nombre y la guarda `CommonTestNamesTest` la
  rechazó (iOS no las acepta); se quitaron.
- `changeCoverage` corrió completas las pruebas de JVM (536) y de Robolectric de `app/shared`, en
  verde. **`:app:shared:check` se cortó por falta de memoria en la computadora**: quedan sin correr
  para este slice las pruebas de navegador, la compilación de iOS y `koverVerify`.
- **Pendiente: la E2E en el emulador**, junto con la del slice 1 (falta memoria libre).

**Deviations.** Ninguna.

**Follow-ups.**
- Correr `OfflineMapTest` completa (3 pruebas) en el emulador.
- Con señal muy débil pero comprobada, el reintento puede dejar el mapa sin estilo hasta que MapLibre
  se rinda (sus esperas son de segundos). Si en el cerro se nota, que el reintento baje primero el
  estilo y sólo lo cambie cuando lo tenga.

**Recap.** Sin señal el mapa muestra el respaldo con el recorrido; al volver internet comprobado
vuelve el mapa con calles sin salir del tracker. Las dos cosas faltan de confirmar en el emulador.

**Próximos pasos (opciones).**
- Slice 3: el mapa de la región, descargado una vez (subir MapLibre a 11.13, generar el PMTiles).
- Pendiente del usuario: memoria libre para la E2E, y permiso para descargar la herramienta `pmtiles`.

## 2026-11-18 — Medición para el slice 3: cuánto pesa el mapa de una región

Con permiso del usuario se bajó `pmtiles` 1.31.2 de su *release* oficial (fuera del repositorio) y se
midió con `extract --dry-run`, que calcula el archivo sin descargarlo: **14 MB** una región de 50 km
de radio, 42 MB una de 100 km, 177 MB un estado completo. La tabla quedó en el roadmap, slice 3.

```
pmtiles extract https://build.protomaps.com/20261117.pmtiles zona.pmtiles --bbox=<oeste,sur,este,norte> --dry-run
```

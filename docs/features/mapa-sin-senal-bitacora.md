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

## 2026-11-18 — Slice 3: el mapa de la región, descargado una vez

**Objective.** Que con el mapa de la región bajado una vez, con señal, el tracker muestre calles y
veredas en el cerro sin señal.

**Lo publicado (con visto bueno del usuario).** Release `mapa-region-20261117` en
`jaimeCervantes/HazloSano-MapStyles`, con `region.pmtiles`: 14 296 342 bytes, sha256
`0d1f2b17…f025eb`, recortado del mapa de Protomaps del 2026-11-17 hasta el zoom 15. El enlace público
responde sin cuenta. Para quitarlo: borrar la release y su etiqueta en GitHub; el app dejaría de
poder bajarlo (los que ya lo tienen lo siguen usando).

**Decisions + rationale.**
- **El mapa de la región va primero, haya señal o no.** Usarlo sólo cuando falla el de internet no
  arreglaba el caso del cerro: con la copia del estilo en la caché, el de internet «carga» sin red y
  se ve sin calles. `MapBackgroundState` pide REGION → ONLINE → FALLBACK, y una falla con el de la
  región en pantalla no cambia nada.
- **Desde Ajustes**, porque se hace una vez y con señal. La sección sólo sale donde hay mapa.
- **`OfflineMapRepository` en `core`**, con su estado (`Missing`, `Downloading`, `Ready`, `Failed`,
  `Unavailable`). Reemplaza un contrato viejo del mismo nombre, traído de `hazlosano-tracker`, por
  ruta y con callbacks, que nada usaba.
- **`FileOfflineMapRepository` en `androidMain`**, con Ktor: baja a `region.pmtiles.part` y sólo
  renombra si pesa exactamente lo publicado. Un archivo de otro tamaño es de otra versión y cuenta
  como sin bajar.
- **Uno por proceso**, con un alcance propio: los ajustes piden la descarga y el mapa mira si
  terminó, y la descarga sigue al salir de Ajustes.
- **El estilo y las fuentes, en los assets del APK.** El estilo se completa con la ruta del archivo
  al pedirlo (`pmtiles://file:///…`); las fuentes se leen con `asset://`. Las capas que piden íconos
  se quitaron porque no hay sprite sin señal; a la de los nombres de pueblos sólo se le quitó el
  punto que sale por debajo del zoom 8.
- **MapLibre 11.5.1 → 11.13.5**, la última de la 11; se quitó `android-plugin-annotation-v9`.

**Files touched.**
- `core`: `domain/feature/movement/model/OfflineMap.kt` (nuevo),
  `domain/feature/movement/repository/OfflineMapRepository.kt` (contrato nuevo).
- `app/shared/src/commonMain/`: `feature/movement/ui/MapBackgroundState.kt` (REGION),
  `data/movement/map/OfflineMapRepositoryFactory.kt` (nuevo), `core/util/map/MapConstants.kt`,
  `feature/settings/` (ViewModel, fábrica, pantalla), `composeResources/values{,-en}/strings.xml`.
- `app/shared/src/androidMain/`: `data/movement/map/FileOfflineMapRepository.kt` y su fábrica
  (nuevos), `feature/movement/ui/RegionStyle.kt` (nuevo), `MovementMap.android.kt`,
  `assets/map/region_style.json` y `assets/map/fonts/` (nuevos).
- `jvmMain`, `jsMain`, `iosMain`: la fábrica, que devuelve `UnavailableOfflineMap`.
- `gradle/libs.versions.toml`, `app/shared/build.gradle.kts`.
- Pruebas: `core/.../OfflineMapStateTest.kt` (nuevo), `commonTest/.../MapBackgroundStateTest.kt`
  (4 nuevas), `commonTest/.../SettingsViewModelTest.kt` (2), `jvmTest/.../SettingsScreenTest.kt` (5),
  `androidHostTest/.../FileOfflineMapRepositoryTest.kt` (14, nuevo),
  `androidHostTest/.../RegionStyleTest.kt` (4, nuevo), `app/e2e/.../OfflineMapTest.kt` (1),
  `app/e2e/.../HazloSanoApp.kt` (`downloadRegionMap`).
- Docs: `docs/features/mapa-sin-senal.md`, `features/mapa_sin_senal.feature`, `docs/pruebas.md`.

**Key commands.**
```
.\gradlew.bat :app:shared:jvmTest --tests "*MapBackgroundStateTest" --tests "*SettingsScreenTest" --tests "*SettingsViewModelTest" --tests "*AppearanceTest"
.\gradlew.bat :app:shared:testAndroidHostTest --tests "*FileOfflineMapRepositoryTest" --tests "*RegionStyleTest"
.\gradlew.bat :app:androidApp:compileDebugKotlin :app:e2e:compileDebugKotlin
.\gradlew.bat :core:jvmTest --tests "*OfflineMapStateTest"
.\gradlew.bat changeCoverage "-PchangeCoverage.base=HEAD"
.\gradlew.bat :core:check
.\gradlew.bat :app:shared:check
.\gradlew.bat :app:shared:testAndroidHostTest --tests "*FileOfflineMapRepositoryTest" --tests "*SettingsViewModelTest"
```

**Validation results.**
- Todas las pruebas nuevas en verde: 4 de core, 4 + 2 de la lógica común, 5 de pantalla, 18 de
  Robolectric.
- `changeCoverage` contra el commit anterior: **85.7 %** (138 de 161). Sin cubrir: la fábrica de
  Android (el objeto único), las líneas de `MovementMap.android.kt` que hablan con MapLibre (las
  cubre la E2E) y el cableado de la pantalla de ajustes con su ViewModel.
- `:core:check`: la primera corrida falló en `koverVerify` (96.9 % contra el mínimo de 97): los
  cuatro estados sin datos no los tocaba ninguna prueba de `core`. La regla de cuándo se puede
  empezar una descarga pasó del repositorio de Android a `OfflineMapState.acceptsDownload`, con su
  prueba en `core`; después, en verde.
- El estilo pasa el validador de MapLibre (`@maplibre/maplibre-gl-style-spec` 23, `validateStyleMin`).
- La primera versión de `RegionStyleTest` falló en Windows: la ruta del archivo con `\` rompía el
  JSON. `regionStyleJson` recibe ahora la ruta del teléfono como texto.
- **`:app:shared:check` se cortó por falta de memoria** mientras compilaba, antes de correr pruebas.
  Sin correr completos para este slice: las pruebas de navegador, la compilación de iOS y
  `koverVerify` de `app/shared`.
- **Pendiente: la E2E en el emulador** (ahora 4 en `OfflineMapTest`). Es la única que comprueba que
  MapLibre 11.13.5 abre el PMTiles y las fuentes de los assets.

**Deviations.** Fuera de la región, con el archivo guardado, el mapa no muestra calles aunque haya
señal (ver el roadmap). La sección no avisa de esto; borrar el mapa devuelve el de internet.

**Follow-ups.**
- Correr `:app:shared:check` y `OfflineMapTest` con memoria libre.
- Probar en el teléfono: bajar el mapa en Ajustes, poner el modo avión y abrir el tracker.
- Slice 4: elegir el mapa según la zona, para que fuera de la región vuelva el de internet.

**Recap.** El mapa de la región está publicado y el app lo baja desde Ajustes; con él guardado, el
tracker lo usa primero, con o sin señal. Falta verlo en el emulador o en el teléfono.

**Próximos pasos (opciones).**
- Correr la E2E y el `check` (pendiente: memoria libre).
- Slice 4: cualquier zona, y elegir el mapa según dónde se está.

## 2026-11-20 — Primera corrida de la E2E: sin red MapLibre no avisa, plazo propio de 10 s

**Objective.** Correr lo pendiente de los slices 1 a 3: `:app:shared:check` y las 4 pruebas de
`OfflineMapTest`, que nunca habían corrido por falta de memoria.

**Resultados de la primera corrida.**
- `:app:shared:check`: en verde, con `koverVerify`.
- `OfflineMapTest`: **2 de 4 en verde**.
  - **Slice 3, en verde.** Con el mapa de la región bajado y el modo avión, el mapa carga el estilo
    de la región con 77 capas, en 0.4 s, y MapLibre no se queja del PMTiles ni de las fuentes. Era lo
    único que faltaba ver en un dispositivo.
  - **Con señal, en verde.** El estilo de internet carga en 1.8 s.
  - **Slice 2, en rojo, por un fallo real.** Sin red, el app pidió el estilo de internet y en 50 s no
    llegó ni la carga ni la falla. Al volver la red, MapLibre bajó el estilo. **MapLibre 11.13 no
    avisa que falló sin red**: guarda la petición hasta que vuelve. Sin aviso no se pide el respaldo,
    y el mapa queda sin estilo y sin aviso, justo lo que el slice 1 venía a quitar. Es lo que la
    bitácora del slice 1 dejó previsto: «si no avisara, hace falta un plazo de espera propio».
  - **Slice 1, en rojo, por un fallo de la prueba.** El toque en «Empezar una salida» se perdió
    mientras la pantalla todavía cambiaba, y el tracker no se abrió. El mapa no llegó a entrar.

**Decisions + rationale.**
- **Cada estilo pedido tiene 10 s para cargar**, y si no, cuenta como falla
  (`MapBackgroundState.LOAD_TIMEOUT`). Medido en el emulador: la región carga en 0.4 s y el de
  internet, con señal, en 1.8 s; 10 s deja margen para señal lenta. El plazo cubre también el caso
  del cerro que el slice 2 dejó como riesgo: una red que dice tener internet y no trae nada.
- **El plazo de un estilo ya reemplazado no corta al siguiente.** Cada petición lleva un número; si
  MapLibre avisa que falló la región y se pide la de internet, el plazo viejo no cuenta.
- **La lógica sigue siendo común.** El estado recibe cómo esperar un plazo
  (`scheduleTimeout`). Android le pasa el alcance de corrutinas de la composición, que corre en el
  hilo principal y se cancela cuando el mapa sale de pantalla: un plazo vencido nunca toca un mapa ya
  destruido. Las pruebas comunes vencen los plazos a mano y prueban la cancelación con tiempo virtual.
- **`tapUntil` sigue esperando si el botón ya no está**: el toque sí llegó y la pantalla nueva sólo
  tarda. Antes el reintento esperaba al botón que ya no estaba y fallaba. `openTracker` lo usa para
  «Empezar una salida».
- **`minBound` de `app/shared` sube de 69 a 70**: la cobertura está en 70.8 %.

**Files touched.**
- `app/shared/src/commonMain/.../feature/movement/ui/MapBackgroundState.kt`: el plazo y
  `CoroutineScope.scheduleTimeout`.
- `app/shared/src/androidMain/.../feature/movement/ui/MovementMap.android.kt`: le pasa el alcance.
- `app/shared/src/commonTest/.../feature/movement/ui/MapBackgroundStateTest.kt`: 7 pruebas nuevas.
- `app/e2e/.../HazloSanoApp.kt`: `tapUntil` y `openTracker`.
- `app/shared/build.gradle.kts`: `minBound(70)`.
- Docs: `docs/features/mapa-sin-senal.md`, `features/mapa_sin_senal.feature`.

**Key commands.**
```
.\gradlew.bat :app:shared:check
.\gradlew.bat :app:e2e:pixel6Api35DebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.hazlosano.e2e.OfflineMapTest" --rerun
.\gradlew.bat :app:shared:jvmTest --tests "*MapBackgroundStateTest"
.\gradlew.bat :app:androidApp:compileDebugKotlin :app:e2e:compileDebugKotlin
.\gradlew.bat changeCoverage "-PchangeCoverage.base=HEAD"
.\gradlew.bat :app:shared:koverLog
.\gradlew.bat :app:shared:koverVerify
```

**Validation results.**
- `MapBackgroundStateTest`: 23 en verde, 7 nuevas.
- `changeCoverage` contra el commit del slice 3: la primera vez **53.8 %**, en rojo; las 6 líneas que
  lanzaban el plazo en Android sólo las cubre la E2E. Esas líneas pasaron a
  `CoroutineScope.scheduleTimeout`, con sus pruebas. Después, **83.3 %** (10 de 12); sin cubrir, las
  2 líneas de `MovementMap.android.kt` que le pasan el alcance. Corrió completas las pruebas de JVM y
  de Robolectric de `app/shared`, en verde.
- `koverVerify` en verde con el mínimo nuevo, y `:app:shared:check` completo con el arreglo, en verde.
- **La segunda corrida de `OfflineMapTest`, con el arreglo, la detuvo Claude Code por falta de memoria
  en la computadora**, cuando ya había compilado e instalado el APK. No se relanzó. Falta ver en verde
  los slices 1 y 2.

**Deviations.** Ninguna con lo acordado: el plazo propio estaba previsto desde el slice 1.

**Follow-ups.**
- Correr `OfflineMapTest` (las 4) con memoria libre.
- Probar en el teléfono: bajar el mapa en Ajustes, poner el modo avión y abrir el tracker.
- Slice 4: elegir el mapa según la zona.

**Recap.** La E2E comprobó que el mapa de la región funciona en un dispositivo, y destapó que sin red y
sin él el mapa se quedaba sin estilo. Con el plazo de 10 s pasa al respaldo; falta verlo en el emulador.

## 2026-11-20 — El plazo en verde en el emulador, y la prueba en el teléfono

**Objective.** Ver en verde los slices 1 y 2 con el plazo de 10 s, y probar el mapa sin señal en el
teléfono de verdad, con sus datos y su caché.

**Segunda corrida de `OfflineMapTest`: 3 de 4 en verde.**
- **Slice 1, en verde.** Recién instalado y sin red: se pide el de internet, a los 10.03 s se pide el
  respaldo y carga en 62 ms. Al volver la red en el `tearDown`, se reintenta el de internet.
- **Slice 2, en verde.** Lo mismo, y al quitar el modo avión el de internet carga en 3.8 s y el aviso
  se va.
- **Con señal, en verde.**
- **Slice 3, en rojo, otra vez por la prueba.** Al reabrir el tracker, «Empezar una salida» se volvió
  a dibujar entre encontrarlo y tocarlo (`StaleObjectException` en `tapUntil`). El mapa no llegó a
  entrar; en la primera corrida esta misma prueba pasó.

**Prueba en el teléfono.** Se instaló encima el APK de debug de `b1f8b00`, que guarda los datos, y
antes se respaldó la base (el checksum es igual al del teléfono). Los pasos se dieron por `adb`, sin
tocar «Iniciar»; al terminar, el modo avión quedó apagado y la pantalla vuelve a apagarse sola.
- **Sin red y sin el mapa de la región**, el estilo de internet sale de la copia de MapLibre en 82 ms,
  sin aviso. Es lo previsto («respaldo, no reemplazo»). El respaldo a los 10 s sólo pasa sin esa copia,
  como recién instalado, y eso lo cubre la E2E: en el teléfono no se ve sin borrar la caché. Con la
  copia, sólo hay teselas de lo que ya se vio con señal: una salida abierta antes se ve con calles; una
  zona nueva, o el zoom 16 del tracker, no tendría.
- **La descarga en Ajustes**: 11 s por wifi, «Guardado.», el archivo con sus 14 296 342 bytes.
- **Con el mapa bajado, el app cerrada y sin red**, se pide el de la región y carga en 68 ms con 77
  capas, sin quejas de MapLibre. En el detalle de una salida se ven calles, veredas, los nombres de los
  pueblos (las fuentes de los assets) y el recorrido encima; con zoom 16, más allá del máximo del
  archivo, se siguen dibujando.
- **Con señal y el mapa bajado** también se pide el de la región, como manda el slice 3.
- **Con el APK optimizado** (`assembleBenchmark` de `d864198`, R8), instalado encima y con otro
  respaldo antes, R8 no rompió nada:
  - sin red, el mapa de la región carga con 77 capas, en el detalle y en el tracker;
  - borrar y volver a bajar el mapa funciona, en 9 s;
  - el app abre en 0.7 s, contra 2.6 a 3.8 s del de debug.

**Decisions + rationale.**
- **`tapUntil` aguanta que el botón se vaya al tocarlo**: anota la `StaleObjectException` y el
  siguiente intento lo busca otra vez.
- **Prender el modo avión a mano pide esperar**: la red tarda unos segundos en irse. La primera mirada
  sin red en el teléfono se hizo a los 4 s y no contó; se repitió esperando `Active default network:
  none` en `dumpsys connectivity`, como hace `setNetwork` en la E2E.

**Files touched.**
- `app/e2e/.../HazloSanoApp.kt`: `tapUntil`.

**Key commands.**
```
.\gradlew.bat :app:androidApp:assembleDebug
adb install -r C:\Users\HP\HazloSano-apks\hazlosano-1.0-2026-11-20-b1f8b00.apk
adb exec-out run-as com.hazlosano cat databases/hazlosano.db > hazlosano.db
adb shell cmd connectivity airplane-mode enable
adb logcat -d -s MovementMap:I
.\gradlew.bat :app:e2e:pixel6Api35DebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.hazlosano.e2e.OfflineMapTest" --rerun
```

**Validation results.**
- Segunda corrida de `OfflineMapTest`: 3 de 4, arriba.
- Tercera corrida, con `tapUntil` arreglado: **4 de 4 en verde**. El toque no se volvió a perder,
  así que el arreglo no llegó a usarse. Slice 1: respaldo a los 10.02 s. Slice 2: el de internet
  vuelve en 2.2 s. Slice 3: el de la región, 77 capas, en 0.2 s.
- En el slice 3 también se vio que el plazo se cancela al salir el mapa de pantalla. Se pidió el de
  internet, se pasó a Ajustes a bajar el mapa y en más de 10 s no se pidió el respaldo: el plazo no
  tocó un mapa ya destruido.

**Deviations.** Ninguna.

**Follow-ups.**
- Slice 4: elegir el mapa según la zona.
- En el cerro, con el mapa de la región bajado: ver el tracker con GPS de verdad.

**Recap.** `OfflineMapTest`, 4 de 4 en verde. El plazo de 10 s funciona en el emulador: recién
instalado y sin red, el mapa pasa al respaldo con el recorrido y vuelve a las calles con la red. En el teléfono, el mapa de la región se
baja en segundos y sin red dibuja calles y veredas con el recorrido encima.

## 2026-11-21 — Slice 5: elegir el estilo del mapa, calles o relieve

**Objective.** Con el mapa de la región guardado, bajar el relieve de la misma región (sombras del
terreno y curvas de nivel cada 20 m) y elegir en Ajustes «Calles» o «Relieve». Satélite queda fuera
por ahora, como pidió el usuario. Antes, `feat/mapa-sin-senal` se fusionó a `main` por fast-forward
(`f5a8726`, 54 commits, sin push), y el slice sigue en la misma rama.

**Decisions + rationale.**
- **El relieve sale de otra fuente**, no «de los mismos datos» como decía el plan: el mapa de
  Protomaps no trae alturas. La altura es la de Mapterhorn (PMTiles, WebP «terrarium», 512 px, hasta
  el zoom 12); en México viene de Copernicus GLO-30, con licencia libre que permite redistribuirla
  citando la fuente. Recortada a la caja de la región: 200 pedazos, 21 797 239 bytes.
- **MapLibre se queda en la 11.13**: ya trae la capa `hillshade` y lee «terrarium». Ninguna versión
  saca curvas de la altura (la propuesta para MapLibre Native se cerró en mayo), así que se calculan
  antes: `tools/map-data/contour_tiles.py`, con sólo numpy y Pillow (el clasificador de permisos no
  dejó bajar e instalar otras herramientas). Lee el PMTiles de altura, suaviza, saca las curvas de cada
  pedazo del zoom 12 con cuadrados marchantes, las une y simplifica, y escribe teselas vectoriales
  (capa `contours`, propiedad `ele`). De 3 a 3617 m, 132 pedazos, 3 111 608 bytes; tarda 2 minutos.
- **Los circulitos se quedan.** Se probó descartar las curvas cerradas de menos de 10 pixeles de
  vuelta (unos 180 m): bajó de 3.14 a 3.11 MB. En ese terreno kárstico son hondonadas y lomitas de
  verdad, no ruido.
- **Dos archivos, una descarga:** un PMTiles guarda un solo tipo de pedazo, y la altura es imagen y
  las curvas vectores. `FileOfflineMapRepository` baja ahora una lista de `MapFile`: avance sobre el
  total, guardado sólo con todos, y al reintentar baja sólo los que faltan. El de la región sigue con
  un archivo (constructor de antes).
- **El estilo de relieve = el de la región + `assets/map/relief_layers.json`**, insertado al pedirlo:
  sombras y curvas justo encima de la última capa de agua; las alturas de las curvas, antes de la
  primera etiqueta. Desde el zoom 12 las curvas de cada 100 m; desde el 14 las de cada 20 m y las
  alturas («600 m»).
- **`MapStyle.RELIEF` cae a `REGION`** si no carga (o no carga en 10 s): quedan las calles.
  `firstMapStyle(regionReady, reliefReady, preferencia)` decide el primero.
- **El mapa cambia de estilo sin cerrarse**: el primero sale de lo guardado y lo elegido
  (`collectAsState`), y si cambia se vuelve a empezar. El bloque que monta las capas al cargar se
  quedó donde estaba; el mapa guarda «cómo pedirle estilos» cuando MapLibre lo tiene listo.
- **La preferencia** es `MapStylePreference` en `core` (`STREETS`, `RELIEF`), guardada como
  `map_style` en la tabla de ajustes, sin migración.
- **Ajustes:** con la región guardada sale la tarjeta del relieve (la misma de la región,
  parametrizada); con el relieve guardado, el grupo «Estilo del mapa».

**Files touched.**
- `core`: `MapStylePreference.kt` (nuevo), `AppSettingsRepository.kt`; prueba `MapStylePreferenceTest`.
- `app/shared` datos: `SqlDelightAppSettingsRepository.kt`, `AppSettingsRepositoryProvider.kt`,
  `FileOfflineMapRepository.kt`, `OfflineMapRepositoryFactory*.kt` (común, Android, iOS, JS, JVM),
  `MapConstants.kt`.
- `app/shared` mapa: `MapBackgroundState.kt`, `MovementMap.android.kt`, `RegionStyle.kt`,
  `assets/map/relief_layers.json` (nuevo).
- `app/shared` Ajustes: `SettingsViewModel.kt`, `SettingsViewModelFactory.kt`, `SettingsScreen.kt`,
  `strings.xml` (español e inglés).
- Pruebas: `MapBackgroundStateTest`, `SettingsViewModelTest`, `AppearanceTest`, `SettingsScreenTest`,
  `AppSettingsMigrationTest`, `FileOfflineMapRepositoryTest`, `ReliefStyleTest` y
  `OfflineMapRepositoryFactoryTest` (nuevas); E2E: `OfflineMapTest`, `HazloSanoApp.kt`.
- `app/shared/build.gradle.kts`: `minBound(71)`.
- `tools/map-data/contour_tiles.py` (nuevo).
- Docs: `docs/features/mapa-sin-senal.md` (slice 5), `features/mapa_sin_senal.feature`.

**Key commands.**
```
pmtiles extract https://download.mapterhorn.com/planet.pmtiles relieve.pmtiles --bbox=<caja de la región> --dry-run
pmtiles extract https://download.mapterhorn.com/planet.pmtiles relieve.pmtiles --bbox=<caja de la región>
python -I tools/map-data/contour_tiles.py relieve.pmtiles curvas.mbtiles
pmtiles convert curvas.mbtiles curvas.pmtiles
.\gradlew.bat :core:jvmTest --tests "*MapStylePreferenceTest"
.\gradlew.bat :app:shared:jvmTest --tests "*MapBackgroundStateTest" --tests "*SettingsScreenTest" --tests "*SettingsViewModelTest" --tests "*AppearanceTest" --tests "*AppSettingsMigrationTest"
.\gradlew.bat :app:shared:testAndroidHostTest --tests "*FileOfflineMapRepositoryTest" --tests "*ReliefStyleTest" --tests "*RegionStyleTest" --tests "*OfflineMapRepositoryFactoryTest"
.\gradlew.bat :app:androidApp:compileDebugKotlin :app:e2e:compileDebugKotlin
.\gradlew.bat changeCoverage
.\gradlew.bat :core:check
.\gradlew.bat :app:shared:check
.\gradlew.bat :app:shared:koverLog :core:koverLog
.\gradlew.bat :app:shared:koverVerify
.\gradlew.bat :app:androidApp:assembleDebug
```

**Validation results.**
- Pruebas nuevas en verde: 3 de `core`, 4 del estado del mapa, 2 del ViewModel, 6 de pantalla, 1 de
  la base, 4 de la descarga en dos archivos, 7 del estilo de relieve y 3 de la fábrica.
- `changeCoverage` contra `main`: la primera vez **67.9 %**, en rojo: el bloque que monta las capas,
  movido de lugar, contaba como cambiado, y faltaban la fábrica y el cableado de Ajustes. Se dejó el
  bloque donde estaba y se probaron los otros dos: **88.0 %** (168 de 191). Sin cubrir, 22 líneas de
  `MovementMap.android.kt`, que sólo cubre la E2E, y una de `FileOfflineMapRepository.kt` (la
  cancelación).
- `:core:check` y `:app:shared:check` en verde. Cobertura: `core` 97.2 %, `app/shared` 71.7 %, y su
  `minBound` sube de 70 a 71.
- **En el teléfono, sin red** (APK de debug, base respaldada antes en
  `C:\Users\HP\HazloSano-respaldos\2026-11-21-antes-de-relieve\`; los dos archivos copiados a mano
  con `adb push` y `run-as`, porque aún no están publicados): Ajustes enseña la tarjeta del relieve
  guardada y el grupo de estilos; con «Relieve», el detalle de una salida pide `RELIEF` y carga con 81
  capas (77 + 4) en 0.4 s, sin quejas de MapLibre. Se ven las sombras y las curvas de cada 100 m; con
  zoom 15, las de cada 20 m y las alturas, debajo de calles y recorrido.
- **La E2E del relieve no ha corrido**: necesita bajar los archivos de la release, que todavía no se
  publica.

**Deviations.**
- Satélite fuera, por decisión del usuario.
- Se editó una prueba con un script de Python en vez de con Edit, contra `CLAUDE.md`; el resto, con
  Edit.

**Follow-ups.**
- Publicar la release `relieve-region-20261121` (espera el visto bueno del usuario) y correr
  `OfflineMapTest` en el emulador.
- Elegir el estilo desde el mapa mismo, sin ir a Ajustes.
- Slice 4: recortar también la altura y calcular las curvas de cada zona.

**Recap.** El relieve está hecho y probado en el teléfono sin red: sombras del terreno y curvas cada
20 m sobre el mapa de la región, elegibles en Ajustes. Falta publicar sus dos archivos para que el app
los baje solo, y con eso correr la E2E.

**Próximos pasos (opciones).**
- **Pendiente del usuario:** visto bueno para publicar la release del relieve (25 MB en dos archivos).
- Probar en el cerro con «Relieve».
- Slice 4: cualquier zona. Antes, decidir lo del almacenamiento (Cloudflare R2, unos dólares al mes) o
  regiones ya recortadas en *releases*.

## 2026-11-21 — El relieve publicado, la E2E en verde, y el estilo se pedía dos veces

**Objective.** Publicar el relieve con el visto bueno del usuario y correr la E2E del slice 5.

**Lo publicado.** Release `relieve-region-20261121` en `HazloSano-MapStyles`, con `relieve.pmtiles`
(21 797 239 bytes, sha256 `f4ca5628…7dbc85`) y `curvas.pmtiles` (3 111 608 bytes, sha256
`3e07fc75…f0dd3e`), con la atribución de Mapterhorn y Copernicus en las notas. Se subió con la API de
GitHub y la llave del administrador de credenciales de git, sin imprimirla. Los enlaces públicos
responden sin cuenta con el tamaño exacto. Para quitarla: borrar la release y su etiqueta.

**Validation results.**
- `OfflineMapTest`: **5 de 5 en verde**. La del relieve bajó los dos mapas de las releases públicas (el
  relieve en 14 s), eligió «Relieve» y, sin red, cargó el estilo de relieve con 81 capas.
- En el registro, al abrir el tracker **se pedía el estilo dos veces seguidas** (y en una prueba, otra
  vez el de la región ya cargado, que lo recarga). Antes del slice 5 era una vez. El efecto que empieza
  el mapa volvía a correr sin que cambiara lo elegido. Arreglo: se recuerda con qué se empezó y sólo
  se vuelve a empezar si cambia. Se añadió al registro, en depuración, «se crea la vista del mapa»:
  con él se vio que la vista se crea una vez, así que era el efecto y no otra vista. Segunda corrida:
  **5 de 5 y una petición por mapa**. En el teléfono, igual.

**Files touched.** `MovementMap.android.kt`.

**Key commands.**
```
bash publish.sh   (fuera del repositorio: crea la release y sube los dos archivos)
.\gradlew.bat :app:e2e:pixel6Api35DebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.hazlosano.e2e.OfflineMapTest" --rerun
```

**Recap.** El relieve está publicado y el app lo baja solo; la E2E de los slices 1 a 3 y 5 está en
verde, y el mapa ya no pide su estilo dos veces.

**Próximos pasos (opciones).** Slice 4 con regiones ya recortadas, como eligió el usuario.

## 2026-11-21 — Slice 4: elegir entre regiones ya recortadas

**Objective.** Que se pueda bajar más de una región, cada una con sus calles y su relieve, y que el
mapa use la región donde se está. El usuario eligió las regiones ya recortadas y publicadas en
*releases* (gratis) en vez de un almacenamiento propio, y pidió como primera región nueva «Orizaba,
Perote y Xalapa», que incluya la ruta de los 500 escalones del cerro del Borrego. Su región sale en el
índice como «Tezonapa y Cosolapa», el nombre que eligió.

**Lo publicado (con visto bueno del usuario).**
- Release `orizaba-perote-xalapa-20261121`: `region.pmtiles` (19 183 264 bytes, sha256 `222e5940…5d66d42`,
  Protomaps del 2026-11-21 hasta el zoom 15), `relieve.pmtiles` (24 639 572, `295984b5…e0464bd`) y
  `curvas.pmtiles` (3 275 675, `ff02f46a…2d433a29`). Caja: oeste -97.575, sur 18.75, este -96.625,
  norte 19.65. Altura de 109 a 5588 m (la cima del Pico de Orizaba sale más baja por el suavizado).
- `regiones.json` en la rama principal de `HazloSano-MapStyles` (commit `882954de`), idéntico a la
  copia del app.
- Para quitarlos: borrar la release y su etiqueta, y el archivo del repositorio. Un app que ya los
  bajó los sigue usando.

**Decisions + rationale.**
- **Índice publicado y copia en el app**: sumar regiones sin otra versión del app, y Ajustes nunca
  vacío sin red. Se pone al día al abrir Ajustes.
- **Validar cada región del índice**: el id es la carpeta donde se escribe (sólo minúsculas, números
  y guiones), enlaces https, tamaños positivos, cajas derechas. Una que no cuadra se salta.
- **Nombres de archivo fijos por región** (`maps/<id>/region.pmtiles`, `relieve.pmtiles`,
  `curvas.pmtiles`): el índice sólo da enlaces y tamaños, no nombres.
- **Los archivos sueltos de antes se mudan** a la carpeta de la primera región al abrir el app.
- **Qué región usa el mapa** (`regionFor` en `core`, `chooseMap` en común): la primera bajada que
  contiene el punto que se mira; fuera de todas, el de internet. El punto es la ubicación en el
  tracker y el centro del recorrido en el detalle de una salida; sin ubicación, la primera bajada. Si
  al llegar la ubicación cambia la región, el mapa vuelve a empezar con la que toca.
- **`OfflineMapsSection.kt`**: la sección de Ajustes salió de `SettingsScreen.kt`, que pasaba de 400
  líneas. Una tarjeta por región.
- **E2E**: Ajustes tiene ahora una tarjeta por región, así que la prueba busca el botón dentro de la
  tarjeta por el nombre. Y el emulador trae de fábrica una ubicación en California, fuera de toda
  región: las pruebas de los slices 3 y 5 ponen el GPS en Tezonapa con un proveedor de prueba
  (`cmd location providers`), y la nueva del slice 4 lo pone en la Ciudad de México.

**Files touched.**
- `core`: `MapRegion.kt` y `RegionMaps.kt` (nuevos); prueba `MapRegionTest`.
- `app/shared` común: `RegionCatalog.kt` y `MapChoice.kt` (nuevos), `OfflineMapRepositoryFactory.kt`
  (índice y descargas por región), `MapBackgroundState.kt` (sin `firstMapStyle`), `MapConstants.kt`
  (el enlace del índice en vez del mapa único), `SettingsViewModel.kt`, `SettingsViewModelFactory.kt`,
  `SettingsScreen.kt`, `OfflineMapsSection.kt` (nuevo), `strings.xml` (español e inglés).
- `app/shared` Android: `FileRegionCatalogRepository.kt` y `FileOfflineRegionMaps.kt` (nuevos),
  `FileOfflineMapRepository.kt` (sin el constructor de un archivo), las fábricas de cada plataforma,
  `MovementMap.android.kt`, `assets/map/regiones.json` (nuevo).
- Pruebas nuevas: `RegionCatalogTest`, `MapChoiceTest`, `FileRegionCatalogRepositoryTest`,
  `FileOfflineRegionMapsTest`, `BundledRegionCatalogTest`; rehechas: `SettingsViewModelTest`,
  `SettingsScreenTest`, `OfflineMapRepositoryFactoryTest`. E2E: `OfflineMapTest`, `HazloSanoApp.kt`.
- Docs: roadmap (slice 4), `features/mapa_sin_senal.feature`.

**Key commands.**
```
pmtiles extract https://build.protomaps.com/20261121.pmtiles region.pmtiles --bbox=-97.575,18.75,-96.625,19.65 --maxzoom=15
pmtiles extract https://download.mapterhorn.com/planet.pmtiles relieve.pmtiles --bbox=-97.575,18.75,-96.625,19.65
python -I tools/map-data/contour_tiles.py relieve.pmtiles curvas.mbtiles
pmtiles convert curvas.mbtiles curvas.pmtiles
bash publish.sh; bash publish-catalog.sh   (fuera del repositorio)
.\gradlew.bat :core:jvmTest --tests "*MapRegionTest"
.\gradlew.bat :app:shared:jvmTest --tests "*RegionCatalogTest" --tests "*MapChoiceTest" --tests "*MapBackgroundStateTest" --tests "*SettingsScreenTest" --tests "*SettingsViewModelTest" --tests "*AppearanceTest"
.\gradlew.bat :app:shared:testAndroidHostTest --tests "*FileOfflineMapRepositoryTest" --tests "*FileRegionCatalogRepositoryTest" --tests "*FileOfflineRegionMapsTest" --tests "*BundledRegionCatalogTest" --tests "*OfflineMapRepositoryFactoryTest" --tests "*ReliefStyleTest" --tests "*RegionStyleTest"
.\gradlew.bat :app:androidApp:compileDebugKotlin :app:e2e:compileDebugKotlin
.\gradlew.bat changeCoverage
.\gradlew.bat :core:check
.\gradlew.bat :app:shared:check
.\gradlew.bat :app:androidApp:assembleDebug
```

**Validation results.**
- Pruebas nuevas en verde: 6 de `core`, 6 del índice, 5 de la elección del mapa, 5 de la copia del
  índice, 7 de las descargas por región, 4 del índice que trae el app, 3 de la fábrica; 11 del
  ViewModel y 20 de pantalla de Ajustes.
- `changeCoverage` contra `main`: **90.1 %** (347 de 385). Sin cubrir, sobre todo el mapa de Android,
  que sólo cubre la E2E.
- `:core:check` falló una vez: la cobertura de `core` bajó a 96.7 %, debajo de su mínimo de 97, porque
  nadie construía `MapRegion` en las pruebas de `core`. Con una prueba más: 97.2 %, en verde.
  `:app:shared:check` en verde, 71.9 % (el mínimo sigue en 71).
- **En el teléfono** (base respaldada antes en `C:\Users\HP\HazloSano-respaldos\2026-11-21-antes-de-regiones\`):
  - los tres archivos sueltos pasaron solos a `maps/tezonapa-cosolapa/`, sin bajarse otra vez;
  - el tracker pide el relieve de esa región, con 81 capas;
  - Ajustes enseña las dos regiones y el estilo;
  - Orizaba bajó de la release nueva: calles en 4 s y relieve en 6 s, con sus tamaños exactos;
  - el índice publicado se leyó sin avisos.
- Las calles de Orizaba (Protomaps del 2026-11-21) traen las mismas capas que las de Tezonapa y que
  pide el estilo.
- **La E2E con regiones no terminó**: Claude Code la detuvo por falta de memoria en la computadora.
  No se relanzó.

**Deviations.** El arreglo del estilo pedido dos veces quedó en el mismo commit del slice 4: los dos
tocan el mismo bloque de `MovementMap.android.kt`.

**Follow-ups.**
- Correr `OfflineMapTest` (6 pruebas) con memoria libre. Ahí se ve también si el GPS de prueba de
  `cmd location` le llega a Play Services; si no, las pruebas de los slices 3 y 5 pedirán el de
  internet y fallarán.
- Ver en el mapa la región de Orizaba estando ahí (o con una salida de ahí).
- Más regiones: el usuario elige cuáles; cada una es una release y una línea en el índice.
- Elegir el estilo desde el mapa, sin ir a Ajustes.

**Recap.** El mapa sin señal ya no es de una sola zona: Ajustes ofrece las regiones del índice
publicado, cada una con sus calles y su relieve, y el mapa usa la región donde se está, o el de
internet lejos de todas. Hay dos regiones publicadas, y lo que el usuario ya tenía siguió sirviendo
sin bajarlo otra vez.

**Próximos pasos (opciones).**
- **Pendiente del usuario:** liberar memoria y pedir que corra la E2E, y decidir qué regiones siguen.
- Probar en el cerro.

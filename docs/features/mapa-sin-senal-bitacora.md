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

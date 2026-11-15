# Bitácora — cada cambio llega con sus pruebas, y se puede comprobar

Append-only. Cada entrada es un slice.

## 2026-11-15 — Slice 1: medir

**Objective.** Saber cuánto código cubren las pruebas, impedir que baje, y poder preguntar "¿qué de lo
que cambié quedó sin probar?" con un comando.

**Decisions + rationale.**
- **Kover 0.9.9** en `:core` y `:app:shared`, con reporte conjunto en la raíz (`kover(projects.…)`).
  Mide las pruebas de JVM y de Android de cada módulo.
- **Exclusiones**, sólo lo que no escribimos: `com.hazlosano.data.db.shared`, `*Queries*`, `*Entity`,
  `HazloSanoDatabase*` (SQLDelight), `hazlosano.app.shared.generated.resources` (Compose),
  `ComposableSingletons` y `@Preview`. Sin ellas `app/shared` salía en 57.2 % con 8580 líneas; con
  ellas, 57.5 % con 6320.
- **Umbral que sólo sube** con `koverVerify` (corre dentro de `check`): `core` 75, `app/shared` 57.
- **`changeCoverage`** como plugin de un `build-logic` incluido, en Kotlin y con pruebas propias: lee
  `git diff -U0` contra el `merge-base` con la rama base (más los archivos sin seguir), lee el XML de
  Kover y cruza las líneas. Mide `commonMain` y `jvmMain` de `core` y `app/shared`; el resto sale
  como "sin medir". Base y mínimo por propiedad: `-PchangeCoverage.base`, `-PchangeCoverage.minimum`.
- **Nombres en inglés.** Empecé con `coberturaDelCambio`/`CoberturaDelCambioPlugin`; el usuario
  corrigió que el código del repo va en inglés. Renombrado a `changeCoverage`, `ChangeCoveragePlugin`,
  paquete `com.hazlosano.buildlogic.coverage`. Mensajes, comentarios y docs siguen en español.
- **El paquete no puede llamarse `build`.** El primer paquete, `com.hazlosano.build`, creaba una
  carpeta `build/` que el `.gitignore` (`**/build/`) ignora: el código del plugin nunca habría llegado
  a git. Lo delató el propio `changeCoverage`, que no listaba esos archivos como nuevos.

**Files touched.**
- nuevo: `build-logic/` (`settings.gradle.kts`, `build.gradle.kts`, `ChangedLines.kt`,
  `KoverLines.kt`, `ChangeCoverage.kt`, `ChangeCoveragePlugin.kt` y tres pruebas), `docs/pruebas.md`.
- `settings.gradle.kts` (`includeBuild("build-logic")`), `build.gradle.kts`, `core/build.gradle.kts`,
  `app/shared/build.gradle.kts`, `gradle/libs.versions.toml`.
- `AGENTS.md`: sección "Testing and coverage (mandatory)", comandos y checklist.
- `features/pruebas_y_cobertura.feature`: el escenario del umbral con los números medidos.

**Key commands.**
```
.\gradlew.bat koverXmlReport koverHtmlReport
.\gradlew.bat koverVerify
.\gradlew.bat :core:koverVerify          # con minBound(76) a propósito: falla, y se devolvió a 75
.\gradlew.bat -p build-logic test --rerun
.\gradlew.bat changeCoverage
.\gradlew.bat changeCoverage "-PchangeCoverage.base=perf/arranque-rapido"
.\gradlew.bat test :core:check :app:shared:check :server:test :app:desktopApp:check :app:webApp:check --continue
```

**Validation results.**
- Reporte de partida (líneas):

  | | Cubiertas | Total | % |
  |---|---|---|---|
  | `core` | 799 | 1060 | **75.4 %** |
  | `app/shared` | 3636 | 6320 | **57.5 %** |
  | — común (`commonMain`) | 3618 | 5601 | 64.6 % |
  | — Android (`androidMain`) | 0 | 670 | **0 %** |
  | — escritorio (`jvmMain`) | 15 | 46 | 32.6 % |
  | conjunto | 4658 | 7380 | 63.1 % |

- `koverVerify` pasa; con el mínimo de `core` en 76 falla con
  `lines covered percentage is 75.377400, but expected minimum is 76`.
- `build-logic`: 13/13 (`ChangeCoverageTest` 6, `ChangedLinesTest` 5, `KoverLinesTest` 2).
- `changeCoverage` contra `main` (las cuatro ramas apiladas): **243 de 330 líneas, 73.6 % → falla**.
  Sin cubrir, sobre todo: `TrackerScreen.kt` (diálogo de batería, 42 líneas), `MainScreen.kt` (9),
  `InterruptedRecordingRecovery.kt` (9), `App.kt` (6), `InProcessRecordingController.kt` (4) y los
  providers. Sin medir: los `actual` de Android, iOS y web, `MainActivity`, el generador del perfil.
- `changeCoverage` contra `perf/arranque-rapido` (sólo este slice): sin líneas medidas → pasa; lista
  `build-logic/` como sin medir.
- Suite completa con `koverVerify` dentro de `check`: BUILD SUCCESSFUL.

**Deviations.** Ninguna sobre el roadmap, salvo el renombrado.

**Follow-ups.**
- **Las ramas apiladas no cumplen su propia regla** (73.6 % contra `main`). Antes del PR a `main` hay
  que cubrir lo listado arriba; casi todo es Compose (`TrackerScreen`, `MainScreen`) y providers, que
  se prueban en `jvmTest`.
- `build-logic` no lo mide Kover: sus pruebas son la red. Se puede añadir más adelante.

**Recap.** La cobertura se mide, no puede bajar, y `changeCoverage` dice qué líneas de un cambio
quedaron sin probar. La primera medición real ya encontró 87 líneas de las ramas anteriores sin
pruebas.

**Próximos pasos (opciones).**
- Cerrar el hueco de las ramas apiladas para que pasen `changeCoverage` contra `main`.
- Slice 2: los huecos de `core`.
- Slice 3: Robolectric, para que Android deje de estar en 0 %.

## 2026-11-15 — Cerrar el hueco de las ramas apiladas

**Objective.** Que lo cambiado por `chore/upgrade-kmp-deps`, `fix/grabacion-sin-perdidas`,
`chore/icono-launcher` y `perf/arranque-rapido` pase `changeCoverage` contra `main` antes del PR.

**Decisions + rationale.**
- **`TrackerScreen` recibe el ViewModel y el `BatteryExemption` por parámetro**, con los de siempre
  por defecto. Así se compone entera en `jvmTest` con dobles. `TrackerScreenTest`: Iniciar con ahorro
  de batería activo graba y muestra el diálogo; «Permitir» llama al sistema; «Ahora no» no; sin
  ahorro no se ofrece; una salida recuperada se anuncia. Antes sólo se probaba el ViewModel.
- **Los providers reciben la base por parámetro** (`recordingCheckpoint(database)`,
  `batteryExemptionOffers(database)`, `resolveInterruptedRecordingUseCase(checkpoint, sessions, clock)`),
  con `DatabaseProvider.getOrNull()` por defecto. `RecordingWiringTest` prueba el cableado sin base
  (web) y con una base SQLite en memoria: una salida que murió hace dos horas acaba en el historial.
- **`AppStartupTest`, prueba de humo del app entero** en la JVM: `App()` pinta Inicio y la barra de
  pilares. Necesita `DatabaseProvider` inicializado, que es global: al principio contaminó
  `SessionRecordingTest` (corría después en la misma JVM, empezó a escribir en esa base y falló dos
  pruebas). Arreglo: `DatabaseProvider.resetForTests()` (interno) en un `finally`.
- `DesktopPermissionsTest`: en escritorio ni hay ahorro de batería ni permiso de sueño.
  `PermisoEnSuenoTest` suma el contenedor `SleepScreen`.

**Files touched.**
- shared main: `TrackerScreen.kt`, `RecordingCheckpointProvider.kt`,
  `BatteryExemptionOffersProvider.kt`, `InterruptedRecordingRecovery.kt`, `DatabaseProvider.kt`,
  `app/shared/build.gradle.kts` (`minBound` 57 → 66).
- shared jvmTest (nuevos): `AppStartupTest.kt`, `data/movement/RecordingWiringTest.kt`,
  `feature/DesktopPermissionsTest.kt`, `feature/movement/tracker/ui/TrackerScreenTest.kt`;
  `PermisoEnSuenoTest.kt` (+1).
- docs: `docs/pruebas.md` (mínimo de `app/shared`).

**Key commands.**
```
.\gradlew.bat :app:shared:jvmTest --tests "*AppStartupTest*" --tests "*RecordingWiringTest*" --tests "*DesktopPermissionsTest*" --tests "*PermisoEnSuenoTest*" --tests "*TrackerScreenTest*"
.\gradlew.bat :app:shared:jvmTest
.\gradlew.bat changeCoverage
.\gradlew.bat :app:shared:koverXmlReport :core:koverXmlReport
.\gradlew.bat koverVerify
.\gradlew.bat test :core:check :app:shared:check :server:test :app:desktopApp:check :app:webApp:check --continue
.\gradlew.bat :app:androidApp:compileDebugKotlin
```

**Validation results.**
- 16 pruebas nuevas, todas en verde (`AppStartupTest` 1, `RecordingWiringTest` 5,
  `DesktopPermissionsTest` 1, `PermisoEnSuenoTest` +1, `TrackerScreenTest` 4… más las 4 ya
  existentes de `PermisoEnSuenoTest`).
- `changeCoverage` contra `main`: **73.6 % → 99.1 %** (329 de 332). Quedan 3 líneas de
  `TrackerScreen`: el ViewModel por defecto y dos que corren tras la espera de 5 s del aviso.
- `app/shared`: **57.5 % → 66.7 %**; `minBound` sube a 66. `core` sigue en 75.4 %.
- Suite completa y compilación de Android: BUILD SUCCESSFUL.

**Deviations.** Ninguna.

**Follow-ups.** Los "sin medir" siguen igual (Android, iOS, web, `app/*`): slices 3–5.

**Recap.** Las cuatro ramas apiladas ya cumplen la regla contra `main`, y `app/shared` ganó 9 puntos
de cobertura, la mayor parte por componer el app entero en una prueba.

**Próximos pasos (opciones).** Slice 2 (huecos de `core`) o slice 3 (Robolectric).

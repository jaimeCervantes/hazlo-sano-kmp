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

## 2026-11-15 — Slice 3: Robolectric para el código Android

**Objective.** Que el código de `androidMain` (0 % de cobertura, 670 líneas) se pruebe en la
computadora, sin emulador, y que Kover y `changeCoverage` lo midan.

**Decisions + rationale.**
- **`withHostTest { isIncludeAndroidResources = true }`** en el target Android de `:app:shared`
  (plugin KMP de AGP). Source set `androidHostTest`, tarea `testAndroidHostTest`, dentro de `check`.
  Dependencias: Robolectric 4.18, `androidx.test:core-ktx` 1.7.0, `work-testing` 2.12.0, JUnit 4.
  `robolectric.properties` con `sdk=35`: Robolectric 4.18 no tiene imagen de la 37 que compila el app.
- **`commonTest` corre también sobre Android.** Tres clases fallaron así y no en la JVM:
  `SessionRecording` y `SessionDetailViewModel` crean por defecto un `TraceStore` que en Android pide
  el contexto. Las pruebas pasan ahora `FakeTraceStore()`, y `InProcessRecordingController` acepta el
  `traceStore` por parámetro. Las pruebas ya no dependen de en qué plataforma corren.
- **El servicio de grabación de verdad.** `Robolectric.buildService` con el mismo `Intent` sin acción
  con el que Android lo relanza, con un respaldo escrito en la base del contexto de prueba. No hizo
  falta tocar el servicio.
- `AndroidBatteryExemption` y `AndroidSleepTrackingPermission` pasan de `private` a `internal` para
  construirlos en una prueba sin componer Compose.
- `awaitOnMainLooper`: el código escribe en `Dispatchers.Default` y publica en el hilo principal, que
  Robolectric deja en pausa; la ayuda alterna los dos hasta ver el resultado.
- `changeCoverage` mide ahora también `androidMain`.

**Files touched.**
- `app/shared/build.gradle.kts` (host tests, dependencias, `minBound` 66 → 69),
  `gradle/libs.versions.toml`.
- androidHostTest (nuevo): `RobolectricSupport.kt`, `data/movement/MovementRecordingServiceTest.kt`,
  `data/movement/ServiceRecordingControllerTest.kt`, `data/sleep/SleepMonitorTest.kt`,
  `feature/AndroidPermissionsTest.kt`, `resources/robolectric.properties`.
- main: `InProcessRecordingController.kt` (`traceStore`), `BatteryExemption.android.kt`,
  `SleepTrackingPermission.android.kt` (`internal`).
- commonTest: `InProcessRecoveryTest.kt`, `SaveSessionAsRouteTest.kt`,
  `SessionDetailViewModelTest.kt` (`FakeTraceStore()`).
- build-logic: `ChangeCoveragePlugin.kt` (mide `androidMain`).
- docs: `docs/pruebas.md` (sección de Robolectric), `AGENTS.md`, `features/pruebas_y_cobertura.feature`.

**Key commands.**
```
.\gradlew.bat :app:shared:testAndroidHostTest
.\gradlew.bat :app:shared:testAndroidHostTest --tests "com.hazlosano.data.*" --tests "com.hazlosano.feature.AndroidPermissionsTest"
.\gradlew.bat :app:shared:koverXmlReport
.\gradlew.bat changeCoverage
.\gradlew.bat test :core:check :app:shared:check :server:test :app:desktopApp:check :app:webApp:check --continue
.\gradlew.bat -p build-logic test --rerun
.\gradlew.bat :app:androidApp:compileDebugKotlin
```

**Validation results.**
- 22 pruebas nuevas de Robolectric en verde: `MovementRecordingServiceTest` 5,
  `ServiceRecordingControllerTest` 7, `SleepMonitorTest` 3, `AndroidPermissionsTest` 7. Las 47 clases
  de `commonTest` también pasan sobre Android.
- Cobertura por archivo: `MovementRecordingService` 89/92, `MovementRecordingStore` 10/10,
  `RecordingControllerFactory.android` 17/18, `SleepMonitor` 30/54,
  `SleepTrackingPermission.android` 21/34, `BatteryExemption.android` 7/11.
- `app/shared`: **66.7 % → 69.9 %**; `minBound` a 69.
- `changeCoverage` contra `main`, ahora midiendo Android: **401 de 424, 94.6 %**. Sin cubrir: los
  `remember…` que crean los permisos dentro de Compose, el caso en que Android no deja al servicio
  relanzado pasar a primer plano, y las 3 líneas de `TrackerScreen`.
- Suite completa (276 s, con Robolectric dentro de `check`), `build-logic` y Android: en verde.

**Deviations.** Ninguna sobre el roadmap.

**Follow-ups.**
- Componer los `remember…` de Android con Compose sobre Robolectric (necesita el manifiesto de prueba
  de Compose).
- El caso "Android 12+ prohíbe pasar a primer plano" se prueba mejor en el emulador (slice 4).

**Recap.** El código Android de la grabación y de los permisos ya tiene pruebas que corren en la
computadora en segundos, y cuenta en la cobertura. Lo único que queda "sin medir" es iOS, web, los
módulos de entrada y `build-logic`.

**Próximos pasos (opciones).** Slice 4 (instrumentación en emulador) o slice 2 (huecos de `core`).

## 2026-11-15 — Slice 2: huecos de core

**Objective.** Que la lógica pura de `core` sin pruebas tenga las suyas, partiendo del reporte por
archivo de Kover (75.4 %).

**Decisions + rationale.**
- **Las pruebas de `GetSleepAnalysisUseCase` y `GetSleepHistoryUseCase` vivían en `app/shared`.**
  Probaban código de `core`, pero Kover mide cada módulo con sus propias pruebas: esas 108 líneas
  contaban como no cubiertas. Se movieron a `core/commonTest` con `git mv`; la única dependencia de
  `app/shared` (`currentEpochMilliseconds`) se cambió por `Clock.System.now()`.
- Al historial le faltaban las ramas de la tendencia (empeorando, estable, con 2–3 noches, una sola
  noche) y la eficiencia de una noche con despertares.
- Pruebas nuevas: `ExportRouteAsGpxUseCase` (nombre de archivo saneado, ruta inexistente o sin
  puntos), `SearchCatalogUseCase`, `SearchProductsUseCase` y `GetProductsByCategoryUseCase`,
  `GetSessionsUseCase`, `GetHomeContentUseCase` y `sampledForPreview`.
- Lo que queda sin cubrir no se persigue: los métodos `$default` que Kotlin genera para los
  parámetros por omisión de las interfaces (`CatalogRepository`, `ProductRepository`…) y
  `HazloSeller`, un modelo que sólo usa `app/shared`.
- Los nombres de prueba en `commonTest` no pueden llevar comas: compilan en JVM pero no para iOS.

**Hallazgo (no corregido en este slice).** `GetSleepHistoryUseCase.computeConsistency` calcula la
desviación estándar de los **instantes absolutos** de inicio de cada noche, no de la hora del día. Dos
noches que empiezan a las 22:00 en días seguidos dan ~720 min de "inconsistencia" en vez de 0: la cifra
de constancia del historial de Sueño siempre es enorme con más de una noche. La prueba existente sólo
comprobaba `> 30`, por eso pasaba. **Corregido el 2026-11-16** (ver abajo).

**Files touched.**
- Movidos a `core/src/commonTest/.../domain/usecase/`: `GetSleepAnalysisUseCaseTest.kt`,
  `GetSleepHistoryUseCaseTest.kt` (más casos).
- Nuevos en `core/src/commonTest/`: `usecase/ProductUseCasesTest.kt`, `usecase/SearchCatalogUseCaseTest.kt`,
  `usecase/GetHomeContentUseCaseTest.kt`, `feature/movement/usecase/ExportRouteAsGpxUseCaseTest.kt`,
  `feature/movement/usecase/GetSessionsUseCaseTest.kt`, `feature/movement/model/TrackPreviewTest.kt`.
- `core/build.gradle.kts` (`minBound` 75 → 97), `docs/pruebas.md`, `features/pruebas_y_cobertura.feature`.

**Key commands.**
```
.\gradlew.bat :core:check :core:koverXmlReport
.\gradlew.bat changeCoverage
.\gradlew.bat test :core:check :app:shared:check :server:test :app:desktopApp:check :app:webApp:check --continue
```

**Validation results.**
- `core`: **75.4 % → 97.3 %** (1031 de 1060 líneas); `minBound` a 97.
- Sólo se tocaron pruebas: `changeCoverage` no cambia respecto al slice 3.

**Recap.** `core` queda casi entero cubierto, y la regla del ratchet impide que vuelva a bajar.

## 2026-11-16 — Slice 4: instrumentación en emulador

**Objective.** Probar en un Android real lo que Robolectric no reproduce: las migraciones sobre el
SQLite del sistema, y que Android vuelva a levantar el servicio de grabación cuando mata el proceso.

**Decisions + rationale.**
- **Emulador gestionado por Gradle** `pixel6Api35` (Pixel 6, API 35 como el teléfono, x86_64),
  declarado en `app/androidApp` y en `app/e2e`. Imagen **Google APIs** y no Play: deja ser root, y
  matar el proceso como el *low memory killer* (`kill -9`) lo necesita. La descarga fue de ~1.5 GB.
- **Migraciones** en `app/androidApp/src/androidTest` (`AndroidMigrationsTest`, 2 pruebas): una base
  dejada en `user_version = 1` y abierta con `AndroidSqliteDriver` llega al esquema de una instalación
  nueva, tabla por tabla y columna por columna. Además, una salida de 120 puntos escrita en esa base
  sigue ahí tras cerrarla y reabrirla. Usa sus propios archivos y nunca `hazlosano.db`.
- **Muerte del proceso** en un módulo nuevo, **`:app:e2e`** (`com.android.test`, *self-instrumenting*,
  UiAutomator). Tiene que correr fuera del proceso del app para sobrevivir a matarlo. El roadmap ponía
  ese módulo en el slice 5; se adelantó porque esta prueba no se puede escribir de otra forma.
- La prueba concede los permisos con `pm grant`, saca el app del ahorro de batería
  (`dumpsys deviceidle whitelist`) y pone el app en español (`cmd locale set-app-locales`).
  **Prueba el caso en que la persona aceptó «Permitir» en el aviso de batería**: estar en esa lista
  es lo que deja a un servicio relanzado volver a primer plano con ubicación.
- La continuidad se comprueba con la duración que marca el tracker: después de matar el proceso tiene
  que valer al menos lo de antes más el tiempo fuera. Una salida que volviera a empezar marcaría casi 0.

**Lo que costó (y quedó resuelto en la prueba).**
- El emulador recién arrancado va saturado: hasta System UI deja de responder. La prueba contesta
  «Wait» a esos avisos y los anota en el registro (`HazloSanoE2E`), en vez de fallar por ellos. Si el
  que no responde es Hazlo Sano y la prueba falla, el fallo lleva la traza de su hilo principal.
- El APK de debug tarda más de 15 s en pintar su primera pantalla en el emulador: las esperas son de
  45 s.
- `dumpsys` abrevia el nombre del servicio (`com.hazlosano/.data.movement…`), y el reloj de la barra de
  estado también tiene forma de duración: la búsqueda se limita al paquete del app.
- Si el servicio no vuelve, el fallo trae las líneas del registro del sistema sobre el app.

**Files touched.**
- `app/androidApp/build.gradle.kts` (runner, `managedDevices`, dependencias de `androidTest`),
  `app/androidApp/src/androidTest/kotlin/com/hazlosano/AndroidMigrationsTest.kt`.
- `app/e2e/` (nuevo): `build.gradle.kts`,
  `src/main/kotlin/com/hazlosano/e2e/RecordingSurvivesProcessDeathTest.kt`.
- `settings.gradle.kts`, `gradle/libs.versions.toml` (`androidx.test:runner` 1.7.0, UiAutomator 2.3.0).
- `docs/pruebas.md` (sección 4), `AGENTS.md`, `features/pruebas_y_cobertura.feature`.

**Key commands.**
```
.\gradlew.bat :app:androidApp:pixel6Api35DebugAndroidTest
.\gradlew.bat :app:e2e:pixel6Api35DebugAndroidTest --rerun
.\gradlew.bat pixel6Api35DebugAndroidTest
```

**Validation results.**
- `AndroidMigrationsTest`: 2 de 2 pasan.
- `RecordingSurvivesProcessDeathTest`: las últimas 5 corridas seguidas, en verde. Antes de que la
  prueba contestara los avisos de "no responde", 2 de 6 fallaron por el emulador saturado.
- Una corrida intermedia falló porque el servicio no estaba a los 90 s, sin registro que dijera por
  qué. No se repitió en las 5 siguientes. Si vuelve a pasar, el fallo trae ahora el registro.
- Primera corrida con descarga: 11 min. Las siguientes, 3–6 min por módulo.

**Follow-ups.**
- Sin la excepción de batería, Android 12+ puede prohibir al servicio relanzado volver a primer plano:
  el código se apaga y deja lo escrito para que el app lo retome al abrirse. Ese camino merece su
  propia prueba E2E (slice 5).

**Recap.** Ya está probado en un Android real que la grabación sobrevive a que el sistema mate el
proceso. Antes sólo se había visto a mano en el teléfono.

## 2026-11-16 — Corrección: la constancia de Sueño mide la hora, no el instante

**Objective.** Que «Constancia» en el historial de Sueño diga cuánto varía la hora de dormirse.

**Decisions + rationale.**
- Cada noche se mide desde la medianoche de su día (`nightKey`), que ya agrupaba las noches con el
  corte de las 18:00. Dormirse a las 00:30 cuenta como las 24:30 de esa noche: una hora después de
  las 23:30, no un día antes. Sin aritmética circular: el corte de las 18:00 ya la resuelve.
- Primero las pruebas: tres casos nuevos fallaban con el cálculo anterior (misma hora → 0; 22:00 y
  23:00 → 30 min; 23:30 y 00:30 → 30 min).

**Files touched.** `core/.../usecase/GetSleepHistoryUseCase.kt`, `GetSleepHistoryUseCaseTest.kt`.

**Validation results.** `:core:check` en verde. Lo que veías como «±720m» o más con dos noches
seguidas a la misma hora ahora es «±0m».

## 2026-11-16 — Slice 5: E2E

**Objective.** Las pruebas de punta a punta que el roadmap pedía (el permiso de Sueño como lo concede
una persona) y las dos que dejó pendientes el slice 4 (el aviso de batería y el caso sin su excepción).

**Decisions + rationale.**
- **`HazloSanoApp`** reúne lo que hacen todas: abrir, tocar con reintento, contestar «Wait» a los
  avisos de "no responde", matar el proceso, leer la duración.
- **Cada prueba parte de un app recién instalado** (`pm clear`): la tarjeta de batería sale una vez
  por instalación y el permiso de Sueño tiene que empezar sin conceder. Como en un teléfono eso borra
  el historial, `startClean` salta la prueba si no está en un emulador (`ro.kernel.qemu`).
- Los diálogos del sistema vienen en inglés (el idioma del emulador): los de permisos se reconocen
  por el id de sus botones (`permission_allow_button`, `permission_deny…_button`), que no cambia con
  el idioma.
- **Calentamiento:** la primera prueba de cada corrida fallaba con Hazlo Sano "no responde". La traza
  mostraba el hilo principal **corriendo** (`state=R`, dibujando un vector de Compose), no bloqueado:
  el emulador de 2 núcleos está saturado tras arrancar. Antes de la primera prueba se espera hasta
  que la carga baje del número de núcleos, con tope de 4 min. En las corridas medidas nunca bajó, así
  que en la práctica son 4 min fijos.

**Hallazgo.** Sin la excepción de batería, Android 15 **también** levantó el servicio en primer plano
a los 30 s de matar el proceso. La excepción no era lo que lo permitía: el servicio relanzado vuelve
igual. El camino de respaldo (apagarse y que el app retome al abrirse) sigue cubierto, pero en este
emulador no hizo falta.

**Files touched.**
- `app/e2e/src/main/kotlin/com/hazlosano/e2e/`: `HazloSanoApp.kt` (nuevo), `SleepPermissionTest.kt`
  (nuevo), `BatteryExemptionTest.kt` (nuevo), `RecordingSurvivesProcessDeathTest.kt` (dos casos).
- `docs/pruebas.md`, `features/pruebas_y_cobertura.feature`.

**Key commands.**
```
.\gradlew.bat :app:e2e:pixel6Api35DebugAndroidTest --rerun
```

**Validation results.** 5 de 5 en verde en la corrida completa. Una segunda corrida de confirmación se
cortó por falta de memoria en la computadora, no por la prueba: queda pendiente repetirla. Cada corrida tarda unos 8 min:
4 de calentamiento y 4 de pruebas.

**Recap.** Lo que antes sólo se comprobaba a mano en el teléfono ya se prueba solo en el emulador:
- el permiso de Sueño, también negado y bloqueado;
- el aviso de batería;
- la grabación que sobrevive a que Android mate el proceso, con y sin la excepción.

## 2026-11-16 — Slice 6: el arranque se mide solo, en el teléfono

**Objective.** Que medir cuánto tarda el app en abrir sea una tarea de Gradle y no una sesión de
`am start` a mano, para repetirlo después de cualquier cambio.

**Decisions + rationale.**
- **`StartupBenchmark` en `:app:baselineprofile`**, junto al generador del perfil: mismo módulo, mismo
  plugin. El plugin ya separa las dos cosas (cada tarea habilita sólo su regla), así que el benchmark
  no regenera el perfil ni al revés.
- **Tres casos, 10 arranques en frío cada uno:** Hazlo Sano sin compilar (`CompilationMode.None`),
  con el perfil (`Partial(Require)`, que falla si el APK no lo trae) y el tracker de referencia sin
  compilar, para compararlo en el mismo estado.
- **En el teléfono, no en el emulador.** Corre con `ANDROID_SERIAL`: sin él, Gradle corre en todo lo
  que vea `adb`, y había un emulador encendido.
- Instala `benchmarkRelease` encima del app con la misma firma: los datos se quedan. Se respaldó la
  base antes y se comprobó después.

**Hallazgo: el perfil de arranque ya no cambia nada.** Las dos maneras de medir coinciden:

| | Macrobenchmark (`timeToInitialDisplayMs`, 10) | `am start -W` (`WaitTime`, 9) |
|---|---|---|
| Hazlo Sano sin compilar | **569 ms** (517–782) | **321 ms** |
| Hazlo Sano con perfil | **613 ms** (494–858) | **304 ms** |
| Tracker sin compilar | **2036 ms** (1670–2457) | **542 ms** |

- Con y sin perfil la diferencia queda dentro de lo que varían las corridas. El 15 de noviembre el
  perfil quitaba un 28 % (739 → 533 ms con `WaitTime`). Desde entonces el arranque hace menos: ya no
  pide el permiso de Actividad Física al abrir (slice 2 de arranque rápido) ni repinta por el tema
  (slice 3). Es la explicación probable, no comprobada: con menos código al abrir, hay menos que
  precompilar. Hoy sin compilar tarda menos que ayer con perfil.
- Hazlo Sano abre más rápido que el tracker en el mismo estado, con las dos maneras de medir.
- Los números de Macrobenchmark salen casi el doble que los de `am start`: graba una traza del sistema
  mientras mide. Se comparan entre sí, no con los de la bitácora de arranque rápido.

**Files touched.**
- `app/baselineprofile/src/main/kotlin/com/hazlosano/baselineprofile/StartupBenchmark.kt` (nuevo).
- `docs/medir-arranque.md` (sección 8 nueva; «Anotarlo» pasa a la 9), `docs/pruebas.md`,
  `features/pruebas_y_cobertura.feature`.

**Key commands.**
```
.\gradlew.bat :app:baselineprofile:compileBenchmarkReleaseKotlin :app:androidApp:assembleBenchmarkRelease
$env:ANDROID_SERIAL = "<serie del teléfono>"; .\gradlew.bat :app:baselineprofile:connectedBenchmarkReleaseAndroidTest
```

**Validation results.** 3 de 3 en verde en el A40 (Android 15), 20 min. El generador del perfil salió
como saltado, como debe. Después, la base del teléfono con las mismas filas que antes (5 salidas,
1047 puntos, 1 ruta, 4 sesiones de sueño) e `integrity_check` ok.

**Lo que se tocó en el teléfono, y cómo deshacerlo.**
- Respaldos en `C:\Users\HP\HazloSano-respaldos\2026-11-16-antes-del-benchmark\`.
- Se instaló `benchmarkRelease` y luego otra vez encima el APK de debug de hoy (`631387e`).
- Se desinstaló la app de pruebas `com.hazlosano.baselineprofile`.
- El tracker quedó sin compilar (`verify`); Android lo recompila solo con el teléfono inactivo y
  cargando.

**Follow-ups.**
- Decidir si el perfil de arranque se sigue manteniendo, ahora que no se nota al abrir. No estorba;
  podría servir en pantallas que el benchmark no mide (tracker, mapa).
- Medir también el tiempo hasta Inicio completa (`reportFullyDrawn` y `timeToFullDisplayMs`) si
  algún día Inicio carga algo lento después del primer cuadro.

**Recap.** El arranque se mide con un comando. Hoy abre en ~0.3 s (`am start`) en el teléfono lento,
más rápido que el tracker, y el perfil ya no hace diferencia.

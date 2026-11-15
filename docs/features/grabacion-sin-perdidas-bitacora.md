# Bitácora — Una salida no se pierde porque el teléfono necesite memoria

Roadmap: `docs/features/grabacion-sin-perdidas.md` · Escenarios: `features/grabacion_sin_perdidas.feature`

---

## Slice 1 — lo grabado no se pierde (2026-11-14)

**Objective.** Que una salida cuyo proceso muere a mitad —la cámara o Facebook piden memoria en un
teléfono lento— llegue al historial hasta donde llegó, con su ruta, y que el tracker lo cuente.

**Decisions + rationale.**
- **Respaldo en SQLDelight** (`RecordingCheckpoint.sq`, migración `10.sqm`): dos tablas nuevas, nada
  existente cambia. Una sola salida a la vez (fila con `id = 0`), porque sólo puede haber una.
- **Se escriben los puntos que el filtro confirma**, no las lecturas crudas: lo recuperado mide igual
  que lo detenido a mano. El tramo que el filtro aún retiene (≤ 60 s) muere con el proceso.
- **Un escritor en orden por grabación** (`Channel` sin límite + una corrutina): no reordena y no
  frena la grabación. Se cierra en `stop()`.
- **El guardado espera al escritor y el respaldo se borra después de guardar.** Las dos escrituras
  van a la misma base; y borrar antes abriría una ventana en la que la salida no está en ningún sitio.
- **El respaldo nunca rompe la grabación**: si la base falla, se sigue grabando en memoria como antes.
- **La salida recuperada termina en su último punto** (`InterruptedRecording.finished()`), con la
  distancia sumada por `recorded()`, la misma cuenta que la grabación en vivo.
- **La recuperación vive en `RecordingController`** y no aparte: es el único que sabe si hay una
  grabación viva, y recuperar la de una grabación en curso la partiría en dos. En Android lo sabe por
  `MovementRecordingStore`, que comparte proceso con el servicio.
- **Se recupera al arrancar el app** (`App.kt`) y no al abrir el tracker, para que el historial la
  tenga aunque no se pase por él. El tracker lo cuenta con un mensaje propio: decir «Sesión guardada»
  de algo que nadie detuvo sería mentir sobre lo que pasó.

**Files touched.**
- `core`: `model/InterruptedRecording.kt`, `repository/RecordingCheckpoint.kt`,
  `repository/RecordingController.kt`, `usecase/RecoverInterruptedRecordingUseCase.kt`.
- `app/shared` datos: `sqldelight/.../RecordingCheckpoint.sq`, `10.sqm`,
  `SqlDelightRecordingCheckpoint.kt`, `RecordingCheckpointProvider.kt`,
  `InterruptedRecordingRecovery.kt`, `SessionRecording.kt`, `InProcessRecordingController.kt`.
- `app/shared` Android: `MovementRecordingStore.kt`, `RecordingControllerFactory.android.kt`,
  `MovementRecordingService.kt`.
- `app/shared` UI: `TrackerViewModel.kt`, `TrackerScreen.kt`, `App.kt`, `strings.xml` (es/en).
- Pruebas: `RecoverInterruptedRecordingUseCaseTest` (core), `SessionRecordingCheckpointTest`,
  `InProcessRecoveryTest`, `TrackerViewModelTest` (commonTest), `GrabacionSinPerdidasTest`,
  `RecordingCheckpointMigrationTest` (jvmTest), `FakeRecordingController`.

**Key commands.**
- `.\gradlew.bat :core:jvmTest :app:shared:jvmTest`
- `.\gradlew.bat test :core:check :app:shared:check :server:test :app:desktopApp:check :app:webApp:check :app:androidApp:compileDebugKotlin --continue`
- `.\gradlew.bat :app:shared:verifyCommonMainHazloSanoDatabaseMigration`

**Validation results.** BUILD SUCCESSFUL. 17 pruebas para este slice, 0 fallos: 4 del caso de uso,
4 de `SessionRecording` con respaldo, 2 de integración contra SQLite (muerte del proceso y detener
normal), 4 de migración y del respaldo SQLDelight, 2 de recuperación en proceso y 1 del tracker.
Migración verificada. Las tareas de iOS no corren en Windows. **Sin probar todavía en el teléfono.**

**Deviations.**
- La recuperación entra en `RecordingController` (tres miembros nuevos) en vez de un componente
  aparte; ver decisiones.
- `SqlDelightRecordingCheckpoint` acepta un dispatcher (por defecto `Default`) para que la prueba de
  integración pueda simular la muerte del proceso de forma determinista.
- Dos pruebas de guarda del proyecto lo cazaron a tiempo: faltaba el texto en inglés y un nombre de
  prueba llevaba una coma que Kotlin/Native rechaza.

**Follow-ups.**
- Slice 2: con `START_STICKY` el servicio puede arrancar **sin** `MainActivity`, y entonces ni
  `DatabaseProvider` ni `MovementServiceLocator` están inicializados. El servicio tendrá que
  inicializarlos él mismo antes de leer el respaldo.
- Si el proceso muere entre guardar la sesión y borrar el respaldo, la salida se recuperaría dos
  veces. Se prefirió eso a perderla; un id de salida en la sesión lo evitaría si llegara a pasar.
- Confirmar la causa en el teléfono con `adb shell dumpsys activity exit-info com.hazlosano`.

**Recap.** Una salida en curso ya no vive sólo en memoria: cada punto confirmado queda en la base
mientras se graba, y si Android mata el proceso, el app la guarda en el historial al volver a abrirse
y el tracker lo dice. Todavía no sigue grabando tras la muerte: lo que se grabe después es otra sesión.

**Próximos pasos (opciones).**
1. Probar en el teléfono: grabar, abrir la cámara en video hasta que el app muera, volver.
2. Slice 2: que el servicio se relance y continúe la misma salida.
3. Slice 3: que volver al app con una grabación viva caiga en el tracker.
4. Pendiente del usuario: la salida de `adb shell dumpsys activity exit-info com.hazlosano`.

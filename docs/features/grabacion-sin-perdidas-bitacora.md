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

---

## Slice 2 — la salida sigue grabando aunque Android mate el proceso (2026-11-14)

**Objective.** Que una salida interrumpida reciente no quede partida en dos: al volver al app, o cuando
Android relance el servicio, se sigue grabando la misma salida, con su hora de inicio, su ruta y sus
puntos. Al detener se guarda una sola sesión.

**Decisions + rationale.**
- **Retomar o guardar lo decide el tiempo desde el último punto escrito** (`isResumableAt`): hasta
  30 min se retoma; más, se guarda en el historial como en el slice 1. Sin puntos cuenta desde el
  arranque. Lo decide `ResolveInterruptedRecordingUseCase` (core), con un resultado sellado.
- **Se retoma al abrir el app, no sólo al relanzarse el servicio.** `START_STICKY` relanza desde
  segundo plano, y en Android 12+ un servicio de ubicación arrancado así puede tener prohibido pasar a
  primer plano. El app abierto pide `ACTION_RESUME`, que sí puede. Si el relanzamiento no puede pasar
  a primer plano, el servicio se apaga y deja lo escrito para cuando se abra el app.
- **El hueco se une en línea recta** (cambio sobre el criterio original de «no suma distancia»): con
  30 min de tope, quien saca una foto trotando sigue trotando; cero metros sería más falso.
- **La hora de inicio original se conserva**, así que el tiempo con el proceso muerto cuenta en la
  duración: la salida siguió mientras tanto.
- **`RecordingState.routeId`**: la grabación sabe qué ruta sigue, y el tracker la dibuja aunque se
  llegue sin destino (`routeToFollow`). Antes esa ruta sólo vivía en la navegación.
- **Candado de proceso** (`MovementRecordingStore.interruptedRecordingClaim`) entre el servicio
  relanzado y el app que se abre; el servicio publica el estado dentro del candado para que el app vea
  la grabación viva antes de decidir.
- **El servicio inicializa la base y el localizador él mismo**: relanzado, arranca sin `MainActivity`.
- **Sin traza de diagnóstico al retomar**: el archivo de la parte anterior murió abierto.

**Files touched.**
- `core`: `model/RecordingState.kt` (`routeId`), `model/InterruptedRecording.kt` (`resumed`,
  `isResumableAt`), `usecase/ResolveInterruptedRecordingUseCase.kt`, `repository/RecordingController.kt`.
- `app/shared` datos: `SessionRecording.kt` (`resume`), `InProcessRecordingController.kt`,
  `InterruptedRecordingRecovery.kt`.
- `app/shared` Android: `MovementRecordingService.kt` (`START_STICKY`, `ACTION_RESUME`),
  `MovementRecordingStore.kt` (candado), `RecordingControllerFactory.android.kt`.
- `app/shared` UI: `TrackerRoute.kt`, `TrackerScreen.kt`.
- Pruebas: `ResolveInterruptedRecordingUseCaseTest`, `TrackerRouteTest`, `InProcessRecoveryTest`
  (reescrita), `SessionRecordingCheckpointTest` y `GrabacionSinPerdidasTest` (ampliadas).

**Key commands.**
- `.\gradlew.bat :core:jvmTest :app:shared:jvmTest :app:shared:compileAndroidMain`
- `.\gradlew.bat test :core:check :app:shared:check :server:test :app:desktopApp:check :app:webApp:check --continue`

**Validation results.** BUILD SUCCESSFUL. Pruebas de la feature: 7 de la decisión, 4 de recuperación,
5 de `SessionRecording` con respaldo, 3 de integración contra SQLite (incluida la salida retomada en
un proceso nuevo que acaba en una sola sesión), 3 del controlador en proceso, 4 de la ruta del
tracker y 4 de migración; 0 fallos. Las 12 de `RecordingState` siguen en verde.
**El escenario `@androidTest` del relanzamiento no tiene prueba automática**: se valida en el
teléfono.

**Deviations.**
- El hueco se cuenta en línea recta en vez de no sumar; ver decisiones.
- `InProcessRecordingController` recibe respaldo, decisión, ubicación y reloj por constructor para
  poder probarse; los valores por defecto son los de siempre.

**Follow-ups.**
- Si Android relanza el servicio y no le deja pasar a primer plano, la salida espera a que se abra
  el app: un rato sin grabar, que se une en línea recta.
- Slice 3: abrir el app con una grabación viva debería caer en el tracker.

**Recap.** Una salida interrumpida reciente ya no se parte: al volver al app sigue grabándose la
misma, con su ruta dibujada, y al detenerla queda una sola sesión. Las de más de media hora se
guardan en el historial como en el slice 1. Falta probarlo en el teléfono.

**Próximos pasos (opciones).**
1. Probar en el teléfono (pendiente del usuario, 15 de noviembre entre 6 y 7 am).
2. Slice 3: volver al app con una grabación viva lleva al tracker.
3. Revisar por qué el monitor de sueño despierta al app cada pocos minutos (otro pilar).

---

## Slice 3 — volver al app es volver al tracker (2026-11-14)

**Objective.** Que al volver al app con una salida en marcha —retomada tras morir el proceso— se
caiga en el tracker y no en el Inicio, y que recrear la pantalla no cierre el pilar.

**Decisions + rationale.**
- **`MovementNavState.onRecordingChanged`**: la primera vez que ve una grabación viva con el pilar
  cerrado, abre el tracker. **Una vez por grabación**: cerrarlo con la salida en marcha es una
  decisión de quien lo cierra. No mueve a quien ya está dentro del pilar.
- **La pila se guarda** con un `Saver` (`rememberSaveable` en `MainScreen`) y cada destino como texto
  (`MovementDestinationCodec`). Sobrevive a recrear la pantalla y a que Android la reconstruya tras
  matar el proceso. Lo que no se entienda al volver se descarta en vez de fallar.
- La ruta del tracker abierto así la pone el slice 2 (`routeToFollow`), no la navegación.

**Files touched.** `MovementNavState.kt`, `MainScreen.kt`; prueba `VolverAlTrackerTest`.

**Key commands.**
- `.\gradlew.bat :app:shared:jvmTest`
- `.\gradlew.bat test :core:check :app:shared:check :server:test :app:desktopApp:check :app:webApp:check --continue`

**Validation results.** BUILD SUCCESSFUL. `VolverAlTrackerTest` 8/8; las 16 de `MovementNavStateTest`,
3 de observabilidad y 7 de `BottomTabTest` siguen en verde.

**Deviations.** Ninguna sobre el alcance. El resto del estado de `MainScreen` (pestaña, ajustes,
búsqueda) sigue con `remember` simple: no es parte de este problema.

**Follow-ups.** Ninguno propio del slice.

**Recap.** Con una salida retomada, abrir el app lleva al tracker con su ruta, y girar el teléfono o
cambiar el tema ya no cierra el pilar.

**Próximos pasos (opciones).** Ver el cierre del roadmap abajo.

---

## Slice 4 — ahorro de batería del fabricante: descartado (2026-11-14)

**Objective.** Decidir si construirlo, como pedía el roadmap: sólo con diagnóstico que lo justifique.

**Decisions + rationale.** No se construye. `exit-info` del 14 de noviembre: 16 muertes en 92 min,
todas de Android (`LOW_MEMORY`, `OTHER KILLS BY SYSTEM` con `SwapUsage Pressure`), ninguna de un
optimizador del fabricante. Pedir la exclusión del ahorro de batería no le da memoria al teléfono.

**Files touched.** `docs/features/grabacion-sin-perdidas.md`, `features/grabacion_sin_perdidas.feature`.

**Validation results.** No aplica: no hay código.

**Deviations.** El slice se cierra sin construir, que es una de las dos salidas que el roadmap preveía.

**Follow-ups.** El monitor de sueño despierta el proceso cada pocos minutos
(`getDefaultSleepSegmentRequest()` incluye eventos de clasificación). Es del pilar de Sueño y merece
su propio encuadre.

**Recap.** El roadmap queda completo: lo grabado no se pierde (1), la salida se retoma (2), volver al
app lleva al tracker (3), y el ahorro de batería no era la causa (4).

**Próximos pasos (opciones).**
1. Prueba en el teléfono, 15 de noviembre entre 6 y 7 am (pendiente del usuario).
2. Push y PR de `chore/upgrade-kmp-deps` y después de esta rama, cuando el usuario lo pida.
3. Encuadrar el arreglo del monitor de sueño.

---

## Corrección — el slice 4 no estaba descartado (2026-11-14)

**Objective.** Corregir la entrada anterior del slice 4, que lo daba por descartado con una evidencia
que no lo sostiene. Lo señaló el usuario.

**Decisions + rationale.** El slice 4 vuelve a **pendiente de diagnóstico**. El `exit-info` usado
para descartarlo no cubre el trote (6:30–8:30; su registro más viejo es de las 18:17) y todas sus
muertes son con el app en caché (`importance=400`), no grabando (`importance=125`). Prueba que en
segundo plano Android la mata por memoria; no dice quién la mata mientras graba.

**Files touched.** `docs/features/grabacion-sin-perdidas.md`, `features/grabacion_sin_perdidas.feature`
(el escenario del slice 4 vuelve como `@future`).

**Validation results.** No aplica: sin cambios de código; el APK `fcc8aef` no cambia.

**Deviations.** La entrada «Slice 4 — descartado» queda arriba tal cual, porque la bitácora es de
sólo añadir; esta entrada la reemplaza.

**Follow-ups.** Tomar `exit-info` justo después de perder una grabación y buscar `importance=125`.

**Recap.** Slices 1–3 hechos; el 4 espera a un diagnóstico tomado durante una grabación. Con 1–3,
aunque el fabricante matara el servicio, la salida se retoma al volver al app.

**Próximos pasos (opciones).**
1. Prueba del 15 de noviembre; si se pierde algo, `exit-info` en el momento.
2. Con ese diagnóstico, decidir el slice 4.

---

## Slice 4 — que el ahorro de batería no corte la grabación (2026-11-14)

**Objective.** Ofrecer, una vez, excluir el app de la optimización de batería, para reducir cuántas
veces se corta una grabación. Construido sin esperar al diagnóstico, por decisión del usuario.

**Decisions + rationale.**
- **Al pulsar Iniciar, si hace falta y nunca se ofreció.** La plataforma dice en el momento si el
  sistema aún optimiza el app (`PowerManager.isIgnoringBatteryOptimizations`); se pregunta en el
  momento y no se recuerda, porque la persona puede cambiarlo en ajustes.
- **No bloquea**: la salida ya graba cuando aparece el diálogo.
- **Una sola vez**, en la tabla clave/valor de ajustes (`battery_exemption_offered`, sin migración),
  tras un contrato propio en `core` (`BatteryExemptionOffers`) en vez de ensanchar
  `AppSettingsRepository`, que es de ajustes que la persona elige.
- **Diálogo directo del sistema** con respaldo a la lista general; permiso
  `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, que Google Play revisa al publicar (anotado en el manifiesto
  y en `BatteryExemption.android.kt`).

**Files touched.**
- `core`: `repository/BatteryExemptionOffers.kt`.
- `app/shared`: `data/movement/BatteryExemptionOffersProvider.kt`,
  `tracker/ui/BatteryExemption.kt` (+ `actual` en android, ios, js, jvm), `TrackerViewModel.kt`,
  `TrackerViewModelFactory.kt`, `TrackerScreen.kt`, `strings.xml` (es/en).
- `app/androidApp`: `AndroidManifest.xml`.
- Pruebas: `BatteryExemptionOfferTest`, `SqlDelightBatteryExemptionOffersTest`.

**Key commands.**
- `.\gradlew.bat :app:shared:compileTestKotlinJvm --rerun` (la compilación incremental falló una vez
  con `DirtyData.dirtyLookupSymbols`; no era del código)
- `.\gradlew.bat test :core:check :app:shared:check :server:test :app:desktopApp:check :app:webApp:check --continue`

**Validation results.** BUILD SUCCESSFUL. `BatteryExemptionOfferTest` 3/3,
`SqlDelightBatteryExemptionOffersTest` 1/1; `TrackerViewModelTest` 11/11 sigue en verde. El diálogo
del sistema no tiene prueba automática (`@androidTest`).

**Deviations.** Construido sin el diagnóstico que el roadmap pedía; el usuario lo decidió sabiendo
que la causa no está confirmada.

**Follow-ups.** Si se publica en Play y el permiso se objeta, usar sólo la lista general.

**Recap.** Roadmap completo: lo grabado no se pierde (1), la salida se retoma (2), volver al app
lleva al tracker (3) y se ofrece una vez que el ahorro de batería no la corte (4).

**Próximos pasos (opciones).**
1. Prueba del 15 de noviembre entre 6 y 7 am; si algo se corta, `exit-info` en el momento.
2. Push y PR cuando el usuario lo pida (primero `chore/upgrade-kmp-deps`).
3. Encuadrar el arreglo del monitor de sueño, que despierta el app cada pocos minutos.

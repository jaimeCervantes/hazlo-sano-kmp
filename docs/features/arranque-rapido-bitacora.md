# Bitácora — el app abre rápido en un teléfono lento

Append-only. Cada entrada es un slice.

## 2026-11-15 — Slice 1: primero la pantalla, después lo demás (medición pendiente)

**Objective.** Que nada del monitor de sueño corra antes de pintar Inicio, y tener una variante
optimizada con la que medir el arranque real.

**Decisions + rationale.**
- **`FirstFrameSignal` + `ReportFirstFrame`** en `app/shared/commonMain/core/startup`: se espera al
  primer cuadro (`LaunchedEffect` + `withFrameNanos`), no a un `delay`, que sería demasiado en un
  teléfono rápido y poco en uno lento. Es común para que pueda usarse en otros targets.
- **`MainActivity`** lanza `startSleepMonitoring()` desde `lifecycleScope` tras el primer cuadro. El
  permiso de Actividad Física se sigue pidiendo en cada arranque, ya con Inicio visible: llevarlo a
  Sueño es el slice 2.
- **`SleepMonitor.start`** ya no encola WorkManager en el hilo de quien llama: va dentro de su
  `scope` en `Dispatchers.Default`, junto con el registro en Play Services. Así es no bloqueante
  también para `BootReceiver` y el resto de llamadores.
- **Variante `benchmark`** = `initWith(release)` + llave de debug + `matchingFallbacks = release`;
  `profileable` en `src/benchmark/AndroidManifest.xml`. `release` pasa a tener R8 y reducción de
  recursos, como debe salir a Play.
- **`ArchiveDebugApk` → `ArchiveApk`** con sufijo por variante; registra `archiveDebugApk` (mismo
  nombre que antes) y `archiveBenchmarkApk`.
- **Lint vital** de release/benchmark lee los assets que copia el arreglo de recursos de Compose;
  se le añadió la dependencia explícita para que Gradle no lo rechace.

**Files touched.**
- shared: `core/startup/FirstFrameSignal.kt` (nuevo), `data/sleep/SleepMonitor.kt`.
- androidApp: `MainActivity.kt`, `build.gradle.kts`, `proguard-rules.pro` (nuevo, sin reglas: no
  hizo falta ninguna), `src/benchmark/AndroidManifest.xml` (nuevo).
- tests: `jvmTest/core/startup/ArranqueRapidoTest.kt` (nuevo).
- docs: `SETUP.md` (sección 5), `AGENTS.md` (comandos), este archivo.

**Key commands.**
```
.\gradlew.bat :app:shared:jvmTest --tests "com.hazlosano.core.startup.*"
.\gradlew.bat :app:androidApp:assembleBenchmark
.\gradlew.bat test :core:check :app:shared:check :server:test :app:desktopApp:check :app:webApp:check --continue
.\gradlew.bat :app:androidApp:assembleDebug
apksigner verify --print-certs <apk>; aapt2 dump xmltree --file AndroidManifest.xml <apk>
```

**Validation results.**
- `ArranqueRapidoTest` 1/1: lo diferido no corre con la pantalla pintada pero sin cuadro nuevo, y sí
  tras él.
- Suite completa y `assembleDebug`: BUILD SUCCESSFUL.
- APK `benchmark` frente a debug:

  | | debug | benchmark |
  |---|---|---|
  | Tamaño | 70 MB | 45 MB |
  | `.dex` | 22 archivos, 74 MB | 1 archivo, 4 MB |
  | Depurable | sí | no |
  | `profileable` | — | sí |
  | Certificado SHA-256 | `acfcacfe…f49d0e` | `acfcacfe…f49d0e` (el mismo) |
  | Recursos de Compose (`.cvr`) | 2 | 2 |

- R8 conservó el motor Android de Ktor (`AndroidEngineContainer`) y sus `META-INF/services`.
- **Tiempos de arranque: pendientes**, hace falta el teléfono conectado.

**Deviations.** Ninguna sobre el roadmap. `proguard-rules.pro` queda sin reglas: las librerías traen
las suyas y R8 no pidió ninguna.

**Follow-ups.**
- Medir: `adb shell am start -S -W com.hazlosano/.MainActivity`, tres veces, para debug y benchmark,
  y lo mismo con el paquete de `hazlosano-tracker`.
- Recorrer el app entero con `benchmark` (Inicio, pilares, tracker con mapa y grabación, importar
  ruta, Ajustes) por si R8 rompió algo que sólo se ve en ejecución.
- La mayor parte de lo que queda en el APK `benchmark` es `libmaplibre.so` en cuatro arquitecturas
  (~42 MB sin comprimir); un AAB de Play sólo entrega la del teléfono.

**Recap.** El monitor de sueño ya no corre antes de la primera pantalla y la variante `benchmark`
existe, instalable encima de la de debug con la misma firma. Falta lo que decide el resto del
roadmap: los tiempos medidos en el teléfono.

**Próximos pasos (opciones).**
- Conectar el teléfono y medir los tres casos (pendiente del usuario).
- Según lo medido: slice 2 (permiso en Sueño), 3 (tema sin parpadeo), 4 (skeletons) o 5 (perfil de
  arranque).

## 2026-11-15 — Slice 1: medición en el teléfono

**Objective.** Los tiempos que el slice 1 dejó pendientes, para decidir el resto del roadmap.

**Decisions + rationale.**
- El teléfono (Android 15, modelo `A40`) no reporta `TotalTime` (`LaunchState: UNKNOWN`) ni la línea
  `Displayed` en el log, así que se usa `WaitTime` de `am start -S -W`. Cinco arranques en frío por
  versión, con 3 s de espera y vuelta al inicio entre cada uno; se compara la mediana.
- `hazlosano-tracker` resultó estar instalado como **release** (no depurable), y Hazlo Sano como debug.

**Validation results.**

| Versión | Corridas (ms) | Mediana |
|---|---|---|
| Hazlo Sano debug (`a288041`) | 6567, 5852, 4242, 4243, 4403 | **4403 ms** |
| hazlosano-tracker release | 535, 531, 442, 339, 410 | **442 ms** |
| Hazlo Sano benchmark (`23b067a`) | 1429, 642, 650, 552, 518 | **642 ms** |

Antes, el usuario midió la misma versión debug en 3700, 3027 y 3020 ms: con el teléfono en otro
estado, el orden de magnitud es el mismo.

- El APK `benchmark` se instaló encima del de debug con `adb install -r`, sin desinstalar: Inicio
  abre, el resumen de sueño conserva sus datos y el log no tiene errores (`logcat -b crash` vacío).
- La primera corrida de `benchmark` (1429 ms) es la primera tras instalar, antes de que ART compile
  nada; sin perfil de arranque así será también la primera apertura de quien lo instale.

**Deviations.** La versión debug medida es la anterior al slice 1 (`a288041`); la mejora de diferir
el monitor de sueño no se aisló, y frente a R8 + no depurable no cambia la conclusión.

**Follow-ups.**
- Falta recorrer el app con `benchmark` (pilares, tracker con mapa y grabación, importar ruta,
  Ajustes) por si R8 rompió algo que sólo se ve en uso.

**Recap.** La lentitud era casi toda el tipo de APK: debug tarda ~7 veces más que `benchmark` en el
mismo teléfono (4.4 s frente a 0.64 s). `benchmark` queda a ~200 ms del tracker, que tiene muchas menos
pantallas y librerías.

**Próximos pasos (opciones).**
- Usar `benchmark` en el día a día y la de debug sólo para depurar.
- Slice 5 (perfil de arranque) para que también la primera apertura tras instalar sea rápida, y
  recortar los ~200 ms restantes.
- Slices 2 y 3 (permiso en Sueño, tema sin parpadeo) por comodidad más que por velocidad.
- Slice 4 (skeletons) se descarta salvo que aparezca una espera visible: Inicio se pinta completo.

## 2026-11-15 — Slice 5: perfil de arranque (se adelantó a los slices 2–4)

**Objective.** Que Android precompile desde la instalación el código de abrir el app y de las
pestañas de los pilares.

**Decisions + rationale.**
- **Se adelantó** a los slices 2–4 porque, medido el slice 1, era el único que prometía velocidad.
- Módulo **`:app:baselineprofile`** (`com.android.test` + `androidx.baselineprofile` 1.5.0,
  `benchmark-macro-junit4` 1.5.0). `BaselineProfileGenerator` concede el permiso de Actividad
  Física (si no, su diálogo tapa las pestañas), abre Inicio y recorre Sueño, Alimentación,
  Movimiento, Mente e Inicio. El tracker queda fuera: pide ubicación y arranca un servicio.
- En `:app:androidApp`: plugin, `profileinstaller` 1.4.1 (instala el perfil también fuera de Play),
  `mergeIntoMain = true` (un perfil para release y benchmark) y
  `automaticGenerationDuringBuild = false` (necesita el teléfono; no puede ir en cada build).
- **Proteger los datos del teléfono.** Las pruebas instrumentadas desinstalan el app al terminar, y
  desinstalar borra la base. Antes de generar: respaldo de la base en
  `C:\Users\HP\HazloSano-respaldos\2026-11-15-antes-de-perfil\` (5 salidas, 1 ruta, 1047 puntos, 3
  noches), `android.injected.androidTest.leaveApksInstalledAfterRun=true` en `gradle.properties`, y
  los tipos `nonMinified*`/`benchmark*` del plugin firmados con la llave de debug para instalarse
  encima en vez de fallar.
- La conexión de assets de Compose pasa a casar cualquier `merge<Variante>Assets`, porque el plugin
  añade tipos de build propios.

**Files touched.**
- nuevo: `app/baselineprofile/` (build, manifest, `BaselineProfileGenerator.kt`),
  `app/androidApp/src/main/generated/baselineProfiles/{baseline,startup}-prof.txt` (25 390 líneas
  cada uno, 1265 de código de Hazlo Sano).
- `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `gradle.properties`,
  `app/androidApp/build.gradle.kts`.
- docs: `docs/medir-arranque.md` (secciones 6 y 7), `features/arranque_rapido.feature` (slice 5
  detallado; el historial real del escenario del slice 1 es de 5 salidas, no 12).

**Key commands.**
```
adb exec-out run-as com.hazlosano cat databases/hazlosano.db > <respaldo>\hazlosano.db
.\gradlew.bat :app:androidApp:generateBaselineProfile        # 8 min 34 s, BUILD SUCCESSFUL
adb uninstall com.hazlosano.baselineprofile
.\gradlew.bat :app:androidApp:assembleBenchmark
adb install -r <apk benchmark con perfil>
adb shell cmd package compile --reset com.hazlosano
adb shell cmd package compile -f -m speed-profile com.hazlosano
```

**Validation results.** Mismo APK `benchmark` con perfil, `WaitTime`:

| Estado | Corridas | Mediana |
|---|---|---|
| Recién instalado con adb | 1509, 747, 677, 694, 714 | 714 ms |
| Compilado con el perfil | 628, 608, 574, 627, 633 | 627 ms |
| Sin compilar (`--reset`) | 828, 730, 708, 718, 729 | 729 ms |
| Compilado con el perfil | 819, 747, 634, 708, 585 | 708 ms |
| Sin compilar (`--reset`), 9 corridas | — | 731 ms |
| Compilado con el perfil, 9 corridas | — | 735 ms |

**El perfil no mejora el arranque habitual en este teléfono**: la diferencia entre estados es menor
que lo que varían las corridas (±100 ms). La primera apertura tras instalar con adb sigue en ~1.5 s,
porque adb no aplica el perfil al instalar; Play sí.

**Deviations.** Se esperaba un 20–40 % de mejora y no apareció. Hipótesis sin comprobar: en este
teléfono el arranque lo dominan el sistema (crear el proceso, cargar las librerías nativas de
MapLibre y Skia) más que el código Kotlin que el perfil precompila.

**Follow-ups.**
- Decidir si el perfil se queda: no cuesta nada al usuario y debería ayudar a la primera apertura
  desde Play, pero añade un módulo y 8 minutos con el teléfono cada vez que se regenere.
- Si se quiere bajar más: medir con Perfetto qué ocupa esos ~700 ms, en vez de suponerlo.

**Recap.** El perfil se genera y viaja en el APK, sin tocar los datos del teléfono, pero en este
teléfono no acelera el arranque habitual. Lo que sí lo hizo fue el slice 1: 4.4 s → ~0.7 s.

**Próximos pasos (opciones).**
- Quedarse con el perfil o quitarlo (decisión del usuario; está en su propio commit).
- Slices 2 y 3: permiso en Sueño y tema sin parpadeo.
- Un análisis con Perfetto del arranque, si 0.7 s todavía se siente lento.

## 2026-11-15 — Slice 5, corrección: el perfil sí acelera el arranque (28 %)

**Objective.** Rehacer la medición de la entrada anterior, que concluyó sin razón que el perfil no
servía.

**Lo que estaba mal (dos fallos, los dos de la medición, no del perfil).**
1. **El perfil no llegaba al APK.** El APK `benchmark` de antes del perfil y el de después llevaban
   un `baseline.prof` del mismo tamaño (10 136 bytes): eran sólo los perfiles de las librerías. El
   perfil fusionado (`merged_art_profile/benchmark/…/baseline-prof.txt`) tenía 5218 líneas y **0** de
   `com/hazlosano`. Con AGP 9, el plugin escribe en `src/main/generated/baselineProfiles` pero no lo
   añade a las fuentes. Arreglo: `sourceSets.main.baselineProfiles.directories.add(...)` en
   `app/androidApp/build.gradle.kts`. Después: 30 609 líneas, 1265 del app.
2. **`speed-profile` no compilaba nada.** Tras `cmd package compile -f -m speed-profile`,
   `dumpsys package dexopt` seguía en `status=verify`: instalado con adb, Android no tenía el perfil
   hasta que `profileinstaller` lo copia. Las medianas "con perfil" de la entrada anterior (735 ms,
   708 ms, 627 ms) son en realidad **sin compilar**. Arreglo: `am broadcast` a
   `ProfileInstallReceiver` antes de compilar, y comprobar el estado antes de cada serie.

**Validation results** (APK `benchmark` con el perfil del app, `WaitTime`, 9 corridas):

| Estado comprobado | Corridas (ms) | Mediana |
|---|---|---|
| `status=speed-profile` | 1016, 520, 544, 533, 566, 512, 522, 533, 519 | **533 ms** |
| `status=verify` | 845, 755, 727, 739, 748, 709, 862, 639, 711 | **739 ms** |

Un 28 % menos, y las corridas con perfil no se solapan con las de sin compilar salvo la primera.

**Resumen del roadmap hasta aquí**, en el mismo teléfono:

| | Mediana |
|---|---|
| debug (como se instalaba antes) | 4403 ms |
| benchmark sin compilar | 739 ms |
| benchmark con perfil compilado | 533 ms |
| hazlosano-tracker release (`speed-profile` por bg-dexopt) | 442 ms |

**Deviations.** La entrada anterior queda como está (append-only); su conclusión y su hipótesis
sobre MapLibre y Skia quedan **retiradas** por esta.

**Follow-ups.**
- `docs/medir-arranque.md` corregido: el `am broadcast`, comprobar `dumpsys package dexopt` antes de
  medir, y comprobar que el perfil fusionado lleva código del app.
- Instalado desde Drive, el perfil se aplica cuando Android compila en segundo plano (teléfono
  inactivo y cargando), así que los primeros arranques serán de ~740 ms y luego de ~530 ms.

**Recap.** De 4.4 s a ~0.53 s: el APK optimizado hace casi todo y el perfil quita otro 28 %. Queda a
~90 ms del tracker.

**Próximos pasos (opciones).**
- Slices 2 y 3: permiso en Sueño y tema sin parpadeo.
- Regenerar el perfil cuando cambie mucho lo que se ve al abrir.

## 2026-11-15 — Slice 2: el permiso de Actividad Física se pide en Sueño

**Objective.** Que abrir el app no ponga un diálogo del sistema delante, y que el permiso se pida
donde se entiende para qué es.

**Decisions + rationale.**
- **Una tarjeta en el pilar de Sueño, no un diálogo al entrar.** Explica para qué es (los sensores
  de movimiento; no graba audio ni video) y pide el permiso al tocar «Activar». Un diálogo del sistema
  que salta solo al cambiar de pestaña repetiría el problema del arranque en otro sitio.
- **Tres estados** (`SleepPermissionState`): concedido (sin tarjeta), se puede pedir («Activar») y
  bloqueado («Abrir ajustes»). Android no dice si un permiso está bloqueado: uno nunca pedido y uno
  negado para siempre se ven igual. Se detecta al pedirlo; se recuerda mientras el app sigue abierta,
  y tras reiniciarla el primer «Activar» vuelve a probar (si está bloqueado no sale diálogo y el
  botón pasa a «Abrir ajustes»).
- **`expect`/`actual`** como `BatteryExemption`: Android pide el permiso con
  `rememberLauncherForActivityResult` y vuelve a mirarlo al volver de los ajustes
  (`LifecycleResumeEffect`). iOS, web y escritorio no piden nada.
- **Conceder arranca el monitor** desde la propia tarjeta. `MainActivity` ya sólo llama a
  `SleepMonitor.startIfPermitted` tras el primer cuadro; los dos diálogos que tenía, con su texto
  escrito en el código, desaparecen y el texto pasa al catálogo (es y en).
- `SleepMonitor.hasPermission` reúne la comprobación, incluido que antes de Android 10 el permiso
  venía concedido al instalar (antes, `MainActivity` lo daba por negado en esos teléfonos).

**Files touched.**
- shared common: `feature/sleep/ui/SleepTrackingPermission.kt`, `SleepPermissionCard.kt` (nuevos),
  `SleepScreen.kt`, `composeResources/values{,-en}/strings.xml`.
- shared actuals: `SleepTrackingPermission.{android,ios,js,jvm}.kt` (nuevos),
  `data/sleep/SleepMonitor.kt`.
- androidApp: `MainActivity.kt`.
- tests: `jvmTest/feature/sleep/ui/PermisoEnSuenoTest.kt` (nuevo).

**Key commands.**
```
.\gradlew.bat :app:shared:jvmTest --tests "com.hazlosano.feature.sleep.*" --tests "*StringCatalog*" --tests "*CommonTestNames*" :app:shared:compileAndroidMain :app:androidApp:compileDebugKotlin
```

**Validation results.** `PermisoEnSuenoTest` 4/4, las pruebas existentes del pilar de Sueño y del
catálogo de textos en verde, Android compila.

**Deviations.** El escenario «Conceder el permiso desde Sueño arranca el monitor» queda para
comprobarlo en el teléfono: el diálogo es del sistema.

**Follow-ups.** Probar en el teléfono los tres estados; para ver «se puede pedir» hay que quitar el
permiso en Ajustes › Apps › Hazlo Sano › Permisos.

**Recap.** El app abre sin diálogos; el permiso se pide desde Sueño con su explicación, y sin él el
monitor no arranca.

**Próximos pasos (opciones).** Slice 3 (abrir sin parpadeo).

## 2026-11-15 — Slice 3: abrir sin parpadeo

**Objective.** Que lo primero que se vea al abrir ya tenga el color, el tema y el idioma con los que
se va a quedar.

**Decisions + rationale.**
- **La ventana, del color del modo del teléfono.** El manifiesto usaba
  `@android:style/Theme.Material.Light.NoActionBar`: antes de que Compose dibuje, Android pinta la
  ventana con ese tema, así que en modo oscuro —el del usuario, que nunca eligió tema— cada arranque
  empezaba con un destello blanco. Ahora `Theme.HazloSano` con `windowBackground` igual al
  `surfaceBackground` del app: `#FAF7F1` en `values`, `#101410` en `values-night`.
- **No pintar hasta saber tema e idioma.** `SettingsViewModel.appearance` combina los dos ajustes y
  vale `Appearance.Loading` hasta que la base contesta los dos; `App` no compone nada mientras tanto y
  se ve el fondo de la ventana. Antes se pintaba con los del sistema y se cambiaba un instante
  después, y cambiar el idioma recrea la pantalla entera (`key(preference)` en `HazloLanguage`).
- **Lo que no se hizo:** quien elija un tema contrario al del teléfono todavía verá la ventana del
  color del teléfono durante lo que tarde la base. Arreglarlo pide
  `UiModeManager.setApplicationNightMode` (Android 12+), que recrea la actividad al cambiar el tema;
  queda como seguimiento.

**Files touched.**
- androidApp: `res/values/themes.xml`, `res/values-night/themes.xml` (nuevos), `AndroidManifest.xml`.
- shared: `feature/settings/presentation/Appearance.kt` (nuevo), `SettingsViewModel.kt`, `App.kt`.
- tests: `commonTest/feature/settings/presentation/AppearanceTest.kt` (nuevo).

**Key commands.**
```
.\gradlew.bat test :core:check :app:shared:check :server:test :app:desktopApp:check :app:webApp:check --continue
```

**Validation results.** `AppearanceTest` 2/2; suite completa BUILD SUCCESSFUL.

**Deviations.** Ninguna.

**Follow-ups.** `setApplicationNightMode` para temas elegidos contrarios al del teléfono.

**Recap.** El arranque ya no pasa por blanco en modo oscuro, y la primera pantalla sale con el tema y
el idioma elegidos.

**Próximos pasos (opciones).** Comprobar en el teléfono los slices 2 y 3.

## 2026-11-15 — Slices 2 y 3: comprobación en el teléfono

**Objective.** Lo que las pruebas en la computadora no alcanzan: la ventana antes de que dibuje
el app, el diálogo del sistema y que conceder arranque el monitor.

**Key commands.**
```
adb shell svc power stayon usb                     # pantalla encendida durante la prueba; al final: false
adb shell am force-stop com.hazlosano
adb shell am start -n com.hazlosano/.MainActivity
adb exec-out screencap -p > captura.png            # justo tras abrir y a los 3 s
adb shell input tap <x> <y>                        # pestaña Sueño, «Activar», «Permitir»
adb shell pm revoke com.hazlosano android.permission.ACTIVITY_RECOGNITION
adb shell dumpsys package com.hazlosano | Select-String "ACTIVITY_RECOGNITION: granted"
adb logcat -d -s SleepMonitor
```

**Validation results** (APK `benchmark` `b8a37c8`, Android 15, modo oscuro, tema "sistema"):
- **Primer instante tras abrir:** la pantalla de inicio del sistema con el ícono sobre `#101410`. Sin
  destello blanco.
- **Con el permiso concedido:** Inicio completo sin diálogo; Sueño sin tarjeta.
- **Con el permiso quitado (`pm revoke`):** el app abre **sin** diálogo (antes salía uno); Sueño
  enseña la tarjeta arriba con «Activar»; tocarlo abre el diálogo del sistema; «Permitir» quita la
  tarjeta y el log dice `Sleep monitoring started successfully`. El permiso quedó concedido otra vez,
  como estaba.
- `logcat -b crash` vacío.

**Deviations.** El estado bloqueado («Abrir ajustes») no se probó en el teléfono: hace falta negar el
permiso dos veces, y desbloquearlo después exige ir a Ajustes a mano. Lo cubre `PermisoEnSuenoTest`.

**Recap.** Los slices 1, 2, 3 y 5 están hechos y comprobados en el teléfono; el 4 (skeletons) queda
descartado porque Inicio se pinta completo de una vez.

**Próximos pasos (opciones).**
- `setApplicationNightMode` para quien elija un tema contrario al del teléfono.
- Push y PR de las ramas apiladas (`chore/upgrade-kmp-deps` → `fix/grabacion-sin-perdidas` →
  `chore/icono-launcher` → `perf/arranque-rapido`), cuando el usuario lo pida.

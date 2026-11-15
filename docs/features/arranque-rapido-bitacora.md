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

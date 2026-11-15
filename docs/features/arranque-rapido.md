# El app abre rápido en un teléfono lento

## Encuadre

- **Problem:** en el teléfono lento del usuario, Hazlo Sano tarda en abrir más que otras apps e
  incluso más que `hazlosano-tracker`, su primera versión.
- **Savings:** menos espera y menos frustración cada vez que se abre, sobre todo justo antes de salir
  a trotar.
- **Why:** un app de hábitos que cuesta abrir se abre menos, y todo el registro depende de que
  abrirla sea inmediato.

## Lo que se encontró antes de empezar

| Qué | Dónde | ¿Bloquea la primera pantalla? |
|---|---|---|
| El APK que se instala es **debug**: depurable, sin R8, sin perfil de arranque, 20+ `.dex` | `app/androidApp/build.gradle.kts` (no hay `release` configurado) | Sí, y probablemente es lo que más pesa: ART no optimiza un app depurable, y Compose es lo que más lo nota |
| `SleepMonitor.start` programa WorkManager y registra Play Services | `MainActivity.onCreate` | En parte: lo de Play Services ya va a `Dispatchers.Default`; WorkManager se encola desde el hilo principal |
| Pedir el permiso de Actividad Física (o su explicación) en **cada** arranque, si no se dio | `MainActivity.onCreate` | Se pone delante del app antes de verlo |
| Tema e idioma empiezan en su valor por defecto y cambian cuando la base responde | `SettingsViewModel` | No bloquea, pero un parpadeo claro→oscuro se percibe como lentitud |
| Abrir la base y aplicar migraciones | `AndroidSqliteDriver` | **No**: el driver abre la base en la primera consulta, y esa va en `Dispatchers.Default` |
| Recuperar una salida interrumpida | `App.kt` | No: va en una corrutina |

Nada de esto está medido todavía. El slice 1 mide antes de seguir.

## Slices

### Slice 1 — primero la pantalla, después lo demás; y medir

**Alcance.**
- Lo del monitor de sueño (WorkManager, Play Services y la petición del permiso) sale de `onCreate`
  y se lanza **después del primer cuadro**, fuera del hilo principal lo que pueda ir fuera.
- Variante **`benchmark`**: como `release` (R8, recursos reducidos, no depurable, `profileable`)
  pero firmada con la llave de debug, para instalarla encima de la actual sin perder datos. Se
  archiva y se sube a Drive como el APK de debug, con `-benchmark` en el nombre.
- Medir con el teléfono conectado: `adb shell am start -S -W`, tres veces cada uno, para debug,
  `benchmark` y `hazlosano-tracker`.

**Decisiones.**
- **Después del primer cuadro, no "después de un rato"**: un `delay` fijo sería demasiado en un
  teléfono rápido y demasiado poco en uno lento. Se espera a que Compose haya pintado.
- **El permiso se sigue pidiendo en cada arranque** en este slice, sólo que ya con el app visible.
  Llevarlo al pilar de Sueño cambia cuándo se pide, y es el slice 2.
- **`benchmark` usa la llave de debug a propósito**: la de publicación todavía no existe, y una firma
  distinta obligaría a desinstalar y perder el historial.
- **R8 puede romper lo que se usa por reflexión** (serialización, SQLDelight, MapLibre, Ktor). La
  variante existe justo para descubrirlo aquí y no al publicar: se recorre el app entero con ella.

**Criterios de aceptación.**
- `MainActivity.onCreate` no llama a nada del monitor de sueño; se lanza tras el primer cuadro.
- Sin el permiso, el diálogo aparece con la pantalla de Inicio ya pintada detrás.
- `:app:androidApp:assembleBenchmark` produce un APK firmado con la llave de debug, no depurable,
  que se instala encima del de debug y conserva el historial.
- Con el APK `benchmark`: Inicio, los pilares, el tracker con mapa y grabación, importar una ruta y
  Ajustes funcionan como en debug.
- Tabla de tiempos de arranque (debug, benchmark, tracker) en la bitácora.

### Slice 2 — el permiso de Actividad Física se pide en el pilar de Sueño

Se pide al entrar a Sueño, que es donde se entiende para qué es, y no en cada arranque.

### Slice 3 — tema e idioma sin parpadeo

La primera pantalla sale ya con el tema y el idioma elegidos.

### Slice 4 — skeletons donde la medición muestre esperas (descartado)

Sólo en las pantallas donde el slice 1 encuentre una espera real que se vea. **Descartado:** medido,
Inicio se pinta completo de una vez y el resumen de sueño ya tenía su hueco mientras carga.

### Slice 5 — perfil de arranque (baseline profile)

Que Android precompile desde la instalación lo que se usa al abrir y en las pantallas principales.

Los slices 2–5 se reordenaron según lo medido: el 5 se hizo antes que el 2 y el 3, y el 4 se descartó.
Resultados en `arranque-rapido-bitacora.md`.

## Fuera de alcance

- La llave de publicación, el AAB y la subida a Google Play.
- Que el monitor de sueño despierte el proceso cada pocos minutos
  (`getDefaultSleepSegmentRequest()`): es del pilar de Sueño, y ya está anotado en
  `grabacion-sin-perdidas.md`.

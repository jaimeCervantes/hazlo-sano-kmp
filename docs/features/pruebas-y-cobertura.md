# Cada cambio llega con sus pruebas, y se puede comprobar

## Encuadre

- **Problem:** hay unas 690 pruebas, todas en la computadora, pero nada dice qué código quedó sin
  probar. El código Android de `app/shared` (27 archivos, entre ellos el servicio de grabación) no
  tiene ninguna, y las validaciones en el teléfono se hacen a mano y se pierden.
- **Savings:** menos fallos que sólo aparecen trotando, menos pruebas manuales repetidas, y que cada
  cambio llegue con su prueba sin depender de acordarse.
- **Why:** el proyecto crece por slices; sin una regla medible, la calidad depende de la memoria de
  quien programa, persona o agente.

## Cómo está hoy

| | Código | Pruebas |
|---|---|---|
| `core` | 72 archivos | 164 (commonTest) |
| `app/shared` común | 151 | 317 (commonTest) + 209 (jvmTest: Compose, SQLDelight) |
| `app/shared` Android | 27 | **0** |
| `server` | 1 | 1 |

Sin cobertura medida, sin CI, sin pruebas en dispositivo salvo el generador del perfil de arranque.

## La pirámide a la que se quiere llegar

| Capa | Herramienta | Dónde corre | Cuándo |
|---|---|---|---|
| Unitarias de dominio y presentación | `kotlin.test` | Computadora | Siempre |
| Unitarias de código Android | Robolectric (host test de Android) | Computadora | Siempre |
| Integración (SQLDelight, Compose) | jvmTest | Computadora | Siempre |
| Instrumentación | `androidx.test` | Emulador de Gradle | Antes de cada PR / CI en PR a `main` |
| E2E | UiAutomator | Emulador de Gradle | Antes de cada PR / CI en PR a `main` |
| Rendimiento | Macrobenchmark | El teléfono lento | Cuando cambie el arranque |

## Slices

### Slice 1 — medir

**Alcance.**
- **Kover** (0.9.9) en `:core` y `:app:shared`, con un reporte conjunto en la raíz:
  `.\gradlew.bat koverHtmlReport koverXmlReport`.
- **Reporte de partida** anotado en la bitácora: cobertura de líneas por módulo.
- **Umbral que sólo sube:** `koverVerify` con el mínimo de cada módulo fijado en lo medido hoy
  (redondeado hacia abajo). Bajarlo es un cambio deliberado y visible en el diff.
- **`coberturaDelCambio`:** cruza `git diff` contra `main` (más lo no commiteado) con el XML de Kover
  y falla si las líneas ejecutables nuevas o modificadas tienen menos de **80 %** cubierto. Lista
  cada línea sin cubrir con su archivo. Las líneas de código que Kover no mide (Android antes del
  slice 3, iOS, web) se listan aparte como "sin medir" y no cuentan, para que nadie crea que están
  cubiertas.
- **La regla en `AGENTS.md`** y la guía **`docs/pruebas.md`**: qué capa para qué, comandos con su
  sintaxis explicada, cómo leer los reportes.

**Decisiones.**
- **Kover y no JaCoCo**: es el de JetBrains para Kotlin Multiplatform y entiende los source sets de
  KMP; JaCoCo exige cablearlo a mano por target.
- **`coberturaDelCambio` en Kotlin, como plugin de un `build-logic` incluido** y con sus propias
  pruebas, en vez de un script o de `diff-cover` (Python): no añade otro gestor de paquetes, y su
  lógica —leer el diff, leer el XML, cruzarlos— es comportamiento que merece pruebas.
- **80 % de las líneas cambiadas, no del proyecto**: exigir un porcentaje global castiga a quien toca
  un archivo viejo sin pruebas; exigirlo al cambio hace que cada slice deje lo suyo probado y que el
  total suba solo.
- **Exclusiones explícitas y con motivo**: código generado (SQLDelight, `Res` de Compose) y
  `@Preview`. Lo que no se pueda probar en la computadora no se excluye a escondidas: va en la lista
  de "sin medir" o se cubre en otra capa.

**Criterios de aceptación.**
- `koverXmlReport` produce un reporte que incluye `core` y `app/shared` (common y jvm).
- `koverVerify` pasa con los umbrales de hoy y falla si se baja la cobertura de un módulo.
- `coberturaDelCambio` pasa, falla y lista según la tabla del `.feature`, con pruebas propias.
- `AGENTS.md` y `docs/pruebas.md` explican la regla y los comandos.

### Slice 2 — huecos de `core`

Los archivos de lógica pura sin pruebas: `GeoDistance`, `RouteGeometry`, `SearchProductsUseCase`,
`GetProductsByCategoryUseCase`, `TraceSummary`, `TrackPreview`, y lo que el reporte del slice 1
señale.

### Slice 3 — Robolectric para el código Android

Host tests de Android (`withHostTest`) en `:app:shared`, medidos por Kover. Primero la grabación
(`MovementRecordingService`, `RecordingControllerFactory`, `MovementRecordingStore`) y el permiso de
Sueño.

### Slice 4 — instrumentación en emulador

Emulador gestionado por Gradle (Android 15 con Google Play). La grabación sobrevive a que Android
mate el proceso (el escenario `@androidTest` de `grabacion_sin_perdidas.feature`); las migraciones en
el SQLite de Android.

### Slice 5 — E2E

Módulo `:app:e2e` con UiAutomator: arrancar sin diálogo, la tarjeta del permiso en Sueño, Activar →
Permitir. Los escenarios `@androidTest` de `arranque_rapido.feature`.

### Slice 6 — rendimiento

`StartupBenchmark` en `:app:baselineprofile`: sin compilar, con perfil, y el tracker de referencia,
en el teléfono.

### Slice 7 — CI

GitHub Actions: un trabajo rápido en cada push (computadora + `coberturaDelCambio` + `koverVerify`)
y uno con emulador sólo en los PR a `main` o a mano (`workflow_dispatch`), para quedar dentro de los
minutos gratis aunque el repositorio sea privado. El push lo hace el usuario.

## Fuera de alcance

- Pruebas de iOS: requieren macOS.
- Rendimiento en CI: las máquinas compartidas varían más que la diferencia a medir.
- Firebase Test Lab: anotado como opción para teléfonos reales, no se configura aquí.

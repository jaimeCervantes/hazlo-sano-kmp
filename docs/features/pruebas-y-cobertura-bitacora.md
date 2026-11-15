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

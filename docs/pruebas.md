# Pruebas: qué se prueba dónde, por qué, y cómo correrlo a mano

Esta guía explica la pirámide de pruebas de Hazlo Sano y cómo ejecutar cada capa desde la línea de
comandos, comando por comando. La regla que se exige a cada cambio está al final y en `AGENTS.md`.

Los comandos son de PowerShell en Windows, desde la raíz del repositorio. En macOS/Linux, cambia
`.\gradlew.bat` por `./gradlew`.

---

## 1. La pirámide

```
                  ▲  pocas, lentas, en el teléfono
                 ╱ ╲        Rendimiento (Macrobenchmark)
                ╱───╲
               ╱ E2E ╲      UiAutomator, en emulador
              ╱───────╲
             ╱ Instru- ╲    androidx.test, en emulador
            ╱  mentación╲
           ╱─────────────╲
          ╱  Integración  ╲  SQLDelight en memoria, Compose en JVM
         ╱─────────────────╲
        ╱     Unitarias     ╲  dominio, ViewModels, Robolectric
       ╱─────────────────────╲
      ▼  muchas, rápidas, en la computadora
```

| Capa | Qué prueba | Herramienta | Dónde corre | Tiempo | Estado |
|---|---|---|---|---|---|
| **Unitarias** | Reglas de negocio, casos de uso, ViewModels, lógica pura | `kotlin.test`, `kotlinx-coroutines-test` | Computadora | Segundos | ~480 pruebas (`core`, `app/shared` commonTest) |
| **Unitarias de Android** | Código de `androidMain` (servicio, permisos) sin dispositivo | Robolectric | Computadora | Segundos | 22 pruebas (`app/shared` androidHostTest) + las de commonTest otra vez, sobre Android |
| **Integración** | Piezas reales juntas: SQLDelight con su base, pantallas Compose | Driver SQLite en memoria, `runComposeUiTest` | Computadora (JVM) | Segundos–minuto | ~210 pruebas (`app/shared` jvmTest) |
| **Instrumentación** | Código Android en un Android real: SQLite de Android, servicios | `androidx.test` | Emulador de Gradle | Minutos | 2 pruebas (`app/androidApp` androidTest) |
| **E2E** | Lo que hace una persona y lo que hace el sistema: tocar, matar el proceso | UiAutomator, `adb shell` | Emulador de Gradle | Minutos | 9 pruebas (`app/e2e`) |
| **Rendimiento** | Cuánto tarda en abrir | Macrobenchmark | **El teléfono lento** | Minutos | Generador del perfil y `StartupBenchmark` (`app/baselineprofile`) |

### Por qué tiene esta forma

**La base es ancha porque es barata y precisa.** Una prueba unitaria corre en milisegundos, no
necesita nada más que la JVM y, cuando falla, señala una función. Por eso la mayor parte de lo que se
prueba vive ahí: cada regla de negocio, cada caso de un `Scenario Outline`.

**La punta es estrecha porque es cara y vaga.** Una prueba E2E arranca un emulador, instala el app y
toca la pantalla: tarda minutos, depende de tiempos y animaciones, y cuando falla dice "algo entre el
toque y la pantalla se rompió". Sirve para comprobar que las piezas, ya probadas por separado,
funcionan juntas en un Android de verdad; no para probar cada regla.

**Cada capa atrapa lo que la de abajo no puede ver.** Una unitaria no sabe si Android relanza el
servicio; la instrumentación sí. La instrumentación no sabe si el diálogo del sistema aparece; la E2E
sí. Ninguna sabe si el app abre rápido en un teléfono lento; el benchmark sí.

### Pros y contras de cada capa

| Capa | Pros | Contras |
|---|---|---|
| Unitarias | Rapidísimas; señalan la función exacta; corren en cualquier lado, también en CI barato; empujan a separar la lógica de la plataforma | No ven la integración ni la plataforma: un caso de uso correcto puede estar mal conectado |
| Unitarias de Android (Robolectric) | Prueban `androidMain` sin emulador y en segundos; Kover las mide | Robolectric **simula** Android: no reproduce todo (muerte real del proceso, Play Services, fabricantes) |
| Integración | Prueban la base de verdad (consultas, migraciones) y las pantallas reales; siguen siendo rápidas | El SQLite de la JVM no es exactamente el de Android; Compose en JVM no es el dibujo del teléfono |
| Instrumentación | Android real: servicios, procesos, SQLite de Android, permisos | Lentas (arrancar el emulador); más frágiles; necesitan imagen del emulador (1–2 GB) |
| E2E | Prueban el app como la usa una persona, incluidos diálogos del sistema | Las más lentas y frágiles; un fallo no dice dónde está el error; caras de mantener |
| Rendimiento | Números reales en el teléfono que importa | Sólo en dispositivo físico; varían con el estado del teléfono; hay que repetir y usar la mediana |

### Qué va en cada capa (cómo decidir)

1. **¿Es una regla que se puede expresar sin Android, Compose ni base?** → unitaria en `core` o en
   `app/shared/commonTest`. Es el caso por defecto.
2. **¿Es código de `androidMain`?** → Robolectric. Si necesita un Android real (otro proceso, el
   sistema relanzando algo, Play Services) → instrumentación.
3. **¿Depende de SQLDelight o de cómo se pinta una pantalla?** → integración en `jvmTest`.
4. **¿Necesita tocar algo del sistema (un diálogo de permiso, la pantalla de inicio)?** → E2E.
5. **¿Es velocidad?** → rendimiento, en el teléfono.

Si una prueba de arriba falla y ninguna de abajo, falta una prueba abajo.

---

## 2. Correr cada capa a mano

### Lo de siempre: todas las pruebas de la computadora

```powershell
.\gradlew.bat test :core:check :app:shared:check :server:test :app:desktopApp:check :app:webApp:check --continue
```
- `.\gradlew.bat` ejecuta el Gradle del repositorio (el *wrapper*): la misma versión para todos, sin
  instalar nada. `.\` es "en esta carpeta"; PowerShell no ejecuta lo que está en la carpeta actual si
  no se le dice.
- Cada palabra después es una **tarea**. `test` corre las pruebas de todos los módulos que la tienen.
- `:core:check` es la tarea `check` del módulo `core`. Los dos puntos separan módulos:
  `:app:shared` es el módulo `shared` dentro de `app`. `check` corre las pruebas de todos los targets
  del módulo (JVM, Android, JS, iOS cuando se puede) **y `koverVerify`**.
- `--continue` sigue con las demás tareas aunque una falle, para ver todos los fallos de una vez en
  vez de sólo el primero.

### Unitarias e integración de un solo módulo o target

```powershell
.\gradlew.bat :core:jvmTest
.\gradlew.bat :app:shared:jvmTest
.\gradlew.bat :app:shared:jsTest
```
- En un módulo multiplataforma, cada target tiene su tarea: `jvmTest`, `jsTest`,
  `iosSimulatorArm64Test` (sólo en macOS)… `jvmTest` es la más rápida y la que mide Kover.
- Las pruebas de `commonTest` corren en **todos** los targets; las de `jvmTest`, sólo en la JVM.

### Las pruebas de Android en la computadora (Robolectric)

```powershell
.\gradlew.bat :app:shared:testAndroidHostTest
.\gradlew.bat :app:shared:testAndroidHostTest --tests "com.hazlosano.data.movement.*"
```
- `testAndroidHostTest` corre en la JVM de la computadora las pruebas de
  `app/shared/src/androidHostTest/` **y otra vez las de `commonTest`**, esta vez con el runtime de
  Android. No hace falta emulador ni teléfono.
- **Robolectric** pone debajo un Android simulado: se puede arrancar el servicio de grabación de
  verdad, darle o quitarle permisos al app, mirar qué notificación puso o qué pantalla quiso abrir.
- Cada clase de prueba lleva `@RunWith(RobolectricTestRunner::class)`. La versión de Android que se
  simula está en `src/androidHostTest/resources/robolectric.properties` (`sdk=35`); una prueba puede
  pedir otra con `@Config(sdk = [28])`.
- Lo que Robolectric **no** reproduce: que Android mate el proceso y relance el servicio de verdad,
  Google Play Services, lo que hace cada fabricante. Eso va a instrumentación (emulador) o al teléfono.
- Es más lenta que `jvmTest` (arrancar el Android simulado cuesta unos segundos por clase), pero corre
  dentro de `:app:shared:check` igual que las demás.

### Una sola clase o una sola prueba

```powershell
.\gradlew.bat :app:shared:jvmTest --tests "com.hazlosano.feature.sleep.ui.PermisoEnSuenoTest"
.\gradlew.bat :app:shared:jvmTest --tests "*PermisoEnSuenoTest*"
.\gradlew.bat :app:shared:jvmTest --tests "com.hazlosano.feature.sleep.*"
```
- `--tests "<patrón>"` filtra qué pruebas corren. Puede ser el nombre completo de una clase, o llevar
  `*` como comodín: `*Permiso*` es cualquier clase cuyo nombre contenga "Permiso", y
  `com.hazlosano.feature.sleep.*` es todo ese paquete.
- Se puede repetir: `--tests "A" --tests "B"` corre las dos.
- Las comillas evitan que PowerShell interprete el `*`.

### Volver a correr aunque nada haya cambiado

```powershell
.\gradlew.bat :app:shared:jvmTest --rerun
```
- Gradle no repite una tarea si sus entradas no cambiaron (dice `UP-TO-DATE`). `--rerun` la fuerza.
  Útil cuando se sospecha de una prueba inestable o de la caché.

### Ver el resultado de las pruebas

- Reporte HTML de cada módulo y target: `app/shared/build/reports/tests/jvmTest/index.html`. Lista
  cada clase, cada prueba, su tiempo y, si falló, el mensaje.
- Los XML de `build/test-results/<tarea>/` son lo mismo para máquinas. Para contar rápido:
  ```powershell
  Select-String -Path app\shared\build\test-results\jvmTest\*.xml -Pattern 'tests="\d+"' | Select-Object -First 5
  ```
  `Select-String -Path <archivos> -Pattern <expresión>` busca la expresión en los archivos, como
  `grep`. `'tests="\d+"'` es "tests=", comillas, uno o más dígitos (`\d+`) y comillas.

### Las pruebas de `build-logic` (la herramienta de cobertura)

```powershell
.\gradlew.bat -p build-logic test
```
- `-p <carpeta>` ejecuta Gradle en otra carpeta como si fuera la raíz. `build-logic` es un build
  aparte (incluido por `settings.gradle.kts`) con la lógica de `changeCoverage` y sus pruebas.

---

## 3. Cobertura

La cobertura dice **qué líneas ejecutó alguna prueba**. No dice si la prueba comprobaba lo correcto:
una línea cubierta por una prueba sin `assert` cuenta igual. Es una señal de qué falta, no una nota de
calidad.

### El reporte

```powershell
.\gradlew.bat koverHtmlReport
```
- Corre las pruebas que Kover mide (`jvmTest` y `testAndroidHostTest` de `core` y `app/shared`) con un agente que anota
  cada línea ejecutada, y genera el reporte.
- Ábrelo en `build/reports/kover/html/index.html` (el conjunto) o en
  `core/build/reports/kover/html/index.html` (sólo un módulo). Cada archivo se ve con sus líneas en
  verde (cubiertas), rojo (no) o amarillo (una rama de un `if` sin probar).

```powershell
.\gradlew.bat koverXmlReport
```
- El mismo reporte en XML (`build/reports/kover/report.xml`), que es el que lee `changeCoverage`.

```powershell
.\gradlew.bat :core:koverHtmlReport
```
- Sólo un módulo: más rápido cuando sólo tocaste `core`.

**Qué no se mide:** el código que generan SQLDelight y los recursos de Compose (no lo escribimos) y
las `@Preview`. Está en el bloque `kover { reports { filters { excludes … } } }` de
`build.gradle.kts` y `app/shared/build.gradle.kts`. Android (`androidMain`) se mide con las pruebas
de Robolectric.

### El umbral de cada módulo

```powershell
.\gradlew.bat koverVerify
```
- Falla si la cobertura de líneas de un módulo baja de su mínimo. También corre dentro de `check`.
- Mínimos actuales (lo medido, redondeado hacia abajo): `core` 97 %, `app/shared` 69 %.
  Están en `minBound(…)` de cada `build.gradle.kts`. **Sólo se suben**: cuando un slice deje la
  cobertura más alta, se sube el número en ese mismo cambio.

### La cobertura del cambio

```powershell
.\gradlew.bat changeCoverage
```
- Compara tu rama con `main` (lo commiteado en la rama y lo que todavía no), toma las líneas
  **nuevas o modificadas** y mira en el reporte de Kover cuántas cubrió alguna prueba. Falla si son
  menos del 80 %.
- Antes corre `koverXmlReport` solo; no hace falta lanzarlo aparte.
- La salida lista cada línea sin cubrir con su archivo, y aparte el código que tocaste y Kover no
  mide (iOS, web, los módulos `app/*` de entrada, `build-logic`). Ese no cuenta como
  cubierto ni como fallo: hay que probarlo en su capa.

```powershell
.\gradlew.bat changeCoverage "-PchangeCoverage.base=perf/arranque-rapido"
.\gradlew.bat changeCoverage "-PchangeCoverage.minimum=90"
```
- `-P<nombre>=<valor>` pasa una propiedad a Gradle. `changeCoverage.base` es contra qué rama
  comparar (por defecto `main`): útil con ramas apiladas, para medir sólo lo de la tuya.
  `changeCoverage.minimum` cambia el 80 %.
- En PowerShell, **pon entre comillas** todo el `-P…`: si no, PowerShell parte el argumento en el
  punto y Gradle recibe basura (`Task '.base=…' not found`).

---

## 4. Pruebas en dispositivo

### El emulador gestionado por Gradle

Las pruebas de instrumentación y E2E corren en un emulador que **Gradle descarga, arranca sin
ventana, usa y apaga**. Está declarado en `app/androidApp/build.gradle.kts` y en
`app/e2e/build.gradle.kts` con el nombre `pixel6Api35`: un Pixel 6 con Android 15 (API 35), como el
teléfono de pruebas, con la imagen **Google APIs**. Se eligió esa imagen y no la de Google Play porque
deja ser root, y la prueba de muerte del proceso lo necesita.

- La primera vez descarga la imagen (~1.5 GB) a la carpeta del SDK de Android. Las siguientes,
  sólo arranca.
- Necesita la aceleración de hardware de Windows (Hypervisor / WHPX), la misma que el emulador de
  Android Studio.
- No toca el teléfono ni sus datos: el emulador se crea limpio cada vez.

El nombre de la tarea es `<emulador><Variante>AndroidTest`:

```
.\gradlew.bat :app:androidApp:pixel6Api35DebugAndroidTest
.\gradlew.bat :app:e2e:pixel6Api35DebugAndroidTest
```

- `pixel6Api35`: el nombre del emulador declarado en `managedDevices`.
- `Debug`: la variante del app que se instala.
- `AndroidTest`: correr las pruebas instrumentadas de ese módulo.
- Para correr las dos en una sola vez: `.\gradlew.bat pixel6Api35DebugAndroidTest` (sin módulo,
  Gradle la busca en todos).
- El reporte queda en
  `<módulo>/build/reports/androidTests/managedDevice/debug/pixel6Api35/index.html`.

**No van dentro de `check`**: tardan minutos, y `check` es lo que se corre en cada cambio. Se corren
cuando se toca lo que prueban: el servicio de grabación, las migraciones, la navegación del arranque.

### Instrumentación (`app/androidApp/src/androidTest`)

Corre **dentro del proceso del app**, con su código y su contexto. Sirve para lo que sólo un Android
real responde. Hoy: las migraciones `.sqm` sobre el SQLite del sistema, aplicadas por
`SQLiteOpenHelper` como en un app que se actualiza (`AndroidMigrationsTest`). Usa sus propios archivos
de base, nunca `hazlosano.db`.

### E2E (`app/e2e`)

Un módulo aparte que maneja el app **desde fuera**: UiAutomator toca la pantalla como una persona y
`adb shell` hace lo que haría el sistema. Corre en su propio proceso (*self-instrumenting*), por eso
puede matar el del app y seguir viva para ver qué pasa después.

- `RecordingSurvivesProcessDeathTest`: empieza una salida desde el tracker, vuelve al inicio del
  teléfono, mata el proceso con `kill -9` como root (como el *low memory killer*), y comprueba que
  Android levanta el servicio solo, en primer plano, y que la duración sigue contando desde el
  principio.
- `SleepPermissionTest`: abrir no pregunta nada; «Activar» en Sueño → «Allow» concede el permiso y
  quita la tarjeta; negarlo dos veces lo bloquea y «Abrir ajustes» lleva a los del app.
- `BatteryExemptionTest`: «Permitir» en el aviso de batería abre el diálogo del sistema, y aceptarlo
  saca al app del ahorro de batería.
- `RecordingSurvivesProcessDeathTest` tiene además el caso **sin** la excepción de batería: tras
  matar el proceso, abrir el app encuentra la misma salida.
- `OfflineMapTest`: con el modo avión y el app recién instalada (sin la copia del estilo que guarda
  MapLibre), el tracker avisa que no hay señal y el mapa monta sus capas sobre el fondo de respaldo;
  al quitar el modo avión vuelve el mapa con calles sin salir del tracker; con red, el mapa sale como
  siempre; y con el mapa de la región bajado desde Ajustes (14 MB de GitHub: necesita red), cerrar
  el app y abrirlo sin red carga ese mapa sin aviso, y MapLibre no se queja del archivo ni de las
  fuentes. Que las capas se montaron se lee del registro del mapa
  (`logcat -s MovementMap`). Al terminar vuelve a prender la red, pase lo que pase.
- Las ayudas comunes (abrir, tocar, matar el proceso, leer la duración, prender y apagar la red)
  viven en `HazloSanoApp`.
- **Cada prueba empieza con el app recién instalado** (`pm clear`), y por eso **se saltan solas
  fuera de un emulador** (miran `ro.kernel.qemu`): en tu teléfono borrarían el historial.
- Antes de la primera prueba se espera a que el emulador se calme (hasta 4 min): recién arrancado
  tiene 2 núcleos ocupados por Play Services, y el app no consigue CPU para dibujar.
- Antes de empezar concede los permisos con `pm grant`, saca el app del ahorro de batería con
  `dumpsys deviceidle whitelist +com.hazlosano` y pone el app en español con
  `cmd locale set-app-locales com.hazlosano --locales es-MX`: el emulador viene en inglés y las
  pruebas buscan los textos que ve quien usa el app.

**Lo frágil del emulador, y cómo lo maneja la prueba.** Recién arrancado, el emulador va saturado:
Play Services se pone al día y hasta System UI muestra «isn't responding». La prueba contesta «Wait»
a esos avisos y lo anota en el registro con la etiqueta `HazloSanoE2E`. Las esperas son de 45 s porque
el APK de debug tarda en pintar su primera pantalla. Para volver a correrla aunque nada haya cambiado,
añade `--rerun`: Gradle da por buena una prueba de dispositivo que ya pasó con las mismas entradas.

**En un teléfono conectado** (`connectedDebugAndroidTest`) la de muerte del proceso falla diciendo
que no pudo matar el proceso: un teléfono normal no deja ser root. Las de instrumentación sí corren,
pero respalda antes la base (abajo).

### Rendimiento

- **Medir el arranque:** `.\gradlew.bat :app:baselineprofile:connectedBenchmarkReleaseAndroidTest`
  con el teléfono conectado (`StartupBenchmark`): diez arranques en frío sin compilar, con perfil y
  del tracker de referencia. Cómo leerlo y qué pide (batería, `ANDROID_SERIAL`) en
  `docs/medir-arranque.md`, sección 8.
- **Rendimiento a mano:** `docs/medir-arranque.md`, con cada comando de `adb` explicado.
- **Regenerar el perfil de arranque:** `.\gradlew.bat :app:androidApp:generateBaselineProfile`,
  también en `docs/medir-arranque.md`.

**Antes de correr cualquier prueba en tu teléfono personal, respalda la base** (ver
`docs/medir-arranque.md`): las pruebas instrumentadas instalan y pueden desinstalar el app, y
desinstalar borra sus datos. `gradle.properties` deja el app instalada al terminar
(`android.injected.androidTest.leaveApksInstalledAfterRun=true`), pero un respaldo no cuesta nada.

---

## 5. La regla para cada cambio

1. **Todo cambio de comportamiento trae sus pruebas**, en la capa más baja que pueda verlo.
2. **`changeCoverage` pasa** (80 % de las líneas nuevas o modificadas) antes de dar el cambio por
   terminado.
3. **`koverVerify` pasa**, y si el cambio subió la cobertura de un módulo, el `minBound` sube con él.
4. **Lo que sale como "sin medir" se prueba en su capa** (Robolectric, instrumentación, E2E) o se
   dice en el reporte por qué no.
5. **El reporte final de cada cambio incluye los comandos corridos** y el porcentaje que dio
   `changeCoverage`.

Cuando un cambio no puede cumplir el 80 % (por ejemplo, un composable que sólo dibuja un mapa
nativo), se dice en el reporte qué líneas quedan sin cubrir y por qué. No se baja el mínimo para que
pase.

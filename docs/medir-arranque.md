# Medir cuánto tarda el app en abrir

Cómo se midió el arranque en `docs/features/arranque-rapido-bitacora.md`, para poder repetirlo
después de cualquier cambio y comparar con números en vez de con la sensación.

## Antes de empezar

- El teléfono conectado por USB con la **depuración USB** activada (Ajustes → Opciones de
  desarrollador). `adb` viene con las platform-tools del SDK de Android.
- **Mide la versión que se va a usar, no la de depuración.** Un APK de debug es depurable y sin R8,
  y Android no lo optimiza: en el teléfono de pruebas tardó 4.4 s frente a 0.64 s de `benchmark`.
  Medir debug sólo dice cuánto tarda debug.
- **La primera apertura después de instalar no cuenta** para comparar: Android todavía no compiló
  nada. Anótala aparte, porque es la que vive quien acaba de instalar.

## 1. Comprobar qué está conectado e instalado

```powershell
adb devices
```
Lista los teléfonos que `adb` ve. Cada línea es `<número de serie>  device`. Si dice `unauthorized`,
acepta el aviso en el teléfono; si no sale nada, revisa el cable y la depuración USB.

```powershell
adb shell getprop ro.product.model
adb shell getprop ro.build.version.release
```
- `adb shell <comando>` ejecuta `<comando>` dentro del teléfono.
- `getprop <propiedad>` lee una propiedad del sistema: `ro.product.model` es el modelo y
  `ro.build.version.release` la versión de Android. Sirve para anotar en qué se midió.

```powershell
adb shell pm list packages | Select-String hazlo
```
- `pm` es el gestor de paquetes de Android; `list packages` lista los ids de las apps instaladas.
- `Select-String hazlo` (PowerShell; en bash, `grep hazlo`) deja sólo las líneas que contienen
  "hazlo".

```powershell
adb shell dumpsys package com.hazlosano | Select-String "versionName|lastUpdateTime|pkgFlags"
```
- `dumpsys package <id>` vuelca todo lo que Android sabe de esa app.
- `versionName` es la versión, `lastUpdateTime` cuándo se instaló (para saber **qué** APK es), y
  `pkgFlags` contiene `DEBUGGABLE` si es una versión de depuración. Si no aparece, es release o
  `benchmark`.

```powershell
adb shell cmd package resolve-activity --brief com.hazlosano.tracker
```
Dice qué pantalla abre el ícono de esa app, con la forma `<paquete>/<actividad>`, que es lo que pide
`am start`. Para Hazlo Sano es `com.hazlosano/.MainActivity`; el punto inicial abrevia el paquete.

## 2. Instalar la versión a medir

```powershell
adb install -r "C:\Users\<tú>\HazloSano-apks\hazlosano-1.0-2026-11-15-23b067a-benchmark.apk"
```
- `install <apk>` instala el APK que está en la computadora.
- `-r` **reemplaza** la app existente conservando sus datos. Sólo funciona si la firma es la misma:
  debug y `benchmark` usan la llave de debug de esta computadora, así que pasan de una a otra sin
  perder el historial. Con otra firma falla con `INSTALL_FAILED_UPDATE_INCOMPATIBLE`; **no
  desinstales para salir del paso**, porque desinstalar borra los datos.

## 3. Medir un arranque en frío

```powershell
adb shell am start -S -W com.hazlosano/.MainActivity
```
- `am` es el gestor de actividades; `start <paquete>/<actividad>` abre esa pantalla, como tocar el
  ícono.
- `-S` **detiene el proceso antes** de abrir. Sin él, si el app estaba en memoria, se mide un
  arranque en caliente, que es mucho más rápido y no es lo que se quiere comparar.
- `-W` **espera** a que la pantalla termine de abrirse e imprime los tiempos.

La salida trae:

| Línea | Qué significa |
|---|---|
| `Status: ok` | Abrió. Otro valor es un error |
| `LaunchState: COLD` | Arranque en frío (proceso nuevo). `UNKNOWN` lo dan algunos fabricantes, que no lo informan |
| `TotalTime` | Desde que se pidió abrir hasta el primer cuadro del app. **Es la métrica preferida** |
| `WaitTime` | Lo mismo más lo que tardó el sistema en atender la petición. Se usa cuando no hay `TotalTime` |

El teléfono de pruebas (`A40`, Android 15) da `LaunchState: UNKNOWN` y no da `TotalTime`, así que la
bitácora usa `WaitTime`. Compara siempre la misma métrica.

### Otra fuente: la línea `Displayed` del log

```powershell
adb logcat -c
adb shell am start -S -W com.hazlosano/.MainActivity
adb logcat -d -s ActivityTaskManager:I
```
- `logcat` es el registro del sistema. `-c` lo **vacía**, para que lo que se lea después sea sólo de
  este arranque.
- `-d` imprime lo que hay y termina (sin `-d` se queda escuchando).
- `-s ActivityTaskManager:I` filtra: sólo la etiqueta `ActivityTaskManager`, desde el nivel `I`
  (información). Ahí sale `Displayed com.hazlosano/.MainActivity: +642ms`.

Algunos fabricantes no escriben esa línea; en el teléfono de pruebas no sale.

## 4. Repetir y quedarse con la mediana

Un solo arranque no dice nada: varía con lo que el teléfono esté haciendo. Se hacen **cinco**, con
pausas, y se compara la **mediana** (el valor del medio una vez ordenados), que no se deja arrastrar
por una corrida rara como lo haría el promedio.

```powershell
for ($i = 1; $i -le 5; $i++) {
    adb shell am start -S -W com.hazlosano/.MainActivity | Select-String "WaitTime|TotalTime"
    Start-Sleep -Seconds 3
    adb shell input keyevent KEYCODE_HOME
    Start-Sleep -Seconds 2
}
```
- `for (...)` repite el bloque cinco veces.
- `Start-Sleep -Seconds 3` deja que el app termine de cargar antes de salir de ella.
- `input keyevent KEYCODE_HOME` simula pulsar el botón de inicio, para que cada corrida empiece con
  el app en segundo plano, igual que la anterior.

Para el tracker, cambia el componente por `com.hazlosano.tracker/com.hazlosano.app.MainActivity`.

## 5. Comprobar que el arranque rápido no esconde un fallo

Un app que se cierra al abrir también "arranca rápido". Después de medir:

```powershell
adb logcat -d -b crash
adb logcat -d | Select-String "FATAL|AndroidRuntime|ClassNotFound|NoSuchMethod|MissingResource"
adb exec-out screencap -p > inicio.png
```
- `-b crash` lee el búfer de **cierres inesperados**; vacío es lo esperado.
- La segunda línea busca en el log los errores típicos de una versión con R8: una clase o un método
  que R8 quitó porque sólo se usaba por reflexión, o un recurso que no llegó al APK.
- `exec-out screencap -p` hace una captura de pantalla y la manda a la computadora como PNG
  (`exec-out`, a diferencia de `shell`, no altera los bytes). Ábrela y mira que Inicio esté completo.

## 6. Comparar con y sin el código compilado

Android no ejecuta un APK siempre igual: al principio interpreta y compila "al vuelo" (JIT), y más
tarde, con el teléfono inactivo y cargando, precompila a código nativo lo que se usa (AOT). Para
comparar dos versiones hay que ponerlas en el **mismo** estado, o se mide la diferencia entre "recién
instalado" y "ya optimizado", no entre versiones.

```powershell
adb shell cmd package compile --reset com.hazlosano
```
- `cmd package compile` controla la compilación de una app.
- `--reset` **borra lo compilado**: deja el app como recién instalada, sin código nativo.

```powershell
adb shell am broadcast -a androidx.profileinstaller.action.INSTALL_PROFILE com.hazlosano/androidx.profileinstaller.ProfileInstallReceiver
adb shell cmd package compile -f -m speed-profile com.hazlosano
```
- **Primero hay que darle el perfil a Android.** Instalado con `adb`, el perfil que trae el APK
  (`assets/dexopt/baseline.prof`) no se aplica solo: lo copia `profileinstaller` dentro del app, y
  sin eso `speed-profile` **no compila nada**. `am broadcast -a <acción> <paquete>/<receptor>` manda
  esa orden directamente al receptor de `profileinstaller`; `result=1` es que lo instaló.
- `-m speed-profile` compila a nativo **sólo lo que dice el perfil**. Es lo que haría el teléfono
  por sí mismo con el tiempo (con el teléfono inactivo y cargando), y lo que hace Play al instalar.
- `-f` lo **fuerza** aunque Android crea que ya está al día.
- Otros modos: `verify` (nada compilado, sólo verificado) y `speed` (todo compilado). `speed` no
  es realista: ningún usuario lo tiene.

**Comprueba siempre el estado antes de medir**, porque un comando que dice `Success` puede no haber
compilado nada:

```powershell
adb shell dumpsys package dexopt | Select-String "com.hazlosano-" -Context 0,1
```
- `dumpsys package dexopt` lista el estado de compilación de cada app.
- `-Context 0,1` enseña también la línea siguiente, que es la que dice `[status=…]`: `verify` es
  sin compilar y `speed-profile` compilado con perfil. Si tras `speed-profile` sigue en `verify`,
  Android no tenía perfil: falta el `am broadcast`.

Comparación justa, la misma versión en los dos estados, una detrás de otra:

```powershell
adb shell am broadcast -a androidx.profileinstaller.action.INSTALL_PROFILE com.hazlosano/androidx.profileinstaller.ProfileInstallReceiver
adb shell cmd package compile -f -m speed-profile com.hazlosano
# comprobar status=speed-profile, y nueve arranques como en el paso 4
adb shell cmd package compile --reset com.hazlosano
# comprobar status=verify, y otros nueve
```

Si la diferencia entre medianas es menor que lo que varían las corridas entre sí (en el teléfono de
pruebas, unos ±100 ms), **no hay diferencia**, aunque un número sea menor.

## 7. Regenerar el perfil de arranque

El perfil (`app/androidApp/src/main/generated/baselineProfiles/`) es la lista del código que se usa al
abrir el app. Se genera abriendo el app de verdad en el teléfono conectado:

```powershell
.\gradlew.bat :app:androidApp:generateBaselineProfile
```
- Construye una versión `nonMinifiedRelease` del app y el módulo `:app:baselineprofile`, los
  instala, y corre `BaselineProfileGenerator`: abre Inicio y pasa por las pestañas de los pilares.
- Tarda unos 8 minutos. Al terminar copia `baseline-prof.txt` y `startup-prof.txt` a `src/main`;
  esos dos archivos van en el repositorio.
- **Comprueba que llegó al APK.** El perfil fusionado de la variante debe contener código del app:
  ```powershell
  Select-String -Path app\androidApp\build\intermediates\merged_art_profile\benchmark\mergeBenchmarkArtProfile\baseline-prof.txt -Pattern "com/hazlosano" | Measure-Object
  ```
  Un `Count` de 0 es que sólo lleva los perfiles de las librerías. Con AGP 9 pasaba: la carpeta
  `generated/baselineProfiles` se añade a mano en `app/androidApp/build.gradle.kts`.
- **Respalda antes la base del teléfono** (ver abajo). `gradle.properties` tiene
  `android.injected.androidTest.leaveApksInstalledAfterRun=true` para que Gradle no desinstale el
  app al terminar, que borraría sus datos, pero un respaldo no cuesta nada.
- Después, desinstala la app de pruebas que deja: `adb uninstall com.hazlosano.baselineprofile`.

Cuándo regenerarlo: cuando cambie mucho lo que se ve al abrir (una pantalla de Inicio nueva, otra
navegación). Un perfil viejo no rompe nada; sólo deja de cubrir el código nuevo.

### Respaldar la base del teléfono

`run-as` sólo funciona con un APK **depurable**, así que primero se instala el de debug encima:

```powershell
adb install -r "C:\Users\<tú>\HazloSano-apks\hazlosano-1.0-<fecha>-<commit>.apk"
adb exec-out run-as com.hazlosano cat databases/hazlosano.db > hazlosano.db
```
- `run-as <paquete>` ejecuta el comando **como si fuera el app**, con acceso a su carpeta privada.
- `cat databases/hazlosano.db` lee la base; `exec-out` la manda a la computadora sin alterar los
  bytes, y `>` la guarda en un archivo.

Para restaurarla, con el APK de debug instalado y el app cerrado (todavía no se ha necesitado, así
que estos tres comandos no se han probado en el teléfono):

```powershell
adb shell am force-stop com.hazlosano
adb push hazlosano.db /data/local/tmp/hazlosano.db
adb shell run-as com.hazlosano cp /data/local/tmp/hazlosano.db databases/hazlosano.db
```

## 8. Medirlo solo, con Macrobenchmark

Los pasos 3 a 6, hechos por una prueba: `StartupBenchmark` en `:app:baselineprofile`. Abre el app en
frío diez veces en cada estado y da la mediana, el mínimo y el máximo.

```powershell
$env:ANDROID_SERIAL = "<número de serie del teléfono>"
.\gradlew.bat :app:baselineprofile:connectedBenchmarkReleaseAndroidTest
```
- `ANDROID_SERIAL` dice a Gradle en **qué** dispositivo correr. Sin él corre en todos los que vea
  `adb devices`, emuladores incluidos, y un emulador no dice nada del teléfono lento.
- La tarea construye la variante `benchmarkRelease` (R8, perfilable, firmada con la llave de debug) y
  la **instala encima** del app: misma firma, los datos se quedan. Aun así, **respalda antes la base**
  (sección 7). Al terminar queda instalada esa variante, que no es depurable: para volver a respaldar
  con `run-as`, instala encima el APK de debug.
- **Batería al 25 % o más.** Con menos, Macrobenchmark se niega (`LOW-BATTERY`): un teléfono con poca
  batería se frena y los números no valdrían.
- La pantalla tiene que estar encendida y desbloqueada.

Mide tres cosas:

| Prueba | Estado | Qué representa |
|---|---|---|
| `arranqueSinCompilar` | `CompilationMode.None` | Recién instalado por `adb` o Drive |
| `arranqueConPerfil` | `Partial(Require)`: el perfil de arranque aplicado | Lo que deja Play al instalar, o el teléfono con el tiempo |
| `arranqueDelTrackerDeReferencia` | `None` | La referencia: un app más chica, mismo teléfono y mismo día |

`Require` falla si el APK no trae perfil, en vez de medir sin él sin decir nada.

La métrica es `timeToInitialDisplayMs`: hasta el **primer cuadro** del app, como `TotalTime` (paso 3).
Cada arranque espera además a ver «Inicio» antes de pasar al siguiente, pero esa espera no cuenta.

**No compares sus números con los de `am start`.** En el teléfono de pruebas salen casi el doble
(~570 ms frente a ~320 ms del mismo APK sin compilar): Macrobenchmark graba una traza del sistema
mientras mide, y en un teléfono lento eso pesa. Compara Macrobenchmark con Macrobenchmark.

La corrida completa tarda unos 20 minutos. Gradle no imprime los números: están en
`app/baselineprofile/build/outputs/androidTest-results/connected/benchmarkRelease/` (el XML dice qué
pasó) y, con cada corrida, en
`app/baselineprofile/build/outputs/connected_android_test_additional_output/benchmarkRelease/connected/<teléfono>/`,
en un `*-benchmarkData.json`.

El tracker se mide sin compilar para compararlo en el mismo estado; eso borra lo que Android tenía
precompilado de él. Lo vuelve a compilar solo, con el teléfono inactivo y cargando.

## 9. Anotarlo

En la bitácora de la feature: el teléfono y su Android, qué APK (commit y variante), las cinco
corridas, la mediana y la métrica usada (`TotalTime` o `WaitTime`).

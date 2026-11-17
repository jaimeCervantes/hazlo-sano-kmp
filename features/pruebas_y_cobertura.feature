Feature: Cada cambio llega con sus pruebas, y se puede comprobar

  Context:
  - Problem: hay unas 690 pruebas pero nada dice qué código quedó sin probar; el código Android de
    app/shared no tiene ninguna, y las validaciones en el teléfono se hacen a mano y se pierden.
  - Savings: menos fallos que sólo aparecen trotando, menos pruebas manuales repetidas, y cada cambio
    con su prueba sin depender de acordarse.
  - Why: el proyecto crece por slices; sin una regla medible, la calidad depende de la memoria de
    quien programa.

  Como quien cambia el código de Hazlo Sano
  Quiero saber qué de lo que cambié quedó sin probar
  Para no descubrirlo en el teléfono, trotando

  # ─────── Slice 1 — medir ───────

  Note: "líneas del cambio" son las líneas ejecutables nuevas o modificadas en `git diff` contra
  `main`, más lo no commiteado. Una línea en blanco, un comentario o un `import` no es ejecutable:
  Kover no la cuenta y aquí tampoco.

  @slice-1
  Scenario Outline: changeCoverage decide según lo cubierto de las líneas del cambio
    Given un cambio con <ejecutables> líneas ejecutables nuevas o modificadas en código medido
    And las pruebas cubren <cubiertas> de ellas
    When corro changeCoverage con el mínimo de 80 %
    Then <resultado>

    Examples:
      | ejecutables | cubiertas | resultado                                              | reason                              |
      | 10          | 8         | pasa con 80 %                                          | el borde cuenta                     |
      | 10          | 7         | falla con 70 % y lista las 3 líneas sin cubrir          | lo que hay que probar, con su línea |
      | 0           | 0         | pasa: no hay líneas ejecutables que medir               | un cambio sólo de docs o comentarios |

  @slice-1
  Scenario: Las líneas de código que Kover no mide se listan aparte
    Given un cambio que toca "SleepMonitor.kt" en androidMain, que Kover todavía no mide
    And 10 líneas medidas de commonMain, 9 de ellas cubiertas
    When corro changeCoverage
    Then pasa con 90 %
    And lista "SleepMonitor.kt" como sin medir, sin contarlo como cubierto ni como fallo

  @slice-1
  Scenario: Las líneas de un archivo borrado o de pruebas no cuentan
    Given un cambio que borra "Greeting.kt" y añade "GeoDistanceTest.kt"
    When corro changeCoverage
    Then ninguna de esas líneas entra en la cuenta

  @slice-1
  Scenario Outline: El umbral de cada módulo sólo sube
    Given que el mínimo de <modulo> es <minimo> %, lo medido el 2026-11-15 redondeado hacia abajo
    When la cobertura de líneas de <modulo> queda en <medido> %
    Then koverVerify <resultado>

    Examples:
      | modulo     | minimo | medido | resultado |
      | core       | 75     | 75.4   | pasa      |
      | core       | 76     | 75.4   | falla     |
      | app/shared | 57     | 57.5   | pasa      |

  # ─────── Slices futuros ───────

  # ─────── Slice 2 — huecos de core ───────

  @slice-2
  Scenario: Los casos de uso de core se prueban en core
    Given las pruebas de GetSleepAnalysisUseCase y GetSleepHistoryUseCase vivían en app/shared
    When corro ".\gradlew.bat :core:koverXmlReport"
    Then esas pruebas corren en core y su código cuenta en la cobertura de core

  @slice-2
  Scenario: La lógica de core sin pruebas ya tiene las suyas
    Given exportar una ruta a GPX, buscar en el catálogo, buscar productos, el historial de salidas,
      el inicio y el muestreo de la silueta no tenían ninguna prueba
    When corro ".\gradlew.bat :core:check"
    Then cada uno tiene pruebas en verde
    And la cobertura de core queda en al menos 97 % y su minBound sube a 97

  # ─────── Slice 3 — Robolectric para el código Android ───────

  Note: Robolectric simula Android dentro de la JVM. Arranca el servicio real, concede o niega
  permisos, y deja ver la notificación o la pantalla que el app quiso abrir. No reproduce que Android
  mate el proceso de verdad: eso es el slice 4.

  @slice-3
  Scenario Outline: El servicio de grabación, al llegarle cada orden
    Given <antes>
    When el servicio recibe <orden>
    Then <resultado>

    Examples:
      | antes                                                   | orden                             | resultado                                                        |
      | una salida de "Subida al cerro" que paró hace 2 minutos | un Intent sin acción (relanzado)  | sigue grabando con su hora de inicio, su ruta y sus 2 puntos       |
      | una salida que paró hace 120 minutos                    | un Intent sin acción (relanzado)  | la guarda en el historial, la anuncia y se apaga                  |
      | nada pendiente                                          | un Intent sin acción (relanzado)  | se apaga sin grabar                                               |
      | una salida que paró hace 2 minutos                      | RESUME (el app al abrirse)        | sigue grabando en primer plano                                    |
      | nada                                                    | START con la ruta 7, luego STOP   | graba en primer plano con la ruta 7, y al detener se apaga         |

  @slice-3
  Scenario: Lo que se mide de Android cuenta en la cobertura
    Given las pruebas de Robolectric de app/shared
    When corro koverXmlReport
    Then MovementRecordingService tiene 89 de sus 92 líneas cubiertas
    And changeCoverage ya no lista androidMain como sin medir

  # ─────── Slice 4 — instrumentación en emulador ───────

  Note: Corren en un emulador que Gradle descarga, arranca sin ventana y apaga (Android 15, Google
  APIs). No usan el teléfono personal ni sus datos.

  @slice-4 @androidTest
  Scenario: Las migraciones funcionan sobre el SQLite de Android
    Given una base que se quedó en la versión 1
    When el app la abre con su driver de Android
    Then queda en la versión actual con las mismas tablas y columnas que una instalación nueva

  @slice-4 @androidTest
  Scenario: La salida en curso escrita en disco sigue ahí al reabrir la base
    Given una salida con 120 puntos escrita en una base migrada
    When se cierra y se vuelve a abrir, como haría un proceso nuevo
    Then están los 120 puntos, la ruta y la hora de inicio

  @slice-4 @androidTest
  Scenario: La grabación sobrevive en un Android real a que maten el proceso
    Given que permití que el app no se duerma por ahorro de batería
    And que grabo una salida desde el tracker y vuelvo al inicio del teléfono
    When el sistema mata el proceso del app sin avisar
    Then Android vuelve a levantar el servicio en otro proceso y en primer plano, sin abrir el app
    And al abrir el app la duración sigue contando desde que empezó la salida

  # ─────── Slice 5 — E2E ───────

  Note: Cada prueba empieza con el app recién instalado (`pm clear`). Por eso se niegan a correr fuera
  de un emulador: en un teléfono personal borrarían su historial.

  @slice-5 @androidTest
  Scenario: Abrir sin permiso y concederlo desde Sueño, como una persona
    Given el app recién instalado, sin el permiso de Actividad Física
    When lo abro, entro a Sueño, toco «Activar» y «Allow» en el diálogo del sistema
    Then no hubo diálogo al abrir, la tarjeta desaparece y el permiso queda concedido

  @slice-5 @androidTest
  Scenario: Negar el permiso dos veces lo bloquea
    Given el app recién instalado, sin el permiso de Actividad Física
    When toco «Activar» y lo niego, dos veces
    Then la tarjeta ofrece «Abrir ajustes», que lleva a los ajustes de Hazlo Sano

  @slice-5 @androidTest
  Scenario: «Permitir» en el aviso de batería exime al app
    Given el app recién instalado, dentro del ahorro de batería
    When inicio una salida, toco «Permitir» en el aviso y «Allow» en el diálogo del sistema
    Then el sistema deja de optimizar la batería de Hazlo Sano y la salida sigue grabando

  @slice-5 @androidTest
  Scenario: Sin la excepción de batería, la salida sigue al abrir el app
    Given que inicio una salida y contesto «Ahora no» al aviso de batería
    When el sistema mata el proceso
    Then al abrir el app la duración sigue contando desde que empezó la salida

  # ─────── Slice 6 — rendimiento ───────

  Note: Corre en el teléfono conectado, no en el emulador: lo que se mide es el teléfono lento. Instala
  la variante `benchmarkRelease` encima del app con la misma firma, así que los datos se quedan; aun
  así se respalda la base antes.

  @slice-6 @phone
  Scenario: El arranque se mide solo
    Given el teléfono conectado, con al menos 25 % de batería
    When corro ".\gradlew.bat :app:baselineprofile:connectedBenchmarkReleaseAndroidTest"
    Then reporta la mediana, el mínimo y el máximo de 10 arranques en frío hasta el primer cuadro
    And lo hace sin compilar, con el perfil de arranque, y para el tracker de referencia sin compilar
    And los datos del app siguen ahí al terminar

  @slice-7 @future
  Scenario: Cada push corre las pruebas de la computadora en GitHub
    Given un push a cualquier rama
    When termina el trabajo rápido de CI
    Then corrió las pruebas, koverVerify y changeCoverage
    And el trabajo con emulador sólo corre en los PR a main o a mano

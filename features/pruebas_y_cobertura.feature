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
  Scenario Outline: coberturaDelCambio decide según lo cubierto de las líneas del cambio
    Given un cambio con <ejecutables> líneas ejecutables nuevas o modificadas en código medido
    And las pruebas cubren <cubiertas> de ellas
    When corro coberturaDelCambio con el mínimo de 80 %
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
    When corro coberturaDelCambio
    Then pasa con 90 %
    And lista "SleepMonitor.kt" como sin medir, sin contarlo como cubierto ni como fallo

  @slice-1
  Scenario: Las líneas de un archivo borrado o de pruebas no cuentan
    Given un cambio que borra "Greeting.kt" y añade "GeoDistanceTest.kt"
    When corro coberturaDelCambio
    Then ninguna de esas líneas entra en la cuenta

  @slice-1
  Scenario Outline: El umbral de cada módulo sólo sube
    Given que el umbral de <modulo> está en el <umbral> % medido el primer día
    When la cobertura de líneas de <modulo> queda en <medido> %
    Then koverVerify <resultado>

    Examples:
      | modulo     | umbral | medido   | resultado |
      | core       | el de hoy | igual o más | pasa   |
      | core       | el de hoy | 1 punto menos | falla |
      | app/shared | el de hoy | igual o más | pasa   |

  # ─────── Slices futuros ───────

  @slice-2 @future
  Scenario: La lógica pura de core tiene sus pruebas
    Given los archivos de core que ninguna prueba menciona
    When corro koverXmlReport
    Then cada uno tiene líneas cubiertas

  @slice-3 @future
  Scenario: El código Android se prueba en la computadora
    Given MovementRecordingService con un intent vacío, como cuando Android lo relanza
    When lo arranco en una prueba de Robolectric
    Then retoma la salida escrita y Kover cuenta esas líneas

  @slice-4 @future @androidTest
  Scenario: La grabación sobrevive en un Android real a que maten el proceso
    Given una grabación en el emulador con 120 puntos simulados
    When se mata el proceso del app
    Then el servicio vuelve y sigue con los 120 puntos y la misma hora de inicio

  @slice-5 @future @androidTest
  Scenario: Abrir sin permiso y concederlo desde Sueño, como una persona
    Given el app instalado en el emulador sin el permiso de Actividad Física
    When abro el app, entro a Sueño, toco «Activar» y «Permitir»
    Then no hubo diálogo al abrir y la tarjeta desaparece al conceder

  @slice-6 @future @androidTest
  Scenario: El arranque se mide solo
    Given el teléfono conectado
    When corro StartupBenchmark
    Then reporta el tiempo hasta la primera pantalla sin compilar, con perfil y del tracker

  @slice-7 @future
  Scenario: Cada push corre las pruebas de la computadora en GitHub
    Given un push a cualquier rama
    When termina el trabajo rápido de CI
    Then corrió las pruebas, koverVerify y coberturaDelCambio
    And el trabajo con emulador sólo corre en los PR a main o a mano

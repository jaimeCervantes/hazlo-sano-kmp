Feature: El app abre rápido en un teléfono lento

  Context:
  - Problem: en el teléfono lento del usuario, Hazlo Sano tarda en abrir más que otras apps e incluso
    más que hazlosano-tracker, su primera versión.
  - Savings: menos espera y menos frustración cada vez que se abre, sobre todo antes de salir a trotar.
  - Why: un app de hábitos que cuesta abrir se abre menos, y el registro depende de que abrirla sea
    inmediato.

  Como alguien que abre el app justo antes de salir a trotar
  Quiero ver la pantalla de Inicio en cuanto toco el icono
  Para no esperar ni dudar de si el app respondió

  # ─────── Slice 1 — primero la pantalla, después lo demás; y medir ───────

  Note: el APK de debug es depurable y sin R8, y eso solo puede explicar casi toda la lentitud. Por
  eso el slice mide los tres casos antes de decidir qué más hacer.

  @slice-1
  Scenario Outline: Qué se hace antes y qué después de pintar la primera pantalla
    Given que abro el app con el permiso de Actividad Física <permiso>
    When el app arranca
    Then antes del primer cuadro no se hace nada del monitor de sueño
    And después del primer cuadro <despues>

    Examples:
      | permiso    | despues                                                         |
      | concedido  | se programa el refresco cada 6 h y se registra el monitor       |
      | sin pedir  | se pide el permiso, con Inicio ya pintado detrás                |

  @slice-1
  Scenario: Lo que se lanza tras el primer cuadro no corre en el hilo principal
    Given que el app ya pintó su primer cuadro
    When se lanzan las tareas de arranque diferidas
    Then programar el refresco y registrar el monitor corren fuera del hilo principal

  @slice-1 @androidTest
  # Manual: la firma, la instalación encima y R8 sólo se comprueban en un teléfono.
  Scenario: La variante optimizada se instala encima de la de debug sin perder nada
    Given que tengo instalado el APK de debug con 5 salidas y 1 ruta en el historial
    When instalo encima el APK "benchmark"
    Then el historial sigue teniendo las 5 salidas y la ruta
    And Inicio, los pilares, el tracker con mapa, importar una ruta y Ajustes funcionan

  @slice-1 @androidTest
  # Manual: se mide con `adb shell am start -S -W`, tres veces cada uno.
  Scenario Outline: Cuánto tarda cada versión en mostrar su primera pantalla
    Given que el app <version> está cerrado del todo
    When lo abro con "adb shell am start -S -W"
    Then queda anotado su TotalTime en la bitácora

    Examples:
      | version              |
      | Hazlo Sano debug     |
      | Hazlo Sano benchmark |
      | hazlosano-tracker    |

  # ─────── Slices futuros — se reordenan según lo medido ───────

  @slice-2 @future
  Scenario: El permiso de Actividad Física se pide al entrar a Sueño
    Given que nunca he dado el permiso de Actividad Física
    When abro el app
    Then no se me pide nada hasta que entro al pilar de Sueño

  @slice-3 @future
  Scenario: La primera pantalla sale ya con el tema elegido
    Given que elegí el tema oscuro
    When abro el app
    Then la primera pantalla se pinta oscura, sin pasar por la clara

  @slice-4 @future
  Scenario: Lo que tarda en llegar se reserva con un skeleton
    Given una sección de Inicio cuyos datos tardan en leerse
    When abro el app
    Then la sección ocupa su lugar con un skeleton hasta que llegan

  # ─────── Slice 5 — perfil de arranque ───────

  Note: en el teléfono de pruebas el perfil no mejoró el arranque habitual más allá del ruido
  (731 ms sin compilar frente a 735 ms con el perfil, mediana de 9). Donde podría notarse es en la
  primera apertura de una instalación desde Play, que aplica el perfil al instalar; con adb o Drive
  se aplica más tarde, cuando el teléfono está inactivo.

  @slice-5 @androidTest
  # Instrumentado: el perfil sólo se genera abriendo el app de verdad en un teléfono.
  Scenario: El perfil se genera recorriendo Inicio y los pilares
    Given el teléfono conectado con Hazlo Sano instalado y su historial
    When genero el perfil con ":app:androidApp:generateBaselineProfile"
    Then queda en "app/androidApp/src/main/generated/baselineProfiles/"
    And el app sigue instalada con su historial

  @slice-5 @androidTest
  # Manual: se mide como en docs/medir-arranque.md.
  Scenario Outline: Cuánto tarda con y sin el perfil compilado
    Given el APK benchmark con perfil instalado
    And su código <estado>
    When lo abro nueve veces con "adb shell am start -S -W"
    Then la mediana de WaitTime es de <mediana>

    Examples:
      | estado                                       | mediana |
      | sin compilar (cmd package compile --reset)   | 731 ms  |
      | compilado con el perfil (-m speed-profile)   | 735 ms  |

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

  # ─────── Slice 2 — el permiso de Actividad Física se pide en Sueño ───────

  Note: el app ya no abre con un diálogo del sistema delante. El pilar de Sueño explica para qué
  sirve el permiso y lo pide cuando se toca «Activar». Si Android ya no deja volver a pedirlo (se
  negó dos veces), el botón lleva a los ajustes del app.

  @slice-2
  Scenario: Abrir el app no pide el permiso
    Given que nunca he dado el permiso de Actividad Física
    When abro el app
    Then no aparece ningún diálogo de permiso
    And el monitor de sueño no arranca

  @slice-2
  Scenario Outline: Lo que enseña el pilar de Sueño según el permiso
    Given que el permiso de Actividad Física está <estado>
    When entro al pilar de Sueño
    Then <tarjeta>

    Examples:
      | estado                         | tarjeta                                                         |
      | concedido                      | no hay tarjeta de permiso                                       |
      | sin conceder, se puede pedir   | explica para qué es, con el botón «Activar»                     |
      | negado sin poder volver a pedir | explica cómo activarlo en ajustes, con el botón «Abrir ajustes» |

  @slice-2
  Scenario Outline: Lo que hace cada botón de la tarjeta
    Given la tarjeta de permiso con el botón <boton>
    When lo toco
    Then <resultado>

    Examples:
      | boton            | resultado                                        |
      | «Activar»        | el sistema pregunta por Actividad Física          |
      | «Abrir ajustes»  | se abren los ajustes de Hazlo Sano en el teléfono |

  @slice-2 @androidTest
  # Manual: el diálogo es del sistema.
  Scenario: Conceder el permiso desde Sueño arranca el monitor
    Given la tarjeta de permiso en el pilar de Sueño
    When toco «Activar» y concedo el permiso
    Then la tarjeta desaparece y el monitor de sueño arranca

  # ─────── Slice 3 — abrir sin parpadeo ───────

  Note: la ventana de Android se pintaba siempre clara (Theme.Material.Light) hasta que Compose
  dibujaba, aunque el teléfono estuviera en modo oscuro. Y el tema y el idioma elegidos llegaban un
  momento después del primer cuadro, así que el app se pintaba con los del sistema y luego cambiaba.

  @slice-3 @androidTest
  # Manual: la ventana la pinta el sistema antes que el app.
  Scenario Outline: La ventana sale del color del modo del teléfono
    Given el teléfono en modo <modo>
    When abro el app
    Then antes de que el app dibuje, el fondo ya es <fondo>

    Examples:
      | modo   | fondo                 |
      | claro  | crema (#FAF7F1)       |
      | oscuro | casi negro (#101410)  |

  @slice-3
  Scenario Outline: El app no se pinta hasta saber el tema y el idioma elegidos
    Given que elegí el tema <tema> y el idioma <idioma>
    When abro el app
    Then la primera pantalla que se pinta ya tiene el tema <tema> y el idioma <idioma>

    Examples:
      | tema    | idioma  |
      | oscuro  | inglés  |
      | claro   | español |
      | sistema | sistema |

  # Descartado: medido, Inicio se pinta completo de una vez.
  @slice-4 @future
  Scenario: Lo que tarda en llegar se reserva con un skeleton
    Given una sección de Inicio cuyos datos tardan en leerse
    When abro el app
    Then la sección ocupa su lugar con un skeleton hasta que llegan

  # ─────── Slice 5 — perfil de arranque ───────

  Note: con el perfil compilado el app abre en 533 ms frente a 739 ms sin compilar (mediana de 9,
  un 28 % menos). Instalado con adb o desde Drive, Android lo compila por su cuenta más tarde, con el
  teléfono inactivo; Play lo hace al instalar.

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
    And su código <estado>, comprobado con "dumpsys package dexopt"
    When lo abro nueve veces con "adb shell am start -S -W"
    Then la mediana de WaitTime es de <mediana>

    Examples:
      | estado                                                | mediana |
      | sin compilar (status=verify)                          | 739 ms  |
      | compilado con el perfil (status=speed-profile)        | 533 ms  |

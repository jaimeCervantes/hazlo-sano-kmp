Feature: Una salida no se pierde porque el teléfono necesite memoria

  Context:
  - Problem: en un teléfono lento, trotando con una ruta GPX cargada, cambiar a Facebook o a la cámara
    y volver al app a veces borra la salida entera. Todo lo grabado vive sólo en memoria, y Android
    mata el proceso cuando otra app le pide memoria, aunque haya servicio en primer plano.
  - Savings: no repetir recorridos, no perder entrenamientos ya hechos, y poder usar el teléfono en la
    salida sin miedo a lo que cueste.
  - Why: el pilar de Movimiento sólo sirve si se confía en que graba; historial, detalle y
    estadísticas se construyen sobre sesiones grabadas.

  Como alguien que trota siguiendo una ruta y saca fotos por el camino
  Quiero que lo que llevo grabado sobreviva a que Android cierre el app
  Para no tener que repetir la salida ni perder el registro

  # ─────── Slice 1 — lo grabado no se pierde ───────

  Note: los puntos que se escriben son los que el filtro ya confirmó, los mismos que acabarían en la
  sesión. El tramo que el filtro aún retiene —hasta 60 s— se pierde con el proceso.

  @slice-1
  Scenario: Lo que se va grabando queda escrito mientras se graba
    Given que empecé a grabar a las 07:00:00 siguiendo la ruta "Subida al cerro"
    When el filtro confirma 120 puntos
    Then queda escrito en el almacenamiento:
      | campo       | valor           |
      | inicio      | 07:00:00        |
      | ruta        | Subida al cerro |
      | puntos      | 120             |

  @slice-1
  Scenario: Al volver a abrir el app, la salida interrumpida se guarda hasta donde llegó
    Given una salida interrumpida que empezó a las 07:00:00 siguiendo "Subida al cerro"
    And su último punto escrito es de las 07:18:40, tras 2.340 m recorridos en 120 puntos
    When abro el app a las 09:00, sin ninguna grabación en curso
    Then el historial tiene una sesión nueva:
      | campo     | valor           |
      | ruta      | Subida al cerro |
      | puntos    | 120             |
      | distancia | 2.340 m         |
      | duración  | 18:40           |
    And no queda ninguna salida pendiente de recuperar

  @slice-1
  Scenario: El tracker avisa de que recuperó una salida
    Given que al abrir el app se recuperó una salida de 2.340 m y 18:40
    When abro el tracker
    Then me dice que se recuperó una salida interrumpida de 2,34 km y 18:40

  @slice-1
  Scenario Outline: Qué queda pendiente según cómo terminó la grabación
    Given que empecé a grabar y el filtro confirmó <puntos> puntos
    When la grabación <desenlace>
    Then al abrir el app se recuperan <recuperadas> salidas

    Examples:
      | puntos | desenlace                      | recuperadas | reason                                      |
      | 120    | se detiene con el botón        | 0           | ya se guardó; no hay nada que recuperar     |
      | 120    | muere con el proceso           | 1           | el caso que motiva este roadmap             |
      | 0      | muere con el proceso           | 0           | una salida sin puntos no es una sesión      |

  @slice-1
  Scenario: Una grabación viva no se recupera como si estuviera interrumpida
    Given que estoy grabando y llevo 120 puntos escritos
    When vuelvo al app sin que el proceso haya muerto
    Then la grabación sigue en curso con sus 120 puntos
    And el historial no tiene ninguna sesión nueva

  # ─────── Slice 2 — sigue grabando aunque Android mate el proceso ───────

  Note: lo que decide entre retomar y guardar es cuánto hace del último punto escrito. Media hora
  cubre de sobra una foto, un video o un mensaje; más que eso ya no es la misma salida, sino una
  olvidada, y se guarda en el historial como en el slice 1.

  Note: el hueco mientras el proceso estuvo muerto se cuenta en línea recta, del último punto al
  primero tras retomar. Con media hora como tope es lo más cercano a lo que de verdad se recorrió:
  quien saca una foto trotando sigue trotando.

  @slice-2
  Scenario Outline: Retomar o guardar según cuánto hace del último punto
    Given una salida interrumpida siguiendo "Subida al cerro" con <puntos> puntos
    And su último punto escrito es de hace <minutos> minutos
    When el app vuelve a arrancar sin ninguna grabación en curso
    Then la salida <desenlace>

    Examples:
      | puntos | minutos | desenlace                          | reason                                   |
      | 120    | 2       | sigue grabando con sus 120 puntos  | una foto o un video                      |
      | 120    | 30      | sigue grabando con sus 120 puntos  | el borde todavía cuenta como la misma    |
      | 120    | 31      | se guarda en el historial          | ya no es la misma salida                 |
      | 0      | 2       | sigue grabando sin puntos          | murió antes de confirmar el primero      |
      | 0      | 31      | se descarta sin crear sesión       | ni salida ni sesión que guardar          |

  @slice-2
  Scenario: Retomada, al detener se guarda una sola sesión con lo de antes y lo de después
    Given que grababa "Subida al cerro" desde las 07:00:00 cuando Android mató el proceso
    And el app la retomó dos minutos después
    When sigo trotando y detengo la grabación
    Then el historial tiene una sola sesión nueva
    And empieza a las 07:00:00, sigue "Subida al cerro" y tiene los puntos de antes y de después

  @slice-2
  Scenario: El tracker vuelve a dibujar la ruta de la salida retomada
    Given que se retomó una salida que sigue "Subida al cerro"
    When abro el tracker sin haber llegado desde la ruta
    Then el tracker dibuja "Subida al cerro" debajo del recorrido

  @slice-2 @androidTest
  # Instrumentado: necesita que el sistema relance de verdad un servicio START_STICKY.
  Scenario: Android relanza el servicio sin que se abra el app
    Given que grababa "Subida al cerro" con 120 puntos cuando Android mató el proceso
    When Android vuelve a levantar el servicio por su cuenta
    Then la salida sigue grabando con la misma hora de inicio y los 120 puntos de antes

  # ─────── Slice 3 — volver al app es volver al tracker ───────

  @slice-3
  Scenario: Recrear la pantalla no cierra el tracker
    Given que llegué al tracker desde "Subida al cerro" en Mis rutas
    When Android recrea la pantalla
    Then sigo en el tracker siguiendo "Subida al cerro"
    And volver atrás me lleva al detalle de la ruta y después a Mis rutas

  @slice-3
  Scenario: Abrir el app con una salida en marcha lleva al tracker
    Given que la salida se retomó al volver a abrir el app
    And el pilar de Movimiento está cerrado
    When el app ve la grabación viva
    Then abre el tracker

  @slice-3
  Scenario Outline: El tracker se abre solo una vez por salida
    Given una salida en marcha que ya se enseñó en el tracker
    When <accion>
    Then el tracker <resultado>

    Examples:
      | accion                                           | resultado          |
      | cierro el tracker con la salida en marcha        | no se vuelve a abrir |
      | la salida termina y empieza otra con el pilar cerrado | se abre otra vez   |

  @slice-3
  Scenario: Si ya estaba en otra pantalla del pilar, no me mueve
    Given que estoy en el detalle de "Subida al cerro"
    When el app ve una grabación viva
    Then sigo en el detalle de "Subida al cerro"

  # ─────── Slice 4 — que el ahorro de batería no corte la grabación ───────

  Note: se construye sin esperar al diagnóstico, por decisión del usuario: prefiere reducir cuántas
  veces se corta aunque no se sepa todavía si el fabricante es quien la corta. El `exit-info` del 14
  de noviembre no lo decide: sus muertes son de la tarde y con el app en caché, no grabando.

  Note: se ofrece una sola vez y la grabación no lo espera: ya está grabando cuando aparece.

  @slice-4
  Scenario Outline: Ofrecer, una vez, que el sistema no corte la grabación
    Given que el sistema <estado> la batería de Hazlo Sano
    And que <antes>
    When pulso Iniciar
    Then la salida empieza a grabarse
    And el app <ofrece>

    Examples:
      | estado              | antes                        | ofrece                                          |
      | optimiza            | nunca se me ofreció          | explica por qué y ofrece excluirlo del ahorro    |
      | ya no optimiza      | nunca se me ofreció          | no ofrece nada                                   |
      | optimiza            | ya contesté «Ahora no»       | no vuelve a ofrecerlo                            |

  @slice-4 @androidTest
  # Instrumentado: el diálogo es del sistema, no del app.
  Scenario: Permitir lleva al diálogo del sistema
    Given que el app me ofrece excluirlo del ahorro de batería
    When pulso «Permitir»
    Then el sistema me pregunta si Hazlo Sano puede ejecutarse en segundo plano

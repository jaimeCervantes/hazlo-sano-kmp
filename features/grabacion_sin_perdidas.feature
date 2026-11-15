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
    When abro el app y no hay ninguna grabación en curso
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

  @slice-2 @future @androidTest
  # Instrumentado: necesita que el sistema relance de verdad un servicio START_STICKY.
  Scenario: Android relanza el servicio y la salida continúa
    Given que grababa "Subida al cerro" con 120 puntos cuando Android mató el proceso
    When Android vuelve a levantar el servicio
    Then la salida sigue grabando con la misma hora de inicio y los 120 puntos de antes
    And al detener se guarda una sola sesión con lo de antes y lo de después

  # ─────── Slice 3 — volver al app es volver al tracker ───────

  @slice-3 @future
  Scenario: Recrear la pantalla no cierra el tracker
    Given que el tracker está abierto con una grabación en curso
    When Android recrea la pantalla
    Then sigo en el tracker con la ruta "Subida al cerro" dibujada

  # ─────── Slice 4 — ahorro de batería del fabricante ───────

  @slice-4 @future
  Scenario: Se ofrece excluir el app del ahorro de batería
    Given que el diagnóstico confirmó que el fabricante mata el app
    When inicio mi primera grabación
    Then el app explica por qué y ofrece excluirlo de la optimización de batería

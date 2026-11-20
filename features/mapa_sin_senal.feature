Feature: El mapa sirve donde no hay señal

  Context:
  - Problem: el pilar de Movimiento se usa sobre todo para subir cerros, y arriba no hay datos. Sin
    internet el estilo del mapa no carga, y sin estilo no se dibuja ni el recorrido ni la ruta ni el
    punto propio.
  - Savings: no perderse ni depender de la señal en el cerro; no tener que bajar para saber por dónde
    se iba.
  - Why: un app para moverse al aire libre tiene que servir donde la gente se mueve, en cualquier
    estado o país.

  Como quien sube un cerro en bici o trotando
  Quiero ver mi recorrido y mi ruta aunque no haya señal
  Para saber por dónde voy sin tener que bajar

  # ─────── Slice 1 — el recorrido se ve siempre ───────

  Note: "estilo de internet" es `osm_style.json`, que se descarga de GitHub. "Estilo de respaldo" es
  un fondo liso que viene dentro del app. MapLibre guarda copia de lo que ya descargó: con esa copia
  el estilo de internet carga aunque no haya red, y entonces no hace falta el de respaldo.

  @slice-1
  Scenario Outline: Qué estilo muestra el mapa según lo que pase al cargar
    Given el mapa está cargando el estilo de internet
    When <evento>
    Then el mapa muestra <estilo>
    And <aviso>

    Examples:
      | evento                                         | estilo                  | aviso                     | reason                                   |
      | el estilo de internet carga                    | el estilo de internet   | no hay aviso              | con señal, como hoy                      |
      | el estilo de internet carga desde la caché     | el estilo de internet   | no hay aviso              | sin señal pero ya visto antes; para MapLibre es el mismo aviso de carga |
      | falla con "Failed to load style: no network"   | el estilo de respaldo   | se ve el aviso sin señal  | sin señal y sin copia: hoy, pantalla en blanco |
      | pasan 10 s sin que cargue ni falle             | el estilo de respaldo   | se ve el aviso sin señal  | sin red, MapLibre 11.13 espera la red sin avisar que falló |

  @slice-1
  Scenario: El plazo de un estilo que ya se reemplazó no corta al siguiente
    Given el estilo de la región falló y el mapa pidió el de internet
    When se vencen los 10 s del de la región
    Then el de internet sigue con sus propios 10 s

  @slice-1
  Scenario: Una falla después de cargar no cambia el estilo
    Given el mapa ya muestra el estilo de internet
    When llega una falla de carga
    Then el mapa sigue con el estilo de internet y sin aviso

  @slice-1
  Scenario: El respaldo se pide una sola vez
    Given el estilo de internet falló y el mapa pidió el de respaldo
    When llega otra falla
    Then no se vuelve a pedir el de respaldo

  @slice-1 @androidTest
  Scenario: Sin señal y recién instalado, el recorrido se dibuja igual
    # Sólo en el emulador: hace falta MapLibre de verdad y apagar los datos del dispositivo.
    Given el app recién instalado, sin copia del estilo, y los datos y el Wi-Fi apagados
    When abro el tracker y empiezo una salida
    Then se ve el aviso "Sin señal: el mapa de fondo no cargó. Tu recorrido se sigue dibujando."
    And el mapa tiene montadas las capas del recorrido, la ruta y el punto propio

  @slice-1 @androidTest
  Scenario: Con señal, el mapa sale como siempre
    Given el app recién instalado y con red
    When abro el tracker
    Then el mapa carga el estilo de internet y no hay aviso

  # ─────── Slice 2 — vuelve el mapa al volver la señal ───────

  Note: "vuelve internet" es que Android diga que una red tiene salida a internet **comprobada**
  (`NET_CAPABILITY_VALIDATED`). Estar conectado a una antena sin datos, o a un Wi-Fi con portal de
  acceso, no cuenta: reintentar ahí dejaría el mapa sin estilo mientras espera.

  @slice-2
  Scenario Outline: Qué hace el mapa cuando vuelve internet
    Given el mapa <estado>
    When vuelve internet
    Then <resultado>

    Examples:
      | estado                                  | resultado                                                       |
      | muestra el fondo de respaldo            | pide el estilo de internet, y el aviso sigue hasta que cargue    |
      | muestra el estilo de internet           | no pide nada                                                     |
      | todavía carga el estilo de internet     | no pide nada                                                     |
      | ya reintenta el estilo de internet      | no lo vuelve a pedir                                             |

  @slice-2
  Scenario: El reintento carga y el aviso se va
    Given el mapa reintenta el estilo de internet desde el fondo de respaldo
    When el estilo de internet carga
    Then el mapa muestra el estilo de internet y ya no hay aviso

  @slice-2
  Scenario Outline: Si el reintento no carga, vuelve el respaldo
    Given el mapa reintenta el estilo de internet desde el fondo de respaldo
    When <pasa>
    Then el mapa vuelve a pedir el fondo de respaldo, para no quedarse sin estilo

    Examples:
      | pasa                                      | reason                                          |
      | el estilo de internet falla otra vez      |                                                 |
      | pasan 10 s sin que cargue                 | señal comprobada pero tan débil que no trae nada |

  @slice-2
  Scenario Outline: Cuándo dice Android que volvió internet
    Given el app escucha los cambios de la red
    When la red "wlan0" informa <capacidades>
    Then <aviso>

    Examples:
      | capacidades                                        | aviso                        | reason                                  |
      | INTERNET y VALIDATED                               | avisa que volvió internet    | hay salida comprobada                   |
      | INTERNET sin VALIDATED                             | no avisa                     | antena sin datos o portal de acceso     |
      | INTERNET y VALIDATED, dos veces seguidas           | avisa una sola vez           | la misma red no vuelve dos veces        |
      | VALIDATED, la pierde y la recupera                 | avisa dos veces              | cada vuelta cuenta                      |

  @slice-2 @androidTest
  Scenario: Al quitar el modo avión vuelve el mapa con calles
    # Sólo en el emulador: hace falta MapLibre de verdad y prender la red del dispositivo.
    Given el tracker abierto sin red, con el aviso de sin señal
    When quito el modo avión
    Then el aviso desaparece sin salir de la pantalla
    And el estilo de internet carga con las capas del recorrido montadas encima

  # ─────── Slice 3 — el mapa de la región, descargado una vez ───────

  Note: "mapa de la región" es `region.pmtiles` (14 MB, 50 km de radio), publicado como release de
  `HazloSano-MapStyles`. Se baja desde Ajustes, sección "Mapa sin señal", y se guarda en el teléfono.
  Su estilo y las fuentes de las etiquetas vienen dentro del app.

  @slice-3
  Scenario Outline: Qué ofrece la sección "Mapa sin señal" de Ajustes
    Given el mapa de la región está <estado>
    Then la sección muestra <qué>

    Examples:
      | estado                         | qué                                                     |
      | sin bajar                      | el botón "Descargar (14 MB)"                            |
      | bajándose, con 7 de 14 MB      | la barra de avance y "Descargando: 7 de 14 MB"           |
      | guardado                       | "Guardado. El mapa lo usa con o sin señal." y "Borrar"   |
      | sin terminar por falta de señal| que no se pudo descargar, y "Reintentar"                 |
      | en una plataforma sin mapa     | nada: la sección no sale                                 |

  @slice-3
  Scenario Outline: Cómo termina una descarga
    Given el mapa de la región sin bajar
    When toco "Descargar (14 MB)" y <pasa>
    Then <resultado>

    Examples:
      | pasa                                   | resultado                                                    |
      | llegan los 14 296 342 bytes            | queda guardado y la sección dice "Guardado"                  |
      | se corta la señal a la mitad           | no queda nada a medias donde el mapa lo buscaría, y se puede reintentar |
      | el servidor no lo tiene                | no queda nada, y se puede reintentar                         |
      | llegan más bytes de los que pesa       | no queda nada, y se puede reintentar                         |

  @slice-3
  Scenario: Pedirlo otra vez mientras baja no empieza otra descarga
    Given el mapa de la región bajándose
    When toco descargar otra vez
    Then sigue una sola descarga

  @slice-3
  Scenario: Un archivo de otra versión cuenta como sin bajar
    Given en el teléfono un mapa de la región de otro tamaño que el publicado
    Then la sección ofrece descargarlo
    And al bajarlo, el nuevo reemplaza al viejo

  @slice-3
  Scenario Outline: Qué estilo pide el mapa con el de la región guardado
    Given el mapa de la región guardado en el teléfono
    When el mapa <evento>
    Then el mapa muestra <estilo>

    Examples:
      | evento                                         | estilo                                   | reason                                       |
      | empieza                                        | el de la región, sin aviso               | no depende de la señal, haya o no            |
      | no puede cargar el de la región                | el de internet                           | como si no estuviera                         |
      | no puede cargar ni el de la región ni el de internet | el fondo de respaldo, con aviso    | nunca queda sin estilo                       |
      | ya muestra el de la región y vuelve internet   | sigue con el de la región                | no hay nada que recuperar                    |

  @slice-3
  Scenario: El estilo de la región sólo pide lo que hay en el teléfono
    Given el estilo de la región que viene dentro del app
    Then apunta al archivo guardado con "pmtiles://file:///…"
    And cada fuente de sus etiquetas está en los assets
    And no pide íconos

  @slice-3 @androidTest
  Scenario: Con el mapa de la región bajado, sin señal el mapa sale de él
    # Sólo en el emulador: hace falta MapLibre de verdad, la red para bajarlo y luego apagarla.
    Given el app recién instalado y con red
    When bajo el mapa de la región desde Ajustes
    And cierro el app, pongo el modo avión y abro el tracker
    Then el mapa carga el estilo de la región con las capas del recorrido montadas encima
    And no hay aviso de sin señal
    And MapLibre no se queja del archivo ni de las fuentes

  # ─────── Slices futuros ───────

  @slice-4 @future
  Scenario: Descargar el área de una ruta en otro estado
    Given la ruta "Subida al cerro" importada y con señal
    When toco "Descargar mapa" en su detalle
    Then se descarga el área de la ruta más 2 km alrededor
    And sin señal el mapa de esa zona se ve con calles

  @slice-5 @future
  Scenario: Elegir el estilo del mapa
    Given el mapa de la zona descargado
    When elijo "Relieve"
    Then el mapa muestra curvas de nivel, también sin señal

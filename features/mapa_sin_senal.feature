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
  Scenario: Si el reintento falla, vuelve el respaldo
    Given el mapa reintenta el estilo de internet desde el fondo de respaldo
    When el estilo de internet falla otra vez
    Then el mapa vuelve a pedir el fondo de respaldo, para no quedarse sin estilo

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

  # ─────── Slices futuros ───────

  @slice-3 @future
  Scenario: El mapa de la región se baja una vez y sirve sin señal
    Given el archivo del mapa de la región publicado y el teléfono con señal
    When toco "Descargar mapa de la región"
    Then el archivo queda guardado en el teléfono
    And sin señal el mapa de esa zona se ve con calles y veredas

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

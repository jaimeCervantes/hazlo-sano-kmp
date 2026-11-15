# Una salida no se pierde porque el teléfono necesite memoria

## Encuadre

- **Problem:** en un teléfono lento, trotando con una ruta GPX cargada, cambiar a Facebook o a la
  cámara para una foto o un video y volver al app a veces borra la salida entera: no hay avance, no
  hay sesión guardada, y hay que volver a pulsar Iniciar. Pasa a veces sí y a veces no, y no depende
  de cuánto tiempo se estuvo fuera.
- **Savings:** no repetir recorridos, no perder el registro de entrenamientos ya hechos, y poder usar
  el teléfono en la salida —fotos, mensajes— sin miedo a lo que cueste.
- **Why:** el pilar de Movimiento sólo sirve si se confía en que graba. Historial, detalle y
  estadísticas se construyen sobre sesiones grabadas; una que puede desaparecer sin aviso invalida
  todo lo demás.

## Lo que se encontró, con su causa

| Qué se ve | Dónde | Causa |
|---|---|---|
| La salida desaparece al volver de otra app | `SessionRecording.kt`, `MovementRecordingStore.kt` | **Todo lo grabado vive sólo en memoria**: puntos, distancia, tiempo y ruta seguida. Sólo se escribe en la base al pulsar Detener |
| …sólo a veces, sin relación con el tiempo fuera | Android | Con poca RAM, la cámara (sobre todo en video) o Facebook piden memoria y Android **mata procesos**, el nuestro incluido aunque tenga servicio en primer plano. Depende de cuánta memoria pidió la otra app, no de los minutos |
| Tras la muerte no se intenta nada | `MovementRecordingService.kt` | `START_NOT_STICKY`, y el comentario lo dice: «nothing is persisted to resume from». Aunque Android levantara el servicio, no habría de dónde retomar |
| A veces se vuelve al inicio y no al tracker | `MainScreen.kt:147` | `remember { MovementNavState() }` no sobrevive a que Android recree la pantalla (girar el teléfono con la cámara, cambio de tema). Aquí la grabación **sigue**, pero parece perdida |

**Pendiente de confirmar en el teléfono** con `adb shell dumpsys activity exit-info com.hazlosano`:
`LOW_MEMORY` confirma la memoria; un `OTHER` con nombre de optimizador apunta al ahorro de batería
del fabricante, que se ataca aparte (slice 4).

## Slices

### Slice 1 — lo grabado no se pierde

**Alcance.** Mientras se graba, la salida en curso se va escribiendo en la base: al arrancar, la hora
de inicio y la ruta seguida; después, cada punto que el filtro confirma. Si el proceso muere, al
volver a abrir el app esa salida interrumpida **se guarda en el historial hasta donde llegó**, con su
ruta, y el app lo dice. Al detener normalmente, lo escrito se descarta en cuanto la sesión queda
guardada.

**Decisiones.**
- **En SQLDelight y no en un archivo.** La base ya existe en los cinco targets y tiene migraciones
  verificadas; un archivo propio sería un segundo formato que versionar. Migración `10.sqm`, dos tablas
  nuevas, nada existente cambia.
- **Se escriben los puntos confirmados, no las lecturas crudas.** Son los mismos que acabarían en la
  sesión, así que lo recuperado se mide igual que lo detenido a mano. El precio: el último tramo que
  el filtro aún retenía —hasta 60 s— se pierde con el proceso.
- **La salida recuperada termina en su último punto**, no en la hora en que el app volvió a abrirse.
  Es la misma regla que ya aplica `stopped()`: la espera que siguió no es parte de la salida.
- **Un escritor, en orden, fuera del hilo principal.** Un punto cada uno o dos segundos durante horas,
  en un teléfono lento: las escrituras van por una cola a `Dispatchers.IO` y nunca bloquean la
  grabación.
- **La recuperación vive en `core`** (repositorio + caso de uso) y la llama el arranque del app, en
  todos los targets: `InProcessRecordingController` usa el mismo `SessionRecording`.

**Criterios de aceptación.**
- Una grabación de 120 puntos cuyo proceso muere deja en la base sus 120 puntos, la hora de inicio y
  la ruta.
- Al abrir el app sin grabación viva, esa salida aparece en el historial con 120 puntos, su ruta,
  distancia recalculada desde los puntos y duración hasta el último punto.
- El tracker avisa de que se recuperó una salida interrumpida, con su distancia y duración.
- Detener normalmente no deja nada pendiente que recuperar.
- Una salida interrumpida sin ningún punto confirmado no crea sesión vacía.
- `:app:shared:verifyCommonMainHazloSanoDatabaseMigration` en verde con `10.sqm`.

### Slice 2 — la salida sigue grabando aunque Android mate el proceso

**Alcance.** `START_STICKY`: cuando Android levanta el servicio solo, retoma la salida desde lo
escrito —mismos puntos, misma hora de inicio, misma ruta— y sigue grabando. Al volver al app el
tracker enseña **una sola salida continua**, no dos. La recuperación del slice 1 queda para cuando
Android no levanta el servicio.

**Decisiones (al empezarlo).**
- **Retomar o guardar lo decide el tiempo desde el último punto escrito**: hasta 30 min se retoma,
  más se guarda en el historial como en el slice 1. Media hora cubre una foto, un video o un mensaje;
  más ya es una salida olvidada, y retomarla sumaría la espera.
- **Se retoma en cuanto el app vuelve a abrirse**, además de cuando Android relanza el servicio. El
  relanzamiento por `START_STICKY` llega desde segundo plano, y en Android 12+ un servicio de
  ubicación arrancado así puede tener prohibido pasar a primer plano; abrir el app sí lo permite. Si
  el relanzamiento no puede pasar a primer plano, se apaga y deja lo escrito para cuando se abra.
- **El hueco se cuenta en línea recta.** *Cambia el criterio original* («el hueco no suma
  distancia»): con media hora de tope, quien saca una foto trotando sigue trotando, y la recta es lo
  más cercano a lo que recorrió. Cero metros sería más falso que la recta.
- **El servicio relanzado inicializa la base él mismo**: arranca sin `MainActivity`.
- **Un candado de proceso** entre el servicio relanzado y el app que se abre, para que la misma
  salida no se retome y se recupere a la vez.

**Criterios.** Tras una muerte, la sesión guardada al detener tiene los puntos de antes y después y
la hora de inicio original; la ruta GPX vuelve a dibujarse en el tracker; una interrupción de más de
30 min se guarda en vez de retomarse.

### Slice 3 — volver al app es volver al tracker

**Alcance.** Si hay una grabación en curso, abrir o recrear el app lleva al tracker, con la ruta
seguida cargada. La pila de navegación de Movimiento sobrevive a la recreación de la pantalla.

**Criterios.** Girar el teléfono o cambiar el tema con el tracker abierto no lo cierra; abrir el app
con una grabación viva cae en el tracker.

**Decisiones (al empezarlo).**
- **Una vez por grabación.** El tracker se abre la primera vez que se ve una salida viva con el
  pilar cerrado. Quien lo cierra con la salida en marcha quiere estar en otro sitio, y reabrírselo
  sería pelear con él.
- **No mueve a quien ya está dentro del pilar**: si estaba mirando una ruta, se queda ahí.
- **La pila se guarda como texto** (`MovementDestinationCodec`) donde Android guarda el estado de la
  pantalla, así que sobrevive a recrearla y a que Android la reconstruya tras matar el proceso. Lo
  que no se entienda al volver se descarta en vez de fallar.

### Slice 4 — el ahorro de batería del fabricante no la mata

**Alcance.** Al pulsar Iniciar, si el sistema todavía optimiza la batería del app y nunca se le ha
ofrecido, explicar por qué y ofrecer excluirlo. **Se construye sin esperar al diagnóstico**, por
decisión del usuario: prefiere reducir cuántas veces se corta aunque la causa no esté confirmada.

**Decisiones.**
- **Una sola vez**, recordada en la tabla clave/valor de ajustes (sin migración). Se marca al
  enseñarlo, no al contestar: «Ahora no» también es una respuesta.
- **No bloquea**: la salida ya está grabando cuando aparece el diálogo.
- **Diálogo directo del sistema** (`ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`), con la lista
  general de optimización como respaldo en fabricantes que no lo tienen. Necesita el permiso
  `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, que **Google Play revisa al publicar**: lo admite para apps
  cuya función principal se rompe sin él. Si algún día se publica y Play lo objeta, el cambio es usar
  sólo la lista general, que no necesita permiso.
- Sólo Android: en los demás targets nunca hace falta.

**Lo que se sabe y lo que no.** El `exit-info` del 14 de noviembre **no sirve para decidirlo**: sus 16
muertes van de las 18:17 a las 19:49, después del trote de las 6:30–8:30, y todas son con
`importance=400` (app en caché, sin servicio). Dicen que con el app en segundo plano Android la mata
por memoria; no dicen quién la mata **mientras graba** (`importance=125`), que es el caso de este
roadmap. Hace falta un `exit-info` tomado justo después de perder una grabación.

**Mientras tanto no es urgente:** con los slices 1–3, aunque el fabricante matara el servicio, la
salida se retoma al volver al app. Este slice sólo reduciría cuántas veces pasa.

**Lo que sí apareció y queda fuera de este roadmap:** el monitor de sueño
(`SleepMonitor.getDefaultSleepSegmentRequest()`) pide eventos de clasificación que despiertan el
proceso cada pocos minutos todo el día, y Android lo vuelve a matar. Es memoria y batería gastadas en
un teléfono que no las tiene; pertenece al pilar de Sueño.

## Fuera de alcance

- Recuperar el archivo de traza de diagnóstico de una salida interrumpida.
- Builds de iOS: el slice 1 los cubre por ser código común; los slices 2 y 3 son de Android.

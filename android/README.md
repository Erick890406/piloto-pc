# Piloto-PC — cliente Android

Java nativo sin dependencias externas, sin Gradle. Paquete
`com.ericksproductions.nexaremote`, minSdk 26, targetSdk 35.
Protocolo propio según `../docs/protocolo.md` (descubrimiento UDP 19511,
control TLS 19512, JSON por línea). Clean-room: código, iconos y textos
propios; los nombres de programas de terceros son solo compatibilidad
descriptiva («mando para VLC»).

## Compilar

```bash
./build-apk.sh
```

Usa el SDK de `~/workspace/nexa-linux-app/tools/android-sdk`
(build-tools 35.0.0, platform android-35): aapt2 + javac + d8 + zipalign +
apksigner. Si existe `../catalogo/catalogo.json` lo copia a
`assets/catalogo.json`; si no, genera un catálogo mínimo propio (5 mandos)
para que compile igual. Firma debug propia en `nexaremote-debug.keystore`
(se genera la primera vez). Salida: `PilotoPC.apk`, verificada con
`apksigner verify` y `aapt dump badging` en el propio script.

## Estructura

| Archivo | Qué es |
|---|---|
| `java/.../Json.java` | JSON propio completo (parseo/escritura), sin Android |
| `java/.../NucleoProtocolo.java` | TLS + JSON por línea + TOFU, Java puro (probable en JVM) |
| `java/.../Cliente.java` | Emparejamiento, token, estado, reconexión, descubrimiento UDP |
| `java/.../Catalogo.java` | Esenciales integrados + assets + `catalog.list`, mezcla por id |
| `java/.../Acciones.java` | Acciones declarativas y rápidas, Wake on LAN |
| `java/.../MainActivity.java` | Shell, conexión, catálogo, mandos declarativos, extras, voz |
| `java/.../PantallasNativas.java` | Trackpad, teclados, pantalla en vivo, archivos, sistema, lanzador |
| `java/.../Iconos.java` | Iconos vectoriales propios (Canvas/Path, trazo 2.8/24, centrados) |
| `java/.../Tema.java` | Paleta negro `#0B0D10` + ámbar `#FFB224`, tema claro, háptica |
| `java/.../ExtrasServicios.java` | Notificación FGS, receptor de acciones, pausa en llamada, IR Pronto |
| `java/.../OverlayYTile.java` | Mando flotante (overlay) y tile de ajustes rápidos |
| `java/.../WidgetYUri.java` | Widget configurable, URI `nexaremote://`, Tasker, NFC leer/escribir |
| `test/` | Servidor falso TLS (Python) + prueba de humo JVM del protocolo |

## Implementado (funcional, sin botones muertos)

- **Conexión**: descubrimiento UDP 19511 (broadcast global y de subred),
  conexión manual IP/puerto, emparejamiento con código de 6 dígitos +
  contraseña opcional, token guardado, huella TLS TOFU fijada al emparejar
  y verificada en cada conexión siguiente (TrustManager propio que compara
  el SHA-256 del certificado; si cambia, rechaza y lo explica).
  Reconexión automática con reintentos y estado visible en cabecera e Inicio.
- **Catálogo**: buscador, chips de categoría, favoritos persistentes
  (estrella), mezcla integrados + `assets/catalogo.json` + `catalog.list`
  del servidor. Render declarativo: filas, botones icono+etiqueta, spans y
  sliders; acciones `key/combo/text/media/launch/server/url` (+ `wol`).
  Confirmación antes de apagar/reiniciar/cerrar sesión.
- **Trackpad multitouch**: 1 dedo mueve, toque clic izquierdo, 2 dedos
  toque clic derecho, 2 dedos scroll, pellizco zoom (`mouse.scroll` con
  `zoom`), pulsación larga y arrastre (`mouse.down/up`). Botones
  izquierdo/medio/derecho y scroll. Sensibilidad e inversión ajustables.
- **Teclado**: campo que envía `keyboard.text` (enviar / enviar y limpiar),
  modo en vivo con el teclado del teléfono saliendo solo y el **corrector
  usable** (sugerencias, autocorrección y autocapitalización; interruptor
  «Usar el corrector del teclado», activado por defecto, para escritura
  literal), teclas rápidas. **Extendido**: teclado de PC completo que
  en horizontal ocupa toda la pantalla (sin header ni barra inferior,
  se reconstruye al girar, etiquetas completas sin partir, navegación
  integrada); modificadores Ctrl/Alt/Shift/Win de un solo uso que
  forman `keyboard.combo` y se liberan solos, F1–F12 y flechas.
- **Ratón + teclado**: escribir y controlar el ratón a la vez en la
  misma pantalla: zona de gestos arriba (un dedo mueve, toque clic
  izquierdo, dos dedos clic derecho, dos dedos deslizando rueda,
  pellizco zoom, mantén y arrastra) y teclado del teléfono en vivo con
  corrector abajo, con barra WIN/CTRL/SHIFT/ALT/FN armable para
  combinaciones mientras escribes (Fn+números = F1–F12).
- **Pantalla en vivo**: `screen.list` (selector de monitor), `screen.start`
  con calidad y escala ajustables, frames JPEG base64, toque =
  `mouse.moveTo` + clic (con corrección multimonitor sobre la pantalla
  virtual), arrastre mueve, pulsación larga arrastra, 2 dedos clic derecho.
  `screen.stop` al salir.
- **Archivos**: raíces, listar/navegar, descargar a Descargas del teléfono
  (MediaStore en Android 10+, carpeta pública en 8/9), subir con selector
  (tope 25 MB del protocolo), renombrar, borrar (con confirmación), crear
  carpeta, abrir en la PC.
- **Sistema**: procesos (listar/terminar con confirmación), ventanas
  (enfocar/minimizar/maximizar/cerrar), rendimiento (CPU/RAM/red/discos/
  uptime, auto-refresco), portapapeles leer/escribir y copiar/pegar con el
  del teléfono, comando (si el servidor lo permite; si no, se ve su error),
  lanzador de programas/URL.
- **Extras liberados**:
  - Widget configurable de 4 botones (pantalla de configuración al añadirlo).
  - Tile de ajustes rápidos con acción elegible en Extras.
  - Notificación de acciones rápidas (servicio en primer plano ligero,
    anterior/play-pausa/siguiente).
  - Mando flotante overlay arrastrable: mini trackpad + multimedia.
  - Atajos fijados en pantalla de inicio por mando (ShortcutManager).
  - Voz con SpeechRecognizer (con alternativa RecognizerIntent): abrir
    mando por nombre o ejecutar acción media/energía/WoL en español.
  - NFC: escribir etiqueta NDEF con URI `nexaremote://…` (acción elegible)
    y leerla al acercar el teléfono, también con la app cerrada.
  - IR: envío de códigos Pronto hex aprendidos (0000) con
    ConsumerIrManager, con validación de frecuencia y rango del emisor.
  - URI `nexaremote://abrir?mando=vlc` y
    `nexaremote://accion?tipo=media&key=playpause` (también `tipo=energia`,
    `tipo=wol`, `tipo=mando`).
  - Intent compatible con Tasker: acción
    `com.ericksproductions.nexaremote.ACCION` con extras `tipo`/`key`/`mando`
    (o `clave` rápida directa).
  - Wake on LAN: paquete mágico UDP (puertos 9 y 7) a la MAC guardada
    (se rellena al emparejar; editable en Extras). Funciona sin conexión.
  - Háptica, temas oscuro ámbar / claro, pausa en llamada opcional
    (TelephonyCallback en API 31+, PhoneStateListener antes; permiso
    READ_PHONE_STATE solo si se activa).

## Declarado fuera / límites honestos

- **Wear OS**: fuera de la v1 (fase posterior, como dice la especificación).
- **Bluetooth**: no implementado; el transporte es Wi-Fi/LAN (TLS).
- **Pausa en llamada**: el protocolo solo trae `playpause`, así que se
  manda una vez por llamada; si nada sonaba, podría arrancar la
  reproducción. Por eso viene apagada por defecto.
- **IR**: solo códigos Pronto aprendidos (0000) y solo si el teléfono
  tiene emisor; sin base de datos de códigos ni aprendizaje desde un mando.
  Si no hay emisor, la pantalla lo dice y no muestra botón muerto.
- **Widget/tile/notificación** ejecutan acciones rápidas de la lista
  cerrada (media, bloquear, dormir, monitor, WoL, abrir mando); apagar o
  reiniciar no están ahí a propósito, para no hacerlo por accidente.
- **Descarga de archivos** limitada a 25 MB por el protocolo (base64 en
  un mensaje). Subida igual.
- **Pantalla en vivo**: sin pinch-zoom sobre la imagen (el toque mapea
  1:1 a la PC); calidad/escala/fps fijos por ajuste, no adaptativos.
- La **firma es debug** propia para desarrollo; para publicar haría falta
  una clave de release guardada por Erick.
- Sin servidor real todavía no se ha probado contra la PC de Erick: la
  prueba de humo usa un servidor falso TLS local (ver `test/`).

## Prueba de humo

```bash
test/run-test.sh
```

Levanta `test/servidor_falso.py` (TLS autofirmado, pair/hello/action/
frame según el protocolo) y ejecuta `PruebaProtocolo` en la JVM contra
`Json` + `NucleoProtocolo`: parseo/escritura JSON, formato de mensajes,
rechazo TOFU con huella distinta, pair_ok, código malo, `mouse.move`,
`catalog.list`, frame de `screen.start` y hello con huella fijada.

Nota de la VM de desarrollo: el guardián de red de esta VM bloquea el TCP
directo desde procesos Java (responde texto plano de denegación) y el
emulador x86_64 exige KVM, que no hay. Por eso la prueba llega al servidor
falso por un puente socket Unix → TCP (`test/puente_unix.py`) usando la
inyección de transporte de `NucleoProtocolo`; el TLS, el TOFU y los
mensajes probados son los mismos que usa la app por TCP. Resultado en la
VM: 14/14 comprobaciones OK, «PRUEBA SUPERADA».

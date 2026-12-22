# Piloto-PC — protocolo propio v1

Clean-room: protocolo diseñado desde cero para este proyecto. No es compatible
con Unified Remote ni pretende serlo; coexiste con él en puertos propios.

## Puertos

| Puerto | Transporte | Uso |
|---|---|---|
| 19510 | HTTP, solo `127.0.0.1` | Manager local (ajustes, dispositivos, código de emparejamiento, registro) |
| 19511 | UDP broadcast | Descubrimiento en la red local |
| 19512 | TCP + TLS 1.2+ | Control (app Android y otros clientes), JSON por línea |
| 19513 | HTTP + WebSocket, LAN | Cliente web (`web/`) servido por el servidor. Existe porque el manager (19510) es solo localhost por seguridad y el teléfono no puede alcanzarlo; el cliente web se autentica con el mismo código de emparejamiento y recibe un token de sesión web. |

## Descubrimiento (UDP 19511)

El cliente envía por broadcast el texto exacto `NEXA_REMOTE_DISCOVER v1`.
El servidor responde un datagrama JSON:

```json
{"service":"piloto-pc","name":"MI-PC","version":"1.0.0","port":19512,"webPort":19513,"mac":"AA:BB:CC:DD:EE:FF","fingerprint":"<sha256 hex del certificado TLS>"}
```

La MAC permite Wake on LAN desde el teléfono sin conexión al servidor.

## Control (TCP+TLS 19512), JSON por línea UTF-8

Cada mensaje es una línea JSON terminada en `\n`. El cliente pone `id`
(entero creciente) y el servidor responde con el mismo `id`, salvo los
mensajes de empuje (`frame`, `event`) que llevan `id:0`.

### Emparejamiento y sesión

```json
→ {"id":1,"type":"pair","code":"123456","device":"Mi teléfono","password":"opcional"}
← {"id":1,"type":"pair_ok","token":"<token de dispositivo>","fingerprint":"<sha256 hex>","server":"MI-PC","version":"1.0.0","mac":"..."}
→ {"id":1,"type":"hello","token":"<token guardado>","device":"Mi teléfono"}
← {"id":1,"type":"hello_ok","server":"MI-PC","version":"1.0.0","mac":"...","capabilities":["mouse","keyboard","screen","files","process","system","catalog","custom"]}
← {"id":1,"type":"error","code":"bad_code|bad_token|bad_password|rate_limited|unauthorized","message":"..."}
```

- El código de 6 dígitos se muestra en la PC (bandeja/manager), caduca a los
  5 minutos y se quema tras un uso correcto. Máximo 5 intentos fallidos por
  minuto y origen.
- El token es aleatorio de 32 bytes (base64url). El servidor guarda solo su
  hash SHA-256, el nombre del dispositivo y fechas; revocable en el manager.
- El cliente fija (TOFU) la huella SHA-256 del certificado autofirmado en el
  primer emparejamiento y rechaza huellas distintas después.
- Contraseña opcional: si el servidor la tiene activada, `pair` la exige.
- Sin `pair`/`hello` correctos, toda acción se rechaza (`unauthorized`).

### Acciones

```json
→ {"id":2,"type":"action","action":"mouse.move","params":{"dx":12,"dy":-4}}
← {"id":2,"type":"result","ok":true,"data":{}}
← {"id":2,"type":"result","ok":false,"error":"mensaje en español"}
```

Acciones v1 (params entre paréntesis):

- `ping` ()
- Ratón: `mouse.move` (dx,dy), `mouse.moveTo` (x,y absolutos 0..1 de la
  pantalla virtual), `mouse.click` (button=left|right|middle, count=1|2),
  `mouse.down`/`mouse.up` (button), `mouse.scroll` (dy, dx, zoom bool)
- Teclado: `keyboard.text` (text), `keyboard.key` (key: nombre tipo
  `enter,esc,tab,space,backspace,delete,home,end,pageup,pagedown,up,down,
  left,right,f1..f12,win,menu,volup,voldown,mute,playpause,next,prev,stop`),
  `keyboard.combo` (keys: ["ctrl","shift","t"] o texto "ctrl+shift+t")
- Energía: `power.lock|sleep|hibernate|shutdown|restart|logoff|monitorOff`
  (confirm bool obligatorio en shutdown/restart/logoff)
- Pantalla: `screen.list` → data.monitors[{index,name,x,y,w,h,primary}];
  `screen.start` (monitor, quality 10-95, scale 0.1-1, fps 1-15) y
  `screen.stop`. Mientras corre, el servidor empuja:
  `{"id":0,"type":"frame","monitor":0,"w":1280,"h":720,"jpeg":"<base64>"}`
- Archivos (solo raíces permitidas; apagado por defecto):
  `files.roots`, `files.list` (path), `files.open` (path),
  `files.download` (path) → data{name,size,base64} (tope 25 MB),
  `files.upload` (path destino, name, base64), `files.rename` (path,newName),
  `files.delete` (path), `files.mkdir` (path)
- Procesos/ventanas: `process.list`, `process.kill` (pid),
  `window.list`, `window.focus|minimize|maximize|close` (handle),
  `launch` (target: ruta, nombre de programa o URL)
- Sistema: `system.performance` → data{cpuPercent,ramUsedMB,ramTotalMB,
  disks[{name,freeGB,totalGB}],netDownKBs,netUpKBs,uptimeSec},
  `clipboard.get` → data{text}, `clipboard.set` (text),
  `command.run` (command) — solo si está activado en ajustes,
  `tray.cd` (open bool) bandeja CD/DVD, `magnifier.toggle`
- Catálogo y personalizados: `catalog.list` → data{remotes:[…]} (incluye
  personalizados del servidor), `custom.list` → data{remotes:[…]}

### Formato de un mando (catálogo y personalizado)

```json
{
  "id":"vlc","name":"Mando para VLC","category":"Vídeo","icon":"play",
  "description":"…","layout":[
    {"row":[{"label":"Reproducir/Pausa","icon":"play","span":2,
             "action":{"type":"key","key":"space"}},
            {"label":"Pantalla completa","icon":"expand",
             "action":{"type":"key","key":"f"}}]},
    {"row":[{"label":"Volumen","slider":{"min":0,"max":100,"action":{"type":"media","key":"volup"}}}]}
  ]
}
```

Tipos de acción declarativa: `key` (key), `combo` (keys), `text` (text),
`media` (key multimedia), `launch` (target), `server` (action+params del
protocolo, p. ej. power.lock), `url` (target). Sin scripts: nada ejecutable
arbitrario dentro de un mando. Detalle en `docs/mandos-personalizados.md`.

Un mando personalizado vive en `%AppData%\NexaRemote\remotos\<carpeta>\remote.json`
con ese mismo formato; el servidor lo recoge al arrancar y con `custom.list`.

## Cliente web (19513)

HTTP sirve `web/` y WebSocket en `/ws` con los mismos mensajes JSON de arriba
(una trama de texto = un mensaje). La autenticación web usa `pair` con el
código de 6 dígitos y recibe un token de sesión web de corta vida guardado en
`sessionStorage`; el token de dispositivo permanente es solo para la app.

### Notas de implementación del catálogo y la web

- Un mando puede llevar `"pantalla":"trackpad|teclado|teclado-extendido|
  numerico|enviar-texto|scroll|pantalla|archivos|comando|rendimiento|
  lanzador|portapapeles"` cuando su interfaz es una pantalla nativa del
  cliente en vez de una rejilla de botones; en ese caso `layout` puede ir
  vacío o traer una rejilla de apoyo. Los clientes que no conozcan una
  pantalla deben mostrar la rejilla si existe, o un aviso honesto.
- Deslizador con acción `media` de volumen: el cliente envía pasos de
  `volup`/`voldown` según la dirección del movimiento. Deslizador con
  acción `server`: el valor elegido viaja en `params.value`.
- El cliente web puede reanudar su sesión con `hello` y el token de sesión
  web guardado en `sessionStorage`; si el servidor responde `bad_token`, el
  cliente lo descarta y vuelve a pedir el código de 6 dígitos.

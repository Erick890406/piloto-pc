# Mandos personalizados de Piloto-PC

Un mando personalizado es **un solo archivo `remote.json`** con metadatos y
una rejilla de botones/deslizadores cuyas acciones son **declarativas**: el
mando dice *qué tecla, combinación, texto o acción del protocolo* quiere, y
el servidor la ejecuta. No hay scripts, ni Lua, ni código ejecutable dentro
de un mando: si alguien te pasa un `remote.json`, lo peor que puede hacer es
pulsar las teclas que ves escritas en el archivo. Léelo antes de instalarlo
y sabrás exactamente qué hace cada botón.

El formato es el mismo del catálogo oficial (`catalogo/catalogo.json`) y del
protocolo (`docs/protocolo.md`), así que cualquier mando del catálogo sirve
de plantilla.

## Dónde va

En la PC, una carpeta por mando dentro de la carpeta de mandos del servidor:

```
%AppData%\NexaRemote\remotos\
└── mi-reproductor\
    └── remote.json
```

El servidor recoge los mandos al arrancar y también cuando un cliente pide
`custom.list`, así que tras copiar la carpeta basta reabrir la lista de
mandos en el teléfono (o reiniciar el servidor si no aparece). Si dos mandos
comparten `id`, el servidor conserva el primero y anota el conflicto en el
registro; usa ids únicos con prefijo propio, por ejemplo `erick-vlc-sala`.

## Formato completo

```json
{
  "id": "erick-reproductor-sala",
  "name": "Reproductor de la sala",
  "category": "Mis mandos",
  "icon": "play",
  "description": "Atajos de mi reproductor, tal como los tengo configurados.",
  "layout": [
    { "row": [
      { "label": "Anterior", "icon": "prev",
        "action": { "type": "media", "key": "prev" } },
      { "label": "Reproducir/Pausa", "icon": "play", "span": 2,
        "action": { "type": "key", "key": "space" } },
      { "label": "Siguiente", "icon": "next",
        "action": { "type": "media", "key": "next" } }
    ]},
    { "row": [
      { "label": "Pantalla completa", "icon": "expand",
        "action": { "type": "key", "key": "f" } },
      { "label": "Subtítulos", "icon": "subtitle",
        "action": { "type": "combo", "keys": ["ctrl", "s"] } },
      { "label": "Abrir carpeta de películas", "icon": "folder",
        "action": { "type": "launch", "target": "D:\\Películas" } }
    ]},
    { "row": [
      { "label": "Volumen", "slider": { "min": 0, "max": 100,
        "action": { "type": "media", "key": "volup" } } }
    ]}
  ]
}
```

### Campos del mando

| Campo | Obligatorio | Qué es |
|---|---|---|
| `id` | Sí | Identificador único, minúsculas, dígitos y guiones. |
| `name` | Sí | Nombre visible en la lista de mandos. |
| `category` | Sí | Agrupación en la lista (p. ej. `Mis mandos`, `Vídeo`). |
| `icon` | Sí | Nombre de icono del set cerrado (abajo). |
| `description` | Sí | Una frase que diga qué controla. |
| `layout` | Sí* | Filas de botones/deslizadores. |
| `pantalla` | No | Pantalla nativa en vez de rejilla: `trackpad`, `teclado`, `teclado-extendido`, `numerico`, `enviar-texto`, `scroll`, `pantalla`, `archivos`, `comando`, `rendimiento`, `lanzador`, `portapapeles`. Solo tiene sentido en mandos del catálogo; en un personalizado se ignora si hay `layout`. |

### Botones y deslizadores

Cada fila es `{"row": [ … ]}`. Un botón lleva `label`, `icon`, `action` y,
si quieres que ocupe más ancho, `span` (1–4). Un deslizador lleva `label` y
`slider` con `min`, `max` y `action`; al moverlo, el cliente envía la
acción (para volumen, pasos de `volup`/`voldown` según la dirección; para
una acción `server`, el valor va en `params.value`).

### Tipos de acción

| `type` | Campos | Qué hace |
|---|---|---|
| `key` | `key` | Pulsa una tecla: una letra/dígito/símbolo (`"f"`, `"7"`, `"/"`) o un nombre (`enter`, `esc`, `tab`, `space`, `backspace`, `delete`, `home`, `end`, `pageup`, `pagedown`, `up`, `down`, `left`, `right`, `f1`…`f12`, `win`, `menu`, `numpad0`…`numpad9`, `decimal`, …). |
| `combo` | `keys` | Combinación con modificadores: `["ctrl","shift","t"]`. |
| `text` | `text` | Escribe el texto tal cual (Unicode). |
| `media` | `key` | Tecla multimedia del sistema: `playpause`, `next`, `prev`, `stop`, `volup`, `voldown`, `mute`. Funciona con el reproductor que esté sonando. |
| `launch` | `target` | Abre un programa por nombre/ruta o una URL, igual que la acción `launch` del protocolo. |
| `url` | `target` | Abre una dirección `http://` o `https://` en el navegador de la PC. |
| `server` | `action`, `params` | Una acción del protocolo v1: `power.lock`, `tray.cd` con `{"open": true}`, `magnifier.toggle`, `clipboard.get`, etc. Apagar/reiniciar/cerrar sesión exigen `"confirm": true` en `params` y el cliente pide confirmación antes. |

Nada más. En concreto **no** existe acción de script ni de comando libre
dentro de un mando: `command.run` sigue siendo una acción del protocolo que
solo funciona si tú la activas en los ajustes del servidor, y un mando
personalizado no puede activarla por su cuenta.

### Iconos disponibles

Set cerrado; los clientes dibujan su propio SVG por nombre (trazo grueso,
centrado). Si pones un nombre fuera del set, el mando se rechaza al cargar
y queda anotado en el registro.

`play pause stop next prev forward back expand shrink fullscreen-exit volume
volume-down mute subtitle speed repeat shuffle list playlist search home
settings power lock moon restart logout monitor keyboard mouse scroll text
folder file task terminal chart window launch magnifier disc clipboard copy
paste cut camera image music video video-cam video-off browser tab plus
minus close check arrow-up arrow-down arrow-left arrow-right enter mic
mic-off hand chat share heart star game cube presentation slide zoom-in
zoom-out info clock download upload trash refresh bookmark history print
save open aspect audio radio tv film grid dots sun contrast crop rotate jump
chapter pip cast like dislike bell user globe link key number`

## Seguridad de un mando que te pasen

- Léelo: es JSON plano y cada botón declara su acción. Desconfía de botones
  con etiqueta inocente y acción `text` que escriba algo raro, o de
  `launch` hacia rutas que no conoces.
- Un mando no puede leer archivos, ni robar el token, ni ejecutar programas
  que no estén escritos en su `launch`. Tampoco puede saltarse los ajustes:
  archivos fuera de las raíces permitidas y comandos apagados siguen
  apagados aunque el mando los pida.
- Borrar un mando es borrar su carpeta; no deja nada instalado.

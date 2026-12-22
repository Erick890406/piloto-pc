![Piloto-PC — Tu PC en tu mano](marca/banner.svg)

# Piloto-PC

**Tu PC en tu mano.**

Controla tu PC Windows desde el teléfono: trackpad, teclado, pantalla en
vivo, archivos, energía y un catálogo completo de mandos por programa —
VLC, navegadores, streaming, presentaciones, Blender, Minecraft y más —
**todo liberado, sin versión de pago ni funciones bloqueadas**.

Proyecto propio de Erick, construido desde cero (clean-room): código,
protocolo, iconos y textos son de este proyecto. Los nombres de programas
de terceros se usan solo como compatibilidad descriptiva («mando para
VLC»). Especificación en `ESPECIFICACION.md`.

## Instalación en 1 minuto

En tu PC Windows, abre PowerShell y pega este comando: descarga la última
versión, verifica su SHA-256, instala sin administrador, deja el
cortafuegos solo para tu red local, arranca con tu sesión y te muestra el
código para emparejar el teléfono.

```powershell
irm https://raw.githubusercontent.com/Erick890406/piloto-pc/main/instalar.ps1 | iex
```

En el teléfono, descarga `PilotoPC-Android.apk` desde la
[última Release](https://github.com/Erick890406/piloto-pc/releases/latest),
instálala y escribe el código de 6 dígitos que muestra la PC. Ya está:
quedan emparejados y se reconectan solos.

¿Prefieres que lo instale tu agente de IA o hacerlo por consola? Todo es
no interactivo y verificable: `PilotoPC.exe --instalar --silencioso
--autoinicio --cortafuegos-local --json`, `--estado --json`,
`--codigo-emparejamiento --json`, `--desinstalar --silencioso --json`.
Guía para agentes en [AGENTS.md](AGENTS.md) e
[INSTALACION-AGENTES.md](INSTALACION-AGENTES.md); detalle humano en
[docs/instalacion.md](docs/instalacion.md).

## Piezas

| Carpeta | Qué es |
|---|---|
| `servidor/` | Servidor Windows en C# (.NET 8, un solo `.exe`): bandeja, manager solo en `127.0.0.1:19510`, descubrimiento UDP 19511, control TCP+TLS 19512 y cliente web en 19513. |
| `android/` | App Android nativa sin dependencias: descubrimiento, emparejamiento, catálogo, trackpad, teclado extendido a pantalla completa en horizontal, ratón + teclado a la vez, pantalla, archivos, mandos personalizados y extras (widgets, flotante, voz, NFC, IR, URI/Tasker, temas). |
| `web/` | Cliente web estático sin dependencias, servido por el servidor en el puerto 19513: emparejamiento con código, trackpad, teclado, multimedia, energía, pantalla en vivo y catálogo. También abre como archivo a modo de maqueta, mostrando «sin servidor». |
| `catalogo/` | Generador propio (`generar_catalogo.py`, solo stdlib) que produce y valida `catalogo.json`: 55 mandos (20 esenciales + 35 por programa) en el formato declarativo del protocolo. |
| `docs/` | `protocolo.md` (contrato v1), `mandos-personalizados.md`, `seguridad.md` e `instalacion.md`. |
| `marca/` | Identidad Piloto-PC: logo y banner en SVG, iconos Phosphor duotono usados y `generar_marca.py` para regenerar PNG/ICO. Ver `MARCA.md`. |

## Cómo funciona, en corto

1. El servidor muestra un **código de 6 dígitos** en la PC.
2. El teléfono lo escribe una vez; recibe un **token de dispositivo** (en la
   PC solo se guarda su hash) y fija la huella del certificado TLS (TOFU).
3. Desde ahí, mensajes JSON del protocolo propio: ratón, teclado, pantalla
   JPEG en vivo, archivos en raíces permitidas, procesos, energía y el
   catálogo de mandos. Archivos y ejecución de comandos vienen **apagados
   por defecto**; el manager solo escucha en localhost y la regla de
   cortafuegos es solo para red local.

Detalle en `docs/protocolo.md` y `docs/seguridad.md`; instalación y primer
emparejamiento en `docs/instalacion.md`.

## Estado

- **Catálogo**: generado y validado (55 mandos, 590 botones/deslizadores;
  ids únicos, iconos de un set cerrado, acciones declarativas sin scripts).
- **Cliente web**: completo contra el protocolo v1 y probado contra un
  servidor WebSocket falso (`python3 web/prueba_local.py`:
  pair/hello/catálogo/frame).
- **Servidor y app Android**: probados de extremo a extremo en PC y
  teléfono reales (emparejamiento persistente, escritura exacta con
  corrector, trackpad, pantalla en vivo a pantalla completa con
  pellizco/zoom, teclado de PC en horizontal y modo ratón + teclado a la
  vez). Tests: servidor 63/63, teclado PC 348/348 y el resto de baterías
  en verde.
- **Fase 2 declarada**: Bluetooth RFCOMM como transporte alternativo y
  Wear OS. No están en la v1 y no se fingen: quedan anotados aquí.

## Mandos personalizados

Un `remote.json` declarativo en `%AppData%\NexaRemote\remotos\<carpeta>\`,
sin scripts: botones con tecla, combinación, texto, multimedia, lanzar,
URL o acción del servidor. Formato completo y ejemplo en
`docs/mandos-personalizados.md`.

## Licencia

[MIT](LICENSE) © 2026 Erick Olivera (Erick's Productions): úsalo,
modifícalo y compártelo, conservando el aviso de copyright. Los iconos de
interfaz Phosphor/Tabler conservan su licencia MIT, recogida en
[THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).

*Inteligencia que coordina.*

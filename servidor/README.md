# Piloto-PC — servidor

Servidor propio (clean-room) para controlar tu PC con Windows desde tu
teléfono en tu red local. Protocolo en `../docs/protocolo.md`.

## Estructura

- `NexaRemote.Core/` — protocolo JSON por línea, emparejamiento, seguridad,
  catálogo y mandos personalizados, manager web y cliente web. Multiplataforma.
- `NexaRemote.Server/` — app Windows (bandeja del sistema) con las acciones
  reales Win32: ratón/teclado con SendInput, pantalla JPEG multimonitor,
  energía, procesos/ventanas, rendimiento, portapapeles, bandeja CD y lupa.
- `NexaRemote.Prueba/` — servidor de prueba sin Win32 (acciones simuladas
  registradas) para verificar el protocolo en Linux/VM.
- `tests/` — tests sin paquetes externos + prueba de humo en Python.
- `dist/` — `PilotoPC.exe` publicado (un solo archivo) y `catalogo/` si existe.

## Compilar y probar

```bash
dotnet build PilotoPC.sln   # compila también el proyecto Windows (Linux o Windows)
./probar.sh                   # tests + humo real (UDP, TLS, WebSocket, manager)
./publicar.sh                 # dist/PilotoPC.exe win-x64, un solo archivo
```

El `.exe` publicado es autocontenido y comprimido (~69 MB): no necesita .NET
instalado en la PC. Sin comprimir serían 155 MB y dependiente de framework
solo 318 KB, pero exigiría .NET 8 Desktop instalado; por eso va autocontenido.

En la PC: abre `PilotoPC.exe`, queda en la bandeja del sistema. El menú de
la bandeja muestra el código de emparejamiento, abre el manager y permite
arrancar con tu sesión. También acepta `--manager` para abrir el manager al arrancar.

## Puertos

| Puerto | Uso |
|---|---|
| 19510 | Manager web, **solo `127.0.0.1`** (código, dispositivos, ajustes, registro) |
| 19511 | Descubrimiento UDP en la red local |
| 19512 | Control TCP + TLS 1.2+ (JSON por línea) |
| 19513 | Cliente web HTTP + WebSocket (`../web` si existe; si no, página mínima) |

En el cortafuegos de Windows permite Piloto-PC solo en red **privada/local**;
no lo expongas a internet.

## Datos

Todo vive en `%AppData%\NexaRemote\`:

- `ajustes.json` — ajustes y dispositivos emparejados (**solo el hash**
  SHA-256 de cada token; el token en claro nunca se guarda).
- `certificado.pfx` — certificado TLS autofirmado; su huella SHA-256 se
  muestra en el manager y tu teléfono la fija al emparejar (TOFU).
- `registro.log` — conexiones y acciones sensibles.
- `remotos\<carpeta>\remote.json` — tus mandos personalizados (formato
  declarativo, sin scripts; ver `../docs/protocolo.md`).

El catálogo se busca en `remotos\catalogo.json`, `catalogo\` junto al exe y
`..\..\catalogo\` relativo al exe y a la carpeta actual; si no hay catálogo,
se sirve uno esencial mínimo embebido.

## Seguridad

- Emparejamiento con código de 6 dígitos: caduca a los 5 minutos, sirve una
  vez y admite máximo 5 intentos fallidos por minuto y origen. Contraseña
  opcional adicional en el manager.
- Nada en texto plano en la red: control solo con TLS y dispositivo emparejado.
- Archivos **apagados por defecto**; al activarlos, solo las carpetas que
  pongas en el manager (fuera de ellas no se sirve nada, ni con `..`).
- Ejecutar comandos **apagado por defecto**; solo con tu permiso explícito
  en el manager.
- Dispositivos revocables al momento desde el manager.

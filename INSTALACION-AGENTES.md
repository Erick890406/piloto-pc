# Piloto-PC — instalación por consola y por agentes de IA

Si una persona te pide «instálame Piloto-PC», esta página es todo lo que
necesitas. Todos los comandos son **no interactivos**, terminan solos y con
`--json` imprimen **un único objeto JSON** en stdout. No adivines el
resultado: verifica con `--estado --json` y con el código de salida.

## Qué es y qué necesita

- Servidor para **Windows 10/11 x64** (un solo `.exe` autocontenido, no
  necesita .NET instalado) + app **Android** (minSdk 26) en la **misma red
  local**. Sin cuentas, sin pagos.
- Se instala en la carpeta del usuario
  (`%LOCALAPPDATA%\Programs\PilotoPC`) **sin administrador**. El único
  paso que puede pedir administrador es crear las reglas de cortafuegos.
- Puertos: manager `127.0.0.1:19510` (solo localhost), descubrimiento
  UDP `19511`, control TCP+TLS `19512`, cliente web `19513`.
- Datos y emparejamientos viven en `%AppData%\NexaRemote` y **se conservan**
  al actualizar o desinstalar (salvo `--borrar-datos`).

## Vía 1 — un comando (recomendada)

En PowerShell, en la PC de la persona:

```powershell
irm https://raw.githubusercontent.com/Erick890406/piloto-pc/main/instalar.ps1 | iex
```

Descarga la última Release, verifica SHA-256, instala, crea cortafuegos
solo-red-local (pide administrador solo para eso), activa arranque con la
sesión, enciende el servidor y muestra el código de emparejamiento y el
enlace de la app. Para salida máquina:

```powershell
.\instalar.ps1 -Silencioso   # imprime el JSON final del instalador
```

## Vía 2 — comandos exactos, paso a paso

Descarga de la Release `PilotoPC-Windows.zip` (o `PilotoPC.exe` suelto)
y `SHA256SUMS.txt`; verifica el hash antes de ejecutar nada:

```powershell
Get-FileHash .\PilotoPC-Windows.zip -Algorithm SHA256
Expand-Archive .\PilotoPC-Windows.zip -DestinationPath .\piloto-pc -Force
cd .\piloto-pc
.\PilotoPC.exe --instalar --silencioso --autoinicio --cortafuegos-local --json
```

Respuesta (ejemplo):

```json
{"ok":true,"instalado":true,"actualizado":false,"carpeta":"C:\\Users\\TuUsuario\\AppData\\Local\\Programs\\PilotoPC","ejecutable":"...\\PilotoPC.exe","autoinicio":true,"cortafuegos":"solo_red_local","encendido":true,"codigoEmparejamiento":"123456","descargaAppAndroid":"https://github.com/Erick890406/piloto-pc/releases/latest/download/PilotoPC-Android.apk","siguientePaso":"...","codigoSalida":0}
```

Si `codigoSalida` es **3** y `cortafuegos` es `pendiente_admin`, repite
solo ese paso elevado (pide permiso a la persona; es el único paso con
administrador):

```powershell
Start-Process "$env:LOCALAPPDATA\Programs\PilotoPC\PilotoPC.exe" -ArgumentList '--cortafuegos-local','--silencioso','--json' -Verb RunAs -Wait
```

## Verificar que quedó bien (no lo des por hecho)

```powershell
& "$env:LOCALAPPDATA\Programs\PilotoPC\PilotoPC.exe" --estado --json
```

Éxito = código de salida `0`, `"instalado":true`, `"encendido":true`.
Opcional, puertos escuchando:

```powershell
Get-NetTCPConnection -LocalPort 19510,19512,19513 -State Listen
Get-NetUDPEndpoint -LocalPort 19511
```

## Darle el código a la persona

```powershell
& "$env:LOCALAPPDATA\Programs\PilotoPC\PilotoPC.exe" --codigo-emparejamiento --json
# --nuevo genera un código fresco (el anterior deja de valer)
```

Dile a la persona, en lenguaje llano:

1. Descarga la app Android:
   `https://github.com/Erick890406/piloto-pc/releases/latest/download/PilotoPC-Android.apk`
2. Ábrela y permite instalarla si Android lo pregunta (normal fuera de
   Play Store).
3. Con la misma red Wi-Fi que la PC, abre la app, elige su PC y escribe el
   código de 6 dígitos (caduca en 5 minutos, un solo uso).

El código es para la persona: muéstraselo a ella, no lo publiques ni lo
guardes en registros compartidos.

## Actualizar

Repite la vía 1 o el comando `--instalar`: es idempotente, para la
instancia anterior, sustituye el programa y **conserva emparejamientos y
ajustes**. La app Android se actualiza instalando el APK nuevo encima.

## Desinstalar

```powershell
& "$env:LOCALAPPDATA\Programs\PilotoPC\PilotoPC.exe" --desinstalar --silencioso --json
# añade --borrar-datos solo si la persona quiere borrar también ajustes y emparejamientos
```

Quita proceso, arranque con la sesión, acceso directo, reglas de
cortafuegos y carpeta del programa. Si devuelve `3`, repite elevado para
las reglas. Verifica con `--estado --json` (debe dar salida `2`).

## Códigos de salida

| Código | Significado | Qué hacer |
|---|---|---|
| 0 | Correcto | Sigue al siguiente paso |
| 1 | Error inesperado | Lee `error` en el JSON; no reintentes a ciegas |
| 2 | No encendido / no instalado | Instala o enciende el servidor |
| 3 | Falta administrador (cortafuegos) | Repite solo `--cortafuegos-local` elevado, con permiso de la persona |
| 64 | Uso incorrecto | Revisa los argumentos con `--ayuda` |

## Seguridad (no negociable)

- Las reglas de cortafuegos permiten **solo la red local**
  (192.168.0.0/16, 10.0.0.0/8, 172.16.0.0/12) y solo para este ejecutable.
- **Nunca** reenvíes los puertos 19512/19513 en el router ni los expongas
  a internet. Para acceso remoto, que la persona use su VPN.
- El manager (19510) es solo localhost: no lo expongas.
- Archivos y comandos vienen apagados por defecto; no los actives sin que
  la persona lo pida expresamente.
- Verifica siempre el SHA-256 de la descarga contra `SHA256SUMS.txt` de la
  misma Release antes de ejecutar.

## Problemas frecuentes

- **La app no encuentra la PC**: misma red Wi-Fi, cortafuegos creado
  (`--cortafuegos-local`), y algunos routers aíslan clientes (AP
  isolation): prueba añadiendo la PC por IP en la app.
- **SmartScreen avisa**: el ejecutable no va firmado; «Más información →
  Ejecutar de todas formas», solo si el hash verificado coincide.
- **Código caducado**: `--codigo-emparejamiento --nuevo --json`.
- **Puertos ocupados**: otro programa usa 19510–19513; ciérralo o revisa
  con `Get-NetTCPConnection -LocalPort 19512`.

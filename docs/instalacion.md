# Instalación de Piloto-PC

Tres piezas: el **servidor** en la PC (Windows), la **app** en el teléfono
(Android) y el **cliente web**, que no se instala: lo sirve el propio
servidor. Todo es proyecto propio, sin cuentas ni pagos.

## Instalación en 1 minuto (Windows)

En PowerShell, un solo comando:

```powershell
irm https://raw.githubusercontent.com/Erick890406/piloto-pc/main/instalar.ps1 | iex
```

Descarga la última versión desde GitHub Releases, **verifica su SHA-256**,
instala en tu carpeta de usuario (`%LOCALAPPDATA%\Programs\PilotoPC`,
sin administrador), crea las reglas de cortafuegos **solo para tu red
local** (ese único paso puede pedir permiso de administrador), activa el
arranque con tu sesión, enciende el servidor y te muestra el **código de
emparejamiento** y el enlace de la app Android. Correrlo otra vez
actualiza y conserva tus emparejamientos y ajustes.

En tu teléfono: descarga `PilotoPC-Android.apk` desde la misma Release,
ábrelo y permite instalarlo si Android lo pregunta (normal fuera de Play
Store). Con la misma Wi-Fi que la PC, abre la app, elige tu PC y escribe
el código de 6 dígitos.

Desinstalar: `PilotoPC.exe --desinstalar --silencioso` (o
`desinstalar.ps1`); conserva tus datos salvo que añadas `--borrar-datos`.

### ¿Te lo instala tu agente de IA o por consola?

Todos los comandos son no interactivos, con `--json` y códigos de salida
claros (0 correcto, 2 no encendido, 3 falta administrador para el
cortafuegos, 64 uso incorrecto):

```powershell
.\PilotoPC.exe --instalar --silencioso --autoinicio --cortafuegos-local --json
.\PilotoPC.exe --estado --json
.\PilotoPC.exe --codigo-emparejamiento --json
.\PilotoPC.exe --desinstalar --silencioso --json
```

Guía completa para agentes: [`INSTALACION-AGENTES.md`](../INSTALACION-AGENTES.md)
y resumen en [`AGENTS.md`](../AGENTS.md).

## Compilar el servidor (Windows)

Requisitos: SDK de .NET 8 en la máquina de compilación.

```powershell
cd servidor
dotnet publish -c Release -r win-x64 --self-contained true `
  -p:PublishSingleFile=true -o dist
```

Queda un solo `PilotoPC.exe` en `servidor\dist`. Cópialo a la PC donde
quieras controlarla (por ejemplo `C:\PilotoPC\`) y ejecútalo: vive en la
bandeja del sistema, puede arrancar con tu sesión y su manager se abre en
`http://127.0.0.1:19510` (solo desde la propia PC). Al primer arranque crea
su certificado TLS autofirmado y su carpeta de datos en
`%AppData%\NexaRemote\` (dispositivos, ajustes y `remotos\` para mandos
personalizados).

Regla de cortafuegos: permite el ejecutable **solo en red privada/local**.
Si Windows pregunta al primer arranque, marca únicamente «Redes privadas».

## Compilar e instalar la app (Android)

Requisitos: JDK 17 y SDK de Android (build-tools 35.0.0, platform
android-35), indicado con `ANDROID_SDK` o `ANDROID_HOME`. Sin Gradle.

```bash
cd android
./build-apk.sh       # genera PilotoPC.apk firmado con clave debug propia
test/run-test.sh     # tests de protocolo, gestos, teclado y captura en vivo
```

Instala el APK en tu teléfono (USB con depuración o copiándolo y
abriéndolo). La app no necesita cuenta: descubre la PC en la red local o
la añades a mano por IP.

## Primer emparejamiento

1. En la PC, abre el icono de Piloto-PC en la bandeja (o el manager en
   `127.0.0.1:19510`) y pide el **código de emparejamiento** de 6 dígitos.
   Caduca a los 5 minutos.
2. En el teléfono, con la misma red Wi-Fi que la PC, abre la app: tu PC
   debe aparecer por descubrimiento (UDP 19511). Si no aparece, revisa que
   ambos estén en la misma red y que el cortafuegos permita el servidor en
   red privada; también puedes añadirla por IP.
3. Escribe el código (y la contraseña si la activaste en ajustes). La app
   guarda su token de dispositivo y fija la huella del certificado (TOFU,
   ver `docs/seguridad.md`). Ya no tendrás que repetirlo salvo que revoques
   el dispositivo o reinstales el servidor.
4. Prueba lo básico: trackpad, teclado y un mando del catálogo. Si algo no
   responde, el registro del manager dice qué llegó y qué se rechazó.

### Cliente web, sin instalar nada

Desde cualquier teléfono o tableta con navegador en tu red, abre
`http://<IP-de-tu-PC>:19513`. Te pedirá el mismo código de 6 dígitos y
guardará un token de sesión solo en esa pestaña. Sirve para trackpad,
teclado, multimedia, energía, pantalla en vivo y el catálogo completo.

## Wake on LAN (despertar la PC)

Para encender la PC dormida/apagada desde el teléfono:

1. En la BIOS/UEFI de la PC, activa «Wake on LAN» / «Power on by PCI-E».
2. En Windows, Administrador de dispositivos → tu adaptador de red →
   Administración de energía: permite que el dispositivo reactive el equipo
   y, si existe, «solo permitir un Magic Packet».
3. Empareja el teléfono una vez con la PC encendida: la app guarda la MAC
   que anuncia el descubrimiento y podrá enviar el Magic Packet sin
   conexión. Funciona por cable de red; por Wi-Fi depende de que el
   adaptador lo soporte y suele fallar con la PC apagada del todo.

## Coexistencia de puertos

Piloto-PC usa puertos propios —19510 (manager localhost), 19511 UDP
(descubrimiento), 19512 (control TLS) y 19513 (web)— precisamente para
convivir con otro software de control remoto instalado en la misma PC sin
pisarse: ninguno de los dos tiene que cerrarse para que el otro funcione, y
cada app habla solo con su servidor. Si algún puerto estuviera ocupado por
otra cosa, el servidor lo anota en el registro al arrancar; cierra el
programa que lo ocupa o cambia el puerto en ajustes y vuelve a emparejar.

## Actualizar

- **Servidor**: repite el comando de instalación de un minuto (o
  `PilotoPC.exe --instalar --silencioso --autoinicio --cortafuegos-local`):
  para la instancia anterior, sustituye el programa y lo enciende. Tus
  dispositivos emparejados, ajustes y mandos personalizados viven en
  `%AppData%\NexaRemote\` y se conservan; el certificado también, así que
  la app no pedirá emparejar de nuevo.
- **App**: instala el APK nuevo encima del anterior; conserva servidores y
  tokens.
- **Catálogo**: se regenera con `python catalogo/generar_catalogo.py`, que
  valida y escribe `catalogo/catalogo.json`; el servidor lo sirve a los
  clientes con `catalog.list`.

# Piloto-PC — especificación clean-room

Proyecto propio de Erick, construido desde cero. No usa código, iconos, textos ni
assets de Unified Remote, no parchea su binario y no desbloquea su app: las
funciones que allí son «Full» aquí simplemente existen, sin pago ni bloqueo.
Los nombres de programas de terceros (VLC, Spotify…) se usan solo como
compatibilidad descriptiva («mando para VLC»).

Fuentes de capacidades: `analisis/fuentes-publicas.md` (oficiales) y, cuando
Erick lo autorice, el análisis REA de su instalación y del APK
(`analisis/INFORME-REA.md`, pendiente de su OK por la comprobación de riesgo).

## Arquitectura

- **Servidor Windows** (`servidor/`, C# .NET 8, win-x64, un solo .exe):
  bandeja del sistema, arranque con la sesión, manager web solo en
  `127.0.0.1:19510`, descubrimiento UDP `19511`, control TCP con TLS `19512`.
  Puertos propios para coexistir con el original sin pisarlo.
- **Cliente Android** (`android/`, Java nativo sin dependencias): descubrimiento,
  emparejamiento, catálogo de mandos, trackpad, teclado extendido, pantalla,
  archivos, mandos personalizados y extras Full (abajo).
- **Cliente web** (`web/`, servido por el propio servidor): mismo núcleo para
  cualquier teléfono con navegador, sin instalar nada.
- **Protocolo propio**: mensajes JSON por línea sobre TLS 1.2+. Emparejamiento
  con código de 6 dígitos mostrado en la PC; el teléfono guarda un token de
  dispositivo (en el servidor solo su hash) y fija la huella del certificado
  (TOFU). Contraseña opcional adicional. Nada de texto plano en la red.

## Capacidades del servidor (acciones)

- Ratón: mover (relativo/absoluto), clic izq/der/medio, doble, arrastrar,
  scroll vertical/horizontal, zoom (Ctrl+rueda).
- Teclado: texto Unicode, teclas, combinaciones con modificadores, F1–F12,
  multimedia (play/pausa, siguiente, volumen, silencio).
- Energía: bloquear, dormir, hibernar, apagar, reiniciar, cerrar sesión,
  apagar monitor. Wake on LAN desde el teléfono (acción local, sin conexión).
- Pantalla: captura JPEG en vivo con calidad/escala ajustables, clic y arrastre
  sobre la imagen, multimonitor (elegir pantalla).
- Archivos: explorar raíces permitidas, abrir, descargar, subir, renombrar,
  borrar, crear carpeta. Fuera de las raíces permitidas no se sirve nada.
- Procesos y ventanas: listar, enfocar, minimizar/maximizar/cerrar, matar,
  lanzar programa por ruta o nombre.
- Sistema: rendimiento (CPU, RAM, red, discos), portapapeles leer/escribir,
  ejecutar comando (solo con permiso explícito en ajustes), abrir URL/carpeta.
- Mandos personalizados: carpeta con `remote.json` (metadatos + layout de
  botones/deslizadores/listas + acciones declarativas). Sin Lua copiado:
  formato propio documentado en `docs/mandos-personalizados.md`.

## Catálogo de mandos (todo liberado)

Esenciales: Entrada básica (trackpad+teclado), Teclado, Teclado extendido,
Teclado numérico, Enviar texto, Rueda de scroll, Multimedia, Volumen, Energía,
Pantalla, Archivos, Administrador de tareas, Comando, Rendimiento, Ventanas,
Lanzador, Monitor, Lupa, Bandeja CD/DVD, Portapapeles.

Por programa (plantillas de atajos propias): VLC y VLC Avanzado, MPC-HC,
MPC-BE, PotPlayer, BSPlayer, GOM, KMPlayer, foobar2000, Winamp, MusicBee,
iTunes, Spotify, Kodi, Plex, PowerPoint básico/avanzado, Presentaciones de
Google, Chrome, Edge, Firefox, Opera, YouTube, Netflix, Twitch, Disney+,
Prime Video, Crunchyroll, Zoom, Blender (numpad y avanzado), Minecraft,
Fotos de Windows, Reproductor de Windows, Stremio.

## Extras Android (los «Full», liberados)

- Widgets configurables y acciones rápidas (notificación + tile QS).
- Mando flotante sobre otras apps (overlay).
- Atajos fijados en pantalla de inicio.
- Voz: decir el mando o la acción.
- NFC: escribir/leer etiquetas que disparan una acción.
- IR: enviar códigos Pronto si el teléfono tiene emisor.
- URI `nexaremote://` y plugin compatible con Tasker (intent).
- Temas claro/oscuro (oscuro ámbar de Erick por defecto), vibración háptica,
  pausa automática en llamada.
- Wear OS: fuera de la v1, queda anotado como fase posterior.

## Seguridad

- Manager solo localhost; control solo con TLS + dispositivo emparejado.
- Raíces de archivos y ejecución de comandos apagadas por defecto.
- Registro de conexiones y dispositivos revocables desde el manager.
- Cortafuegos: regla solo para red local, como quedó el original.

## Entrega

Servidor compilado y probado en la PC de Erick, APK instalado en su OnePlus,
prueba real escribiendo/moviendo/pantalla, e informe con qué quedó verificado
y qué no (Bluetooth RFCOMM y Wear quedan como fase 2 declarada).

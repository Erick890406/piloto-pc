# Seguridad de Piloto-PC

Piloto-PC controla tu PC desde el teléfono: ratón, teclado, pantalla,
archivos y energía. Eso exige que solo tus dispositivos emparejados puedan
hablar con el servidor, y que lo peligroso venga apagado de fábrica. Este
documento resume el modelo; el contrato exacto está en `docs/protocolo.md`.

## Puertos y superficie

| Puerto | Transporte | Quién lo alcanza |
|---|---|---|
| 19510 | HTTP, solo `127.0.0.1` | Solo tú, sentado en la PC (manager: ajustes, dispositivos, código de emparejamiento, registro). Nunca sale a la red. |
| 19511 | UDP broadcast | Descubrimiento en la red local: nombre, versión, puertos, MAC y huella del certificado. No acepta órdenes. |
| 19512 | TCP + TLS 1.2+ | Control desde la app. Sin emparejar, todo se rechaza. |
| 19513 | HTTP + WebSocket, LAN | Cliente web. La página es pública en tu red, pero controlarla exige el mismo código de emparejamiento. |

Los puertos son propios para coexistir con otro software de control remoto
sin pisarlo. La regla de cortafuegos que crea el instalador es **solo para
red local** (perfil privado): nada de esto debe quedar expuesto a internet.
Si tu red de casa es compartida (vecinos, invitados), trata el código de
emparejamiento como la llave que es: quien lo tenga y esté en tu red puede
emparejar un dispositivo.

## Emparejamiento

1. La PC muestra un **código de 6 dígitos** en la bandeja/manager. Caduca a
   los **5 minutos** y se quema tras un uso correcto.
2. El teléfono lo envía con `pair` (más la contraseña opcional si la
   activaste). Máximo **5 intentos fallidos por minuto y origen**; después,
   `rate_limited`.
3. El servidor entrega un **token de dispositivo** aleatorio de 32 bytes
   (base64url). En la PC se guarda **solo su hash SHA-256**, junto al nombre
   del dispositivo y las fechas. Si alguien copia la configuración del
   servidor, no obtiene tokens utilizables.
4. En adelante el teléfono se presenta con `hello` + token. Cada dispositivo
   se puede **revocar** desde el manager; al revocarlo, su token deja de
   valer al instante.

La contraseña opcional es una segunda barrera sobre el código: útil si el
código pudiera verse en pantalla. No sustituye al código ni al token.

## TOFU: fijar la huella del certificado

El servidor usa un certificado autofirmado para TLS. En el primer
emparejamiento la app guarda su **huella SHA-256** (la que también anuncia
el descubrimiento UDP) y en conexiones siguientes **rechaza cualquier huella
distinta**. Así, aunque alguien en tu red se haga pasar por tu PC, la app no
le entregará el token. Si reinstalas el servidor y cambia el certificado,
tendrás que volver a emparejar: es el comportamiento correcto, no un fallo.

## Cliente web

El cliente web (19513) se empareja con el mismo código de 6 dígitos y
recibe un **token de sesión web de corta vida**, guardado en
`sessionStorage`: vive solo en esa pestaña y desaparece al cerrarla. El
token permanente de dispositivo es solo para la app. La página servida por
HTTP en la LAN no lleva secretos; la sesión nace del código que escribes.

Ojo con la diferencia: el canal de la app va cifrado con TLS fijado por
TOFU; el web va por HTTP/WebSocket en tu red local. Para tu red de casa es
un compromiso aceptable y declarado; no lo expongas fuera ni lo uses en
redes ajenas sin cifrar.

## Apagado por defecto

- **Archivos**: sin raíces permitidas configuradas, `files.*` no sirve
  nada. Cuando configures raíces, fuera de ellas no se lee, ni se sube, ni
  se borra; las descargas tienen tope de 25 MB.
- **Comando** (`command.run`): apagado hasta que lo actives expresamente en
  ajustes. Un mando personalizado no puede activarlo (ver
  `docs/mandos-personalizados.md`: sin scripts).
- **Energía destructiva**: apagar, reiniciar y cerrar sesión exigen
  `confirm: true` en el protocolo y confirmación en el cliente.
- Sin `pair`/`hello` correctos, **toda** acción se rechaza con
  `unauthorized`, incluido el catálogo.

## Registro y revocación

El manager (solo localhost) muestra dispositivos emparejados, conexiones y
el registro de actividad. Si pierdes un teléfono: revoca su dispositivo y
genera un código nuevo; el token viejo no servirá aunque lo conserven.

## Riesgos conocidos y cómo tratarlos

- **Red local hostil**: quien esté en tu LAN puede *ver* el descubrimiento
  UDP (nombre de la PC, MAC, huella) y puede intentar emparejar si consigue
  el código. Mitigación: código de vida corta, límite de intentos,
  contraseña opcional y cortafuegos solo-LAN. No reenvíes 19512/19513 en el
  router.
- **Código mirado por encima del hombro**: caduca en 5 minutos y se quema al
  usarse; si sospechas, genera otro desde el manager.
- **Teléfono robado con la app emparejada**: revoca el dispositivo desde la
  PC. La sesión web muere al cerrar la pestaña.
- **Mandos personalizados de terceros**: son JSON declarativo sin scripts,
  pero un botón puede lanzar un programa o escribir texto. Léelos antes de
  copiarlos a `%AppData%\NexaRemote\remotos\`.
- **Wake on LAN**: la MAC viaja en el descubrimiento para poder despertar
  la PC; es un dato de red local, no una credencial.

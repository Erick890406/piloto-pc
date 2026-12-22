# Identidad de Piloto-PC

**Concepto:** un timón ámbar con un cursor hueso en la esquina inferior
derecha. El timón dice «tú pilotas tu PC»; el cursor dice qué pilotas.
Trazo grueso y consistente, centrado por construcción en el lienzo
(centro exacto 54,54 sobre 108), legible desde 16 px y en grande, sobre
fondo oscuro y claro. Vectorial propio: ningún glifo ni emoji como icono.

**Eslogan:** «Tu PC en tu mano».

## Paleta

| Color | Código | Uso |
|---|---|---|
| Abismo | `#0B0D10` | Fondo principal |
| Cámara | `#12151A` | Tarjetas y superficies |
| Membrana | `#1A1E25` | Superficies elevadas |
| Ámbar núcleo | `#FFB224` | Único acento: timón, acciones, foco |
| Ámbar brillo | `#FFCF5C` | Brillos y estados activos |
| Hueso | `#ECE9E2` | Texto principal y cursor |
| Humo | `#9AA3AD` | Texto secundario |
| Claro | `#F7F4EE` | Fondo de la variante clara |

## Tipografía

La del sistema en cada plataforma (sin fuentes incrustadas): Segoe UI en
Windows, Roboto en Android, sans-serif del navegador en la web. Titulares
en negrita, cuerpo regular; el nombre se escribe **Piloto-PC** (con guion
y PC en mayúsculas).

## Archivos (en `marca/`)

- `logo.svg` — fuente vectorial del icono; `generar_marca.py` regenera
  todos los PNG/ICO desde la misma geometría.
- `logo.png` (1024), `logo-transparente.png`, `icono-16…512.png`,
  `piloto-pc.ico` (exe y bandeja), `favicon.png` (web y manager).
- `banner.png` y `banner-claro.png` — cabecera del README.
- `social-1280x640.png` — imagen social del repositorio de GitHub.
- Android: icono adaptativo, redondo y monocromo en `android/res/`
  (timón vectorial propio, sin PNG).

## Uso correcto e incorrecto

- Correcto: timón ámbar sobre abismo o sobre claro; cursor siempre hueso
  con borde abismo; dejar aire alrededor (al menos el radio del buje).
- Incorrecto: cambiar el ámbar por otro acento, estirar el timón, quitar
  el cursor, ponerlo sobre fondos con ruido o usarlo como emoji/glifo.

## Iconografía de interfaz

- **Paquete base: Phosphor Icons** (MIT), estilo **duotone** —relleno ámbar
  al 20 % con trazo lleno— sobre negro, y **bold** cuando el icono va
  pequeño o sobre fondo claro. Solo se incluyen los iconos usados
  (`marca/iconos/`, incrustados en `web/app.js`); aviso en
  `THIRD-PARTY-NOTICES.md`.
- **Tabler Icons** (MIT) solo donde Phosphor no llegue (nicho: volante,
  ratón, teclado, monitor, mando); nunca paquetes con atribución
  obligatoria o nivel de pago.
- En Android los iconos se dibujan con Canvas/Path propios en el mismo
  lenguaje (rejilla 24, trazo 2,8, extremos redondos, centrados por
  construcción); el logo principal es diseño propio, no de paquete.
- Pesos: duotone para navegación y tarjetas; bold para acciones pequeñas;
  fill solo para estados activos/favoritos; nunca thin/light en interfaz.

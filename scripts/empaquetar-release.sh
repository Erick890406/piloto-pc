#!/usr/bin/env bash
# Empaqueta una Release de Piloto-PC lista para subir a GitHub Releases.
# No publica nada: deja los artefactos en ../dist-release/ (fuera del repo).
#
# Uso: scripts/empaquetar-release.sh [v1.0.5]
# Artefactos:
#   PilotoPC-Windows.zip   exe + catalogo/ + web/ + instalar/desinstalar
#   PilotoPC.exe           servidor suelto (para agentes/consola)
#   PilotoPC-Android.apk   app Android
#   instalar.ps1 / desinstalar.ps1
#   SHA256SUMS.txt           hashes de todo lo anterior
#   NOTAS-RELEASE.md         texto sugerido para la Release
set -euo pipefail
VERSION="${1:-v1.0.5}"
RAIZ="$(cd "$(dirname "$0")/.." && pwd)"
SALIDA="$(cd "$RAIZ/.." && pwd)/dist-release"
mkdir -p "$SALIDA"
cd "$RAIZ"

echo "== Servidor (single-file win-x64) =="
(cd servidor && ./publicar.sh >/dev/null)
test -f servidor/dist/PilotoPC.exe

echo "== App Android =="
# USAR_APK_EXISTENTE=1 empaqueta el APK ya compilado y verificado sin
# recompilar (útil si hay trabajo en curso en android/).
if [ "${USAR_APK_EXISTENTE:-}" = "1" ]; then
  echo "Uso el APK ya compilado en android/PilotoPC.apk"
elif [ -n "${ANDROID_SDK:-}${ANDROID_HOME:-}" ]; then
  (cd android && ./build-apk.sh >/dev/null)
else
  echo "Sin SDK de Android: uso el APK ya compilado en android/PilotoPC.apk"
fi
test -f android/PilotoPC.apk

echo "== Paquete Windows =="
PAQUETE="$(mktemp -d)"
trap 'rm -rf "$PAQUETE"' EXIT
cp servidor/dist/PilotoPC.exe "$PAQUETE/"
[ -d servidor/dist/catalogo ] && cp -r servidor/dist/catalogo "$PAQUETE/"
[ -d servidor/dist/web ] && cp -r servidor/dist/web "$PAQUETE/"
cp instalar.ps1 desinstalar.ps1 "$PAQUETE/"
cat > "$PAQUETE/LEEME.txt" <<'TXT'
Piloto-PC
===========
Instalar:  clic derecho en instalar.ps1 > Ejecutar con PowerShell
           (o en PowerShell: .\instalar.ps1)
También:   .\PilotoPC.exe --instalar --silencioso --autoinicio --cortafuegos-local
Código:    .\PilotoPC.exe --codigo-emparejamiento
Desinstalar: .\desinstalar.ps1
TXT
rm -f "$SALIDA/PilotoPC-Windows.zip"
(cd "$PAQUETE" && zip -qr "$SALIDA/PilotoPC-Windows.zip" .)

cp servidor/dist/PilotoPC.exe "$SALIDA/PilotoPC.exe"
cp android/PilotoPC.apk "$SALIDA/PilotoPC-Android.apk"
cp instalar.ps1 desinstalar.ps1 "$SALIDA/"

cat > "$SALIDA/NOTAS-RELEASE.md" <<EOF
# Piloto-PC $VERSION

Controla tu PC Windows desde tu teléfono Android en tu red local:
trackpad, teclado en vivo con corrector, teclado extendido tipo PC con
combinaciones, pantalla en vivo a pantalla completa con pellizco para
ampliar, 55 mandos y extras. Sin cuentas, sin anuncios, sin versión de pago.

## Instalar en 1 minuto (Windows)

En PowerShell:

\`\`\`powershell
irm https://raw.githubusercontent.com/Erick890406/piloto-pc/main/instalar.ps1 | iex
\`\`\`

Descarga, verifica SHA-256, instala sin administrador (solo el
cortafuegos puede pedir permiso), enciende el servidor y te da el código
de emparejamiento.

## App Android

Descarga \`PilotoPC-Android.apk\`, ábrelo en tu teléfono y permite
instalarlo si Android lo pregunta. Con la misma Wi-Fi que la PC, elige tu
PC y escribe el código de 6 dígitos.

## ¿Tu agente de IA te lo instala?

Dile «instálame Piloto-PC» y apúntalo a \`INSTALACION-AGENTES.md\` del
repo: comandos no interactivos con \`--json\` y códigos de salida claros.

Verifica las descargas contra \`SHA256SUMS.txt\`.
EOF

echo "== SHA256SUMS =="
(cd "$SALIDA" && sha256sum PilotoPC-Windows.zip PilotoPC.exe \
  PilotoPC-Android.apk instalar.ps1 desinstalar.ps1 > SHA256SUMS.txt)

echo
echo "Release $VERSION lista en $SALIDA (sin publicar):"
ls -lh "$SALIDA"
cat "$SALIDA/SHA256SUMS.txt"

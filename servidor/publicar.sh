#!/usr/bin/env bash
# Publica Piloto-PC para Windows x64 en dist/ como un solo .exe
# autocontenido (no necesita .NET instalado en la PC de Erick).
# Si existe ../catalogo/catalogo.json lo copia a dist/catalogo/.
set -euo pipefail
cd "$(dirname "$0")"

# Autocontenido comprimido: ~69 MB (sin comprimir 155 MB; dependiente de
# framework solo 318 KB pero exige .NET 8 Desktop instalado en la PC).
dotnet publish NexaRemote.Server -c Release -r win-x64 --self-contained true \
  -p:PublishSingleFile=true -p:IncludeNativeLibrariesForSelfExtract=true \
  -p:EnableCompressionInSingleFile=true -p:PublishTrimmed=false \
  -p:DebugType=None -p:DebugSymbols=false -o dist
rm -f dist/*.pdb

if [ -f ../catalogo/catalogo.json ]; then
  mkdir -p dist/catalogo
  cp ../catalogo/catalogo.json dist/catalogo/catalogo.json
  echo "Catálogo copiado a dist/catalogo/catalogo.json"
else
  echo "Sin ../catalogo/catalogo.json todavía: el servidor usará el catálogo esencial embebido."
fi

if [ -f ../web/index.html ]; then
  mkdir -p dist/web
  cp ../web/index.html ../web/app.js ../web/estilos.css dist/web/
  echo "Cliente web copiado a dist/web/"
fi

ls -lh dist/

#!/bin/bash
# Piloto-PC (Android) — compilación sin Gradle:
# aapt2 + javac + d8 + zipalign + apksigner. Java nativo, sin dependencias.
# SDK: variable ANDROID_SDK o ANDROID_HOME (build-tools 35.0.0,
# platform android-35). minSdk 26, targetSdk 35, firma debug propia.
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_SDK:-${ANDROID_HOME:-$HOME/Android/Sdk}}"
BT="$SDK/build-tools/35.0.0"
JAR="$SDK/platforms/android-35/android.jar"

# Catálogo: si el proyecto ya tiene ../catalogo/catalogo.json se copia a
# assets; si no, se genera uno mínimo propio para que compile igual.
# (En tiempo de ejecución la app además pide catalog.list al servidor y mezcla.)
mkdir -p assets
if [ -f ../catalogo/catalogo.json ]; then
  cp ../catalogo/catalogo.json assets/catalogo.json
  echo "Catálogo: copiado desde ../catalogo/catalogo.json"
else
  python3 - <<'PY'
import json
catalogo = {"remotes": [
  {"id": "vlc", "name": "Mando para VLC", "category": "Vídeo", "icon": "play",
   "description": "Reproductor VLC: reproducir, buscar y pantalla completa",
   "layout": [
     {"row": [{"label": "Anterior", "icon": "prev", "action": {"type": "key", "key": "p"}},
              {"label": "Reproducir/Pausa", "icon": "play", "span": 2,
               "action": {"type": "key", "key": "space"}},
              {"label": "Siguiente", "icon": "next", "action": {"type": "key", "key": "n"}}]},
     {"row": [{"label": "Atrás 10 s", "icon": "back", "action": {"type": "combo", "keys": ["ctrl", "left"]}},
              {"label": "Pantalla completa", "icon": "expand", "action": {"type": "key", "key": "f"}},
              {"label": "Adelante 10 s", "icon": "chevron", "action": {"type": "combo", "keys": ["ctrl", "right"]}}]},
     {"row": [{"label": "Volumen", "slider": {"min": 0, "max": 100,
               "action": {"type": "media", "key": "volup"}}}]},
     {"row": [{"label": "Abrir VLC en la PC", "icon": "launch", "span": 2,
               "action": {"type": "launch", "target": "vlc"}}]}]},
  {"id": "youtube", "name": "Mando para YouTube", "category": "Streaming", "icon": "media",
   "description": "YouTube en el navegador de la PC",
   "layout": [
     {"row": [{"label": "Reproducir/Pausa", "icon": "play", "span": 2,
               "action": {"type": "key", "key": "k"}},
              {"label": "Pantalla completa", "icon": "expand", "action": {"type": "key", "key": "f"}}]},
     {"row": [{"label": "Atrás 10 s", "icon": "back", "action": {"type": "key", "key": "j"}},
              {"label": "Silencio", "icon": "mute", "action": {"type": "key", "key": "m"}},
              {"label": "Adelante 10 s", "icon": "chevron", "action": {"type": "key", "key": "l"}}]},
     {"row": [{"label": "Abrir YouTube", "icon": "launch", "span": 2,
               "action": {"type": "url", "target": "https://www.youtube.com"}}]}]},
  {"id": "spotify", "name": "Mando para Spotify", "category": "Música", "icon": "media",
   "description": "Spotify en la PC",
   "layout": [
     {"row": [{"label": "Anterior", "icon": "prev", "action": {"type": "media", "key": "prev"}},
              {"label": "Reproducir/Pausa", "icon": "play", "span": 2,
               "action": {"type": "media", "key": "playpause"}},
              {"label": "Siguiente", "icon": "next", "action": {"type": "media", "key": "next"}}]},
     {"row": [{"label": "Bajar volumen", "icon": "voldown", "action": {"type": "media", "key": "voldown"}},
              {"label": "Subir volumen", "icon": "volup", "action": {"type": "media", "key": "volup"}}]},
     {"row": [{"label": "Abrir Spotify", "icon": "launch", "span": 2,
               "action": {"type": "launch", "target": "spotify"}}]}]},
  {"id": "chrome", "name": "Mando para Chrome", "category": "Navegadores", "icon": "window",
   "description": "Pestañas y navegación en Chrome",
   "layout": [
     {"row": [{"label": "Atrás", "icon": "back", "action": {"type": "combo", "keys": ["alt", "left"]}},
              {"label": "Recargar", "icon": "refresh", "action": {"type": "combo", "keys": ["ctrl", "r"]}},
              {"label": "Adelante", "icon": "chevron", "action": {"type": "combo", "keys": ["alt", "right"]}}]},
     {"row": [{"label": "Pestaña nueva", "icon": "plus", "action": {"type": "combo", "keys": ["ctrl", "t"]}},
              {"label": "Cerrar pestaña", "icon": "x", "action": {"type": "combo", "keys": ["ctrl", "w"]}},
              {"label": "Pantalla completa", "icon": "expand", "action": {"type": "key", "key": "f11"}}]}]},
  {"id": "presentaciones", "name": "Presentaciones", "category": "Presentaciones", "icon": "screen",
   "description": "Diapositivas: avanzar, retroceder y pantalla negra",
   "layout": [
     {"row": [{"label": "Anterior", "icon": "back", "action": {"type": "key", "key": "pageup"}},
              {"label": "Siguiente", "icon": "chevron", "span": 2,
               "action": {"type": "key", "key": "pagedown"}}]},
     {"row": [{"label": "Desde el inicio", "icon": "play", "action": {"type": "key", "key": "f5"}},
              {"label": "Pantalla negra", "icon": "monitor", "action": {"type": "key", "key": "b"}},
              {"label": "Salir", "icon": "x", "action": {"type": "key", "key": "esc"}}]}]}
]}
with open("assets/catalogo.json", "w", encoding="utf-8") as f:
    json.dump(catalogo, f, ensure_ascii=False, indent=1)
print("Catálogo mínimo propio generado en assets/catalogo.json")
PY
fi

rm -rf build && mkdir -p build/gen build/classes build/dex
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -o build/sin-firmar.apk -I "$JAR" --manifest AndroidManifest.xml \
  -A assets --java build/gen \
  --min-sdk-version 26 --target-sdk-version 35 \
  build/res.zip

# shellcheck disable=SC2046
javac -encoding UTF-8 -source 8 -target 8 -cp "$JAR" -d build/classes \
  $(find build/gen java -name '*.java')
test -f build/classes/com/ericksproductions/nexaremote/MainActivity.class

# shellcheck disable=SC2046
"$BT/d8" --lib "$JAR" --min-api 26 --output build/dex \
  $(find build/classes -name '*.class')
cd build && zip -q sin-firmar.apk -j dex/classes.dex && cd ..
"$BT/zipalign" -f 4 build/sin-firmar.apk build/alineado.apk

if [ ! -f nexaremote-debug.keystore ]; then
  keytool -genkeypair -keystore nexaremote-debug.keystore -storepass android -keypass android \
    -alias nexaremote -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Piloto-PC Debug, O=Ericks Productions, C=CU" >/dev/null 2>&1
  echo "Keystore debug generado: nexaremote-debug.keystore"
fi
"$BT/apksigner" sign --ks nexaremote-debug.keystore --ks-pass pass:android --key-pass pass:android \
  --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
  --out PilotoPC.apk build/alineado.apk
"$BT/apksigner" verify --verbose PilotoPC.apk
"$BT/aapt" dump badging PilotoPC.apk | head -8
ls -la PilotoPC.apk

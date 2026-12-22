#!/bin/bash
# Prueba de humo del cliente de protocolo contra un servidor falso TLS local.
set -euo pipefail
cd "$(dirname "$0")"
PUERTO=19598
TMP="$(mktemp -d)"
trap 'kill ${SERVIDOR_PID:-} ${PUENTE_PID:-} 2>/dev/null || true; rm -rf "$TMP"' EXIT

openssl req -x509 -newkey rsa:2048 -nodes -days 1 \
  -keyout "$TMP/key.pem" -out "$TMP/cert.pem" \
  -subj "/CN=Piloto-PC Prueba" >/dev/null 2>&1

python3 servidor_falso.py "$PUERTO" "$TMP/cert.pem" "$TMP/key.pem" > "$TMP/servidor.log" 2>&1 &
SERVIDOR_PID=$!
for _ in $(seq 1 50); do
  grep -q LISTO "$TMP/servidor.log" 2>/dev/null && break
  sleep 0.1
done
HUELLA="$(awk '/LISTO/{print $2}' "$TMP/servidor.log")"
echo "Servidor falso en 127.0.0.1:$PUERTO, huella $HUELLA"

python3 puente_unix.py "$TMP/puente.sock" "$PUERTO" > "$TMP/puente.log" 2>&1 &
PUENTE_PID=$!
for _ in $(seq 1 50); do
  grep -q "PUENTE LISTO" "$TMP/puente.log" 2>/dev/null && break
  sleep 0.1
done

mkdir -p "$TMP/clases"
javac -encoding UTF-8 -d "$TMP/clases" \
  ../java/com/ericksproductions/nexaremote/Json.java \
  ../java/com/ericksproductions/nexaremote/NucleoProtocolo.java \
  ../java/com/ericksproductions/nexaremote/GuardadoEmparejamiento.java \
  ../java/com/ericksproductions/nexaremote/EscaneoRed.java \
  PruebaProtocolo.java
timeout 60 java -cp "$TMP/clases" com.ericksproductions.nexaremote.PruebaProtocolo "$PUERTO" "$HUELLA" "$TMP/puente.sock"

# Tests unitarios de coordenadas zoom/pan de la vista Pantalla.
javac -encoding UTF-8 -d "$TMP/clases" \
  ../java/com/ericksproductions/nexaremote/TransformacionPantalla.java \
  PruebaTransformacion.java
java -cp "$TMP/clases" com.ericksproductions.nexaremote.PruebaTransformacion

# Tests unitarios del diff de «Escribir en vivo».
javac -encoding UTF-8 -d "$TMP/clases" \
  ../java/com/ericksproductions/nexaremote/CapturaEnVivo.java \
  PruebaCapturaEnVivo.java
java -cp "$TMP/clases" com.ericksproductions.nexaremote.PruebaCapturaEnVivo

# Tests de gestos de cierre de pantalla completa.
javac -encoding UTF-8 -d "$TMP/clases" \
  ../java/com/ericksproductions/nexaremote/GestosPantalla.java \
  PruebaGestosPantalla.java
java -cp "$TMP/clases" com.ericksproductions.nexaremote.PruebaGestosPantalla

# Tests de distribución de teclado PC y modificadores.
javac -encoding UTF-8 -d "$TMP/clases" \
  ../java/com/ericksproductions/nexaremote/TecladoPc.java \
  PruebaTecladoPc.java
java -cp "$TMP/clases" com.ericksproductions.nexaremote.PruebaTecladoPc

# Tests de gestos del modo combinado ratón + teclado.
javac -encoding UTF-8 -d "$TMP/clases" \
  ../java/com/ericksproductions/nexaremote/GestosRaton.java \
  PruebaGestosRaton.java
java -cp "$TMP/clases" com.ericksproductions.nexaremote.PruebaGestosRaton

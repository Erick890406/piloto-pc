#!/usr/bin/env bash
# Pruebas de Piloto-PC (servidor): tests unitarios + humo real del protocolo.
# Corre en Linux/VM con acciones simuladas; no toca ninguna PC ni teléfono.
set -euo pipefail
cd "$(dirname "$0")"

echo "=== Tests (protocolo y seguridad) ==="
dotnet run --project tests/NexaRemote.Tests

echo
echo "=== Prueba de humo (servidor de prueba + cliente Python) ==="
dotnet build NexaRemote.Prueba --nologo -v q >/dev/null
DATOS="$(mktemp -d)"
LOG="$(mktemp)"
dotnet NexaRemote.Prueba/bin/Debug/net8.0/NexaRemote.Prueba.dll \
  --datos "$DATOS" --manager 29510 --descubrimiento 29511 --control 29512 --web 29513 \
  >"$LOG" 2>&1 &
PID=$!
trap 'kill $PID 2>/dev/null || true; rm -rf "$DATOS" "$LOG"' EXIT

for i in $(seq 1 50); do
  grep -q "^LISTO" "$LOG" 2>/dev/null && break
  sleep 0.2
done
grep "^LISTO" "$LOG" || { echo "El servidor de prueba no arrancó:"; cat "$LOG"; exit 1; }

python3 tests/humo.py 29510 29511 29512 29513

kill $PID 2>/dev/null || true
wait $PID 2>/dev/null || true
trap - EXIT
rm -rf "$DATOS" "$LOG"
echo
echo "TODO EN VERDE: tests + humo."

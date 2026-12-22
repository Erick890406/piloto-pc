#!/usr/bin/env python3
"""Prueba local del cliente web contra un servidor falso (solo stdlib).

Levanta un HTTP+WebSocket mínimo que sirve web/ y responde el protocolo v1
(pair/hello/catalog.list/screen.start+frame/acciones), y luego actúa como
cliente WebSocket crudo para verificar el intercambio completo. No toca la
PC ni producción: todo ocurre en 127.0.0.1 con un puerto efímero.

Uso:  python3 web/prueba_local.py [--servir PUERTO]
Con --servir deja el servidor falso en marcha (para abrir la web a mano o
capturarla) hasta Ctrl+C. Código de emparejamiento de prueba: 123456.
"""
import base64
import hashlib
import json
import socket
import struct
import sys
import threading
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent
WEB = RAIZ / "web"
CATALOGO = RAIZ / "catalogo" / "catalogo.json"
# JPEG 1x1 válido para el frame de prueba.
JPEG_1PX = base64.b64decode(
    "/9j/4AAQSkZJRgABAQEASABIAAD/2wBDAP//////////////////////////////////////////////////////////////////////////////////////"
    "2wBDAf//////////////////////////////////////////////////////////////////////////////////////wAARCAABAAEDASIAAhEBAxEB"
    "/8QAFAABAAAAAAAAAAAAAAAAAAAACf/EABQQAQAAAAAAAAAAAAAAAAAAAAD/xAAUAQEAAAAAAAAAAAAAAAAAAAAA/8QAFBEBAAAAAAAAAAAAAAAAAAAAAP"
    "/aAAwDAQACEQMRAD8AvwH/2Q==")


def marco_ws(payload: bytes) -> bytes:
    cab = bytearray([0x81])
    n = len(payload)
    if n < 126:
        cab.append(n)
    elif n < 65536:
        cab.append(126); cab += struct.pack(">H", n)
    else:
        cab.append(127); cab += struct.pack(">Q", n)
    return bytes(cab) + payload


def leer_marco(conn):
    def leer(n):
        datos = b""
        while len(datos) < n:
            trozo = conn.recv(n - len(datos))
            if not trozo:
                raise ConnectionError("cerrado")
            datos += trozo
        return datos
    b0, b1 = leer(2)
    opcode, enmascarado, n = b0 & 0x0F, b1 & 0x80, b1 & 0x7F
    if n == 126:
        n = struct.unpack(">H", leer(2))[0]
    elif n == 127:
        n = struct.unpack(">Q", leer(8))[0]
    mascara = leer(4) if enmascarado else b""
    datos = leer(n) if n else b""
    if enmascarado:
        datos = bytes(c ^ mascara[i % 4] for i, c in enumerate(datos))
    return opcode, datos


class Manejador(BaseHTTPRequestHandler):
    def log_message(self, *a):
        pass

    def do_GET(self):
        if self.path == "/ws":
            return self.websocket()
        nombre = "index.html" if self.path in ("/", "") else self.path.lstrip("/")
        ruta = (WEB / nombre).resolve()
        if WEB not in ruta.parents or not ruta.is_file():
            self.send_response(404); self.end_headers(); return
        tipos = {".html": "text/html; charset=utf-8",
                 ".css": "text/css; charset=utf-8",
                 ".js": "text/javascript; charset=utf-8"}
        cuerpo = ruta.read_bytes()
        self.send_response(200)
        self.send_header("Content-Type", tipos.get(ruta.suffix, "application/octet-stream"))
        self.send_header("Content-Length", str(len(cuerpo)))
        self.end_headers()
        self.wfile.write(cuerpo)

    def websocket(self):
        clave = self.headers.get("Sec-WebSocket-Key", "")
        acepta = base64.b64encode(hashlib.sha1(
            (clave + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").encode()).digest()).decode()
        self.send_response(101, "Switching Protocols")
        self.send_header("Upgrade", "websocket")
        self.send_header("Connection", "Upgrade")
        self.send_header("Sec-WebSocket-Accept", acepta)
        self.end_headers()
        conn = self.connection
        catalogo = json.loads(CATALOGO.read_text(encoding="utf-8"))["remotes"]
        try:
            while True:
                opcode, datos = leer_marco(conn)
                if opcode == 8:
                    break
                if opcode != 1:
                    continue
                m = json.loads(datos)
                respuesta = self.responder(m, catalogo)
                for r in respuesta:
                    conn.sendall(marco_ws(json.dumps(r).encode()))
        except (ConnectionError, OSError, ValueError):
            pass

    @staticmethod
    def responder(m, catalogo):
        id_ = m.get("id", 0)
        if m.get("type") == "pair":
            if m.get("code") == "123456":
                return [{"id": id_, "type": "pair_ok", "token": "token-de-prueba",
                         "server": "PC-DE-PRUEBA", "version": "1.0.0",
                         "fingerprint": "00" * 32, "mac": "AA:BB:CC:DD:EE:FF"}]
            return [{"id": id_, "type": "error", "code": "bad_code",
                     "message": "Código incorrecto."}]
        if m.get("type") == "hello":
            if m.get("token") == "token-de-prueba":
                return [{"id": id_, "type": "hello_ok", "server": "PC-DE-PRUEBA",
                         "version": "1.0.0", "mac": "AA:BB:CC:DD:EE:FF",
                         "capabilities": ["mouse", "keyboard", "screen",
                                          "catalog"]}]
            return [{"id": id_, "type": "error", "code": "bad_token",
                     "message": "Token no válido."}]
        if m.get("type") == "action":
            accion = m.get("action")
            if accion == "catalog.list":
                return [{"id": id_, "type": "result", "ok": True,
                         "data": {"remotes": catalogo}}]
            if accion == "screen.list":
                return [{"id": id_, "type": "result", "ok": True, "data": {
                    "monitors": [{"index": 0, "name": "Principal", "x": 0,
                                  "y": 0, "w": 1920, "h": 1080,
                                  "primary": True}]}}]
            if accion == "screen.start":
                return [{"id": id_, "type": "result", "ok": True, "data": {}},
                        {"id": 0, "type": "frame", "monitor": 0, "w": 1, "h": 1,
                         "jpeg": base64.b64encode(JPEG_1PX).decode()}]
            return [{"id": id_, "type": "result", "ok": True, "data": {}}]
        return [{"id": id_, "type": "error", "code": "unauthorized",
                 "message": "Mensaje no conocido."}]


class ClienteWS:
    """Cliente WebSocket crudo mínimo para la comprobación automática."""

    def __init__(self, puerto):
        self.conn = socket.create_connection(("127.0.0.1", puerto), timeout=5)
        clave = base64.b64encode(b"0123456789abcdef").decode()
        self.conn.sendall((
            "GET /ws HTTP/1.1\r\nHost: 127.0.0.1\r\nUpgrade: websocket\r\n"
            "Connection: Upgrade\r\nSec-WebSocket-Key: " + clave +
            "\r\nSec-WebSocket-Version: 13\r\n\r\n").encode())
        respuesta = b""
        while b"\r\n\r\n" not in respuesta:
            respuesta += self.conn.recv(4096)
        assert b"101" in respuesta.split(b"\r\n")[0], respuesta[:200]

    def enviar(self, mensaje):
        datos = json.dumps(mensaje).encode()
        mascara = b"\x01\x02\x03\x04"
        cab = bytearray([0x81])
        n = len(datos)
        if n < 126:
            cab.append(0x80 | n)
        elif n < 65536:
            cab.append(0x80 | 126); cab += struct.pack(">H", n)
        else:
            cab.append(0x80 | 127); cab += struct.pack(">Q", n)
        enmascarado = bytes(c ^ mascara[i % 4] for i, c in enumerate(datos))
        self.conn.sendall(bytes(cab) + mascara + enmascarado)

    def recibir(self):
        opcode, datos = leer_marco(self.conn)
        assert opcode == 1, opcode
        return json.loads(datos)


def comprobar(puerto):
    base = f"http://127.0.0.1:{puerto}"
    for ruta, marca in [("/", "Piloto-PC"), ("/app.js", "catalog.list"),
                        ("/estilos.css", "--ambar")]:
        with urllib.request.urlopen(base + ruta, timeout=5) as r:
            cuerpo = r.read().decode()
            assert r.status == 200 and marca in cuerpo, ruta
        print(f"  HTTP {ruta} OK ({len(cuerpo)} caracteres)")
    c = ClienteWS(puerto)
    c.enviar({"id": 1, "type": "pair", "code": "000000", "device": "Prueba"})
    r = c.recibir(); assert r["type"] == "error" and r["code"] == "bad_code", r
    print("  pair con código malo -> bad_code OK")
    c.enviar({"id": 2, "type": "pair", "code": "123456", "device": "Prueba"})
    r = c.recibir(); assert r["type"] == "pair_ok" and r["token"], r
    print("  pair 123456 -> pair_ok con token OK")
    c.enviar({"id": 3, "type": "hello", "token": r["token"], "device": "Prueba"})
    r = c.recibir(); assert r["type"] == "hello_ok", r
    print("  hello con token -> hello_ok OK")
    c.enviar({"id": 4, "type": "action", "action": "catalog.list", "params": {}})
    r = c.recibir()
    n = len(r["data"]["remotes"]); assert r["ok"] and n >= 55, n
    print(f"  catalog.list -> {n} mandos OK")
    c.enviar({"id": 5, "type": "action", "action": "keyboard.key",
              "params": {"key": "space"}})
    r = c.recibir(); assert r["ok"], r
    print("  acción keyboard.key -> result ok OK")
    c.enviar({"id": 6, "type": "action", "action": "screen.start",
              "params": {"monitor": 0, "quality": 65, "scale": 0.75, "fps": 8}})
    r = c.recibir(); assert r["ok"], r
    f = c.recibir()
    assert f["type"] == "frame" and f["id"] == 0 and f["jpeg"], f
    base64.b64decode(f["jpeg"])
    print("  screen.start -> result + frame JPEG (id 0) OK")


def main():
    if len(sys.argv) > 2 and sys.argv[1] == "--servir":
        puerto = int(sys.argv[2])
        servidor = ThreadingHTTPServer(("127.0.0.1", puerto), Manejador)
        print(f"Servidor falso en http://127.0.0.1:{puerto} (código 123456)")
        servidor.serve_forever()
        return 0
    servidor = ThreadingHTTPServer(("127.0.0.1", 0), Manejador)
    puerto = servidor.server_address[1]
    hilo = threading.Thread(target=servidor.serve_forever, daemon=True)
    hilo.start()
    print(f"Servidor falso en 127.0.0.1:{puerto}")
    try:
        comprobar(puerto)
    finally:
        servidor.shutdown()
    print("PRUEBA WEB OK")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

#!/usr/bin/env python3
"""Servidor falso Piloto-PC para la prueba de humo del cliente.

TLS autofirmado, JSON por línea, según docs/protocolo.md:
pair -> pair_ok, hello -> hello_ok, action -> result, screen.start empuja frame.
Uso: servidor_falso.py <puerto> <cert.pem> <key.pem>
Imprime LISTO y la huella SHA-256 del certificado al arrancar.
"""
import hashlib
import json
import socket
import ssl
import sys
import threading

PUERTO = int(sys.argv[1])
CERT, CLAVE = sys.argv[2], sys.argv[3]

with open(CERT, "rb") as f:
    pem = f.read()
# Huella del DER: se extrae decodificando el bloque base64 del PEM.
import base64
der = base64.b64decode(b"".join(
    linea for linea in pem.splitlines() if b"-----" not in linea))
huella = hashlib.sha256(der).hexdigest()

ctx = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
ctx.minimum_version = ssl.TLSVersion.TLSv1_2
ctx.load_cert_chain(CERT, CLAVE)

servidor = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
servidor.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
servidor.bind(("127.0.0.1", PUERTO))
servidor.listen(5)
print("LISTO", huella, flush=True)

def atender(crudo):
    try:
        conn = ctx.wrap_socket(crudo, server_side=True)
    except (ssl.SSLError, ConnectionError, OSError):
        crudo.close()
        return
    archivo = conn.makefile("rwb")
    for linea in archivo:
        linea = linea.strip()
        if not linea:
            continue
        msg = json.loads(linea.decode("utf-8"))
        mid = msg.get("id", 0)
        tipo = msg.get("type")
        if tipo == "pair":
            if msg.get("code") == "123456":
                resp = {"id": mid, "type": "pair_ok", "token": "token-de-prueba",
                        "fingerprint": huella, "server": "PC-FALSA",
                        "version": "1.0.0", "mac": "AA:BB:CC:DD:EE:FF"}
            else:
                resp = {"id": mid, "type": "error", "code": "bad_code",
                        "message": "Código incorrecto"}
            archivo.write((json.dumps(resp) + "\n").encode())
            archivo.flush()
        elif tipo == "hello":
            if msg.get("token") == "token-de-prueba":
                resp = {"id": mid, "type": "hello_ok", "server": "PC-FALSA",
                        "version": "1.0.0", "mac": "AA:BB:CC:DD:EE:FF",
                        "capabilities": ["mouse", "keyboard", "screen"]}
            else:
                resp = {"id": mid, "type": "error", "code": "bad_token",
                        "message": "Token no válido"}
            archivo.write((json.dumps(resp) + "\n").encode())
            archivo.flush()
        elif tipo == "action":
            accion = msg.get("action")
            if accion == "catalog.list":
                datos = {"remotes": [{"id": "vlc", "name": "Mando para VLC",
                                      "category": "Vídeo", "icon": "play",
                                      "layout": []}]}
                resp = {"id": mid, "type": "result", "ok": True, "data": datos}
            elif accion == "screen.start":
                resp = {"id": mid, "type": "result", "ok": True, "data": {}}
                archivo.write((json.dumps(resp) + "\n").encode())
                # JPEG 1x1 mínimo en base64
                frame = {"id": 0, "type": "frame", "monitor": 0, "w": 1, "h": 1,
                         "jpeg": "/9j/4AAQSkZJRgABAQEASABIAAD/2wBDAP//////////////////////////////////////////////////////////////////////////////////////2wBDAf//////////////////////////////////////////////////////////////////////////////////////wAARCAABAAEDASIAAhEBAxEB/8QAFAABAAAAAAAAAAAAAAAAAAAACf/EABQQAQAAAAAAAAAAAAAAAAAAAAD/xAAUAQEAAAAAAAAAAAAAAAAAAAAA/8QAFBEBAAAAAAAAAAAAAAAAAAAAAP/aAAwDAQACEQMRAD8AvwH/2Q=="}
                archivo.write((json.dumps(frame) + "\n").encode())
                archivo.flush()
                continue
            elif accion == "mouse.move":
                params = msg.get("params", {})
                resp = {"id": mid, "type": "result", "ok": True,
                        "data": {"dx": params.get("dx"), "dy": params.get("dy")}}
            else:
                resp = {"id": mid, "type": "result", "ok": True, "data": {}}
            archivo.write((json.dumps(resp) + "\n").encode())
            archivo.flush()
    conn.close()


while True:
    crudo, _ = servidor.accept()
    threading.Thread(target=atender, args=(crudo,), daemon=True).start()

#!/usr/bin/env python3
"""Prueba de humo del protocolo Piloto-PC v1 contra PilotoPC.Prueba.
Uso: humo.py [manager] [descubrimiento] [control] [web]  (defecto 29510-29513)
Sale != 0 si algo falla."""
import base64, hashlib, json, os, socket, ssl, struct, sys, urllib.request

MANAGER, DESC, CONTROL, WEB = (int(x) for x in (sys.argv[1:5] + ["29510", "29511", "29512", "29513"])[:4])
fallos = []

def ok(cond, nombre, detalle=""):
    print(("  ok    " if cond else "  FALLO ") + nombre + (f"  [{detalle}]" if detalle and not cond else ""))
    if not cond:
        fallos.append(nombre)

def http_json(puerto, ruta, cuerpo=None):
    datos = json.dumps(cuerpo).encode() if cuerpo is not None else None
    req = urllib.request.Request(f"http://127.0.0.1:{puerto}{ruta}", data=datos,
                                 headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=5) as r:
        return json.loads(r.read().decode())

def http_texto(puerto, ruta):
    with urllib.request.urlopen(f"http://127.0.0.1:{puerto}{ruta}", timeout=5) as r:
        return r.read().decode()

print("== Manager (solo 127.0.0.1) ==")
html = http_texto(MANAGER, "/")
ok("Piloto-PC" in html and "#FFB224" in html, "manager sirve página negro/ámbar")
estado = http_json(MANAGER, "/api/estado")
codigo = estado["code"]
ok(len(codigo) == 6 and codigo.isdigit(), "manager da código de 6 dígitos", codigo)
ok(len(estado["fingerprint"]) == 64, "manager da huella SHA-256")
ok(estado["settings"]["filesEnabled"] is False and estado["settings"]["commandEnabled"] is False,
   "archivos y comando apagados por defecto")

print("== Descubrimiento UDP ==")
s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
s.settimeout(3)
s.connect(("127.0.0.1", DESC))  # connect+send: sendto está bloqueado en esta VM
s.send(b"NEXA_REMOTE_DISCOVER v1")
datos = s.recv(4096)
desc = json.loads(datos.decode())
ok(desc["service"] == "piloto-pc" and desc["port"] == CONTROL and desc["webPort"] == WEB,
   "UDP responde service/puertos", str(desc))
ok(desc["fingerprint"] == estado["fingerprint"], "UDP huella == huella del manager")

print("== Control TLS: sin emparejar no hay acciones ==")
ctx = ssl.create_default_context()
ctx.check_hostname = False
ctx.verify_mode = ssl.CERT_NONE

def conectar():
    raw = socket.create_connection(("127.0.0.1", CONTROL), timeout=5)
    tls = ctx.wrap_socket(raw, server_hostname="localhost")
    return tls, tls.makefile("rwb", buffering=0)

def enviar(f, obj):
    f.write((json.dumps(obj) + "\n").encode())
    return json.loads(f.readline().decode())

tls, f = conectar()
r = enviar(f, {"id": 1, "type": "action", "action": "ping", "params": {}})
ok(r.get("type") == "error" and r.get("code") == "unauthorized", "acción sin emparejar -> unauthorized", str(r))
r = enviar(f, {"id": 2, "type": "pair", "code": "000000" if codigo != "000000" else "111111", "device": "Humo"})
ok(r.get("code") == "bad_code", "código malo -> bad_code", str(r))
r = enviar(f, {"id": 3, "type": "pair", "code": codigo, "device": "Teléfono de humo"})
ok(r.get("type") == "pair_ok" and r.get("token"), "pair correcto -> pair_ok con token", str(r))
token = r.get("token", "")
ok(r.get("fingerprint") == estado["fingerprint"], "pair_ok trae la huella (TOFU)")

print("== Acciones autenticadas ==")
r = enviar(f, {"id": 4, "type": "action", "action": "ping", "params": {}})
ok(r.get("ok") is True and r["data"].get("pong") is True, "ping -> pong", str(r))
r = enviar(f, {"id": 5, "type": "action", "action": "mouse.move", "params": {"dx": 12, "dy": -4}})
ok(r.get("ok") is True, "mouse.move ok (simulado)", str(r))
r = enviar(f, {"id": 6, "type": "action", "action": "catalog.list", "params": {}})
remotos = r.get("data", {}).get("remotes", [])
ok(r.get("ok") is True and len(remotos) >= 5, f"catalog.list -> {len(remotos)} mandos", str(r)[:200])
r = enviar(f, {"id": 7, "type": "action", "action": "command.run", "params": {"command": "echo hola"}})
ok(r.get("ok") is False, "command.run rechazado con el permiso apagado", str(r))
r = enviar(f, {"id": 8, "type": "action", "action": "files.list", "params": {"path": "/"}})
ok(r.get("ok") is False, "files.list rechazado con archivos apagados", str(r))

print("== Frame push de pantalla ==")
f.write((json.dumps({"id": 9, "type": "action", "action": "screen.start",
                     "params": {"monitor": 0, "quality": 70, "scale": 0.75, "fps": 10}}) + "\n").encode())
marco = None
for _ in range(10):
    msg = json.loads(f.readline().decode())
    if msg.get("type") == "frame":
        marco = msg
        break
ok(marco is not None and marco.get("id") == 0 and marco.get("jpeg"), "frame push id:0 con jpeg base64")
r = enviar(f, {"id": 10, "type": "action", "action": "screen.stop", "params": {}})
# puede llegar un frame en vuelo antes del result; se lee hasta el result
while r.get("type") == "frame":
    r = json.loads(f.readline().decode())
ok(r.get("ok") is True, "screen.stop ok", str(r))
tls.close()

print("== Hello con token guardado ==")
tls, f = conectar()
r = enviar(f, {"id": 1, "type": "hello", "token": token, "device": "Teléfono de humo"})
ok(r.get("type") == "hello_ok" and "mouse" in r.get("capabilities", []), "hello con token -> hello_ok", str(r))
r = enviar(f, {"id": 2, "type": "action", "action": "ping", "params": {}})
ok(r.get("ok") is True, "ping tras hello", str(r))
tls.close()
tls, f = conectar()
r = enviar(f, {"id": 1, "type": "hello", "token": "token-falso", "device": "X"})
ok(r.get("code") == "bad_token", "hello con token falso -> bad_token", str(r))
tls.close()

print("== Cliente web + WebSocket ==")
web = http_texto(WEB, "/")
ok("Piloto-PC" in web, "puerto web sirve página (cliente o mínima embebida)")
estado = http_json(MANAGER, "/api/codigo", {})
codigo_web = estado["code"]

def ws_conectar():
    raw = socket.create_connection(("127.0.0.1", WEB), timeout=5)
    clave = base64.b64encode(os.urandom(16)).decode()
    peticion = (f"GET /ws HTTP/1.1\r\nHost: 127.0.0.1:{WEB}\r\nUpgrade: websocket\r\n"
                f"Connection: Upgrade\r\nSec-WebSocket-Key: {clave}\r\nSec-WebSocket-Version: 13\r\n\r\n")
    raw.sendall(peticion.encode())
    respuesta = b""
    while b"\r\n\r\n" not in respuesta:
        respuesta += raw.recv(4096)
    assert b"101" in respuesta.split(b"\r\n")[0], respuesta[:200]
    return raw

def ws_enviar(sock, texto):
    datos = texto.encode()
    mascara = os.urandom(4)
    cab = bytearray([0x81])
    if len(datos) < 126:
        cab.append(0x80 | len(datos))
    elif len(datos) <= 65535:
        cab.append(0x80 | 126); cab += struct.pack(">H", len(datos))
    else:
        cab.append(0x80 | 127); cab += struct.pack(">Q", len(datos))
    cab += mascara
    sock.sendall(bytes(cab) + bytes(b ^ mascara[i % 4] for i, b in enumerate(datos)))

def ws_recibir(sock):
    def leer(n):
        buf = b""
        while len(buf) < n:
            trozo = sock.recv(n - len(buf))
            if not trozo: raise ConnectionError("ws cerrado")
            buf += trozo
        return buf
    b0, b1 = leer(2)
    longitud = b1 & 0x7F
    if longitud == 126: longitud = struct.unpack(">H", leer(2))[0]
    elif longitud == 127: longitud = struct.unpack(">Q", leer(8))[0]
    return leer(longitud).decode()

ws = ws_conectar()
ws_enviar(ws, json.dumps({"id": 1, "type": "pair", "code": codigo_web, "device": "Web de humo"}))
r = json.loads(ws_recibir(ws))
ok(r.get("type") == "pair_ok" and r.get("token"), "WS pair -> pair_ok (token de sesión web)", str(r))
ws_enviar(ws, json.dumps({"id": 2, "type": "action", "action": "ping", "params": {}}))
r = json.loads(ws_recibir(ws))
ok(r.get("ok") is True and r["data"].get("pong") is True, "WS ping -> pong", str(r))
ws.close()

print("== Revocar desde el manager ==")
estado = http_json(MANAGER, "/api/estado")
ids = [d["id"] for d in estado["devices"]]
ok(len(ids) >= 1, "el dispositivo emparejado aparece en el manager", str(estado["devices"]))
for id_disp in ids:
    http_json(MANAGER, "/api/revocar", {"id": id_disp})
tls, f = conectar()
r = enviar(f, {"id": 1, "type": "hello", "token": token, "device": "Teléfono de humo"})
ok(r.get("code") == "bad_token", "tras revocar, el token deja de entrar", str(r))
tls.close()

print(f"RESULTADO HUMO: {'todo en verde' if not fallos else str(len(fallos)) + ' FALLOS: ' + ', '.join(fallos)}")
sys.exit(1 if fallos else 0)

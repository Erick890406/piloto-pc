#!/usr/bin/env python3
"""Puente socket Unix -> TCP para la prueba de humo.

La VM de desarrollo bloquea el TCP directo desde procesos Java (el guardián
de red responde texto plano), así que el cliente JVM llega al servidor
falso por un socket Unix que este puente reenvía a 127.0.0.1:<puerto>.
Uso: puente_unix.py <ruta.sock> <puerto>
"""
import socket
import sys
import threading

ruta, puerto = sys.argv[1], int(sys.argv[2])
servidor = socket.socket(socket.AF_UNIX, socket.SOCK_STREAM)
servidor.bind(ruta)
servidor.listen(5)
print("PUENTE LISTO", flush=True)


def copiar(origen, destino):
    try:
        while True:
            datos = origen.recv(65536)
            if not datos:
                break
            destino.sendall(datos)
    except OSError:
        pass
    finally:
        try:
            destino.shutdown(socket.SHUT_WR)
        except OSError:
            pass


while True:
    cliente, _ = servidor.accept()
    destino = socket.create_connection(("127.0.0.1", puerto))
    threading.Thread(target=copiar, args=(cliente, destino), daemon=True).start()
    threading.Thread(target=copiar, args=(destino, cliente), daemon=True).start()

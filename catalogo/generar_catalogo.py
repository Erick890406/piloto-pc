#!/usr/bin/env python3
"""Generador propio del catálogo de mandos de Piloto-PC (clean-room).

Produce catalogo.json junto a este script y lo valida antes de escribirlo:
ids únicos, iconos dentro del set definido, acciones declarativas válidas
(key|combo|text|media|launch|server|url), spans y sliders coherentes.
Sin scripts: ningún mando puede ejecutar código arbitrario; las acciones
`server` solo pueden nombrar acciones del protocolo v1 (docs/protocolo.md).

Los atajos de cada programa son hechos públicos de compatibilidad escritos
de memoria en plantillas propias; no se copia código, texto ni assets de
ningún producto.
"""
import json
import re
import sys
from collections import Counter
from pathlib import Path

# --- Set cerrado de iconos (los clientes dibujan su propio SVG por nombre) ---
ICONOS = {
    "play", "pause", "stop", "next", "prev", "forward", "back", "expand",
    "shrink", "volume", "volume-down", "mute", "subtitle", "speed", "repeat",
    "shuffle", "list", "search", "home", "settings", "power", "lock", "moon",
    "restart", "logout", "monitor", "keyboard", "mouse", "scroll", "text",
    "folder", "file", "task", "terminal", "chart", "window", "launch",
    "magnifier", "disc", "clipboard", "copy", "paste", "cut", "camera",
    "image", "music", "video", "browser", "tab", "plus", "minus", "close",
    "check", "arrow-up", "arrow-down", "arrow-left", "arrow-right", "enter",
    "mic", "mic-off", "video-cam", "video-off", "hand", "chat", "share",
    "heart", "star", "game", "cube", "presentation", "slide", "zoom-in",
    "zoom-out", "fullscreen-exit", "info", "clock", "download", "upload",
    "trash", "refresh", "bookmark", "history", "print", "save", "open",
    "aspect", "audio", "playlist", "radio", "tv", "film", "grid", "dots",
    "sun", "contrast", "crop", "rotate", "jump", "chapter", "pip", "cast",
    "like", "dislike", "bell", "user", "globe", "link", "key", "number",
}

ACCIONES_SERVIDOR = {
    "ping", "mouse.move", "mouse.moveTo", "mouse.click", "mouse.down",
    "mouse.up", "mouse.scroll", "keyboard.text", "keyboard.key",
    "keyboard.combo", "power.lock", "power.sleep", "power.hibernate",
    "power.shutdown", "power.restart", "power.logoff", "power.monitorOff",
    "screen.list", "screen.start", "screen.stop", "files.roots", "files.list",
    "files.open", "files.download", "files.upload", "files.rename",
    "files.delete", "files.mkdir", "process.list", "process.kill",
    "window.list", "window.focus", "window.minimize", "window.maximize",
    "window.close", "launch", "system.performance", "clipboard.get",
    "clipboard.set", "command.run", "tray.cd", "magnifier.toggle",
    "catalog.list", "custom.list",
}

TECLAS_NOMBRADAS = {
    "enter", "esc", "tab", "space", "backspace", "delete", "home", "end",
    "pageup", "pagedown", "up", "down", "left", "right", "win", "menu",
    "volup", "voldown", "mute", "playpause", "next", "prev", "stop",
    "ctrl", "alt", "shift", "insert", "printscreen", "capslock", "numlock",
    "scrolllock", "pause", "break", "apps", "numpad0", "numpad1", "numpad2",
    "numpad3", "numpad4", "numpad5", "numpad6", "numpad7", "numpad8",
    "numpad9", "multiply", "add", "subtract", "decimal", "divide",
} | {f"f{i}" for i in range(1, 13)}


def tecla_valida(k):
    return isinstance(k, str) and (k in TECLAS_NOMBRADAS or len(k) == 1)


# --- Constructores cortos de botones/acciones ---
def K(key):        return {"type": "key", "key": key}
def C(*keys):      return {"type": "combo", "keys": list(keys)}
def T(text):       return {"type": "text", "text": text}
def M(key):        return {"type": "media", "key": key}
def L(target):     return {"type": "launch", "target": target}
def U(target):     return {"type": "url", "target": target}
def S(action, **params):
    a = {"type": "server", "action": action}
    if params:
        a["params"] = params
    return a


def B(label, icon, action, span=1):
    b = {"label": label, "icon": icon, "action": action}
    if span != 1:
        b["span"] = span
    return b


def SL(label, action, lo=0, hi=100):
    return {"label": label, "slider": {"min": lo, "max": hi, "action": action}}


def R(*botones):
    return {"row": list(botones)}


def mando(id_, name, category, icon, description, layout=None, pantalla=None):
    m = {"id": id_, "name": name, "category": category, "icon": icon,
         "description": description, "layout": layout or []}
    if pantalla:
        m["pantalla"] = pantalla
    return m


# --- Plantillas propias reutilizables (atajos públicos de cada familia) ---
def fila_transporte(play_key="space", prev_key=None, next_key=None,
                    back_key="left", fwd_key="right"):
    fila = [B("Atrás", "back", K(back_key))]
    if prev_key:
        fila.append(B("Anterior", "prev", K(prev_key)))
    fila.append(B("Reproducir/Pausa", "play", K(play_key), span=2))
    if next_key:
        fila.append(B("Siguiente", "next", K(next_key)))
    fila.append(B("Adelante", "forward", K(fwd_key)))
    return R(*fila)


def fila_volumen(up="up", down="down", mute="m"):
    return R(B("Volumen −", "volume-down", K(down)),
             B("Silencio", "mute", K(mute)),
             B("Volumen +", "volume", K(up)))


def fila_navegacion():
    return R(B("Arriba", "arrow-up", K("up")),
             B("Abajo", "arrow-down", K("down")),
             B("Izquierda", "arrow-left", K("left")),
             B("Derecha", "arrow-right", K("right")),
             B("Aceptar", "enter", K("enter")))


def reproductor_video(id_, name, desc, *, play="space", fs="f", mute="m",
                      vol_up="up", vol_down="down", back="left", fwd="right",
                      prev=None, next_=None, subs=None, audio=None, speed_up=None,
                      speed_down=None, stop=None, playlist=None, extra=()):
    filas = [fila_transporte(play, prev, next_, back, fwd),
             R(B("Pantalla completa", "expand", fs if isinstance(fs, dict) else K(fs), span=2),
               B("Silencio", "mute", K(mute)),
               B("Volumen −", "volume-down", K(vol_down)),
               B("Volumen +", "volume", K(vol_up)))]
    fila3 = []
    if subs:
        fila3.append(B("Subtítulos", "subtitle", K(subs)))
    if audio:
        fila3.append(B("Audio", "audio", K(audio)))
    if speed_down:
        fila3.append(B("Más lento", "speed", K(speed_down)))
    if speed_up:
        fila3.append(B("Más rápido", "speed", K(speed_up)))
    if playlist:
        fila3.append(B("Lista", "list", K(playlist)))
    if stop:
        fila3.append(B("Detener", "stop", K(stop)))
    if fila3:
        filas.append(R(*fila3))
    filas.extend(extra)
    filas.append(R(SL("Volumen del sistema", M("volup"))))
    return mando(id_, name, "Vídeo", "video", desc, filas)


def reproductor_musica(id_, name, desc, *, play="space", stop=None, prev="z",
                       next_="b", mute=None, vol_up=None, vol_down=None,
                       shuffle=None, repeat=None, search=None, extra=()):
    filas = [R(B("Anterior", "prev", K(prev)),
               B("Reproducir/Pausa", "play", K(play), span=2),
               B("Siguiente", "next", K(next_)))]
    fila2 = []
    if stop:
        fila2.append(B("Detener", "stop", K(stop)))
    if shuffle:
        fila2.append(B("Aleatorio", "shuffle", K(shuffle)))
    if repeat:
        fila2.append(B("Repetir", "repeat", K(repeat)))
    if search:
        fila2.append(B("Buscar", "search", K(search)))
    if mute:
        fila2.append(B("Silencio", "mute", K(mute)))
    if fila2:
        filas.append(R(*fila2))
    if vol_up and vol_down:
        filas.append(R(B("Volumen −", "volume-down", K(vol_down)),
                       B("Volumen +", "volume", K(vol_up))))
    filas.extend(extra)
    filas.append(R(SL("Volumen del sistema", M("volup"))))
    return mando(id_, name, "Música", "music", desc, filas)


def navegador(id_, name, desc):
    return mando(id_, name, "Navegadores", "browser", desc, [
        R(B("Atrás", "arrow-left", C("alt", "left")),
          B("Adelante", "arrow-right", C("alt", "right")),
          B("Recargar", "refresh", C("ctrl", "r")),
          B("Inicio", "home", C("alt", "home"))),
        R(B("Nueva pestaña", "plus", C("ctrl", "t")),
          B("Cerrar pestaña", "close", C("ctrl", "w")),
          B("Reabrir pestaña", "history", C("ctrl", "shift", "t")),
          B("Pestaña siguiente", "tab", C("ctrl", "tab"))),
        R(B("Barra de direcciones", "link", C("ctrl", "l"), span=2),
          B("Buscar en página", "search", C("ctrl", "f")),
          B("Favorito", "bookmark", C("ctrl", "d"))),
        R(B("Zoom −", "zoom-out", C("ctrl", "-")),
          B("Zoom 100 %", "search", C("ctrl", "0")),
          B("Zoom +", "zoom-in", C("ctrl", "+")),
          B("Pantalla completa", "expand", K("f11"))),
        R(B("Historial", "history", C("ctrl", "h")),
          B("Descargas", "download", C("ctrl", "j")),
          B("Nueva ventana", "window", C("ctrl", "n")),
          B("Ventana privada", "lock", C("ctrl", "shift", "n"))),
        R(B("Desplazar arriba", "arrow-up", K("pageup")),
          B("Desplazar abajo", "arrow-down", K("pagedown")),
          B("Principio", "arrow-up", K("home")),
          B("Final", "arrow-down", K("end"))),
    ])


def streaming(id_, name, desc, url, *, play="space", fs="f", mute="m",
              back="left", fwd="right", vol_up="up", vol_down="down",
              subs=None, next_ep=None, extra=()):
    filas = [
        R(B("Abrir en el navegador", "launch", U(url), span=2),
          B("Pantalla completa", "expand", K(fs))),
        fila_transporte(play, None, None, back, fwd),
        R(B("Volumen −", "volume-down", K(vol_down)),
          B("Silencio", "mute", K(mute)),
          B("Volumen +", "volume", K(vol_up))),
    ]
    fila = []
    if subs:
        fila.append(B("Subtítulos", "subtitle", K(subs)))
    if next_ep:
        fila.append(B("Episodio siguiente", "next", next_ep))
    fila.append(B("Salir de pantalla completa", "fullscreen-exit", K("esc")))
    filas.append(R(*fila))
    filas.extend(extra)
    return mando(id_, name, "Streaming", "tv", desc, filas)


# --- Catálogo ---
def construir():
    mandos = []

    # ===== Esenciales (20) =====
    E = "Esenciales"
    mandos += [
        mando("entrada-basica", "Entrada básica", E, "mouse",
              "Trackpad táctil con clic, clic derecho, scroll y zoom, más teclado.",
              pantalla="trackpad"),
        mando("teclado", "Teclado", E, "keyboard",
              "Escribe en la PC con el teclado del teléfono.",
              pantalla="teclado"),
        mando("teclado-extendido", "Teclado extendido", E, "keyboard",
              "F1–F12, modificadores, navegación y teclas especiales.",
              pantalla="teclado-extendido"),
        mando("numerico", "Teclado numérico", E, "number",
              "Bloque numérico completo para cuentas y datos.",
              pantalla="numerico"),
        mando("enviar-texto", "Enviar texto", E, "text",
              "Escribe o pega un texto y envíalo de una vez a la PC.",
              pantalla="enviar-texto"),
        mando("rueda-scroll", "Rueda de scroll", E, "scroll",
              "Rueda táctil para desplazar documentos y páginas.",
              pantalla="scroll"),
        mando("multimedia", "Multimedia", E, "play",
              "Reproducir, pausar y saltar de pista en cualquier reproductor.",
              [R(B("Anterior", "prev", M("prev")),
                 B("Reproducir/Pausa", "play", M("playpause"), span=2),
                 B("Siguiente", "next", M("next"))),
               R(B("Detener", "stop", M("stop")),
                 B("Silencio", "mute", M("mute"))),
               R(SL("Volumen", M("volup"))) ]),
        mando("volumen", "Volumen", E, "volume",
              "Volumen del sistema con deslizador y silencio.",
              [R(B("Volumen −", "volume-down", M("voldown")),
                 B("Silencio", "mute", M("mute")),
                 B("Volumen +", "volume", M("volup"))),
               R(SL("Volumen", M("volup"))) ]),
        mando("energia", "Energía", E, "power",
              "Bloquear, dormir, apagar o reiniciar la PC. Apagar, reiniciar y "
              "cerrar sesión piden confirmación.",
              [R(B("Bloquear", "lock", S("power.lock")),
                 B("Apagar monitor", "monitor", S("power.monitorOff"))),
               R(B("Dormir", "moon", S("power.sleep")),
                 B("Hibernar", "moon", S("power.hibernate"))),
               R(B("Cerrar sesión", "logout",
                   S("power.logoff", confirm=True))),
               R(B("Reiniciar", "restart",
                   S("power.restart", confirm=True)),
                 B("Apagar", "power",
                   S("power.shutdown", confirm=True))) ]),
        mando("pantalla", "Pantalla", E, "monitor",
              "Mira la pantalla de la PC en vivo y toca para hacer clic.",
              pantalla="pantalla"),
        mando("archivos", "Archivos", E, "folder",
              "Explora las carpetas permitidas: abrir, descargar y subir.",
              pantalla="archivos"),
        mando("administrador-tareas", "Administrador de tareas", E, "task",
              "Procesos en marcha: ver, enfocar y terminar.",
              [R(B("Abrir administrador", "task", C("ctrl", "shift", "esc"),
                   span=2),
                 B("Actualizar lista", "refresh", S("process.list"))),
               fila_navegacion(),
               R(B("Terminar tarea", "close", K("delete")),
                 B("Menú Archivo", "open", C("alt", "f")),
                 B("Cerrar", "close", C("alt", "f4"))) ]),
        mando("comando", "Comando", E, "terminal",
              "Ejecuta un comando en la PC (solo si lo activas en ajustes).",
              pantalla="comando"),
        mando("rendimiento", "Rendimiento", E, "chart",
              "CPU, memoria, discos y red de la PC en tiempo real.",
              pantalla="rendimiento"),
        mando("ventanas", "Ventanas", E, "window",
              "Cambia entre ventanas y acomódalas en la pantalla.",
              [R(B("Cambiar ventana", "window", C("alt", "tab"), span=2),
                 B("Vista de tareas", "grid", C("win", "tab"))),
               R(B("Acoplar izquierda", "arrow-left", C("win", "left")),
                 B("Acoplar derecha", "arrow-right", C("win", "right"))),
               R(B("Maximizar", "expand", C("win", "up")),
                 B("Minimizar", "arrow-down", C("win", "down")),
                 B("Mostrar escritorio", "home", C("win", "d"))),
               R(B("Cerrar ventana", "close", C("alt", "f4")),
                 B("Nuevo escritorio", "plus", C("win", "ctrl", "d")),
                 B("Escritorio siguiente", "arrow-right",
                   C("win", "ctrl", "right"))) ]),
        mando("lanzador", "Lanzador", E, "launch",
              "Abre programas y carpetas frecuentes de un toque.",
              [R(B("Explorador", "folder", C("win", "e")),
                 B("Buscar", "search", C("win", "s")),
                 B("Configuración", "settings", C("win", "i"))),
               R(B("Navegador", "browser", L("https://www.google.com")),
                 B("Bloc de notas", "text", L("notepad.exe")),
                 B("Calculadora", "number", L("calc.exe"))),
               R(B("Terminal", "terminal", L("wt.exe")),
                 B("Paint", "image", L("mspaint.exe")),
                 B("Panel de control", "settings", L("control.exe"))) ],
              pantalla="lanzador"),
        mando("monitor", "Monitor", E, "monitor",
              "Apaga la pantalla o cambia el modo de proyección.",
              [R(B("Apagar monitor", "monitor", S("power.monitorOff"),
                   span=2)),
               R(B("Proyección", "cast", C("win", "p"), span=2)),
               R(B("Opción anterior", "arrow-up", K("up")),
                 B("Opción siguiente", "arrow-down", K("down")),
                 B("Confirmar", "check", K("enter"))) ]),
        mando("lupa", "Lupa", E, "magnifier",
              "Lupa de Windows: acercar, alejar y cerrar.",
              [R(B("Activar / acercar", "zoom-in", C("win", "+"), span=2),
                 B("Alejar", "zoom-out", C("win", "-"))),
               R(B("Cerrar lupa", "close", C("win", "esc")),
                 B("Invertir colores", "contrast", C("ctrl", "alt", "i"))) ]),
        mando("bandeja-cd-dvd", "Bandeja CD/DVD", E, "disc",
              "Abre y cierra la bandeja del lector óptico.",
              [R(B("Abrir bandeja", "disc", S("tray.cd", open=True), span=2)),
               R(B("Cerrar bandeja", "disc", S("tray.cd", open=False),
                   span=2)) ]),
        mando("portapapeles", "Portapapeles", E, "clipboard",
              "Lee y escribe el portapapeles de la PC; copiar y pegar.",
              [R(B("Copiar", "copy", C("ctrl", "c")),
                 B("Pegar", "paste", C("ctrl", "v")),
                 B("Cortar", "cut", C("ctrl", "x"))),
               R(B("Ver portapapeles", "clipboard", S("clipboard.get"),
                   span=2),
                 B("Historial", "history", C("win", "v"))) ],
              pantalla="portapapeles"),
    ]

    # ===== Vídeo =====
    mandos.append(reproductor_video(
        "vlc", "Mando para VLC", "Reproducir, buscar, volumen y pantalla "
        "completa en VLC.", subs="v", audio="b", speed_up="+", speed_down="-",
        stop="s", playlist="l", prev="p", next_="n",
        extra=[R(B("Captura de imagen", "camera", C("shift", "s")),
                 B("Aspecto", "aspect", K("a")),
                 B("Recortar", "crop", K("c")),
                 B("Info", "info", C("ctrl", "i")))]))
    mandos.append(mando("vlc-avanzado", "Mando para VLC Avanzado", "Vídeo",
        "video", "VLC a fondo: saltos, velocidad, subtítulos, audio y vídeo.",
        [fila_transporte("space", "p", "n"),
         R(B("Pantalla completa", "expand", K("f"), span=2),
           B("Siempre visible", "window", K("t")),
           B("Interfaz mínima", "grid", C("ctrl", "h"))),
         R(B("Salto corto atrás", "back", C("shift", "left")),
           B("Salto corto adelante", "forward", C("shift", "right")),
           B("Salto largo atrás", "back", C("ctrl", "left")),
           B("Salto largo adelante", "forward", C("ctrl", "right"))),
         R(B("Más lento", "speed", K("-")),
           B("Velocidad normal", "speed", K("=")),
           B("Más rápido", "speed", K("+")),
           B("Fotograma a fotograma", "chapter", K("e"))),
         R(B("Subtítulos", "subtitle", K("v")),
           B("Retrasar subtítulos", "clock", K("h")),
           B("Adelantar subtítulos", "clock", K("g")),
           B("Pista de audio", "audio", K("b"))),
         R(B("Volumen −", "volume-down", C("ctrl", "down")),
           B("Silencio", "mute", K("m")),
           B("Volumen +", "volume", C("ctrl", "up"))),
         R(B("Lista", "list", K("l")),
           B("Aleatorio", "shuffle", K("r")),
           B("Repetir", "repeat", K("r")),
           B("Captura", "camera", C("shift", "s"))),
         R(B("Abrir archivo", "open", C("ctrl", "o")),
           B("Preferencias", "settings", C("ctrl", "p")),
           B("Detener", "stop", K("s")),
           B("Salir", "close", C("ctrl", "q"))),
         R(SL("Volumen del sistema", M("volup")))]))
    mandos.append(reproductor_video(
        "mpc-hc", "Mando para MPC-HC", "Control completo de MPC-HC.",
        fs=C("alt", "enter"), back="left", fwd="right", prev="pageup", next_="pagedown",
        subs="s", audio="a", stop=".",
        extra=[R(B("Ir a…", "clock", C("ctrl", "g")),
                 B("Captura", "camera", C("alt", "i")),
                 B("Aspecto", "aspect", K("a")))]))
    # MPC-HC usa Ctrl+arriba/abajo para velocidad; se corrige la fila genérica
    mandos[-1]["layout"][2] = R(
        B("Subtítulos", "subtitle", K("s")),
        B("Audio", "audio", K("a")),
        B("Más lento", "speed", C("ctrl", "down")),
        B("Más rápido", "speed", C("ctrl", "up")),
        B("Detener", "stop", K(".")))
    mandos.append(reproductor_video(
        "mpc-be", "Mando para MPC-BE", "Control completo de MPC-BE.", fs=C("alt", "enter"),
        prev="pageup", next_="pagedown", subs="s", audio="a", stop=".",
        extra=[R(B("Más lento", "speed", C("ctrl", "down")),
                 B("Más rápido", "speed", C("ctrl", "up")),
                 B("Captura", "camera", C("alt", "i")),
                 B("Lista", "list", C("ctrl", "7")))]))
    mandos.append(reproductor_video(
        "potplayer", "Mando para PotPlayer", "PotPlayer: saltos, velocidad, "
        "subtítulos y captura.", fs="enter", prev="pageup", next_="pagedown", subs="v",
        audio="a", speed_up="c", speed_down="x", stop="f4",
        extra=[R(B("Captura", "camera", C("ctrl", "e")),
                 B("Aspecto", "aspect", C("ctrl", "f5")),
                 B("Lista", "list", K("f6")))]))
    mandos[-1]["layout"][-2] = R(B("Captura", "camera", C("ctrl", "e")),
                                 B("Lista", "list", K("f6")),
                                 B("Detener", "stop", C("ctrl", "f4")))
    mandos.append(reproductor_video(
        "bsplayer", "Mando para BSPlayer", "BSPlayer con subtítulos y "
        "velocidad.", fs="f", subs="s", speed_up="+", speed_down="-",
        prev="pageup", next_="pagedown",
        extra=[R(B("Captura", "camera", K("p")),
                 B("Aspecto", "aspect", K("a")))]))
    mandos.append(reproductor_video(
        "gom", "Mando para GOM Player", "GOM Player: reproducción y saltos.",
        fs=C("ctrl", "enter"), back="left", fwd="right", prev="pageup", next_="pagedown",
        subs="s", speed_up="c", speed_down="x",
        extra=[R(B("Captura", "camera", C("ctrl", "e")),
                 B("Lista", "list", K("f8")))]))
    mandos.append(reproductor_video(
        "kmplayer", "Mando para KMPlayer", "KMPlayer con subtítulos, audio "
        "y velocidad.", fs="enter", prev="pageup", next_="pagedown",
        subs="x", audio="a", speed_up="+", speed_down="-",
        extra=[R(B("Captura", "camera", C("ctrl", "a")),
                 B("Lista", "list", K("f6")))]))

    # ===== Música =====
    mandos.append(reproductor_musica(
        "foobar2000", "Mando para foobar2000", "foobar2000: pistas y volumen "
        "del sistema.", play="space", stop=None, prev="z", next_="x",
        extra=[R(B("Buscar", "search", C("ctrl", "f")),
                 B("Silencio", "mute", M("mute")))]))
    mandos[-1]["layout"][0] = R(B("Anterior", "prev", M("prev")),
                                B("Reproducir/Pausa", "play", M("playpause"),
                                  span=2),
                                B("Siguiente", "next", M("next")))
    mandos.append(reproductor_musica(
        "winamp", "Mando para Winamp", "Winamp clásico: transporte, "
        "aleatorio y repetición.", play="x", stop="v", prev="z", next_="b",
        shuffle="s", repeat="r", search="j", vol_up="up", vol_down="down"))
    mandos.append(reproductor_musica(
        "musicbee", "Mando para MusicBee", "MusicBee: transporte y búsqueda.",
        play="space", prev="left", next_="right", shuffle="s", search="f", extra=[
            R(B("Buscar de verdad", "search", C("ctrl", "f")),
              B("Silencio", "mute", M("mute")))]))
    mandos[-1]["layout"][0] = R(B("Anterior", "prev", M("prev")),
                                B("Reproducir/Pausa", "play", M("playpause"),
                                  span=2),
                                B("Siguiente", "next", M("next")))
    mandos[-1]["layout"][1] = R(B("Aleatorio", "shuffle", M("playpause")),
                                B("Buscar", "search", C("ctrl", "f")),
                                B("Silencio", "mute", M("mute")))
    mandos.append(reproductor_musica(
        "itunes", "Mando para iTunes", "iTunes / Apple Music en Windows.",
        play="space", prev="left", next_="right",
        shuffle="s", repeat="r", search="f", vol_up="up", vol_down="down",
        extra=[R(B("Buscar", "search", C("ctrl", "f")),
                 B("Mini reproductor", "window", C("ctrl", "shift", "m")))]))
    mandos[-1]["layout"][0] = R(
        B("Anterior", "prev", C("ctrl", "left")),
        B("Reproducir/Pausa", "play", K("space"), span=2),
        B("Siguiente", "next", C("ctrl", "right")))
    mandos[-1]["layout"][1] = R(
        B("Aleatorio", "shuffle", C("ctrl", "s")),
        B("Repetir", "repeat", C("ctrl", "r")),
        B("Buscar", "search", C("ctrl", "f")))
    mandos.append(mando("spotify", "Mando para Spotify", "Música", "music",
        "Spotify: reproducir, buscar, me gusta y volumen.",
        [R(B("Anterior", "prev", C("ctrl", "left")),
           B("Reproducir/Pausa", "play", K("space"), span=2),
           B("Siguiente", "next", C("ctrl", "right"))),
         R(B("Aleatorio", "shuffle", C("ctrl", "s")),
           B("Repetir", "repeat", C("ctrl", "r")),
           B("Me gusta", "heart", C("alt", "shift", "b"))),
         R(B("Buscar", "search", C("ctrl", "k"), span=2),
           B("Inicio", "home", C("alt", "shift", "h"))),
         R(B("Volumen −", "volume-down", C("ctrl", "down")),
           B("Volumen +", "volume", C("ctrl", "up")),
           B("Silencio", "mute", M("mute"))),
         R(B("Atrás 15 s", "back", C("shift", "left")),
           B("Adelante 15 s", "forward", C("shift", "right"))),
         R(SL("Volumen del sistema", M("volup")))]))

    # ===== Centro multimedia =====
    mandos.append(mando("kodi", "Mando para Kodi", "Centro multimedia", "tv",
        "Kodi con cruceta, reproducción y menús.",
        [fila_navegacion(),
         R(B("Atrás", "back", K("backspace")),
           B("Menú contextual", "dots", K("c")),
           B("Inicio", "home", K("esc")),
           B("Info", "info", K("i"))),
         fila_transporte("space", None, None, "left", "right"),
         R(B("Pantalla completa", "expand", K("tab")),
           B("Subtítulos", "subtitle", K("l")),
           B("Audio", "audio", K("a")),
           B("Detener", "stop", K("x"))),
         R(B("Volumen −", "volume-down", K("-")),
           B("Silencio", "mute", K("f8")),
           B("Volumen +", "volume", K("+"))),
         R(B("Buscar", "search", C("ctrl", "f")),
           B("Favoritos", "star", K("q")),
           B("Reproducir ahora", "list", K("n")))]))
    mandos.append(mando("plex", "Mando para Plex", "Centro multimedia", "film",
        "Plex en el navegador o la app: reproducción y navegación.",
        [fila_navegacion(),
         fila_transporte("space", None, None, "left", "right"),
         R(B("Pantalla completa", "expand", K("f")),
           B("Subtítulos", "subtitle", K("s")),
           B("Silencio", "mute", K("m")),
           B("Detener", "stop", K("esc"))),
         R(B("Volumen −", "volume-down", K("down")),
           B("Volumen +", "volume", K("up")),
           B("Buscar", "search", K("/")))]))

    # ===== Presentaciones =====
    mandos.append(mando("powerpoint-basico", "PowerPoint básico",
        "Presentaciones", "presentation",
        "Pasa diapositivas y presenta sin tocar la PC.",
        [R(B("Anterior", "prev", K("pageup")),
           B("Siguiente", "next", K("pagedown"), span=2)),
         R(B("Empezar", "play", K("f5"), span=2),
           B("Desde esta", "slide", C("shift", "f5"))),
         R(B("Pantalla en negro", "monitor", K("b")),
           B("Pantalla en blanco", "sun", K("w")),
           B("Salir", "close", K("esc")))]))
    mandos.append(mando("powerpoint-avanzado", "PowerPoint avanzado",
        "Presentaciones", "presentation",
        "Presentador completo: puntero, tinta, zoom y diapositivas.",
        [R(B("Anterior", "prev", K("pageup")),
           B("Siguiente", "next", K("pagedown"), span=2)),
         R(B("Empezar", "play", K("f5")),
           B("Desde esta", "slide", C("shift", "f5")),
           B("Salir", "close", K("esc"))),
         R(B("Primera", "home", K("home")),
           B("Última", "chapter", K("end")),
           B("Ir a diapositiva…", "number", C("ctrl", "g"))),
         R(B("Puntero láser", "magnifier", C("ctrl", "l")),
           B("Pluma", "text", C("ctrl", "p")),
           B("Borrar tinta", "trash", K("e"))),
         R(B("Ver todas", "grid", C("ctrl", "s")),
           B("Vista presentador", "monitor", C("alt", "f5")),
           B("Pausa", "pause", K("s"))),
         R(B("Pantalla en negro", "monitor", K("b")),
           B("Pantalla en blanco", "sun", K("w")),
           B("Ocultar puntero", "mouse", C("ctrl", "h")))]))
    mandos.append(mando("presentaciones-google", "Presentaciones de Google",
        "Presentaciones", "presentation",
        "Google Slides en el navegador: presentar y navegar.",
        [R(B("Anterior", "prev", K("pageup")),
           B("Siguiente", "next", K("pagedown"), span=2)),
         R(B("Presentar", "play", C("ctrl", "shift", "enter"), span=2),
           B("Salir", "close", K("esc"))),
         R(B("Pantalla completa", "expand", K("f11")),
           B("Puntero láser", "magnifier", K("l")),
           B("Subtítulos", "subtitle", K("c"))),
         R(B("Primera", "home", K("home")),
           B("Última", "chapter", K("end")),
           B("Preguntas", "chat", K("a")))]))

    # ===== Navegadores =====
    mandos.append(navegador("chrome", "Mando para Chrome",
                            "Pestañas, zoom, búsqueda e historial en Chrome."))
    mandos.append(navegador("edge", "Mando para Edge",
                            "Pestañas, zoom, búsqueda e historial en Edge."))
    mandos.append(navegador("firefox", "Mando para Firefox",
                            "Pestañas, zoom, búsqueda e historial en Firefox."))
    mandos.append(navegador("opera", "Mando para Opera",
                            "Pestañas, zoom, búsqueda e historial en Opera."))

    # ===== Streaming =====
    mandos.append(streaming(
        "youtube", "Mando para YouTube", "YouTube web: reproducir, buscar, "
        "velocidad, subtítulos y modo cine.", "https://www.youtube.com",
        subs="c", extra=[
            R(B("Modo cine", "film", K("t")),
              B("Mini reproductor", "pip", K("i")),
              B("Vídeo anterior", "prev", C("shift", "p"))),
            R(B("Más lento", "speed", C("shift", ",")),
              B("Más rápido", "speed", C("shift", ".")),
              B("Buscar", "search", K("/"))),
            R(B("10 s atrás", "back", K("j")),
              B("10 s adelante", "forward", K("l")),
              B("Siguiente vídeo", "next", C("shift", "n")))]))
    mandos[-1]["layout"][1] = R(B("10 s atrás", "back", K("j")),
                                B("Reproducir/Pausa", "play", K("k"), span=2),
                                B("10 s adelante", "forward", K("l")))
    mandos.append(streaming(
        "netflix", "Mando para Netflix", "Netflix web: reproducir, buscar, "
        "subtítulos y episodio siguiente.", "https://www.netflix.com", extra=[
            R(B("10 s atrás", "back", K("j")),
              B("10 s adelante", "forward", K("l")),
              B("Saltar intro", "next", K("s")))]))
    mandos.append(streaming(
        "twitch", "Mando para Twitch", "Twitch web: directo, chat y "
        "pantalla completa.", "https://www.twitch.tv", extra=[
            R(B("Modo teatro", "film", C("alt", "t")),
              B("Silencio", "mute", K("m")),
              B("Buscar", "search", K("/")))]))
    mandos.append(streaming(
        "disney-plus", "Mando para Disney+", "Disney+ web: reproducir y "
        "buscar.", "https://www.disneyplus.com"))
    mandos.append(streaming(
        "prime-video", "Mando para Prime Video", "Prime Video web: "
        "reproducir, buscar y subtítulos.", "https://www.primevideo.com"))
    mandos.append(streaming(
        "crunchyroll", "Mando para Crunchyroll", "Crunchyroll web: "
        "reproducir y pantalla completa.", "https://www.crunchyroll.com"))

    # ===== Comunicación / creación / juegos / fotos =====
    mandos.append(mando("zoom", "Mando para Zoom", "Comunicación", "video-cam",
        "Zoom: micrófono, cámara, compartir y mano levantada.",
        [R(B("Silenciar / activar micro", "mic", C("alt", "a"), span=2),
           B("Cámara", "video-cam", C("alt", "v"))),
         R(B("Compartir pantalla", "share", C("alt", "s")),
           B("Chat", "chat", C("alt", "h")),
           B("Participantes", "user", C("alt", "u"))),
         R(B("Levantar la mano", "hand", C("alt", "y")),
           B("Pantalla completa", "expand", C("alt", "f")),
           B("Grabar", "camera", C("alt", "r"))),
         R(B("Salir", "close", C("alt", "q")))]))
    numpad = []
    for fila in (("7", "8", "9"), ("4", "5", "6"), ("1", "2", "3")):
        numpad.append(R(*[B(f"Vista {n}", "cube", K(f"numpad{n}")) for n in fila]))
    numpad += [
        R(B("Vista cámara", "camera", K("numpad0")),
          B("Vista frontal", "cube", K("numpad1")),
          B("Vista lateral", "cube", K("numpad3"))),
        R(B("Vista superior", "cube", K("numpad7")),
          B("Perspectiva", "cube", K("numpad5")),
          B("Centrar selección", "search", K("decimal"))),
    ]
    mandos.append(mando("blender-numpad", "Blender numpad", "Creación", "cube",
        "Vistas numéricas de Blender para quien no tiene bloque numérico.",
        numpad))
    mandos.append(mando("blender-avanzado", "Blender avanzado", "Creación",
        "cube", "Blender: modos, transformaciones y render.",
        [R(B("Mover", "mouse", K("g")),
           B("Rotar", "rotate", K("r")),
           B("Escalar", "expand", K("s")),
           B("Confirmar", "check", K("enter"))),
         R(B("Modo edición", "grid", K("tab")),
           B("Añadir objeto", "plus", C("shift", "a")),
           B("Duplicar", "copy", C("shift", "d")),
           B("Borrar", "trash", K("x"))),
         R(B("Deshacer", "back", C("ctrl", "z")),
           B("Rehacer", "forward", C("ctrl", "shift", "z")),
           B("Guardar", "save", C("ctrl", "s")),
           B("Buscar función", "search", K("f3"))),
         R(B("Renderizar", "camera", K("f12")),
           B("Animación", "film", C("ctrl", "f12")),
           B("Reproducir animación", "play", K("space"))),
         R(B("Vista cámara", "camera", K("numpad0")),
           B("Perspectiva", "cube", K("numpad5")),
           B("Centrar", "search", K("decimal")),
           B("Ocultar", "monitor", K("h")))]))
    mandos.append(mando("minecraft", "Mando para Minecraft", "Juegos", "game",
        "Minecraft: inventario, chat, perspectiva y pausa.",
        [R(B("Inventario", "grid", K("e")),
           B("Chat", "chat", K("t")),
           B("Comando", "terminal", K("/")),
           B("Pausa", "pause", K("esc"))),
         R(B("Perspectiva", "camera", K("f5")),
           B("Captura", "camera", K("f2")),
           B("Pantalla completa", "expand", K("f11")),
           B("Soltar objeto", "download", K("q"))),
         R(B("Avanzar", "arrow-up", K("w")),
           B("Izquierda", "arrow-left", K("a")),
           B("Retroceder", "arrow-down", K("s")),
           B("Derecha", "arrow-right", K("d"))),
         R(B("Saltar", "arrow-up", K("space")),
           B("Agacharse", "arrow-down", K("shift")),
           B("Correr", "forward", K("ctrl")),
           B("Lista de jugadores", "user", K("tab")))]))
    mandos.append(mando("fotos-windows", "Fotos de Windows", "Fotos", "image",
        "Fotos de Windows: pasar, zoom, girar y presentación.",
        [R(B("Anterior", "prev", K("left")),
           B("Siguiente", "next", K("right"), span=2)),
         R(B("Zoom +", "zoom-in", C("ctrl", "+")),
           B("Zoom −", "zoom-out", C("ctrl", "-")),
           B("Zoom 100 %", "search", C("ctrl", "0"))),
         R(B("Girar", "rotate", C("ctrl", "r")),
           B("Presentación", "play", K("f5")),
           B("Pantalla completa", "expand", C("alt", "enter"))),
         R(B("Borrar", "trash", K("delete")),
           B("Guardar copia", "save", C("ctrl", "s")),
           B("Imprimir", "print", C("ctrl", "p")))]))
    mandos.append(reproductor_video(
        "reproductor-windows", "Reproductor de Windows",
        "Reproductor multimedia de Windows (Media Player).",
        fs="f11", mute="m", prev="p", next_="n",
        extra=[R(B("Buscar", "search", C("ctrl", "f")),
                 B("Mini reproductor", "pip", C("ctrl", "m")))]))
    mandos[-1]["category"] = "Vídeo"
    mandos.append(streaming(
        "stremio", "Mando para Stremio", "Stremio: reproducir, buscar y "
        "pantalla completa.", "https://web.stremio.com", subs="s", extra=[
            R(B("Buscar", "search", C("ctrl", "k")),
              B("Biblioteca", "list", C("ctrl", "l")))]))
    mandos[-1]["category"] = "Centro multimedia"

    return mandos


# --- Validación ---
def validar(mandos):
    errores = []
    ids = [m["id"] for m in mandos]
    for id_, n in Counter(ids).items():
        if n > 1:
            errores.append(f"id duplicado: {id_}")
    for m in mandos:
        donde = m.get("id", "?")
        if not re.fullmatch(r"[a-z0-9-]+", m.get("id", "")):
            errores.append(f"{donde}: id no válido")
        for campo in ("name", "category", "description"):
            if not str(m.get(campo, "")).strip():
                errores.append(f"{donde}: falta {campo}")
        if m.get("icon") not in ICONOS:
            errores.append(f"{donde}: icono de mando fuera del set: {m.get('icon')}")
        if not m.get("layout") and not m.get("pantalla"):
            errores.append(f"{donde}: sin layout ni pantalla nativa")
        for fila in m.get("layout", []):
            botones = fila.get("row")
            if not botones:
                errores.append(f"{donde}: fila vacía")
                continue
            for b in botones:
                if not str(b.get("label", "")).strip():
                    errores.append(f"{donde}: botón sin etiqueta")
                if "slider" in b:
                    s = b["slider"]
                    if not (isinstance(s.get("min"), (int, float)) and
                            isinstance(s.get("max"), (int, float)) and
                            s["min"] < s["max"]):
                        errores.append(f"{donde}/{b['label']}: slider min/max")
                    validar_accion(s.get("action"), donde, b["label"], errores)
                else:
                    if b.get("icon") not in ICONOS:
                        errores.append(
                            f"{donde}/{b.get('label')}: icono fuera del set: "
                            f"{b.get('icon')}")
                    if b.get("span", 1) not in (1, 2, 3, 4):
                        errores.append(f"{donde}/{b['label']}: span no válido")
                    validar_accion(b.get("action"), donde, b["label"], errores)
    return errores


def validar_accion(a, donde, etiqueta, errores):
    if not isinstance(a, dict):
        errores.append(f"{donde}/{etiqueta}: acción ausente")
        return
    tipo = a.get("type")
    if tipo == "key":
        if not tecla_valida(a.get("key")):
            errores.append(f"{donde}/{etiqueta}: tecla no válida {a.get('key')!r}")
    elif tipo == "combo":
        keys = a.get("keys")
        if not keys or not all(tecla_valida(k) for k in keys):
            errores.append(f"{donde}/{etiqueta}: combo no válido {keys!r}")
    elif tipo == "text":
        if not str(a.get("text", "")):
            errores.append(f"{donde}/{etiqueta}: texto vacío")
    elif tipo == "media":
        if a.get("key") not in ("playpause", "next", "prev", "stop",
                                 "volup", "voldown", "mute"):
            errores.append(f"{donde}/{etiqueta}: media no válida {a.get('key')!r}")
    elif tipo in ("launch", "url"):
        if not str(a.get("target", "")).strip():
            errores.append(f"{donde}/{etiqueta}: destino vacío")
        if tipo == "url" and not str(a["target"]).startswith(("http://", "https://")):
            errores.append(f"{donde}/{etiqueta}: url sin http(s)")
    elif tipo == "server":
        if a.get("action") not in ACCIONES_SERVIDOR:
            errores.append(
                f"{donde}/{etiqueta}: acción de servidor fuera del protocolo: "
                f"{a.get('action')!r}")
        if a.get("action") in ("power.shutdown", "power.restart",
                               "power.logoff"):
            if not (a.get("params") or {}).get("confirm"):
                errores.append(
                    f"{donde}/{etiqueta}: {a['action']} sin confirm=true")
    else:
        errores.append(f"{donde}/{etiqueta}: tipo de acción no válido {tipo!r}")


def main():
    mandos = construir()
    errores = validar(mandos)
    if errores:
        print("VALIDACIÓN FALLIDA:", file=sys.stderr)
        for e in errores:
            print(" -", e, file=sys.stderr)
        return 1
    salida = Path(__file__).with_name("catalogo.json")
    datos = {"version": "1.0.0", "remotes": mandos}
    salida.write_text(json.dumps(datos, ensure_ascii=False, indent=1) + "\n",
                      encoding="utf-8")
    por_categoria = Counter(m["category"] for m in mandos)
    botones = sum(len(f["row"]) for m in mandos for f in m["layout"])
    print(f"OK: {len(mandos)} mandos, {botones} botones/deslizadores, "
          f"{salida} ({salida.stat().st_size} bytes)")
    for categoria in sorted(por_categoria):
        print(f"  {categoria}: {por_categoria[categoria]}")
    nativas = [m["id"] for m in mandos if m.get("pantalla")]
    print(f"  Pantallas nativas ({len(nativas)}): {', '.join(nativas)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

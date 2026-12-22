package com.ericksproductions.nexaremote;

import android.content.Context;
import android.widget.Toast;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Ejecuta acciones declarativas de un mando y acciones rápidas
 * (widget, tile, notificación, overlay, voz, NFC, URI, Tasker).
 * Tipos declarativos: key, combo, text, media, launch, server, url.
 */
public final class Acciones {
    private Acciones() {}

    /** Acciones rápidas elegibles en widget/tile: clave -> etiqueta visible. */
    public static final String[][] RAPIDAS = {
            {"playpause", "Reproducir / Pausa"},
            {"next", "Siguiente"},
            {"prev", "Anterior"},
            {"stop", "Detener"},
            {"volup", "Subir volumen"},
            {"voldown", "Bajar volumen"},
            {"mute", "Silencio"},
            {"lock", "Bloquear la PC"},
            {"sleep", "Dormir la PC"},
            {"monitorOff", "Apagar monitor"},
            {"wol", "Despertar la PC (WoL)"},
            {"abrir:entrada-basica", "Abrir trackpad"},
            {"abrir:multimedia", "Abrir multimedia"},
            {"abrir:pantalla", "Abrir pantalla en vivo"},
    };

    public static String etiquetaRapida(String clave) {
        for (String[] par : RAPIDAS) if (par[0].equals(clave)) return par[1];
        if (clave != null && clave.startsWith("abrir:")) return "Abrir " + clave.substring(6);
        return clave == null ? "" : clave;
    }

    public static String iconoRapida(String clave) {
        if (clave == null) return "dot";
        if (clave.startsWith("abrir:")) return "grid";
        switch (clave) {
            case "playpause": return "play";
            case "next": return "next";
            case "prev": return "prev";
            case "stop": return "stop";
            case "volup": return "volup";
            case "voldown": return "voldown";
            case "mute": return "mute";
            case "lock": return "lock";
            case "sleep": return "sleep";
            case "monitorOff": return "monitor";
            case "wol": return "bolt";
            default: return "dot";
        }
    }

    private static Cliente.Resultado aviso(final Context ctx, final String okTexto) {
        return new Cliente.Resultado() {
            public void ok(Map<String, Object> datos) {
                if (okTexto != null) Toast.makeText(ctx, okTexto, Toast.LENGTH_SHORT).show();
            }
            public void error(String mensaje) {
                Toast.makeText(ctx, mensaje, Toast.LENGTH_LONG).show();
            }
        };
    }

    /** Acción rápida por clave. Devuelve true si era una clave conocida. */
    public static boolean rapida(Context ctx, String clave) {
        if (clave == null) return false;
        Cliente cliente = Cliente.get(ctx);
        Tema.vibrar(ctx);
        switch (clave) {
            case "playpause": case "next": case "prev": case "stop":
            case "volup": case "voldown": case "mute":
                cliente.accion("keyboard.key", Json.mapa("key", clave), aviso(ctx, null));
                return true;
            case "lock":
                cliente.accion("power.lock", null, aviso(ctx, "PC bloqueada"));
                return true;
            case "sleep":
                cliente.accion("power.sleep", null, aviso(ctx, "La PC se va a dormir"));
                return true;
            case "monitorOff":
                cliente.accion("power.monitorOff", null, aviso(ctx, "Monitor apagado"));
                return true;
            case "wol":
                despertar(ctx, cliente.prefs().mac(), aviso(ctx, "Paquete de despertar enviado"));
                return true;
            default:
                if (clave.startsWith("abrir:")) {
                    android.content.Intent i = new android.content.Intent(ctx, MainActivity.class);
                    i.setAction(MainActivity.ACCION_ABRIR_MANDO);
                    i.putExtra("mando", clave.substring(6));
                    i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                            | android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP);
                    ctx.startActivity(i);
                    return true;
                }
                return false;
        }
    }

    /** Acción declarativa de un botón/slider del catálogo. */
    public static void declarativa(Context ctx, Map<String, Object> accion) {
        declarativa(ctx, accion, null);
    }

    public static void declarativa(final Context ctx, Map<String, Object> accion,
                                   final Cliente.Resultado resultado) {
        if (accion == null) return;
        Cliente cliente = Cliente.get(ctx);
        Tema.vibrar(ctx);
        String tipo = Json.texto(accion, "type", "");
        Cliente.Resultado r = resultado != null ? resultado : aviso(ctx, null);
        switch (tipo) {
            case "key":
                cliente.accion("keyboard.key",
                        Json.mapa("key", Json.texto(accion, "key", "")), r);
                break;
            case "media":
                cliente.accion("keyboard.key",
                        Json.mapa("key", Json.texto(accion, "key", "")), r);
                break;
            case "combo": {
                Object keys = accion.get("keys");
                Map<String, Object> params = Json.mapa();
                if (keys instanceof List) params.put("keys", keys);
                else params.put("keys", Json.texto(accion, "keys", ""));
                cliente.accion("keyboard.combo", params, r);
                break;
            }
            case "text":
                cliente.accion("keyboard.text",
                        Json.mapa("text", Json.texto(accion, "text", "")), r);
                break;
            case "launch":
            case "url":
                cliente.accion("launch",
                        Json.mapa("target", Json.texto(accion, "target", "")), r);
                break;
            case "server": {
                Map<String, Object> params = Json.sub(accion, "params");
                cliente.accion(Json.texto(accion, "action", ""), params, r);
                break;
            }
            case "wol":
                despertar(ctx, Json.texto(accion, "mac", cliente.prefs().mac()),
                        aviso(ctx, "Paquete de despertar enviado"));
                break;
            default:
                Toast.makeText(ctx, "Acción no reconocida: " + tipo, Toast.LENGTH_SHORT).show();
                break;
        }
    }

    /** Wake on LAN: paquete mágico UDP (broadcast, puertos 9 y 7). */
    public static void despertar(final Context ctx, final String mac,
                                 final Cliente.Resultado resultado) {
        final byte[] macBytes = parseMac(mac);
        if (macBytes == null) {
            if (resultado != null) resultado.error(
                    "Falta la MAC de la PC. Empareja la PC o escribe su MAC en Extras.");
            return;
        }
        new Thread(new Runnable() {
            public void run() {
                DatagramSocket socket = null;
                try {
                    byte[] paquete = new byte[102];
                    for (int i = 0; i < 6; i++) paquete[i] = (byte) 0xff;
                    for (int i = 0; i < 16; i++)
                        System.arraycopy(macBytes, 0, paquete, 6 + i * 6, 6);
                    socket = new DatagramSocket();
                    socket.setBroadcast(true);
                    InetAddress difusion = InetAddress.getByName("255.255.255.255");
                    for (int puerto : new int[]{9, 7}) {
                        for (int vez = 0; vez < 3; vez++) {
                            socket.send(new DatagramPacket(paquete, paquete.length, difusion, puerto));
                        }
                    }
                    final Cliente.Resultado r = resultado;
                    if (r != null) new android.os.Handler(android.os.Looper.getMainLooper())
                            .post(new Runnable() {
                                public void run() { r.ok(Json.mapa()); }
                            });
                } catch (final Exception e) {
                    final Cliente.Resultado r = resultado;
                    if (r != null) new android.os.Handler(android.os.Looper.getMainLooper())
                            .post(new Runnable() {
                                public void run() {
                                    r.error("No se pudo enviar el paquete: " + e.getMessage());
                                }
                            });
                } finally {
                    if (socket != null) socket.close();
                }
            }
        }, "nexa-wol").start();
    }

    public static byte[] parseMac(String mac) {
        if (mac == null) return null;
        String limpio = mac.replaceAll("[^0-9A-Fa-f]", "");
        if (limpio.length() != 12) return null;
        byte[] b = new byte[6];
        try {
            for (int i = 0; i < 6; i++)
                b[i] = (byte) Integer.parseInt(limpio.substring(i * 2, i * 2 + 2), 16);
        } catch (NumberFormatException e) {
            return null;
        }
        return b;
    }

    public static List<String> clavesRapidas() {
        List<String> claves = new ArrayList<String>();
        for (String[] par : RAPIDAS) claves.add(par[0]);
        return claves;
    }
}

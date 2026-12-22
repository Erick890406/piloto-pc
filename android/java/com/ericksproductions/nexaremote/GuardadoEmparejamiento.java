package com.ericksproductions.nexaremote;

/**
 * Guardado del emparejamiento con persistencia SÍNCRONA.
 *
 * Defecto real (2026-12-22, OnePlus/ColorOS): el servidor registraba el
 * dispositivo emparejado pero la app volvía a «Ninguna PC emparejada».
 * La causa era guardar con apply() (asíncrono): ColorOS mata el proceso
 * al pasar a segundo plano antes de que el disco reciba el token.
 * Aquí el emparejamiento solo se da por bueno tras commit(), que escribe
 * en disco antes de devolver. Java puro para poder probarlo en JVM
 * simulando la muerte del proceso justo después de pair_ok.
 */
public final class GuardadoEmparejamiento {

    /** Editor mínimo (SharedPreferences.Editor en Android, falso en pruebas). */
    public interface Editor {
        Editor putString(String clave, String valor);
        Editor putInt(String clave, int valor);
        /** Escritura síncrona a disco. Devuelve si quedó guardado. */
        boolean commit();
        /** Escritura asíncrona: puede perderse si el proceso muere. No usar aquí. */
        void apply();
    }

    private GuardadoEmparejamiento() {}

    /**
     * Guarda host/puerto/nombre/mac/token/huella de forma síncrona.
     * Nunca llama a apply(). Devuelve el resultado de commit().
     */
    public static boolean guardar(Editor e, String host, int puerto, String nombre,
                                  String mac, String token, String huella) {
        if (token == null || token.isEmpty() || host == null || host.isEmpty()) return false;
        e.putString("host", host);
        e.putInt("puerto", puerto);
        e.putString("nombre_pc", nombre == null ? "" : nombre);
        e.putString("mac", mac == null ? "" : mac);
        e.putString("token", token);
        e.putString("huella", huella == null ? "" : huella);
        return e.commit();
    }
}

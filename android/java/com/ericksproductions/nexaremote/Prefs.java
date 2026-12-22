package com.ericksproductions.nexaremote;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.LinkedHashSet;
import java.util.Set;

/** Preferencias y datos del emparejamiento (solo en el teléfono). */
public final class Prefs {
    private final SharedPreferences sp;

    public Prefs(Context ctx) {
        sp = ctx.getSharedPreferences("nexa_remote", Context.MODE_PRIVATE);
    }

    public String host() { return sp.getString("host", ""); }
    public int puerto() { return sp.getInt("puerto", 19512); }
    public String nombrePc() { return sp.getString("nombre_pc", ""); }
    public String mac() { return sp.getString("mac", ""); }
    public String token() { return sp.getString("token", ""); }
    public String huella() { return sp.getString("huella", ""); }
    public boolean emparejado() { return !token().isEmpty() && !host().isEmpty(); }

    public void guardarServidor(String host, int puerto, String nombre, String mac) {
        SharedPreferences.Editor e = sp.edit();
        if (host != null && !host.isEmpty()) e.putString("host", host);
        if (puerto > 0) e.putInt("puerto", puerto);
        if (nombre != null && !nombre.isEmpty()) e.putString("nombre_pc", nombre);
        if (mac != null && !mac.isEmpty()) e.putString("mac", mac);
        e.commit(); // síncrono: ColorOS puede matar el proceso al instante
    }

    /**
     * Emparejamiento con commit() síncrono ANTES de darlo por bueno.
     * Con apply() el token se perdía si ColorOS mataba el proceso al
     * pasar a segundo plano (defecto real del 2026-12-22).
     * Devuelve true solo si quedó escrito en disco.
     */
    public boolean guardarEmparejamiento(String host, int puerto, String nombre, String mac,
                                         String token, String huella) {
        final SharedPreferences.Editor real = sp.edit();
        GuardadoEmparejamiento.Editor editor = new GuardadoEmparejamiento.Editor() {
            public GuardadoEmparejamiento.Editor putString(String clave, String valor) {
                real.putString(clave, valor);
                return this;
            }
            public GuardadoEmparejamiento.Editor putInt(String clave, int valor) {
                real.putInt(clave, valor);
                return this;
            }
            public boolean commit() { return real.commit(); }
            public void apply() { real.apply(); }
        };
        return GuardadoEmparejamiento.guardar(editor, host, puerto, nombre, mac, token, huella);
    }

    public void olvidar() {
        sp.edit().remove("token").remove("huella").commit();
    }

    public void guardarMac(String mac) { sp.edit().putString("mac", mac).commit(); }

    // Ajustes de la app
    public boolean escribirEnVivo() { return sp.getBoolean("escribir_en_vivo", false); }
    public void escribirEnVivo(boolean v) {
        sp.edit().putBoolean("escribir_en_vivo", v).commit();
    }

    /** Corrector del teclado en «Escribir en vivo»: activado por defecto. */
    public boolean usarCorrector() { return sp.getBoolean("usar_corrector", true); }
    public void usarCorrector(boolean v) {
        sp.edit().putBoolean("usar_corrector", v).commit();
    }

    public boolean ayudaCombinadoVista() { return sp.getBoolean("ayuda_combinado", false); }
    public void marcarAyudaCombinadoVista() {
        sp.edit().putBoolean("ayuda_combinado", true).commit();
    }

    public boolean ayudaPantallaVista() { return sp.getBoolean("ayuda_pantalla", false); }
    public void marcarAyudaPantallaVista() {
        sp.edit().putBoolean("ayuda_pantalla", true).commit();
    }

    public boolean temaClaro() { return sp.getBoolean("tema_claro", false); }
    public void temaClaro(boolean v) { sp.edit().putBoolean("tema_claro", v).apply(); }
    public boolean haptica() { return sp.getBoolean("haptica", true); }
    public void haptica(boolean v) { sp.edit().putBoolean("haptica", v).apply(); }
    public boolean pausaLlamada() { return sp.getBoolean("pausa_llamada", false); }
    public void pausaLlamada(boolean v) { sp.edit().putBoolean("pausa_llamada", v).apply(); }
    public boolean notificacionActiva() { return sp.getBoolean("notificacion", false); }
    public void notificacionActiva(boolean v) { sp.edit().putBoolean("notificacion", v).apply(); }
    public float sensibilidad() { return sp.getFloat("sensibilidad", 1.6f); }
    public void sensibilidad(float v) { sp.edit().putFloat("sensibilidad", v).apply(); }
    public boolean scrollInvertido() { return sp.getBoolean("scroll_invertido", false); }
    public void scrollInvertido(boolean v) { sp.edit().putBoolean("scroll_invertido", v).apply(); }
    public String accionTile() { return sp.getString("accion_tile", "playpause"); }
    public void accionTile(String v) { sp.edit().putString("accion_tile", v).apply(); }

    // Favoritos del catálogo
    public Set<String> favoritos() {
        return new LinkedHashSet<String>(sp.getStringSet("favoritos", new LinkedHashSet<String>()));
    }

    public boolean esFavorito(String id) { return favoritos().contains(id); }

    public void alternarFavorito(String id) {
        Set<String> f = favoritos();
        if (f.contains(id)) f.remove(id); else f.add(id);
        sp.edit().putStringSet("favoritos", f).apply();
    }

    // Widget: acción por hueco (4 huecos por widget)
    public String accionWidget(int widgetId, int hueco) {
        String[] defecto = {"playpause", "next", "volup", "lock"};
        return sp.getString("widget_" + widgetId + "_" + hueco, defecto[hueco % 4]);
    }

    public void accionWidget(int widgetId, int hueco, String accion) {
        sp.edit().putString("widget_" + widgetId + "_" + hueco, accion).apply();
    }

    public void borrarWidget(int widgetId) {
        SharedPreferences.Editor e = sp.edit();
        for (int i = 0; i < 4; i++) e.remove("widget_" + widgetId + "_" + i);
        e.apply();
    }
}

package com.ericksproductions.nexaremote;

import java.util.List;

/** Tests de distribución PC y modificadores sin pegarse. */
public final class PruebaTecladoPc {
    private static int fallos = 0;
    private static int total = 0;

    private static void cierto(String nombre, boolean condicion) {
        total++;
        if (!condicion) {
            fallos++;
            System.out.println("FALLO " + nombre);
        } else {
            System.out.println("ok    " + nombre);
        }
    }

    private static boolean existe(List<List<TecladoPc.Tecla>> filas, String codigo) {
        for (List<TecladoPc.Tecla> fila : filas)
            for (TecladoPc.Tecla t : fila)
                if (t.codigo.equals(codigo)) return true;
        return false;
    }

    public static void main(String[] args) {
        List<List<TecladoPc.Tecla>> completo = TecladoPc.filas(true);
        cierto("6 filas", completo.size() == 6);
        String[] esenciales = {"esc", "f1", "f12", "printscreen", "backspace",
                "tab", "q", "p", "capslock", "a", "ñ", "enter", "shift",
                "z", "m", "ctrl", "win", "alt", "space", "altgr", "menu",
                "insert", "delete", "home", "end", "pageup", "pagedown",
                "up", "down", "left", "right", "numlock", "numpad0",
                "numpad9", "divide", "multiply", "subtract", "add", "decimal"};
        for (String codigo : esenciales)
            cierto("tecla " + codigo, existe(completo, codigo));

        List<List<TecladoPc.Tecla>> principal = TecladoPc.filas(false);
        cierto("sin numerico no hay numpad", !existe(principal, "numpad7"));
        cierto("sin numerico hay flechas", existe(principal, "up")
                && existe(principal, "left"));
        cierto("sin numerico hay navegacion", existe(principal, "insert")
                && existe(principal, "delete") && existe(principal, "pageup")
                && existe(principal, "pagedown"));

        TecladoPc.Modificadores mods = new TecladoPc.Modificadores();
        mods.alternar("shift");
        List<String> combo = mods.comboPara("a");
        cierto("shift+letra", combo.size() == 2
                && combo.get(0).equals("shift") && combo.get(1).equals("a"));
        cierto("shift se libera tras la letra", !mods.hayActivos());
        List<String> sola = mods.comboPara("b");
        cierto("siguiente letra sin shift", sola.size() == 1);

        mods.alternar("ctrl");
        mods.alternar("alt");
        List<String> ctrlAlt = mods.comboPara("tab");
        cierto("ctrl+alt+tab", ctrlAlt.size() == 3);
        cierto("ctrl+alt liberados", !mods.hayActivos());

        mods.alternar("shift");
        mods.alternar("shift");
        cierto("doble toque desactiva", !mods.activo("shift"));

        mods.alternar("win");
        mods.limpiar();
        cierto("salir limpia todo", !mods.hayActivos());

        // 1.0.6: filas uniformes y etiquetas completas sin partir.
        for (boolean numerico : new boolean[]{true, false}) {
            java.util.List<java.util.List<TecladoPc.Tecla>> filas =
                    TecladoPc.filas(numerico);
            float total = TecladoPc.unidades(filas.get(0));
            for (java.util.List<TecladoPc.Tecla> fila : filas)
                cierto("fila uniforme numerico=" + numerico,
                        Math.abs(TecladoPc.unidades(fila) - total) < 0.01f);
            // Anchos típicos: apaisado 915dp (sin numérico, como se
            // muestra) y vertical con scroll 780dp.
            for (float anchoUtil : new float[]{915f - 28f, 780f - 28f}) {
                if (numerico && anchoUtil < 800f) continue;
                float unidad = anchoUtil / total;
                for (java.util.List<TecladoPc.Tecla> fila : filas)
                    for (TecladoPc.Tecla t : fila) {
                        if (t.etiqueta.isEmpty()) continue;
                        cierto("etiqueta sin partir " + t.etiqueta
                                        + " a " + (int) anchoUtil + "dp",
                                !t.etiqueta.contains("\n")
                                        && TecladoPc.etiquetaCabe(t.etiqueta,
                                                unidad * t.ancho - 4f,
                                                TecladoPc.tamanoEtiqueta(
                                                        t.etiqueta,
                                                        unidad * t.ancho - 4f)));
                    }
            }
        }
        cierto("alto fila llena apaisado", TecladoPc.altoFila(300f) == 50f);
        cierto("tecla proporcionada en apaisado (casi cuadrada o mas ancha)",
                (915f - 28f) / TecladoPc.totalUnidades(false)
                        > TecladoPc.altoFila(411f - 44f - 20f) * 0.75f);

        // Capa Fn del modo combinado.
        cierto("fn+1=f1", "f1".equals(TecladoPc.teclaFn("1")));
        cierto("fn+0=f10", "f10".equals(TecladoPc.teclaFn("0")));
        cierto("fn+minus=f11", "f11".equals(TecladoPc.teclaFn("minus")));
        cierto("fn+arriba=repag", "pageup".equals(TecladoPc.teclaFn("up")));
        cierto("fn+borrar=supr", "delete".equals(TecladoPc.teclaFn("backspace")));
        cierto("fn+letra sin funcion", TecladoPc.teclaFn("a") == null);

        System.out.println(fallos == 0
                ? "TECLADO PC: " + total + "/" + total + " en verde"
                : "TECLADO PC: " + fallos + " fallos de " + total);
        if (fallos > 0) System.exit(1);
    }
}

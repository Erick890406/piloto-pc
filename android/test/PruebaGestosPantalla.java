package com.ericksproductions.nexaremote;

/** Tests de gestos de cierre: cortina desde arriba y lengüeta. */
public final class PruebaGestosPantalla {
    private static int fallos = 0;
    private static int total = 0;

    private static void cierto(String nombre, boolean real, boolean esperado) {
        total++;
        if (real != esperado) {
            fallos++;
            System.out.println("FALLO " + nombre + ": esperado " + esperado
                    + " real " + real);
        } else {
            System.out.println("ok    " + nombre);
        }
    }

    public static void main(String[] args) {
        float borde = 48f, minimo = 120f;
        cierto("cortina clara cierra",
                GestosPantalla.esCierreDesdeArriba(10, 5, 200, 1, borde, minimo), true);
        cierto("pan en medio no cierra",
                GestosPantalla.esCierreDesdeArriba(500, 0, 200, 1, borde, minimo), false);
        cierto("deslizamiento corto no cierra",
                GestosPantalla.esCierreDesdeArriba(10, 0, 60, 1, borde, minimo), false);
        cierto("dos dedos no cierra (pellizco)",
                GestosPantalla.esCierreDesdeArriba(10, 0, 200, 2, borde, minimo), false);
        cierto("de lado no cierra",
                GestosPantalla.esCierreDesdeArriba(10, 200, 130, 1, borde, minimo), false);
        cierto("hacia arriba no cierra",
                GestosPantalla.esCierreDesdeArriba(10, 0, -200, 1, borde, minimo), false);
        cierto("toque lengueta centro",
                GestosPantalla.esToqueLengueta(1200, 10, 2400, 180, 60), true);
        cierto("toque fuera de lengueta",
                GestosPantalla.esToqueLengueta(300, 10, 2400, 180, 60), false);
        cierto("toque bajo lengueta es clic PC",
                GestosPantalla.esToqueLengueta(1200, 200, 2400, 180, 60), false);

        System.out.println(fallos == 0
                ? "GESTOS: " + total + "/" + total + " en verde"
                : "GESTOS: " + fallos + " fallos de " + total);
        if (fallos > 0) System.exit(1);
    }
}
